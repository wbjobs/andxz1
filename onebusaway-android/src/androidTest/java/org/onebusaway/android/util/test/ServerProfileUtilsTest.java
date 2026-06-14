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
package org.onebusaway.android.util.test;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.onebusaway.android.util.ServerProfile;
import org.onebusaway.android.util.ServerProfileUtils;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import androidx.test.runner.AndroidJUnit4;

import static androidx.test.InstrumentationRegistry.getTargetContext;
import static junit.framework.Assert.assertEquals;
import static junit.framework.Assert.assertNull;

/**
 * Tests for {@link ServerProfileUtils}, covering URL normalization (so stored values match what the
 * API layer requests) and the JSON persistence round-trip.
 */
@RunWith(AndroidJUnit4.class)
public class ServerProfileUtilsTest {

    private Context mContext;

    // The persistence round-trip writes to the real app SharedPreferences, so snapshot whatever is
    // there and restore it afterward to keep the test hermetic.
    private List<ServerProfile> mSavedProfiles;

    @Before
    public void before() {
        mContext = getTargetContext();
        mSavedProfiles = ServerProfileUtils.getProfiles();
    }

    @After
    public void after() {
        ServerProfileUtils.saveProfiles(mSavedProfiles);
    }

    @Test
    public void testNormalizeUrlPrependsHttpsWhenNoScheme() {
        assertEquals("https://api.example.com",
                ServerProfileUtils.normalizeUrl(mContext, "api.example.com", false));
    }

    @Test
    public void testNormalizeUrlPreservesExplicitHttp() {
        // http:// must be preserved for local/debug servers (matches ObaContext.setUrl read-time
        // behavior, which never forces https on an explicit scheme).
        assertEquals("http://localhost:8080",
                ServerProfileUtils.normalizeUrl(mContext, "http://localhost:8080", false));
    }

    @Test
    public void testNormalizeUrlPreservesExplicitHttps() {
        assertEquals("https://api.example.com",
                ServerProfileUtils.normalizeUrl(mContext, "https://api.example.com", false));
    }

    @Test
    public void testNormalizeUrlTrimsWhitespace() {
        assertEquals("https://api.example.com",
                ServerProfileUtils.normalizeUrl(mContext, "  https://api.example.com  ", false));
    }

    @Test
    public void testNormalizeUrlBlankReturnsEmpty() {
        assertEquals("", ServerProfileUtils.normalizeUrl(mContext, null, false));
        assertEquals("", ServerProfileUtils.normalizeUrl(mContext, "", false));
        assertEquals("", ServerProfileUtils.normalizeUrl(mContext, "   ", true));
    }

    @Test
    public void testNormalizeOtpUrlTrimsTrailingSlash() {
        assertEquals("https://otp.example.com",
                ServerProfileUtils.normalizeUrl(mContext, "https://otp.example.com/", true));
    }

    @Test
    public void testNormalizeOtpUrlPrependsSchemeAndTrimsSlash() {
        assertEquals("https://otp.example.com",
                ServerProfileUtils.normalizeUrl(mContext, "otp.example.com/", true));
    }

    @Test
    public void testNormalizeOtpUrlWithoutTrailingSlashUnchanged() {
        assertEquals("https://otp.example.com",
                ServerProfileUtils.normalizeUrl(mContext, "https://otp.example.com", true));
    }

    @Test
    public void testProfilesRoundTrip() {
        List<ServerProfile> profiles = new ArrayList<>();
        profiles.add(new ServerProfile("Tampa", "https://api.tampa.example.com",
                "https://otp.tampa.example.com"));
        profiles.add(new ServerProfile("OBA only", "https://api.oba.example.com", null));
        profiles.add(new ServerProfile("OTP only", null, "https://otp.example.com"));

        ServerProfileUtils.saveProfiles(profiles);
        List<ServerProfile> read = ServerProfileUtils.getProfiles();

        assertEquals(3, read.size());

        assertEquals("Tampa", read.get(0).getName());
        assertEquals("https://api.tampa.example.com", read.get(0).getObaUrl());
        assertEquals("https://otp.tampa.example.com", read.get(0).getOtpUrl());

        assertEquals("OBA only", read.get(1).getName());
        assertEquals("https://api.oba.example.com", read.get(1).getObaUrl());
        assertNull(read.get(1).getOtpUrl());

        assertEquals("OTP only", read.get(2).getName());
        assertNull(read.get(2).getObaUrl());
        assertEquals("https://otp.example.com", read.get(2).getOtpUrl());
    }

    @Test
    public void testSaveEmptyListReturnsEmpty() {
        ServerProfileUtils.saveProfiles(new ArrayList<>());
        assertEquals(0, ServerProfileUtils.getProfiles().size());
    }
}
