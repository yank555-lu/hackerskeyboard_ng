/*
 * Copyright (C) 2008 The Android Open Source Project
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

import androidx.fragment.app.Fragment;
import androidx.preference.ListPreference;

/** Settings sub-screen for the keyboard's look (res/xml/prefs_view.xml). */
public class PrefScreenView extends PrefActivityBase {

    @Override
    protected Fragment createFragment() {
        return new SettingsFragment();
    }

    public static class SettingsFragment extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_view;
        }

        @Override
        public void onCreatePreferences(android.os.Bundle savedInstanceState, String rootKey) {
            // Store the e-ink default first so the switch shows the state in use.
            GlobalKeyboardSettings.ensureEinkDefault(
                    androidx.preference.PreferenceManager.getDefaultSharedPreferences(requireContext()));
            super.onCreatePreferences(savedInstanceState, rootKey);
        }

        @Override
        public void onResume() {
            super.onResume();
            ListPreference renderMode = findPreference(LatinIME.PREF_RENDER_MODE);
            if (renderMode != null && LatinKeyboardBaseView.sSetRenderMode == null) {
                renderMode.setEnabled(false);
                renderMode.setSummary(R.string.render_mode_unavailable);
            }
        }
    }
}
