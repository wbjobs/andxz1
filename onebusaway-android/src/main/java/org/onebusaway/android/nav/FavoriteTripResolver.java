/*
 * Copyright (C) 2024 University of South Florida (sjbarbeau@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.onebusaway.android.nav;

import android.content.Context;
import android.text.TextUtils;
import android.util.Log;

import org.onebusaway.android.io.ObaApi;
import org.onebusaway.android.io.elements.ObaArrivalInfo;
import org.onebusaway.android.io.elements.ObaTripSchedule;
import org.onebusaway.android.io.request.ObaArrivalInfoRequest;
import org.onebusaway.android.io.request.ObaArrivalInfoResponse;
import org.onebusaway.android.io.request.ObaTripDetailsRequest;
import org.onebusaway.android.io.request.ObaTripDetailsResponse;

import java.util.Calendar;

/**
 * Resolves a favorite trip's stale tripId to a fresh, currently-active tripId.
 *
 * Trip IDs expire after GTFS schedule updates. This resolver uses a tiered
 * matching strategy to find the current trip that best matches the favorite's
 * stored attributes (route, direction, stops, headsign, departure time).
 */
public class FavoriteTripResolver {

    private static final String TAG = "FavoriteTripResolver";

    /** Maximum time window (in minutes) for exact-match arrival matching */
    private static final int EXACT_MATCH_WINDOW_MINUTES = 10;

    /** Maximum time window (in minutes) for time-shifted match */
    private static final int TIME_SHIFTED_WINDOW_MINUTES = 60;

    /** Arrival query window (in minutes ahead of now) */
    private static final int ARRIVAL_QUERY_MINUTES_AFTER = 120;

    public enum MatchStatus {
        /** Exact match found (fast path or arrival match within time window) */
        EXACT_MATCH,
        /** Match found but departure time has shifted significantly */
        TIME_SHIFTED,
        /** Route matches but headsign differs or destination not verified */
        APPROXIMATE,
        /** No matching trip found at the origin stop */
        NO_MATCH,
        /** Network or API error during resolution */
        NETWORK_ERROR
    }

    /**
     * Immutable result of a trip resolution attempt.
     */
    public static class ResolveResult {
        public final MatchStatus status;
        public final String tripId;
        public final String message;
        public final long actualDepartureMinutes;

        public ResolveResult(MatchStatus status, String tripId, String message) {
            this(status, tripId, message, -1);
        }

        public ResolveResult(MatchStatus status, String tripId, String message,
                long actualDepartureMinutes) {
            this.status = status;
            this.tripId = tripId;
            this.message = message;
            this.actualDepartureMinutes = actualDepartureMinutes;
        }

        public boolean isSuccess() {
            return status == MatchStatus.EXACT_MATCH || status == MatchStatus.TIME_SHIFTED;
        }
    }

    /**
     * Resolve a favorite trip to a fresh tripId.
     *
     * This method performs network calls and must NOT be called on the main thread.
     *
     * @param context              Application context
     * @param lastKnownTripId      The cached tripId (may be stale)
     * @param routeId              The route ID (stable across GTFS updates)
     * @param originStopId         The stop where the user boards
     * @param destinationStopId    The stop where the user exits
     * @param headsign             The stored headsign text
     * @param departureMinutes     Expected departure time in minutes-from-midnight
     * @return ResolveResult with match status, resolved tripId, and user message
     */
    public static ResolveResult resolve(Context context, String lastKnownTripId,
            String routeId, String originStopId, String destinationStopId,
            String headsign, int departureMinutes) {

        // Strategy 1: Fast path - try last known tripId
        if (!TextUtils.isEmpty(lastKnownTripId)) {
            ResolveResult fastResult = tryFastPath(context, lastKnownTripId,
                    destinationStopId);
            if (fastResult != null && fastResult.status == MatchStatus.EXACT_MATCH) {
                return fastResult;
            }
        }

        // Strategy 2: Arrival matching at origin stop
        return tryArrivalMatching(context, routeId, originStopId, destinationStopId,
                headsign, departureMinutes);
    }

    /**
     * Fast path: validate the last known tripId against the current schedule.
     */
    private static ResolveResult tryFastPath(Context context, String tripId,
            String destinationStopId) {
        try {
            ObaTripDetailsResponse response = ObaTripDetailsRequest
                    .newRequest(context, tripId)
                    .call();

            if (response.getCode() != ObaApi.OBA_OK) {
                Log.d(TAG, "Fast path: tripId " + tripId + " returned code "
                        + response.getCode());
                return null; // Trip doesn't exist, fall through to arrival matching
            }

            // Validate destination stop is still in schedule
            ObaTripSchedule schedule = response.getSchedule();
            if (schedule != null && schedule.getStopTimes() != null) {
                for (ObaTripSchedule.StopTime st : schedule.getStopTimes()) {
                    if (destinationStopId.equals(st.getStopId())) {
                        return new ResolveResult(MatchStatus.EXACT_MATCH, tripId,
                                "Trip matched via cached ID");
                    }
                }
            }

            // Trip exists but destination stop is no longer on this route
            Log.d(TAG, "Fast path: tripId valid but destination stop not in schedule");
            return new ResolveResult(MatchStatus.APPROXIMATE, tripId,
                    "Route may have changed");

        } catch (Exception e) {
            Log.w(TAG, "Fast path failed: " + e.getMessage());
            return null; // Fall through to arrival matching
        }
    }

    /**
     * Arrival matching: query arrivals at the origin stop and find the best
     * match by route + headsign + departure time.
     */
    private static ResolveResult tryArrivalMatching(Context context, String routeId,
            String originStopId, String destinationStopId,
            String headsign, int departureMinutes) {
        try {
            ObaArrivalInfoResponse response = ObaArrivalInfoRequest
                    .newRequest(context, originStopId, ARRIVAL_QUERY_MINUTES_AFTER)
                    .call();

            if (response.getCode() != ObaApi.OBA_OK) {
                return new ResolveResult(MatchStatus.NETWORK_ERROR, null,
                        "Failed to query arrivals at origin stop");
            }

            ObaArrivalInfo[] arrivals = response.getArrivalInfo();
            if (arrivals == null || arrivals.length == 0) {
                return new ResolveResult(MatchStatus.NO_MATCH, null,
                        "No upcoming arrivals at origin stop");
            }

            String normalizedHeadsign = normalizeHeadsign(headsign);

            // Find best matching arrival
            ObaArrivalInfo bestMatch = null;
            int bestTimeDelta = Integer.MAX_VALUE;
            boolean headsignMatched = false;

            for (ObaArrivalInfo arrival : arrivals) {
                // Must match route
                if (!routeId.equals(arrival.getRouteId())) {
                    continue;
                }

                long arrivalDepartureMin = getMinutesFromMidnight(
                        arrival.getScheduledDepartureTime());
                int timeDelta = Math.abs((int) (arrivalDepartureMin - departureMinutes));

                // Handle day boundary wrap
                if (timeDelta > 720) {
                    timeDelta = 1440 - timeDelta;
                }

                boolean thisHeadsignMatches = normalizedHeadsignMatches(
                        normalizedHeadsign, arrival.getHeadsign());

                if (thisHeadsignMatches && timeDelta <= EXACT_MATCH_WINDOW_MINUTES) {
                    // Exact match: same route, same headsign, within time window
                    if (timeDelta < bestTimeDelta) {
                        bestMatch = arrival;
                        bestTimeDelta = timeDelta;
                        headsignMatched = true;
                    }
                } else if (thisHeadsignMatches && timeDelta <= TIME_SHIFTED_WINDOW_MINUTES) {
                    // Time-shifted match
                    if (!headsignMatched && timeDelta < bestTimeDelta) {
                        bestMatch = arrival;
                        bestTimeDelta = timeDelta;
                        headsignMatched = true;
                    }
                } else if (!headsignMatched && bestMatch == null
                        && timeDelta <= TIME_SHIFTED_WINDOW_MINUTES) {
                    // Approximate: route matches, headsign differs
                    if (timeDelta < bestTimeDelta) {
                        bestMatch = arrival;
                        bestTimeDelta = timeDelta;
                    }
                }
            }

            if (bestMatch == null) {
                return new ResolveResult(MatchStatus.NO_MATCH, null,
                        "No matching trip found for this route");
            }

            // Post-match validation: verify destination stop is in the trip's schedule
            boolean destVerified = verifyDestinationInTrip(context, bestMatch.getTripId(),
                    destinationStopId);

            if (!destVerified) {
                return new ResolveResult(MatchStatus.APPROXIMATE, bestMatch.getTripId(),
                        "Route may have changed - destination stop not confirmed",
                        getMinutesFromMidnight(bestMatch.getScheduledDepartureTime()));
            }

            if (headsignMatched) {
                if (bestTimeDelta <= EXACT_MATCH_WINDOW_MINUTES) {
                    return new ResolveResult(MatchStatus.EXACT_MATCH, bestMatch.getTripId(),
                            "Trip found",
                            getMinutesFromMidnight(bestMatch.getScheduledDepartureTime()));
                } else {
                    return new ResolveResult(MatchStatus.TIME_SHIFTED, bestMatch.getTripId(),
                            "Schedule changed",
                            getMinutesFromMidnight(bestMatch.getScheduledDepartureTime()));
                }
            } else {
                return new ResolveResult(MatchStatus.APPROXIMATE, bestMatch.getTripId(),
                        "Headsign differs from saved trip",
                        getMinutesFromMidnight(bestMatch.getScheduledDepartureTime()));
            }

        } catch (Exception e) {
            Log.e(TAG, "Arrival matching failed: " + e.getMessage());
            return new ResolveResult(MatchStatus.NETWORK_ERROR, null,
                    "Network error during trip resolution");
        }
    }

    /**
     * Verify that the destination stop appears in the given trip's schedule.
     */
    private static boolean verifyDestinationInTrip(Context context, String tripId,
            String destinationStopId) {
        try {
            ObaTripDetailsResponse response = ObaTripDetailsRequest
                    .newRequest(context, tripId)
                    .call();

            if (response.getCode() != ObaApi.OBA_OK) {
                return false;
            }

            ObaTripSchedule schedule = response.getSchedule();
            if (schedule == null || schedule.getStopTimes() == null) {
                return false;
            }

            for (ObaTripSchedule.StopTime st : schedule.getStopTimes()) {
                if (destinationStopId.equals(st.getStopId())) {
                    return true;
                }
            }
            return false;

        } catch (Exception e) {
            Log.w(TAG, "Destination verification failed: " + e.getMessage());
            return false;
        }
    }

    /**
     * Normalize a headsign string for fuzzy comparison.
     */
    private static String normalizeHeadsign(String headsign) {
        if (TextUtils.isEmpty(headsign)) {
            return "";
        }
        return headsign.trim().toLowerCase().replaceAll("\\s+", " ");
    }

    /**
     * Check if the stored headsign matches the arrival's headsign.
     */
    private static boolean normalizedHeadsignMatches(String storedNormalized,
            String arrivalHeadsign) {
        if (TextUtils.isEmpty(storedNormalized)) {
            return false;
        }
        String arrivalNormalized = normalizeHeadsign(arrivalHeadsign);
        return storedNormalized.equals(arrivalNormalized);
    }

    /**
     * Convert a timestamp (milliseconds since epoch) to minutes-from-midnight
     * in the device's local timezone.
     */
    private static long getMinutesFromMidnight(long timestampMs) {
        if (timestampMs <= 0) {
            return 0;
        }
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timestampMs);
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
    }
}
