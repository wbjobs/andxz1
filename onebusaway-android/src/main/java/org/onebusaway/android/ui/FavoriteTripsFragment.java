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
package org.onebusaway.android.ui;

import android.app.ProgressDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.ContextMenu;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.io.elements.ObaRegion;
import org.onebusaway.android.nav.FavoriteTripResolver;
import org.onebusaway.android.nav.NavigationService;
import org.onebusaway.android.provider.ObaContract;
import org.onebusaway.android.util.DBUtil;
import org.onebusaway.android.util.ReminderUtils;
import org.onebusaway.android.util.UIUtils;

import androidx.appcompat.app.AlertDialog;
import androidx.cursoradapter.widget.SimpleCursorAdapter;
import androidx.loader.app.LoaderManager;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;

import java.util.Calendar;

/**
 * Fragment displaying the user's saved favorite trips.
 * Tapping a favorite resolves the trip to a fresh tripId and starts navigation.
 */
public final class FavoriteTripsFragment extends ListFragment
        implements LoaderManager.LoaderCallbacks<Cursor> {

    public static final String TAG = "FavoriteTripsFragment";

    private static final String[] PROJECTION = {
            ObaContract.FavoriteTrips._ID,
            ObaContract.FavoriteTrips.NAME,
            ObaContract.FavoriteTrips.ROUTE_ID,
            ObaContract.FavoriteTrips.HEADSIGN,
            ObaContract.FavoriteTrips.DEPARTURE_MINUTES,
            ObaContract.FavoriteTrips.ORIGIN_STOP_ID,
            ObaContract.FavoriteTrips.DESTINATION_STOP_ID,
            ObaContract.FavoriteTrips.BEFORE_DESTINATION_STOP_ID,
            ObaContract.FavoriteTrips.LAST_KNOWN_TRIP_ID,
            ObaContract.FavoriteTrips.REGION_ID
    };

    private static final int COL_ID = 0;
    private static final int COL_NAME = 1;
    private static final int COL_ROUTE_ID = 2;
    private static final int COL_HEADSIGN = 3;
    private static final int COL_DEPARTURE_MINUTES = 4;
    private static final int COL_ORIGIN_STOP_ID = 5;
    private static final int COL_DESTINATION_STOP_ID = 6;
    private static final int COL_BEFORE_DEST_STOP_ID = 7;
    private static final int COL_LAST_KNOWN_TRIP_ID = 8;
    private static final int COL_REGION_ID = 9;

    private static final Handler mHandler = new Handler();

    private class Observer extends ContentObserver {
        Observer() {
            super(mHandler);
        }

        @Override
        public boolean deliverSelfNotifications() {
            return false;
        }

        public void onChange(boolean selfChange) {
            if (isAdded()) {
                getLoaderManager().restartLoader(0, null, FavoriteTripsFragment.this);
            }
        }
    }

    private SimpleCursorAdapter mAdapter;
    private Observer mObserver;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
            Bundle savedInstanceState) {
        return super.onCreateView(inflater, container, savedInstanceState);
    }

    @Override
    public void onActivityCreated(Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        setHasOptionsMenu(false);
        setEmptyText(getString(R.string.favorite_trip_empty));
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

    private SimpleCursorAdapter newAdapter() {
        final String[] from = {
                ObaContract.FavoriteTrips.NAME,
                ObaContract.FavoriteTrips.HEADSIGN
        };
        final int[] to = {
                R.id.favorite_trip_name,
                R.id.favorite_trip_details
        };

        SimpleCursorAdapter adapter = new SimpleCursorAdapter(
                getActivity(),
                R.layout.fragment_favorite_trips_listitem,
                null, from, to, 0);

        adapter.setViewBinder(new SimpleCursorAdapter.ViewBinder() {
            @Override
            public boolean setViewValue(View view, Cursor cursor, int columnIndex) {
                if (columnIndex == COL_NAME) {
                    TextView text = (TextView) view;
                    String name = cursor.getString(columnIndex);
                    text.setText(!TextUtils.isEmpty(name) ? name
                            : getString(R.string.trip_info_noname));
                    return true;
                } else if (columnIndex == COL_HEADSIGN) {
                    TextView text = (TextView) view;
                    String routeId = cursor.getString(COL_ROUTE_ID);
                    String headsign = cursor.getString(COL_HEADSIGN);
                    int depMin = cursor.getInt(COL_DEPARTURE_MINUTES);

                    StringBuilder details = new StringBuilder();

                    // Route short name
                    String routeName = ReminderUtils.getRouteShortName(getActivity(), routeId);
                    if (!TextUtils.isEmpty(routeName)) {
                        details.append(routeName);
                    }

                    // Headsign
                    if (!TextUtils.isEmpty(headsign)) {
                        if (details.length() > 0) details.append(" \u00b7 ");
                        details.append(UIUtils.formatDisplayText(headsign));
                    }

                    // Departure time
                    if (depMin > 0) {
                        if (details.length() > 0) details.append(" \u00b7 ");
                        details.append(formatDepartureTime(depMin));
                    }

                    text.setText(details.toString());
                    return true;
                }
                return false;
            }
        });

        return adapter;
    }

    /**
     * Format minutes-from-midnight as a display time string (e.g. "8:30 AM").
     */
    private static String formatDepartureTime(int minutesFromMidnight) {
        int hours = minutesFromMidnight / 60;
        int minutes = minutesFromMidnight % 60;
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, hours);
        cal.set(Calendar.MINUTE, minutes);
        return android.text.format.DateFormat.getTimeFormat(
                Application.get().getApplicationContext()).format(cal.getTime());
    }

    // ---- Tap: one-tap restart ----

    @Override
    public void onListItemClick(ListView l, View v, int position, long id) {
        startFavoriteTrip(l, position);
    }

    // ---- Context menu ----

    private static final int CONTEXT_MENU_START = 1;
    private static final int CONTEXT_MENU_RENAME = 2;
    private static final int CONTEXT_MENU_DELETE = 3;
    private static final int CONTEXT_MENU_SHOW_ORIGIN = 4;
    private static final int CONTEXT_MENU_SHOW_DESTINATION = 5;

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v,
            ContextMenu.ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);
        AdapterView.AdapterContextMenuInfo info =
                (AdapterView.AdapterContextMenuInfo) menuInfo;
        final TextView text = (TextView) info.targetView
                .findViewById(R.id.favorite_trip_name);
        menu.setHeaderTitle(text.getText());
        menu.add(0, CONTEXT_MENU_START, 0, R.string.favorite_trip_start);
        menu.add(0, CONTEXT_MENU_RENAME, 0, R.string.favorite_trip_rename);
        menu.add(0, CONTEXT_MENU_DELETE, 0, R.string.trip_list_context_delete);
        menu.add(0, CONTEXT_MENU_SHOW_ORIGIN, 0, R.string.favorite_trip_show_origin);
        menu.add(0, CONTEXT_MENU_SHOW_DESTINATION, 0, R.string.favorite_trip_show_destination);
    }

    @Override
    public boolean onContextItemSelected(android.view.MenuItem item) {
        AdapterView.AdapterContextMenuInfo info =
                (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        switch (item.getItemId()) {
            case CONTEXT_MENU_START:
                startFavoriteTrip(getListView(), info.position);
                return true;
            case CONTEXT_MENU_RENAME:
                renameFavoriteTrip(getListView(), info.position);
                return true;
            case CONTEXT_MENU_DELETE:
                deleteFavoriteTrip(getListView(), info.position);
                return true;
            case CONTEXT_MENU_SHOW_ORIGIN:
                showStop(getListView(), info.position, COL_ORIGIN_STOP_ID);
                return true;
            case CONTEXT_MENU_SHOW_DESTINATION:
                showStop(getListView(), info.position, COL_DESTINATION_STOP_ID);
                return true;
            default:
                return super.onContextItemSelected(item);
        }
    }

    // ---- Actions ----

    private void startFavoriteTrip(ListView l, int position) {
        Cursor c = getCursorAt(l, position);
        if (c == null) return;

        final long rowId = c.getLong(COL_ID);
        final String routeId = c.getString(COL_ROUTE_ID);
        final String originStopId = c.getString(COL_ORIGIN_STOP_ID);
        final String destStopId = c.getString(COL_DESTINATION_STOP_ID);
        final String beforeDestStopId = c.getString(COL_BEFORE_DEST_STOP_ID);
        final String headsign = c.getString(COL_HEADSIGN);
        final int departureMinutes = c.getInt(COL_DEPARTURE_MINUTES);
        final String lastKnownTripId = c.getString(COL_LAST_KNOWN_TRIP_ID);
        final int savedRegionId = c.getInt(COL_REGION_ID);

        // Check region match
        ObaRegion currentRegion = Application.get().getCurrentRegion();
        if (currentRegion != null && savedRegionId >= 0
                && savedRegionId != currentRegion.getId()) {
            Toast.makeText(getActivity(),
                    R.string.favorite_trip_region_mismatch, Toast.LENGTH_LONG).show();
            return;
        }

        // Show progress dialog and resolve in background
        final ProgressDialog progress = new ProgressDialog(getActivity());
        progress.setMessage(getString(R.string.favorite_trip_resolving));
        progress.setCancelable(true);
        progress.show();

        new AsyncTask<Void, Void, FavoriteTripResolver.ResolveResult>() {
            @Override
            protected FavoriteTripResolver.ResolveResult doInBackground(Void... params) {
                return FavoriteTripResolver.resolve(
                        Application.get().getApplicationContext(),
                        lastKnownTripId, routeId, originStopId, destStopId,
                        headsign, departureMinutes);
            }

            @Override
            protected void onPostExecute(FavoriteTripResolver.ResolveResult result) {
                if (!isAdded() || progress.isShowing() == false) return;
                progress.dismiss();
                handleResolveResult(result, rowId, destStopId, beforeDestStopId);
            }

            @Override
            protected void onCancelled() {
                if (progress.isShowing()) {
                    progress.dismiss();
                }
            }
        }.execute();
    }

    /**
     * Handle the result of trip resolution with appropriate degradation.
     */
    private void handleResolveResult(FavoriteTripResolver.ResolveResult result,
            long favoriteId, String destStopId, String beforeDestStopId) {
        if (!isAdded()) return;

        switch (result.status) {
            case EXACT_MATCH:
                // Directly start navigation
                launchNavigation(result.tripId, destStopId, beforeDestStopId);
                ObaContract.FavoriteTrips.updateLastKnownTripId(
                        getActivity(), favoriteId, result.tripId);
                Toast.makeText(getActivity(),
                        R.string.favorite_trip_exact_match, Toast.LENGTH_SHORT).show();
                break;

            case TIME_SHIFTED:
                showConfirmationDialog(
                        getString(R.string.favorite_trip_time_shifted,
                                formatDepartureTime(result.actualDepartureMinutes > 0
                                        ? (int) result.actualDepartureMinutes : 0),
                                formatDepartureTime(result.actualDepartureMinutes > 0
                                        ? (int) result.actualDepartureMinutes : 0)),
                        result.tripId, destStopId, beforeDestStopId, favoriteId);
                break;

            case APPROXIMATE:
                showConfirmationDialog(
                        getString(R.string.favorite_trip_approximate),
                        result.tripId, destStopId, beforeDestStopId, favoriteId);
                break;

            case NO_MATCH:
                new MaterialAlertDialogBuilder(getActivity())
                        .setMessage(R.string.favorite_trip_no_match)
                        .setPositiveButton(R.string.favorite_trip_delete,
                                (dialog, which) -> {
                                    ObaContract.FavoriteTrips.delete(getActivity(), favoriteId);
                                    getLoaderManager().getLoader(0).onContentChanged();
                                })
                        .setNegativeButton(R.string.favorite_trip_cancel, null)
                        .show();
                break;

            case NETWORK_ERROR:
                Toast.makeText(getActivity(),
                        R.string.favorite_trip_network_error, Toast.LENGTH_LONG).show();
                break;
        }
    }

    private void showConfirmationDialog(String message, String tripId,
            String destStopId, String beforeDestStopId, long favoriteId) {
        new MaterialAlertDialogBuilder(getActivity())
                .setMessage(message)
                .setPositiveButton(R.string.favorite_trip_continue, (dialog, which) -> {
                    launchNavigation(tripId, destStopId, beforeDestStopId);
                    ObaContract.FavoriteTrips.updateLastKnownTripId(
                            getActivity(), favoriteId, tripId);
                })
                .setNegativeButton(R.string.favorite_trip_cancel, null)
                .show();
    }

    /**
     * Launch NavigationService and TripDetailsActivity for the resolved trip.
     */
    private void launchNavigation(String tripId, String destStopId, String beforeDestStopId) {
        Intent serviceIntent = new Intent(getActivity(), NavigationService.class);
        serviceIntent.putExtra(NavigationService.DESTINATION_ID, destStopId);
        serviceIntent.putExtra(NavigationService.BEFORE_STOP_ID, beforeDestStopId);
        serviceIntent.putExtra(NavigationService.TRIP_ID, tripId);
        getActivity().startService(serviceIntent);

        // Also open TripDetailsActivity
        new TripDetailsActivity.Builder(getActivity(), tripId)
                .setStopId(destStopId)
                .setScrollMode(TripDetailsListFragment.SCROLL_MODE_STOP)
                .setUpMode(NavHelp.UP_MODE_BACK)
                .start();
    }

    private void renameFavoriteTrip(ListView l, int position) {
        Cursor c = getCursorAt(l, position);
        if (c == null) return;

        final long rowId = c.getLong(COL_ID);
        final String currentName = c.getString(COL_NAME);

        final EditText editText = new EditText(getActivity());
        editText.setText(currentName);
        editText.selectAll();

        new MaterialAlertDialogBuilder(getActivity())
                .setTitle(R.string.favorite_trip_rename_title)
                .setView(editText)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String newName = editText.getText().toString().trim();
                    if (!TextUtils.isEmpty(newName)) {
                        ObaContract.FavoriteTrips.rename(getActivity(), rowId, newName);
                        getLoaderManager().getLoader(0).onContentChanged();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void deleteFavoriteTrip(ListView l, int position) {
        Cursor c = getCursorAt(l, position);
        if (c == null) return;

        final long rowId = c.getLong(COL_ID);

        new MaterialAlertDialogBuilder(getActivity())
                .setMessage(R.string.trip_info_delete_trip)
                .setTitle(R.string.trip_info_delete)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    ObaContract.FavoriteTrips.delete(getActivity(), rowId);
                    getLoaderManager().getLoader(0).onContentChanged();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showStop(ListView l, int position, int stopIdColumn) {
        Cursor c = getCursorAt(l, position);
        if (c == null) return;
        String stopId = c.getString(stopIdColumn);
        if (!TextUtils.isEmpty(stopId)) {
            ArrivalsListActivity.start(getActivity(), stopId);
        }
    }

    private Cursor getCursorAt(ListView l, int position) {
        SimpleCursorAdapter adapter = (SimpleCursorAdapter) l.getAdapter();
        Cursor c = adapter.getCursor();
        if (c == null) return null;
        c.moveToPosition(position - l.getHeaderViewsCount());
        return c;
    }
}
