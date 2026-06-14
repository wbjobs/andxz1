/*
 * Copyright (C) 2024 Open Transit Software Foundation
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

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.database.widealerts.AlertsRepository;
import org.onebusaway.android.database.widealerts.entity.AlertEntity;

import java.util.ArrayList;

/**
 * Fragment that displays a list of region-wide GTFS alerts (the "Alerts Inbox").
 */
public class AlertsInboxFragment extends Fragment {

    public static final String TAG = "AlertsInboxFragment";

    private ListView mListView;
    private TextView mEmptyView;
    private ProgressBar mProgressBar;
    private AlertsInboxAdapter mAdapter;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_alerts_inbox, container, false);
        mListView = root.findViewById(R.id.alerts_inbox_list);
        mEmptyView = root.findViewById(R.id.alerts_inbox_empty);
        mProgressBar = root.findViewById(R.id.alerts_inbox_progress);

        mAdapter = new AlertsInboxAdapter(requireContext());
        mListView.setAdapter(mAdapter);
        mListView.setOnItemClickListener((parent, view, position, id) -> {
            AlertEntity alert = mAdapter.getItem(position);
            if (alert != null) {
                // Mark as read
                AlertsRepository.markAsRead(requireContext(), alert.getId());
                // Show detail dialog
                AlertDetailDialogFragment.newInstance(
                        alert.getId(), alert.getTitle(), alert.getDescription(), alert.getUrl()
                ).show(getChildFragmentManager(), AlertDetailDialogFragment.TAG);
                // Refresh to update read state visual
                loadAlerts();
            }
        });
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadAlerts();
    }

    private void loadAlerts() {
        if (Application.get().getCurrentRegion() == null) {
            showEmpty();
            return;
        }
        showProgress();
        String regionId = String.valueOf(Application.get().getCurrentRegion().getId());

        // Trigger background refresh (silent — populates Room)
        Application.getGtfsAlerts().fetchAlertsForInbox(regionId);

        // Load from local DB
        AlertsRepository.getAlertsByRegion(requireContext(), regionId, alerts -> {
            if (!isAdded()) return;
            mAdapter.setData(alerts);
            if (alerts.isEmpty()) {
                showEmpty();
            } else {
                showList();
            }
        });
    }

    private void showProgress() {
        mProgressBar.setVisibility(View.VISIBLE);
        mListView.setVisibility(View.GONE);
        mEmptyView.setVisibility(View.GONE);
    }

    private void showEmpty() {
        mProgressBar.setVisibility(View.GONE);
        mListView.setVisibility(View.GONE);
        mEmptyView.setVisibility(View.VISIBLE);
    }

    private void showList() {
        mProgressBar.setVisibility(View.GONE);
        mListView.setVisibility(View.VISIBLE);
        mEmptyView.setVisibility(View.GONE);
    }
}
