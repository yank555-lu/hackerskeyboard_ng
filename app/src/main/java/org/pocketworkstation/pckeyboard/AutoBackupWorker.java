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

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/**
 * The backup made about a minute after the last settings change (see
 * {@link SettingsBackup#onSettingChanged}). Planned through WorkManager, so it still
 * happens if Android stops the keyboard in the meantime.
 */
public class AutoBackupWorker extends Worker {
    private static final String TAG = "HK/AutoBackupWorker";
    private static final String WORK_NAME = "settings_backup_auto";

    public AutoBackupWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context app = getApplicationContext();
        if (!SettingsBackup.isFolderPicked(app)) return Result.success();
        try {
            SettingsBackup.backupNow(app, SettingsBackup.Kind.AUTO);
        } catch (Exception e) {
            Log.w(TAG, "Auto-backup failed", e);
            if (getRunAttemptCount() < 3) return Result.retry();
            BackupAlert.show(app);
        }
        return Result.success();
    }

    /** Plans the backup [delayMs] from now, replacing one that is already planned. */
    static void schedule(Context context, long delayMs) {
        try {
            OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(AutoBackupWorker.class)
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .build();
            WorkManager.getInstance(context.getApplicationContext())
                    .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request);
        } catch (Exception e) {
            Log.w(TAG, "Could not plan the auto-backup", e);
        }
    }

    /** Cancels a planned backup (a manual backup or a restore made it unnecessary). */
    static void cancel(Context context) {
        try {
            WorkManager.getInstance(context.getApplicationContext()).cancelUniqueWork(WORK_NAME);
        } catch (Exception e) {
            Log.w(TAG, "Could not cancel the auto-backup", e);
        }
    }
}
