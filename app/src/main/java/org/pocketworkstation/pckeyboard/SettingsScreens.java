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
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.AutoText;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceManager;

/**
 * The settings screens: the top level ({@link Root}) and one screen per group. Each
 * loads its res/xml file; the few settings that need code are handled here.
 * {@link SettingsBackupFragment} is the "Backup & restore" screen.
 */
public final class SettingsScreens {

    private SettingsScreens() {}

    /** Top level (res/xml/prefs.xml): one entry per group screen. */
    public static class Root extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs;
        }

        @Override
        public void onResume() {
            super.onResume();
            Preference setup = findPreference("screen_setup");
            if (setup != null) setup.setSummary(Setup.statusText(requireContext()));
            Preference about = findPreference("screen_about");
            if (about != null) about.setSummary(SettingsBackup.appVersion(requireContext()));
        }
    }

    /**
     * Setup (res/xml/prefs_setup.xml): switch the keyboard on, make it the current one,
     * and a text field to try it. Replaces the old main page.
     */
    public static class Setup extends PrefFragmentBase {
        /** Updates the status lines when the input method picker closes. */
        private final ViewTreeObserver.OnWindowFocusChangeListener mFocusListener =
                hasFocus -> { if (hasFocus) updateStatus(); };

        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_setup;
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            super.onCreatePreferences(savedInstanceState, rootKey);
            Preference enable = findPreference("setup_enable");
            enable.setOnPreferenceClickListener(p -> {
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                return true;
            });
            Preference choose = findPreference("setup_choose");
            choose.setOnPreferenceClickListener(p -> {
                InputMethodManager imm = (InputMethodManager)
                        requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.showInputMethodPicker();
                return true;
            });
        }

        @Override
        public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
            super.onViewCreated(view, savedInstanceState);
            view.getViewTreeObserver().addOnWindowFocusChangeListener(mFocusListener);
        }

        @Override
        public void onDestroyView() {
            View view = getView();
            if (view != null) {
                view.getViewTreeObserver().removeOnWindowFocusChangeListener(mFocusListener);
            }
            super.onDestroyView();
        }

        @Override
        public void onResume() {
            super.onResume();
            updateStatus();
        }

        private void updateStatus() {
            if (!isAdded()) return;
            Context context = requireContext();
            Preference enable = findPreference("setup_enable");
            Preference choose = findPreference("setup_choose");
            boolean enabled = isEnabled(context);
            enable.setSummary(enabled ? R.string.setup_enabled : R.string.setup_enable_todo);
            choose.setSummary(isActive(context) ? R.string.setup_active : R.string.setup_choose_todo);
            choose.setEnabled(enabled);
        }

        /** Is Hacker's Keyboard switched on in Android's keyboard list? */
        static boolean isEnabled(Context context) {
            InputMethodManager imm = (InputMethodManager)
                    context.getSystemService(Context.INPUT_METHOD_SERVICE);
            for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                if (info.getPackageName().equals(context.getPackageName())) return true;
            }
            return false;
        }

        /** Is Hacker's Keyboard the keyboard in use? */
        static boolean isActive(Context context) {
            String current = Settings.Secure.getString(context.getContentResolver(),
                    Settings.Secure.DEFAULT_INPUT_METHOD);
            return current != null && current.startsWith(context.getPackageName() + "/");
        }

        /** Switched on and in use: nothing left to set up. */
        static boolean isReady(Context context) {
            return isEnabled(context) && isActive(context);
        }

        /** One line for the top level, e.g. "Not switched on yet: tap to set up". */
        static String statusText(Context context) {
            if (!isEnabled(context)) return context.getString(R.string.setup_status_not_enabled);
            if (!isActive(context)) return context.getString(R.string.setup_status_not_active);
            return context.getString(R.string.setup_status_ready);
        }
    }

    /** Languages (res/xml/prefs_languages.xml): input languages and app language. */
    public static class Languages extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_languages;
        }
    }

    /** Appearance (res/xml/prefs_view.xml): theme, e-ink mode, sizes. */
    public static class Appearance extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_view;
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            // Store the e-ink default first so the switch shows the state in use.
            GlobalKeyboardSettings.ensureEinkDefault(
                    PreferenceManager.getDefaultSharedPreferences(requireContext()));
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

    /** Layout (res/xml/prefs_layout.xml): rows, extra keys, when the keyboard shows. */
    public static class Layout extends PrefFragmentBase {
        private static final int REQUEST_NOTIFICATION_PERMISSION = 1;

        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_layout;
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            super.onCreatePreferences(savedInstanceState, rootKey);
            if (savedInstanceState == null) requestNotificationPermissionIfNeeded();
        }

        @Override
        public void onResume() {
            super.onResume();
            // Without the compact 5-row layout, offer only the 4-row and full 5-row modes.
            if (!LatinIME.sKeyboardSettings.compactModeEnabled) {
                trimCompactMode(findPreference("pref_keyboard_mode_portrait"));
                trimCompactMode(findPreference("pref_keyboard_mode_landscape"));
            }
            updateSummaries();
        }

        private static void trimCompactMode(ListPreference pref) {
            if (pref == null) return;
            CharSequence[] entries = pref.getEntries();
            CharSequence[] values = pref.getEntryValues();
            if (entries.length > 2) {
                pref.setEntries(new CharSequence[] { entries[0], entries[2] });
                pref.setEntryValues(new CharSequence[] { values[0], values[2] });
            }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            super.onSharedPreferenceChanged(prefs, key);
            if (LatinIME.PREF_KEYBOARD_NOTIFICATION.equals(key)) {
                requestNotificationPermissionIfNeeded();
            }
            updateSummaries();
        }

        private void updateSummaries() {
            ListPreference settingsKey = findPreference(LatinIMESettings.PREF_SETTINGS_KEY);
            if (settingsKey != null) {
                int index = settingsKey.findIndexOfValue(settingsKey.getValue());
                if (index >= 0) {
                    settingsKey.setSummary(
                            getResources().getStringArray(R.array.settings_key_modes)[index]);
                }
            }
            ListPreference voice = findPreference("voice_mode");
            if (voice != null) {
                int index = voice.findIndexOfValue(voice.getValue());
                if (index >= 0) {
                    voice.setSummary(
                            getResources().getStringArray(R.array.voice_input_modes_summary)[index]);
                }
            }
        }

        /**
         * Android 13+ asks the user before an app may show notifications. If the keyboard
         * notification is switched on but not allowed yet, ask for it.
         */
        private void requestNotificationPermissionIfNeeded() {
            if (Build.VERSION.SDK_INT < 33) return;
            SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
            if (!prefs.getBoolean(LatinIME.PREF_KEYBOARD_NOTIFICATION, false)) return;
            if (ContextCompat.checkSelfPermission(requireContext(),
                    Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                return;
            }
            requireActivity().requestPermissions(
                    new String[] { Manifest.permission.POST_NOTIFICATIONS },
                    REQUEST_NOTIFICATION_PERMISSION);
        }
    }

    /** Typing (res/xml/prefs_typing.xml): capitals, long-press keys, suggestions. */
    public static class Typing extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_typing;
        }

        @Override
        public void onResume() {
            super.onResume();
            // "Quick fixes" needs Android's AutoText, which some devices don't have.
            Preference quickFixes = findPreference("quick_fixes");
            if (quickFixes != null && AutoText.getSize(getListView()) < 1) {
                PreferenceGroup prediction = findPreference("prediction_settings");
                if (prediction != null) prediction.removePreference(quickFixes);
            }
        }
    }

    /** Sound & vibration (res/xml/prefs_feedback.xml). */
    public static class Feedback extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_feedback;
        }
    }

    /** Gestures & keys (res/xml/prefs_actions.xml): swipes, volume keys, modifier keys. */
    public static class Gestures extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_actions;
        }
    }

    /** Emoji (res/xml/prefs_emoji.xml). */
    public static class Emoji extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_emoji;
        }
    }

    /** About (res/xml/prefs_about.xml): version, the NG project, debugging. */
    public static class About extends PrefFragmentBase {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_about;
        }

        @Override
        public void onResume() {
            super.onResume();
            Preference version = findPreference("label_version");
            if (version != null) version.setSummary(SettingsBackup.appVersion(requireContext()));
            updateConnectionInfo();
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            super.onSharedPreferenceChanged(prefs, key);
            updateConnectionInfo();
        }

        private void updateConnectionInfo() {
            Preference info = findPreference("input_connection_info");
            if (info == null) return;
            info.setSummary(String.format("%s type=%s",
                    LatinIME.sKeyboardSettings.editorPackageName,
                    LatinIMESettings.inputTypeDesc(LatinIME.sKeyboardSettings.editorInputType)));
        }
    }
}
