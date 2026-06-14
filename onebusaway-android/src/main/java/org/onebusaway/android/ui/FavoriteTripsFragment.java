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
package org.onebusaway.android.ui;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.database.Cursor;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.ContextMenu;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.nav.FavoriteTripResolver;
import org.onebusaway.android.nav.NavigationService;
import org.onebusaway.android.provider.ObaContract;
import org.onebusaway.android.util.LocationUtils;
import org.onebusaway.android.util.UIUtils;

import androidx.cursoradapter.widget.SimpleCursorAdapter;
import androidx.loader.app.LoaderManager;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;

import java.util.Calendar;

/**
 * Lists saved favorite trips and lets the user restart a destination reminder with a single tap.
 *
 * <p>Because trip IDs expire, each row stores a <em>recoverable identity</em> (route + headsign +
 * boarding/destination stops + scheduled departure time-of-day). Tapping a row re-resolves a fresh
 * trip ID off the main thread via {@link FavoriteTripResolver} and then starts
 * {@link NavigationService}. If re-resolution fails for any reason, it degrades gracefully by
 * showing a short explanation and opening the boarding stop's arrivals so the user can pick the
 * trip manually.
 */
public final class FavoriteTripsFragment extends ListFragment
        implements LoaderManager.LoaderCallbacks<Cursor> {

    public static final String TAG = "FavoriteTripsFragment";

    private static final String[] PROJECTION = {
            ObaContract.FavoriteTrips._ID,
            ObaContract.FavoriteTrips.ROUTE_ID,
            ObaContract.FavoriteTrips.ROUTE_SHORT_NAME,
            ObaContract.FavoriteTrips.HEADSIGN,
            ObaContract.FavoriteTrips.BOARDING_STOP_ID,
            ObaContract.FavoriteTrips.BOARDING_STOP_NAME,
            ObaContract.FavoriteTrips.DESTINATION_STOP_ID,
            ObaContract.FavoriteTrips.DESTINATION_STOP_NAME,
            ObaContract.FavoriteTrips.SCHEDULED_DEPARTURE
    };

    private static final int COL_ID = 0;

    private static final int COL_ROUTE_ID = 1;

    private static final int COL_ROUTE_SHORT_NAME = 2;

    private static final int COL_HEADSIGN = 3;

    private static final int COL_BOARDING_STOP_ID = 4;

    private static final int COL_BOARDING_STOP_NAME = 5;

    private static final int COL_DESTINATION_STOP_ID = 6;

    private static final int COL_DESTINATION_STOP_NAME = 7;

    private static final int COL_SCHEDULED_DEPARTURE = 8;

    private static final int CONTEXT_MENU_DELETE = 1;

    private static final Handler mHandler = new Handler();

    private SimpleCursorAdapter mAdapter;

    private Observer mObserver;

    private class Observer extends ContentObserver {

        Observer() {
            super(mHandler);
        }

        @Override
        public boolean deliverSelfNotifications() {
            return false;
        }

        @Override
        public void onChange(boolean selfChange) {
            if (isAdded()) {
                getLoaderManager().restartLoader(0, null, FavoriteTripsFragment.this);
            }
        }
    }

    @Override
    public void onActivityCreated(Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        setEmptyText(getString(R.string.favorite_trips_empty));
        registerForContextMenu(getListView());

        mAdapter = newAdapter();
        setListAdapter(mAdapter);

        ContentResolver cr = getActivity().getContentResolver();
        mObserver = new Observer();
        cr.registerContentObserver(ObaContract.FavoriteTrips.CONTENT_URI, true, mObserver);

        getLoaderManager().initLoader(0, null, this);
    }

    @Override
    public void onDestroy() {
        if (mObserver != null) {
            ContentResolver cr = getActivity().getContentResolver();
            cr.unregisterContentObserver(mObserver);
            mObserver = null;
        }
        super.onDestroy();
    }

    private SimpleCursorAdapter newAdapter() {
        final String[] from = {
                ObaContract.FavoriteTrips.DESTINATION_STOP_NAME,
                ObaContract.FavoriteTrips.ROUTE_SHORT_NAME,
                ObaContract.FavoriteTrips.HEADSIGN,
                ObaContract.FavoriteTrips.SCHEDULED_DEPARTURE
        };
        final int[] to = {
                R.id.name,
                R.id.route_name,
                R.id.headsign,
                R.id.departure_time
        };
        SimpleCursorAdapter simpleAdapter =
                new SimpleCursorAdapter(getActivity(), R.layout.trip_list_listitem, null, from,
                        to, 0);

        simpleAdapter.setViewBinder((view, cursor, columnIndex) -> {
            if (columnIndex == COL_DESTINATION_STOP_NAME) {
                String name = cursor.getString(columnIndex);
                if (TextUtils.isEmpty(name)) {
                    name = getString(R.string.trip_info_noname);
                }
                ((TextView) view).setText(getString(R.string.favorite_trip_to, name));
                return true;
            } else if (columnIndex == COL_ROUTE_SHORT_NAME) {
                String routeName = cursor.getString(columnIndex);
                TextView text = (TextView) view;
                if (TextUtils.isEmpty(routeName)) {
                    text.setText("");
                } else {
                    text.setText(getString(R.string.trip_info_route, routeName));
                }
                return true;
            } else if (columnIndex == COL_HEADSIGN) {
                ((TextView) view).setText(UIUtils.formatDisplayText(cursor.getString(columnIndex)));
                return true;
            } else if (columnIndex == COL_SCHEDULED_DEPARTURE) {
                long seconds = cursor.getLong(columnIndex);
                ((TextView) view).setText(getString(R.string.favorite_trip_departs,
                        formatTimeOfDay(getActivity(), seconds)));
                return true;
            }
            return false;
        });
        return simpleAdapter;
    }

    /**
     * Formats a time-of-day (seconds since midnight) as a localized clock time.
     */
    private static String formatTimeOfDay(Context context, long secondsSinceMidnight) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long millis = c.getTimeInMillis() + secondsSinceMidnight * 1000L;
        return DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_TIME);
    }

    @Override
    public Loader<Cursor> onCreateLoader(int id, Bundle args) {
        return new CursorLoader(getActivity(),
                ObaContract.FavoriteTrips.CONTENT_URI,
                PROJECTION,
                null,
                null,
                ObaContract.FavoriteTrips.CREATED_AT + " DESC");
    }

    @Override
    public void onLoadFinished(Loader<Cursor> loader, Cursor data) {
        mAdapter.swapCursor(data);
    }

    @Override
    public void onLoaderReset(Loader<Cursor> loader) {
        mAdapter.swapCursor(null);
    }

    @Override
    public void onListItemClick(ListView l, View v, int position, long id) {
        Cursor c = cursorAt(l, position);
        if (c == null) {
            return;
        }
        restartFavorite(
                c.getString(COL_ROUTE_ID),
                c.getString(COL_HEADSIGN),
                c.getString(COL_BOARDING_STOP_ID),
                c.getString(COL_DESTINATION_STOP_ID),
                c.getLong(COL_SCHEDULED_DEPARTURE));
    }

    /**
     * Re-resolves a fresh trip ID for the saved favorite (off the main thread) and starts the
     * destination reminder, or degrades gracefully on failure.
     */
    private void restartFavorite(final String routeId, final String headsign,
            final String boardingStopId, final String destinationStopId,
            final long scheduledDeparture) {
        final Context context = getActivity();
        if (context == null) {
            return;
        }
        // NavigationService needs location to detect approach; bail early with a hint if it's off.
        if (!LocationUtils.isLocationEnabled(context)) {
            Toast.makeText(context, R.string.favorite_trip_needs_location, Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(context, R.string.favorite_trip_resolving, Toast.LENGTH_SHORT).show();

        final FavoriteTripResolver resolver = new FavoriteTripResolver(routeId, headsign,
                boardingStopId, destinationStopId, scheduledDeparture);
        new Thread(() -> {
            final FavoriteTripResolver.Result result =
                    resolver.resolve(Application.get().getApplicationContext());
            mHandler.post(() -> onFavoriteResolved(result, boardingStopId));
        }).start();
    }

    private void onFavoriteResolved(FavoriteTripResolver.Result result, String boardingStopId) {
        if (!isAdded()) {
            return;
        }
        Context context = getActivity();
        if (context == null) {
            return;
        }
        if (result.success) {
            Intent serviceIntent = new Intent(context, NavigationService.class);
            serviceIntent.putExtra(NavigationService.TRIP_ID, result.tripId);
            serviceIntent.putExtra(NavigationService.DESTINATION_ID, result.destinationStopId);
            serviceIntent.putExtra(NavigationService.BEFORE_STOP_ID, result.beforeStopId);
            startNavigationService(serviceIntent);
            Toast.makeText(context, R.string.destination_reminder_title, Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(context, failureMessage(result.failure), Toast.LENGTH_LONG).show();
            // Graceful degradation: open arrivals at the boarding stop so the user can re-pick.
            ArrivalsListActivity.start(context, boardingStopId);
        }
    }

    private static int failureMessage(FavoriteTripResolver.Failure failure) {
        switch (failure) {
            case NO_MATCHING_TRIP:
                return R.string.favorite_trip_error_no_match;
            case TRIP_DETAILS_UNAVAILABLE:
                return R.string.favorite_trip_error_details;
            case DESTINATION_NOT_ON_TRIP:
                return R.string.favorite_trip_error_destination;
            case ARRIVALS_UNAVAILABLE:
            default:
                return R.string.favorite_trip_error_arrivals;
        }
    }

    private void startNavigationService(Intent serviceIntent) {
        Context app = Application.get().getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.startForegroundService(serviceIntent);
        } else {
            app.startService(serviceIntent);
        }
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v,
            ContextMenu.ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);
        AdapterView.AdapterContextMenuInfo info = (AdapterView.AdapterContextMenuInfo) menuInfo;
        TextView text = info.targetView.findViewById(R.id.name);
        if (text != null) {
            menu.setHeaderTitle(text.getText());
        }
        menu.add(0, CONTEXT_MENU_DELETE, 0, R.string.favorite_trip_delete_title);
    }

    @Override
    public boolean onContextItemSelected(android.view.MenuItem item) {
        AdapterView.AdapterContextMenuInfo info =
                (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        if (item.getItemId() == CONTEXT_MENU_DELETE) {
            confirmDelete(info.position);
            return true;
        }
        return super.onContextItemSelected(item);
    }

    private void confirmDelete(int position) {
        Cursor c = cursorAt(getListView(), position);
        if (c == null) {
            return;
        }
        final long rowId = c.getLong(COL_ID);
        new MaterialAlertDialogBuilder(getActivity())
                .setTitle(R.string.favorite_trip_delete_title)
                .setMessage(R.string.favorite_trip_delete_message)
                .setPositiveButton(android.R.string.ok, (dialog, which) ->
                        ObaContract.FavoriteTrips.delete(getActivity(), rowId))
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> dialog.dismiss())
                .show();
    }

    /**
     * Moves the adapter's cursor to the row backing the given list position, accounting for any
     * header views, and returns it (or null if unavailable).
     */
    private Cursor cursorAt(ListView l, int position) {
        SimpleCursorAdapter cursorAdapter = (SimpleCursorAdapter) l.getAdapter();
        if (cursorAdapter == null) {
            return null;
        }
        Cursor c = cursorAdapter.getCursor();
        if (c == null || !c.moveToPosition(position - l.getHeaderViewsCount())) {
            return null;
        }
        return c;
    }
}
