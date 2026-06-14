/*
 * Copyright (C) 2024 OneBusAway contributors.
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
import android.view.MenuItem;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.database.widealerts.AlertsRepository;
import org.onebusaway.android.database.widealerts.entity.AlertEntity;
import org.onebusaway.android.util.UIUtils;
import org.onebusaway.android.widealerts.GtfsAlertsHelper;

import java.util.List;

/**
 * Displays the history of region-wide GTFS alerts that have been surfaced for the current
 * region (newest first). Tapping an alert opens its details and marks it read. The home
 * screen popup that surfaces new alerts is unaffected by this screen.
 */
public class RegionAlertsActivity extends AppCompatActivity {

    private RecyclerView mRecyclerView;

    private View mEmptyView;

    private RegionAlertsAdapter mAdapter;

    private int mRegionId = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_region_alerts);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        UIUtils.setupActionBar(this);
        setTitle(R.string.region_alerts_title);

        mRecyclerView = findViewById(R.id.region_alerts_recycler);
        mEmptyView = findViewById(R.id.region_alerts_empty);
        mRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        mAdapter = new RegionAlertsAdapter(this, this::openAlert);
        mRecyclerView.setAdapter(mAdapter);

        if (Application.get().getCurrentRegion() != null) {
            mRegionId = (int) Application.get().getCurrentRegion().getId();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Reload on resume so newly captured alerts and read-state changes are reflected.
        loadAlerts();
    }

    private void loadAlerts() {
        if (mRegionId == -1) {
            showAlerts(null);
            return;
        }
        new Thread(() -> {
            final List<AlertEntity> alerts =
                    AlertsRepository.getAlertsForRegion(this, mRegionId);
            runOnUiThread(() -> showAlerts(alerts));
        }).start();
    }

    private void showAlerts(List<AlertEntity> alerts) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (alerts == null || alerts.isEmpty()) {
            mRecyclerView.setVisibility(View.GONE);
            mEmptyView.setVisibility(View.VISIBLE);
        } else {
            mRecyclerView.setVisibility(View.VISIBLE);
            mEmptyView.setVisibility(View.GONE);
            mAdapter.setAlerts(alerts);
        }
    }

    private void openAlert(AlertEntity alert) {
        AlertsRepository.markAlertRead(this, alert.getId());
        mAdapter.markRead(alert.getId());
        GtfsAlertsHelper.showWideAlertDialog(this, alert.getTitle(),
                alert.getDescription(), alert.getUrl());
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
