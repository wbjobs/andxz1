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

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.onebusaway.android.R;
import org.onebusaway.android.database.widealerts.entity.AlertEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter for the region-wide alerts inbox. Renders each stored alert with its title,
 * (truncated) description and a relative time, and shows an unread indicator until the
 * alert has been opened.
 */
public class RegionAlertsAdapter extends RecyclerView.Adapter<RegionAlertsAdapter.AlertViewHolder> {

    interface OnAlertClickListener {
        void onAlertClick(AlertEntity alert);
    }

    private final OnAlertClickListener mListener;

    private final List<AlertEntity> mAlerts = new ArrayList<>();

    RegionAlertsAdapter(Context context, OnAlertClickListener listener) {
        mListener = listener;
    }

    void setAlerts(List<AlertEntity> alerts) {
        mAlerts.clear();
        if (alerts != null) {
            mAlerts.addAll(alerts);
        }
        notifyDataSetChanged();
    }

    /**
     * Updates the read state of a single row in place (after the user opens an alert) so the
     * whole list does not need to be reloaded.
     */
    void markRead(String alertId) {
        for (int i = 0; i < mAlerts.size(); i++) {
            AlertEntity a = mAlerts.get(i);
            if (a.getId().equals(alertId) && !a.isRead()) {
                mAlerts.set(i, new AlertEntity(a.getId(), a.getTitle(), a.getDescription(),
                        a.getUrl(), a.getRegionId(), a.getTimestamp(), true));
                notifyItemChanged(i);
                break;
            }
        }
    }

    @NonNull
    @Override
    public AlertViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_region_alert, parent, false);
        return new AlertViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AlertViewHolder holder, int position) {
        holder.bind(mAlerts.get(position));
    }

    @Override
    public int getItemCount() {
        return mAlerts.size();
    }

    class AlertViewHolder extends RecyclerView.ViewHolder {

        private final TextView title;

        private final TextView description;

        private final TextView time;

        private final View unreadIndicator;

        AlertViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.alert_title);
            description = itemView.findViewById(R.id.alert_description);
            time = itemView.findViewById(R.id.alert_time);
            unreadIndicator = itemView.findViewById(R.id.alert_unread_indicator);
        }

        void bind(final AlertEntity alert) {
            title.setText(alert.getTitle());

            String desc = alert.getDescription();
            if (TextUtils.isEmpty(desc)) {
                description.setVisibility(View.GONE);
            } else {
                description.setVisibility(View.VISIBLE);
                description.setText(desc);
            }

            Long ts = alert.getTimestamp();
            if (ts != null) {
                time.setVisibility(View.VISIBLE);
                time.setText(DateUtils.getRelativeTimeSpanString(ts,
                        System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS));
            } else {
                time.setVisibility(View.GONE);
            }

            boolean unread = !alert.isRead();
            unreadIndicator.setVisibility(unread ? View.VISIBLE : View.INVISIBLE);
            title.setTypeface(null, unread ? Typeface.BOLD : Typeface.NORMAL);

            itemView.setOnClickListener(v -> {
                if (mListener != null) {
                    mListener.onAlertClick(alert);
                }
            });
        }
    }
}
