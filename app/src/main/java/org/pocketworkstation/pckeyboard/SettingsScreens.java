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
import android.os.Bundle;
import android.provider.Settings;
import android.text.AutoText;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.preference.ListPreference;
import androidx.preference.MultiSelectListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceManager;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The settings screens: the top level ({@link Root}) and one screen per group. Each
 * loads its res/xml file; the few settings that need code are handled here.
 * {@link SettingsBackupFragment} is the "Backup & restore" screen.
 */
public final class SettingsScreens {

    private SettingsScreens() {}

    /** Top level (res/xml/prefs.xml): one entry per group screen. */
    public static class Root extends PrefFragmentBase implements Updater.Listener {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs;
        }

        @Override
        public void onResume() {
            super.onResume();
            Updater.addListener(this);
            updateSummaries();
            // Look for a new version once per app start, so the Updates entry can say so.
            Context app = requireContext().getApplicationContext();
            if (Updater.isAutoCheckOn(app) && Updater.status() == Updater.Status.IDLE) {
                LatinIMEUtil.runInBackground(() -> Updater.check(app));
            }
        }

        @Override
        public void onPause() {
            Updater.removeListener(this);
            super.onPause();
        }

        @Override
        public void onUpdateStatusChanged() {
            if (isAdded()) updateSummaries();
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            super.onSharedPreferenceChanged(prefs, key);
            updateSummaries();
        }

        /** Each entry's summary shows the current state of its main settings. */
        private void updateSummaries() {
            Context c = requireContext();
            SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
            setSummary("screen_setup", Setup.statusText(c));
            setSummary("screen_languages", join(
                    label(R.string.label_layouts, inputLanguages(prefs)),
                    label(R.string.title_app_language, entry(prefs, AppLanguage.PREF, "",
                            R.array.app_language_entries, R.array.app_language_values))));
            GlobalKeyboardSettings.ensureEinkDefault(prefs);
            String look = prefs.getBoolean("pref_eink_mode", false)
                    ? getString(R.string.title_eink_mode)
                    : entry(prefs, "pref_keyboard_layout", "0",
                            R.array.keyboard_layout_modes, R.array.keyboard_layout_modes_values);
            setSummary("screen_appearance", join(look, label(R.string.label_height,
                    percent(prefs, "settings_height_portrait", R.string.default_height_portrait)
                    + " / "
                    + percent(prefs, "settings_height_landscape", R.string.default_height_landscape))));
            setSummary("screen_layout", join(
                    label(R.string.label_portrait, entry(prefs, "pref_keyboard_mode_portrait",
                            getString(R.string.default_keyboard_mode_portrait),
                            R.array.keyboard_mode_entries, R.array.keyboard_mode_values)),
                    label(R.string.label_landscape, entry(prefs, "pref_keyboard_mode_landscape",
                            getString(R.string.default_keyboard_mode_landscape),
                            R.array.keyboard_mode_entries, R.array.keyboard_mode_values))));
            setSummary("screen_typing", join(
                    check(R.string.auto_cap, prefs.getBoolean("auto_cap",
                            getResources().getBoolean(R.bool.default_auto_cap))),
                    check(R.string.show_suggestions, prefs.getBoolean("show_suggestions",
                            getResources().getBoolean(R.bool.default_suggestions)))));
            setSummary("screen_feedback", join(
                    check(R.string.vibrate_on_keypress, prefs.getBoolean("vibrate_on", false)),
                    check(R.string.sound_on_keypress, prefs.getBoolean("sound_on", false)),
                    check(R.string.popup_on_keypress, prefs.getBoolean("popup_on",
                            getResources().getBoolean(R.bool.default_popup_preview)))));
            String swipes = join(
                    swipe(prefs, "\u2191", "pref_swipe_up", R.string.default_swipe_up),
                    swipe(prefs, "\u2193", "pref_swipe_down", R.string.default_swipe_down),
                    swipe(prefs, "\u2190", "pref_swipe_left", R.string.default_swipe_left),
                    swipe(prefs, "\u2192", "pref_swipe_right", R.string.default_swipe_right));
            setSummary("screen_gestures", swipes.isEmpty()
                    ? getString(R.string.pref_screen_actions_title_summary) : swipes);
            setSummary("screen_emoji", join(
                    label(R.string.title_settings_key_action, entry(prefs,
                            "pref_settings_key_action", "settings",
                            R.array.settings_key_action_entries, R.array.settings_key_action_values)),
                    label(R.string.title_emoji_skin_tone, entry(prefs, "pref_emoji_skin_tone", "0",
                            R.array.emoji_skin_tone_entries, R.array.emoji_skin_tone_values))));
            setSummary("screen_backup", backupSummary(c, prefs));
            setSummary("screen_updates", updatesSummary(c));
            setSummary("screen_about", SettingsBackup.appVersion(c));
        }

        private String updatesSummary(Context c) {
            if (!Updater.isOnlineAllowed(c)) return getString(R.string.summary_update_offline);
            if (Updater.status() == Updater.Status.AVAILABLE && Updater.release() != null) {
                return getString(R.string.update_available, Updater.release().version);
            }
            if (!Updater.isAutoCheckOn(c)) return getString(R.string.summary_update_auto_off);
            if (Updater.status() == Updater.Status.UP_TO_DATE) {
                return getString(R.string.update_up_to_date);
            }
            return getString(R.string.summary_update_auto);
        }

        private void setSummary(String key, CharSequence summary) {
            Preference pref = findPreference(key);
            if (pref != null) pref.setSummary(summary);
        }

        /** The chosen input layouts by name, or the system language if none are chosen. */
        private static String inputLanguages(SharedPreferences prefs) {
            String selected = prefs.getString(LatinIME.PREF_SELECTED_LANGUAGES, "");
            StringBuilder names = new StringBuilder();
            if (selected.isEmpty()) {
                Locale l = Locale.getDefault();
                return LanguageSwitcher.toTitleCase(l.getDisplayName(l));
            }
            for (String lang : selected.split(",")) {
                if (lang.length() < 2) continue;
                Locale l = LocaleUtils.make(lang.substring(0, 2),
                        lang.length() > 4 ? lang.substring(3, 5) : "");
                if (names.length() > 0) names.append(", ");
                names.append(LanguageSwitcher.toTitleCase(l.getDisplayName(l)));
            }
            return names.toString();
        }

        /** The visible name of a list setting's current value. */
        private String entry(SharedPreferences prefs, String key, String def,
                int entriesId, int valuesId) {
            String value = prefs.getString(key, def);
            String[] entries = getResources().getStringArray(entriesId);
            String[] values = getResources().getStringArray(valuesId);
            for (int i = 0; i < values.length && i < entries.length; i++) {
                if (values[i].equals(value)) return entries[i];
            }
            return "";
        }

        /** A height setting such as "35%" (stored as text, e.g. "35.0" or "35%"). */
        private String percent(SharedPreferences prefs, String key, int defId) {
            String value = prefs.getString(key, getString(defId)).replace("%", "").trim();
            try {
                return Math.round(Float.parseFloat(value)) + "%";
            } catch (NumberFormatException e) {
                return value;
            }
        }

        /** One swipe as "arrow action", or null when nothing is assigned. */
        private String swipe(SharedPreferences prefs, String arrow, String key, int defId) {
            String value = prefs.getString(key, getString(defId));
            if ("none".equals(value)) return null;
            String name = entry(prefs, key, getString(defId),
                    R.array.swipe_action_entries, R.array.swipe_action_values);
            return name.isEmpty() ? null : arrow + " " + name;
        }

        private String backupSummary(Context c, SharedPreferences prefs) {
            if (SettingsBackup.getFolder(c) == null) return getString(R.string.backup_folder_none);
            String last = null;
            long time = prefs.getLong(SettingsBackup.PREF_LAST, 0);
            if (time != 0) {
                Date date = new Date(time);
                last = getString(R.string.backup_last, DateFormat.getDateFormat(c).format(date)
                        + " " + DateFormat.getTimeFormat(c).format(date));
            }
            String nightly = null;
            if (prefs.getBoolean(SettingsBackup.PREF_DAILY, true)) {
                int minutes = prefs.getInt(SettingsBackup.PREF_TIME, SettingsBackup.DEFAULT_TIME);
                Calendar at = Calendar.getInstance();
                at.set(Calendar.HOUR_OF_DAY, minutes / 60);
                at.set(Calendar.MINUTE, minutes % 60);
                nightly = getString(R.string.title_backup_daily) + " "
                        + DateFormat.getTimeFormat(c).format(at.getTime());
            }
            String text = join(last, nightly);
            return text.isEmpty() ? getString(R.string.summary_backup_settings) : text;
        }

        private String label(int labelId, String value) {
            return getString(labelId) + ": " + value;
        }

        /** "Title \u2713" when on, "Title \u2717" when off. */
        private String check(int titleId, boolean on) {
            return getString(titleId) + (on ? " \u2713" : " \u2717");
        }

        /** The non-empty parts, separated by " \u00b7 ". */
        private static String join(String... parts) {
            StringBuilder out = new StringBuilder();
            for (String part : parts) {
                if (part == null || part.isEmpty()) continue;
                if (out.length() > 0) out.append(" \u00b7 ");
                out.append(part);
            }
            return out.toString();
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
            // The Onyx refresh settings only mean something on Onyx Boox devices.
            boolean onyx = OnyxRefresh.available();
            Preference refresh = findPreference(OnyxRefresh.PREF_MODE);
            if (refresh != null) refresh.setVisible(onyx);
            Preference clean = findPreference(OnyxRefresh.PREF_CLEAN);
            if (clean != null) clean.setVisible(onyx);
        }

    }

    /** Layout (res/xml/prefs_layout.xml): rows, extra keys, when the keyboard shows. */
    public static class Layout extends PrefFragmentBase {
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

        /** If the keyboard notification is switched on but not allowed yet, ask for it. */
        private void requestNotificationPermissionIfNeeded() {
            if (getPreferenceManager().getSharedPreferences()
                    .getBoolean(LatinIME.PREF_KEYBOARD_NOTIFICATION, false)) {
                requestNotificationPermission();
            }
        }
    }

    /** Typing (res/xml/prefs_typing.xml): capitals, long-press keys, suggestions. */
    public static class Typing extends PrefFragmentBase {
        // Asks for the contacts permission when "Suggest names from contacts" is switched on;
        // the setting only turns on if it's granted.
        private final androidx.activity.result.ActivityResultLauncher<String> mContactsPermission =
                registerForActivityResult(
                        new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                        granted -> {
                            androidx.preference.TwoStatePreference pref =
                                    findPreference(LatinIME.PREF_CONTACTS_SUGGESTIONS);
                            if (pref != null) pref.setChecked(granted);
                        });

        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_typing;
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            super.onCreatePreferences(savedInstanceState, rootKey);
            // "Quick fixes" needs Android's AutoText list, which most current devices
            // don't have. Hide it here, before the page is drawn, so it doesn't
            // show up for a moment and then vanish.
            Preference quickFixes = findPreference("quick_fixes");
            if (quickFixes != null
                    && AutoText.getSize(new android.view.View(requireContext())) < 1) {
                PreferenceGroup prediction = findPreference("prediction_settings");
                if (prediction != null) prediction.removePreference(quickFixes);
            }
            MultiSelectListPreference dictionaries = findPreference(Dictionaries.PREF_LANGUAGES);
            if (dictionaries != null) {
                dictionaries.setSummaryProvider(pref -> chosenEntries(dictionaries));
            }
            Preference order = findPreference(Dictionaries.PREF_ORDER);
            if (order != null) {
                order.setOnPreferenceClickListener(pref -> {
                    DictionaryOrderDialog.show(requireContext());
                    return true;
                });
                updateDictionaryOrder();
            }
            Preference contacts = findPreference(LatinIME.PREF_CONTACTS_SUGGESTIONS);
            if (contacts != null) {
                contacts.setOnPreferenceChangeListener((pref, newValue) -> {
                    if (Boolean.TRUE.equals(newValue) && !hasContactsPermission()) {
                        mContactsPermission.launch(Manifest.permission.READ_CONTACTS);
                        return false; // turned on by the permission answer above
                    }
                    return true;
                });
            }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            super.onSharedPreferenceChanged(prefs, key);
            if (Dictionaries.PREF_LANGUAGES.equals(key) || Dictionaries.PREF_ORDER.equals(key)) {
                updateDictionaryOrder();
            }
        }

        /** Shows the languages in their order; there is nothing to sort with only one. */
        private void updateDictionaryOrder() {
            Preference order = findPreference(Dictionaries.PREF_ORDER);
            if (order == null) return;
            List<String> languages = Dictionaries.chosen(
                    PreferenceManager.getDefaultSharedPreferences(requireContext()));
            order.setVisible(languages.size() > 1);
            order.setSummary(TextUtils.join(", ",
                    DictionaryOrderDialog.names(requireContext(), languages)));
        }

        /** The ticked entries in the order of the list, or a dash. */
        private static String chosenEntries(MultiSelectListPreference pref) {
            StringBuilder text = new StringBuilder();
            CharSequence[] values = pref.getEntryValues();
            for (int i = 0; i < values.length; i++) {
                if (!pref.getValues().contains(values[i].toString())) continue;
                if (text.length() > 0) text.append(", ");
                text.append(pref.getEntries()[i]);
            }
            return text.length() > 0 ? text.toString() : "\u2013";
        }

        private boolean hasContactsPermission() {
            return ContextCompat.checkSelfPermission(requireContext(),
                    Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
        }

        @Override
        public void onResume() {
            super.onResume();
            // The contacts permission can be taken back in Android's settings.
            androidx.preference.TwoStatePreference contacts =
                    findPreference(LatinIME.PREF_CONTACTS_SUGGESTIONS);
            if (contacts != null && contacts.isChecked() && !hasContactsPermission()) {
                contacts.setChecked(false);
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

    /**
     * Updates (res/xml/prefs_updates.xml): the installed version, a check for a new one
     * on GitHub, its release notes and a button to download and install it ({@link Updater}).
     */
    public static class Updates extends PrefFragmentBase implements Updater.Listener {
        @Override
        protected int getPreferencesXml() {
            return R.xml.prefs_updates;
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            super.onCreatePreferences(savedInstanceState, rootKey);
            Preference installed = findPreference("update_installed");
            if (installed != null) installed.setSummary(SettingsBackup.appVersion(requireContext()));
            Preference checkNow = findPreference("update_check_now");
            if (checkNow != null) {
                checkNow.setOnPreferenceClickListener(p -> {
                    if (Updater.isOnlineAllowed(requireContext())) {
                        checkInBackground();
                    } else {
                        openReleasesPage(); // offline: check by hand in the browser
                    }
                    return true;
                });
            }
            // Going online needs the user's OK first: explain, then switch on.
            androidx.preference.TwoStatePreference online = findPreference(Updater.PREF_ONLINE);
            if (online != null) {
                online.setOnPreferenceChangeListener((pref, newValue) -> {
                    if (!Boolean.TRUE.equals(newValue)) return true;
                    new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                            .setTitle(R.string.update_online_confirm_title)
                            .setMessage(R.string.update_online_confirm_text)
                            .setPositiveButton(android.R.string.ok,
                                    (d, w) -> online.setChecked(true))
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                    return false; // turned on by the dialog's OK
                });
            }
            Preference install = findPreference("update_install");
            if (install != null) install.setOnPreferenceClickListener(p -> {
                install();
                return true;
            });
            if (savedInstanceState == null) requestNotificationPermissionIfNeeded();
        }

        @Override
        public void onResume() {
            super.onResume();
            Updater.addListener(this);
            checkIfAllowed();
            updateViews();
        }

        @Override
        public void onPause() {
            Updater.removeListener(this);
            super.onPause();
        }

        @Override
        public void onUpdateStatusChanged() {
            if (isAdded()) updateViews();
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            super.onSharedPreferenceChanged(prefs, key);
            if (Updater.PREF_AUTO_CHECK.equals(key) || Updater.PREF_ONLINE.equals(key)) {
                UpdateWorker.schedule(requireContext(), true);
                requestNotificationPermissionIfNeeded();
            }
            if (Updater.PREF_ONLINE.equals(key)) {
                checkIfAllowed();
                updateViews();
            }
        }

        /** Opening the screen (or going online) checks right away, unless that already happened. */
        private void checkIfAllowed() {
            if (!Updater.isOnlineAllowed(requireContext())) return;
            Updater.Status status = Updater.status();
            if (status == Updater.Status.IDLE || status == Updater.Status.FAILED) {
                checkInBackground();
            }
        }

        private void openReleasesPage() {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse(Updater.RELEASES_PAGE)));
            } catch (android.content.ActivityNotFoundException e) {
                // no browser
            }
        }

        private void checkInBackground() {
            Context app = requireContext().getApplicationContext();
            LatinIMEUtil.runInBackground(() -> Updater.check(app));
        }

        private void install() {
            Updater.Release release = Updater.release();
            if (release == null) return;
            Context c = requireContext();
            // Android asks once whether this app may install updates.
            if (!Updater.canInstall(c)) {
                startActivity(Updater.installPermissionIntent(c));
                return;
            }
            Context app = c.getApplicationContext();
            LatinIMEUtil.runInBackground(() -> Updater.downloadAndInstall(app, release));
        }

        private void updateViews() {
            boolean online = Updater.isOnlineAllowed(requireContext());
            Updater.Status status = online ? Updater.status() : Updater.Status.IDLE;
            Updater.Release release = Updater.release();
            Preference statusPref = findPreference("update_status");
            if (statusPref != null) {
                String text;
                switch (status) {
                    case CHECKING: text = getString(R.string.update_checking); break;
                    case UP_TO_DATE: text = getString(R.string.update_up_to_date); break;
                    case AVAILABLE: case DOWNLOADING:
                        text = release != null
                                ? getString(R.string.update_available, release.version) : "";
                        break;
                    case FAILED: text = getString(R.string.update_failed, Updater.error()); break;
                    default: text = "";
                }
                statusPref.setTitle(text);
                statusPref.setVisible(!text.isEmpty());
                // The release notes: the changes since the previous version.
                boolean notes = release != null && !release.notes.isEmpty()
                        && (status == Updater.Status.AVAILABLE || status == Updater.Status.DOWNLOADING);
                statusPref.setSummary(notes ? release.notes : null);
            }
            Preference install = findPreference("update_install");
            if (install != null) {
                install.setVisible(status == Updater.Status.AVAILABLE
                        || status == Updater.Status.DOWNLOADING);
                install.setEnabled(status == Updater.Status.AVAILABLE);
                install.setSummary(status == Updater.Status.DOWNLOADING
                        ? getString(R.string.update_downloading, Updater.percent()) : null);
            }
            Preference checkNow = findPreference("update_check_now");
            if (checkNow != null) {
                checkNow.setEnabled(status != Updater.Status.CHECKING
                        && status != Updater.Status.DOWNLOADING);
                // Offline, the button opens the releases page instead (JP's wording).
                checkNow.setTitle(online ? R.string.update_check_now : R.string.update_open_releases);
            }
            // The "All releases" link would only repeat that button while offline.
            Preference releases = findPreference("update_releases");
            if (releases != null) releases.setVisible(online);
        }

        /** The daily check's notification needs the user's OK. */
        private void requestNotificationPermissionIfNeeded() {
            if (Updater.isAutoCheckOn(requireContext())) requestNotificationPermission();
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
