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

import android.app.TimePickerDialog;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;
import androidx.preference.TwoStatePreference;

import java.security.GeneralSecurityException;
import java.util.Calendar;
import java.util.List;

/** Settings screen "Backup & restore" (res/xml/prefs_backup.xml), see {@link SettingsBackup}. */
public class SettingsBackupFragment extends PrefFragmentBase {
    private Preference mFolder;
    private Preference mDaily;
    private Preference mTime;
    private Preference mKeep;
    private Preference mAuto;
    private Preference mKeepAuto;
    private Preference mEncrypt;
    private Preference mPassword;
    private Preference mBackupNow;
    private Preference mRestore;

    /** Android's folder picker; the chosen folder becomes the backup folder. */
    private final ActivityResultLauncher<Uri> mPickFolder = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), this::onFolderPicked);

    @Override
    protected int getPreferencesXml() {
        return R.xml.prefs_backup;
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        super.onCreatePreferences(savedInstanceState, rootKey);
        mFolder = findPreference("backup_folder");
        mDaily = findPreference(SettingsBackup.PREF_DAILY);
        mTime = findPreference(SettingsBackup.PREF_TIME);
        mKeep = findPreference(SettingsBackup.PREF_KEEP);
        mAuto = findPreference(SettingsBackup.PREF_AUTO);
        mKeepAuto = findPreference(SettingsBackup.PREF_KEEP_AUTO);
        mEncrypt = findPreference(SettingsBackup.PREF_ENCRYPT);
        mPassword = findPreference("backup_password");
        mBackupNow = findPreference("backup_now");
        mRestore = findPreference("backup_restore");

        mFolder.setOnPreferenceClickListener(p -> {
            try {
                mPickFolder.launch(SettingsBackup.getFolder(requireContext()));
            } catch (android.content.ActivityNotFoundException e) {
                toast(R.string.backup_no_picker);
            }
            return true;
        });
        mTime.setOnPreferenceClickListener(p -> {
            int minutes = backupTime();
            new TimePickerDialog(requireContext(), (view, hour, minute) ->
                    getPreferenceManager().getSharedPreferences().edit()
                            .putInt(SettingsBackup.PREF_TIME, hour * 60 + minute).apply(),
                    minutes / 60, minutes % 60,
                    DateFormat.is24HourFormat(requireContext())).show();
            return true;
        });
        mEncrypt.setOnPreferenceChangeListener((p, on) -> {
            // Without a password, it only switches on once one is set.
            if (!Boolean.TRUE.equals(on) || hasPassword()) return true;
            askNewPassword();
            return false;
        });
        mPassword.setOnPreferenceClickListener(p -> {
            askNewPassword();
            return true;
        });
        mBackupNow.setOnPreferenceClickListener(p -> {
            mBackupNow.setEnabled(false);
            SettingsBackup.backupInBackground(requireContext(), error -> {
                if (!isAdded()) return;
                toast(error == null ? R.string.backup_done : R.string.backup_failed);
                updateState();
            });
            return true;
        });
        mRestore.setOnPreferenceClickListener(p -> {
            chooseBackupToRestore();
            return true;
        });
        if (savedInstanceState == null) requestNotificationPermissionIfNeeded();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateState();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        super.onSharedPreferenceChanged(prefs, key);
        if (SettingsBackup.PREF_FOLDER.equals(key) || SettingsBackup.PREF_DAILY.equals(key)
                || SettingsBackup.PREF_AUTO.equals(key)) {
            requestNotificationPermissionIfNeeded();
        }
        if (SettingsBackup.PREF_LAST.equals(key) || SettingsBackup.PREF_FAILED.equals(key)
                || SettingsBackup.PREF_FOLDER.equals(key)
                || SettingsBackup.PREF_TIME.equals(key)) {
            updateState();
        }
    }

    /** Summaries, and the entries that need a folder are greyed out until one is set. */
    private void updateState() {
        if (mFolder == null || !isAdded()) return;
        Uri folder = SettingsBackup.getFolder(requireContext());
        boolean hasFolder = folder != null;
        mFolder.setSummary(hasFolder ? SettingsBackup.folderName(folder)
                : getString(R.string.backup_folder_none));
        mDaily.setEnabled(hasFolder);
        mTime.setEnabled(hasFolder);
        mKeep.setEnabled(hasFolder);
        mAuto.setEnabled(hasFolder);
        mKeepAuto.setEnabled(hasFolder);
        boolean hasPassword = hasPassword();
        mPassword.setTitle(hasPassword ? R.string.backup_password_change
                : R.string.backup_password_set);
        // E.g. after restoring an open backup of a phone that had the encryption on.
        mPassword.setSummary(((TwoStatePreference) mEncrypt).isChecked() && !hasPassword
                ? getString(R.string.backup_password_missing) : null);
        int minutes = backupTime();
        Calendar time = Calendar.getInstance();
        time.set(Calendar.HOUR_OF_DAY, minutes / 60);
        time.set(Calendar.MINUTE, minutes % 60);
        mTime.setSummary(DateFormat.getTimeFormat(requireContext()).format(time.getTime()));
        mBackupNow.setEnabled(hasFolder);
        mRestore.setEnabled(hasFolder);
        mBackupNow.setSummary(SettingsBackup.status(requireContext()));
    }

    /** For the notification when an automatic backup fails. */
    private void requestNotificationPermissionIfNeeded() {
        SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
        if (SettingsBackup.isFolderPicked(requireContext())
                && (prefs.getBoolean(SettingsBackup.PREF_DAILY, true)
                || prefs.getBoolean(SettingsBackup.PREF_AUTO, true))) {
            requestNotificationPermission();
        }
    }

    /** The nightly backup time, in minutes after midnight. */
    private int backupTime() {
        return getPreferenceManager().getSharedPreferences()
                .getInt(SettingsBackup.PREF_TIME, SettingsBackup.DEFAULT_TIME);
    }

    private boolean hasPassword() {
        return !BackupPassword.get(requireContext()).isEmpty();
    }

    private void askNewPassword() {
        BackupPasswordDialog.askNew(requireContext(), password -> {
            if (!isAdded()) return;
            try {
                SettingsBackup.encryptWith(requireContext(), password);
                ((TwoStatePreference) mEncrypt).setChecked(true);
            } catch (GeneralSecurityException e) {
                toast(R.string.backup_failed);
            }
            updateState();
        });
    }

    private void onFolderPicked(Uri tree) {
        if (tree == null || !isAdded()) return;
        try {
            SettingsBackup.setFolder(requireContext(), tree);
        } catch (SecurityException e) {
            toast(R.string.backup_failed);
            return;
        }
        updateState();
        // After a reinstall: offer the newest backup found in the folder.
        SettingsBackup.listInBackground(requireContext(), backups -> {
            if (isAdded() && !backups.isEmpty()) confirmRestore(backups.get(0), true);
        });
    }

    private void chooseBackupToRestore() {
        SettingsBackup.listInBackground(requireContext(), backups -> {
            if (isAdded()) chooseBackupToRestore(backups);
        });
    }

    private void chooseBackupToRestore(final List<SettingsBackup.BackupFile> backups) {
        if (backups.isEmpty()) {
            toast(R.string.backup_none_found);
            return;
        }
        String[] labels = new String[backups.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = backups.get(i).label(requireContext());
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.backup_restore_choose)
                .setItems(labels, (d, which) -> confirmRestore(backups.get(which), false))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmRestore(final SettingsBackup.BackupFile backup, boolean found) {
        new AlertDialog.Builder(requireContext())
                .setTitle(found ? R.string.backup_found_title : R.string.backup_restore_title)
                .setMessage(getString(R.string.backup_restore_message, backup.label(requireContext())))
                .setPositiveButton(R.string.backup_restore_button, (d, w) -> restore(backup, null))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** [password]: null to try the saved one first. */
    private void restore(final SettingsBackup.BackupFile backup, final String password) {
        SettingsBackup.restoreInBackground(requireContext(), backup, password, error -> {
            if (!isAdded()) return;
            if (error instanceof AgeFile.WrongPasswordException) {
                BackupPasswordDialog.askToRestore(requireContext(), password != null,
                        typed -> {
                            if (isAdded()) restore(backup, typed);
                        });
                return;
            }
            // Afterwards, show the restored values on this screen too.
            if (error instanceof SettingsBackup.WordsMissingException) {
                new AlertDialog.Builder(requireContext())
                        .setMessage(R.string.backup_words_missing)
                        .setPositiveButton(android.R.string.ok, null)
                        .setOnDismissListener(d -> {
                            if (isAdded()) requireActivity().recreate();
                        })
                        .show();
                return;
            }
            toast(error == null ? R.string.backup_restored : R.string.backup_restore_failed);
            if (error == null) requireActivity().recreate();
        });
    }

    private void toast(int text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }
}
