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
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;

import java.util.Calendar;
import java.util.Date;
import java.util.List;

/** Settings sub-screen "Backup & restore" (res/xml/prefs_backup.xml), see {@link SettingsBackup}. */
public class PrefScreenBackup extends PrefActivityBase {

    @Override
    protected Fragment createFragment() {
        return new SettingsFragment();
    }

    public static class SettingsFragment extends PrefFragmentBase {
        private Preference mFolder;
        private Preference mDaily;
        private Preference mTime;
        private Preference mKeep;
        private Preference mAuto;
        private Preference mKeepAuto;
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
        }

        @Override
        public void onResume() {
            super.onResume();
            updateState();
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            super.onSharedPreferenceChanged(prefs, key);
            if (SettingsBackup.PREF_LAST.equals(key) || SettingsBackup.PREF_FOLDER.equals(key)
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
            int minutes = backupTime();
            Calendar time = Calendar.getInstance();
            time.set(Calendar.HOUR_OF_DAY, minutes / 60);
            time.set(Calendar.MINUTE, minutes % 60);
            mTime.setSummary(DateFormat.getTimeFormat(requireContext()).format(time.getTime()));
            mBackupNow.setEnabled(hasFolder);
            mRestore.setEnabled(hasFolder);
            long last = getPreferenceManager().getSharedPreferences()
                    .getLong(SettingsBackup.PREF_LAST, 0);
            mBackupNow.setSummary(last == 0 ? null : getString(R.string.backup_last,
                    DateFormat.getDateFormat(requireContext()).format(new Date(last)) + " "
                    + DateFormat.getTimeFormat(requireContext()).format(new Date(last))));
        }

        /** The nightly backup time, in minutes after midnight. */
        private int backupTime() {
            return getPreferenceManager().getSharedPreferences()
                    .getInt(SettingsBackup.PREF_TIME, SettingsBackup.DEFAULT_TIME);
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
            List<SettingsBackup.BackupFile> backups = SettingsBackup.listBackups(requireContext());
            if (!backups.isEmpty()) confirmRestore(backups.get(0), true);
        }

        private void chooseBackupToRestore() {
            final List<SettingsBackup.BackupFile> backups =
                    SettingsBackup.listBackups(requireContext());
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
                    .setPositiveButton(R.string.backup_restore_button, (d, w) ->
                            SettingsBackup.restoreInBackground(requireContext(), backup, error -> {
                                if (!isAdded()) return;
                                toast(error == null ? R.string.backup_restored
                                        : R.string.backup_restore_failed);
                                // Show the restored values on this screen too.
                                if (error == null) requireActivity().recreate();
                            }))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        }

        private void toast(int text) {
            Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
        }
    }
}
