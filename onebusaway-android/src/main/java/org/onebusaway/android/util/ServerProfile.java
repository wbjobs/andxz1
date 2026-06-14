/*
 * Copyright (C) 2024 OneBusAway contributors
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
package org.onebusaway.android.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * A named set of custom server URLs (OBA REST API and OpenTripPlanner) that the user can save and
 * switch between from Advanced settings. A {@code null} URL means "not set" for that field.
 */
public class ServerProfile {

    @NonNull
    private final String mName;

    @Nullable
    private final String mObaUrl;

    @Nullable
    private final String mOtpUrl;

    public ServerProfile(@NonNull String name, @Nullable String obaUrl, @Nullable String otpUrl) {
        mName = name;
        mObaUrl = obaUrl;
        mOtpUrl = otpUrl;
    }

    @NonNull
    public String getName() {
        return mName;
    }

    @Nullable
    public String getObaUrl() {
        return mObaUrl;
    }

    @Nullable
    public String getOtpUrl() {
        return mOtpUrl;
    }
}
