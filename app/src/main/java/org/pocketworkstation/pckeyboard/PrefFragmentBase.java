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

import android.Manifest;
import android.app.backup.BackupManager;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;

/**
 * Base for the settings fragments (AndroidX Preference). Loads the screen's XML,
 * shows its title, tells Android's backup service when a setting changes, and opens
 * the slider dialog used by {@link SeekBarPreference}.
 */
public abstract class PrefFragmentBase extends PreferenceFragmentCompat
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String DIALOG_TAG = "pref_dialog";

    /** The XML file (res/xml) with this screen's settings. */
    protected abstract int getPreferencesXml();

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(getPreferencesXml(), rootKey);
        // Only the top level has icons; elsewhere don't leave an empty icon column on the left.
        hideIconSpace(getPreferenceScreen());
    }

    private static void hideIconSpace(Preference pref) {
        if (pref == null) return;
        pref.setIconSpaceReserved(false);
        if (pref instanceof PreferenceGroup) {
            PreferenceGroup group = (PreferenceGroup) pref;
            for (int i = 0; i < group.getPreferenceCount(); i++) {
                hideIconSpace(group.getPreference(i));
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // The title bar names the screen that is showing.
        if (getPreferenceScreen() != null && getPreferenceScreen().getTitle() != null) {
            requireActivity().setTitle(getPreferenceScreen().getTitle());
        }
        getPreferenceManager().getSharedPreferences()
                .registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onPause() {
        getPreferenceManager().getSharedPreferences()
                .unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        new BackupManager(requireContext()).dataChanged();
        SettingsBackup.onSettingChanged(requireContext(), key);
        if (AppLanguage.PREF.equals(key) && getActivity() != null) getActivity().recreate();
    }

    /** Android 13+ asks the user before an app may show notifications. */
    protected void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        requireActivity().requestPermissions(
                new String[] { Manifest.permission.POST_NOTIFICATIONS }, 1);
    }

    @Override
    @SuppressWarnings("deprecation") // setTargetFragment is how preference dialogs find their preference.
    public void onDisplayPreferenceDialog(@NonNull Preference preference) {
        if (preference instanceof SeekBarPreference) {
            if (getParentFragmentManager().findFragmentByTag(DIALOG_TAG) != null) return;
            SeekBarPreferenceDialog dialog = SeekBarPreferenceDialog.newInstance(preference.getKey());
            dialog.setTargetFragment(this, 0);
            dialog.show(getParentFragmentManager(), DIALOG_TAG);
        } else {
            super.onDisplayPreferenceDialog(preference);
        }
    }
}
