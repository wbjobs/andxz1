/*
 * Copyright (C) 2026 OneBusAway contributors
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

import org.onebusaway.android.io.ObaApi;
import org.onebusaway.android.io.elements.ObaArrivalInfo;
import org.onebusaway.android.io.elements.ObaTripSchedule;
import org.onebusaway.android.io.request.ObaArrivalInfoRequest;
import org.onebusaway.android.io.request.ObaArrivalInfoResponse;
import org.onebusaway.android.io.request.ObaTripDetailsRequest;
import org.onebusaway.android.io.request.ObaTripDetailsResponse;

/**
 * Re-resolves a fresh trip ID for a saved favorite trip so its destination reminder can be
 * restarted.
 *
 * <p>A favorite stores a <em>recoverable identity</em> (route + headsign + boarding/destination
 * stops + scheduled departure time-of-day) rather than the trip ID itself, because trip IDs
 * expire. This looks up the current arrivals at the boarding stop, matches the saved run by route,
 * headsign and scheduled time-of-day, then loads that trip's details to find the
 * stop-before-destination required to start the reminder (mirroring the live
 * destination-reminder flow).
 *
 * <p>The network calls are blocking, so {@link #resolve(Context)} must be called off the main
 * thread. The caller is responsible for any precondition checks (location/notification
 * permissions) and for acting on the {@link Result}.
 */
public class FavoriteTripResolver {

    /** How far ahead (minutes) to look for matching departures at the boarding stop. */
    private static final int LOOKAHEAD_MINUTES = 120;

    /**
     * Max difference between the saved and a candidate scheduled time-of-day for the candidate to
     * be considered the same run. Schedules drift slightly day to day, so a window is allowed and
     * the nearest candidate within it wins.
     */
    private static final long MATCH_TOLERANCE_SECONDS = 15 * 60;

    private static final long SECONDS_PER_DAY = 24 * 60 * 60;

    /** Why a restart could not be resolved. The caller maps these onto a graceful fallback. */
    public enum Failure {
        /** Couldn't reach the server / got a bad response when listing arrivals. */
        ARRIVALS_UNAVAILABLE,
        /** No upcoming departure at the boarding stop matched the saved trip. */
        NO_MATCHING_TRIP,
        /** Matched a trip, but couldn't load its details to locate the destination. */
        TRIP_DETAILS_UNAVAILABLE,
        /** The destination stop is no longer part of the resolved trip. */
        DESTINATION_NOT_ON_TRIP
    }

    /** Outcome of a resolve attempt: either a usable trip leg or a {@link Failure}. */
    public static final class Result {

        public final boolean success;

        public final Failure failure;

        public final String tripId;

        public final String destinationStopId;

        public final String beforeStopId;

        private Result(boolean success, Failure failure, String tripId,
                String destinationStopId, String beforeStopId) {
            this.success = success;
            this.failure = failure;
            this.tripId = tripId;
            this.destinationStopId = destinationStopId;
            this.beforeStopId = beforeStopId;
        }

        static Result success(String tripId, String destinationStopId, String beforeStopId) {
            return new Result(true, null, tripId, destinationStopId, beforeStopId);
        }

        static Result failure(Failure failure) {
            return new Result(false, failure, null, null, null);
        }
    }

    private final String mRouteId;

    private final String mHeadsign;

    private final String mBoardingStopId;

    private final String mDestinationStopId;

    private final long mScheduledDepartureSeconds;

    /**
     * @param scheduledDepartureSeconds scheduled departure time-of-day from the boarding stop, in
     *                                  seconds since midnight of the service day
     */
    public FavoriteTripResolver(String routeId, String headsign, String boardingStopId,
            String destinationStopId, long scheduledDepartureSeconds) {
        mRouteId = routeId;
        mHeadsign = headsign;
        mBoardingStopId = boardingStopId;
        mDestinationStopId = destinationStopId;
        mScheduledDepartureSeconds = scheduledDepartureSeconds;
    }

    /**
     * Blocking. Must be called off the main thread.
     *
     * @return a {@link Result} carrying either a fresh trip leg to start, or a {@link Failure}.
     */
    public Result resolve(Context context) {
        ObaArrivalInfoResponse arrivals;
        try {
            arrivals = ObaArrivalInfoRequest
                    .newRequest(context, mBoardingStopId, LOOKAHEAD_MINUTES).call();
        } catch (Exception e) {
            return Result.failure(Failure.ARRIVALS_UNAVAILABLE);
        }
        if (arrivals == null || arrivals.getCode() != ObaApi.OBA_OK) {
            return Result.failure(Failure.ARRIVALS_UNAVAILABLE);
        }

        String freshTripId = matchTripId(arrivals.getArrivalInfo());
        if (freshTripId == null) {
            return Result.failure(Failure.NO_MATCHING_TRIP);
        }

        ObaTripDetailsResponse details;
        try {
            details = ObaTripDetailsRequest.newRequest(context, freshTripId).call();
        } catch (Exception e) {
            return Result.failure(Failure.TRIP_DETAILS_UNAVAILABLE);
        }
        if (details == null || details.getCode() != ObaApi.OBA_OK
                || details.getSchedule() == null) {
            return Result.failure(Failure.TRIP_DETAILS_UNAVAILABLE);
        }

        String beforeStopId = findBeforeStopId(details.getSchedule(), mDestinationStopId);
        if (beforeStopId == null) {
            return Result.failure(Failure.DESTINATION_NOT_ON_TRIP);
        }
        return Result.success(freshTripId, mDestinationStopId, beforeStopId);
    }

    /**
     * Picks the trip ID of the upcoming departure that best matches the saved run: same route,
     * same headsign (when one was saved), and the scheduled time-of-day closest to the saved one
     * within {@link #MATCH_TOLERANCE_SECONDS}.
     */
    private String matchTripId(ObaArrivalInfo[] arrivals) {
        if (arrivals == null) {
            return null;
        }
        boolean checkHeadsign = !TextUtils.isEmpty(mHeadsign);
        String best = null;
        long bestDiff = Long.MAX_VALUE;
        for (ObaArrivalInfo a : arrivals) {
            if (!mRouteId.equals(a.getRouteId())) {
                continue;
            }
            if (checkHeadsign
                    && !mHeadsign.trim().equalsIgnoreCase(safeTrim(a.getHeadsign()))) {
                continue;
            }
            long scheduled = a.getScheduledDepartureTime();
            long serviceDate = a.getServiceDate();
            if (scheduled <= 0 || serviceDate <= 0) {
                // No usable scheduled time to match against.
                continue;
            }
            long todSeconds = (scheduled - serviceDate) / 1000L;
            long diff = circularDiffSeconds(todSeconds, mScheduledDepartureSeconds);
            if (diff <= MATCH_TOLERANCE_SECONDS && diff < bestDiff) {
                bestDiff = diff;
                best = a.getTripId();
            }
        }
        return best;
    }

    /**
     * The stop immediately before {@code destinationStopId} in the trip, or null if the
     * destination isn't on the trip (or is its first stop).
     */
    private static String findBeforeStopId(ObaTripSchedule schedule, String destinationStopId) {
        ObaTripSchedule.StopTime[] stopTimes = schedule.getStopTimes();
        if (stopTimes == null) {
            return null;
        }
        for (int i = 1; i < stopTimes.length; i++) {
            if (destinationStopId.equals(stopTimes[i].getStopId())) {
                return stopTimes[i - 1].getStopId();
            }
        }
        return null;
    }

    /** Absolute time-of-day difference in seconds, accounting for wrap-around at midnight. */
    private static long circularDiffSeconds(long a, long b) {
        long d = Math.abs(a - b) % SECONDS_PER_DAY;
        return Math.min(d, SECONDS_PER_DAY - d);
    }

    private static String safeTrim(String s) {
        return s == null ? null : s.trim();
    }
}
