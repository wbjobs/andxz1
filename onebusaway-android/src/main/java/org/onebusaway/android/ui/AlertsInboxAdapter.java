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

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import org.onebusaway.android.R;
import org.onebusaway.android.database.widealerts.entity.AlertEntity;
import org.onebusaway.android.util.ArrayAdapter;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Adapter for displaying alert items in the alerts inbox list.
 */
public class AlertsInboxAdapter extends ArrayAdapter<AlertEntity> {

    private static final SimpleDateFormat DATE_FORMAT =
            new SimpleDateFormat("MMM d, h:mm a", Locale.getDefault());

    public AlertsInboxAdapter(Context context) {
        super(context, R.layout.alert_inbox_item);
    }

    @Override
    protected void initView(View view, AlertEntity alert) {
        TextView titleView = view.findViewById(R.id.alert_inbox_title);
        TextView descView = view.findViewById(R.id.alert_inbox_description);
        TextView timestampView = view.findViewById(R.id.alert_inbox_timestamp);

        titleView.setText(alert.getTitle());

        if (!TextUtils.isEmpty(alert.getDescription())) {
            descView.setText(alert.getDescription());
            descView.setVisibility(View.VISIBLE);
        } else {
            descView.setText(R.string.no_description_available);
            descView.setVisibility(View.VISIBLE);
        }

        if (alert.getTimestamp() > 0) {
            timestampView.setText(DATE_FORMAT.format(new Date(alert.getTimestamp())));
            timestampView.setVisibility(View.VISIBLE);
        } else {
            timestampView.setVisibility(View.GONE);
        }

        // Read/unread visual distinction
        view.setAlpha(alert.isRead() ? 0.6f : 1.0f);
    }
}
