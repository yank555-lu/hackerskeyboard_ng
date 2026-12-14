/*
 * Copyright (C) 2026 Jean-Pierre Rasquin
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package org.pocketworkstation.pckeyboard;

import android.content.SharedPreferences;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;

import com.onyx.android.sdk.api.device.epd.EpdController;
import com.onyx.android.sdk.api.device.epd.UpdateMode;

/**
 * Faster e-ink refresh on Onyx Boox devices, through the Onyx SDK (EpdController).
 * The keyboard's views get a fast black-and-white waveform, so key presses show up
 * sooner; optionally the keyboard is fully redrawn once (a short black flash) each
 * time it appears, to clear the ghost images fast waveforms leave behind.
 * Does nothing on other devices. Every SDK call is guarded: if the firmware doesn't
 * offer it, the keyboard simply keeps the system's refresh.
 */
final class OnyxRefresh {
    private static final String TAG = "HK/OnyxRefresh";

    static final String PREF_MODE = "pref_onyx_refresh";
    static final String PREF_CLEAN = "pref_onyx_clean_on_show";

    /** Set once an SDK call failed, so we don't keep trying (and logging) on every view. */
    private static boolean sBroken;

    private OnyxRefresh() {}

    /** Only Onyx Boox devices have the refresh modes. */
    static boolean available() {
        return GlobalKeyboardSettings.isEinkDevice();
    }

    /** Gives the view and all its children the refresh mode chosen in Settings. */
    static void apply(View root, SharedPreferences prefs) {
        if (root == null || !available() || sBroken) return;
        String mode = prefs.getString(PREF_MODE, "fast");
        UpdateMode updateMode = null;
        if ("fast".equals(mode)) {
            updateMode = UpdateMode.DU;           // fast black and white (~120 ms)
        } else if ("fastest".equals(mode)) {
            updateMode = UpdateMode.ANIMATION;    // A2, the fastest, more ghosting
        }
        applyTree(root, updateMode);
    }

    private static void applyTree(View view, UpdateMode mode) {
        if (sBroken) return;
        try {
            if (mode == null) {
                EpdController.resetViewUpdateMode(view);
            } else {
                EpdController.setViewDefaultUpdateMode(view, mode);
            }
        } catch (Throwable t) {
            sBroken = true;
            Log.w(TAG, "Onyx refresh modes not available", t);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyTree(group.getChildAt(i), mode);
            }
        }
    }

    /** If switched on in Settings: one full redraw (short black flash) to clear ghosting. */
    static void cleanUp(View view, SharedPreferences prefs) {
        if (view == null || !available() || sBroken) return;
        if (!prefs.getBoolean(PREF_CLEAN, false)) return;
        view.post(() -> {
            try {
                EpdController.invalidate(view, UpdateMode.GC);
            } catch (Throwable t) {
                sBroken = true;
                Log.w(TAG, "Onyx full refresh not available", t);
            }
        });
    }
}
