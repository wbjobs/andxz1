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

import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.TextView;

import androidx.fragment.app.DialogFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.onebusaway.android.R;

/**
 * Dialog fragment that displays the details of a GTFS alert.
 */
public class AlertDetailDialogFragment extends DialogFragment {

    public static final String TAG = "AlertDetailDialog";

    private static final String ARG_ID = "id";
    private static final String ARG_TITLE = "title";
    private static final String ARG_DESC = "desc";
    private static final String ARG_URL = "url";

    public static AlertDetailDialogFragment newInstance(String id, String title, String desc, String url) {
        AlertDetailDialogFragment f = new AlertDetailDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_ID, id);
        args.putString(ARG_TITLE, title);
        args.putString(ARG_DESC, desc);
        args.putString(ARG_URL, url);
        f.setArguments(args);
        return f;
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        Bundle args = requireArguments();
        String title = args.getString(ARG_TITLE, "");
        String desc = args.getString(ARG_DESC, "");
        String url = args.getString(ARG_URL, "");

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(!TextUtils.isEmpty(desc) ? desc : getString(R.string.no_description_available))
                .setNegativeButton(R.string.close, (d, w) -> d.dismiss());

        if (!TextUtils.isEmpty(url)) {
            builder.setPositiveButton(R.string.more_info, (d, w) -> {
                Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                startActivity(browserIntent);
            });
        }

        return builder.create();
    }
}
