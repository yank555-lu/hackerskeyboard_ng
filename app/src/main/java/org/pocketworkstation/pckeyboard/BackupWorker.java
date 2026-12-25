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
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;
import androidx.work.BackoffPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.Calendar;
import java.util.concurrent.TimeUnit;

/**
 * The nightly settings backup (like in Shopp-y). WorkManager keeps the planned run
 * across reboots; each run plans the next night's one before it backs up.
 */
public class BackupWorker extends Worker {
    private static final String TAG = "HK/BackupWorker";
    private static final String WORK_NAME = "settings_backup_nightly";

    public BackupWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context app = getApplicationContext();
        // Plan tomorrow's run first, so a failure here can't stop the nightly backups.
        if (getRunAttemptCount() == 0) scheduleNext(app, ExistingWorkPolicy.APPEND_OR_REPLACE);
        if (!isEnabled(app) || !SettingsBackup.isFolderPicked(app)) return Result.success();
        try {
            SettingsBackup.backupNow(app, SettingsBackup.Kind.NIGHTLY);
            return Result.success();
        } catch (Exception e) {
            Log.w(TAG, "Nightly backup failed", e);
            // E.g. the SD card was out: try again a few times.
            if (getRunAttemptCount() < 3) return Result.retry();
            BackupAlert.show(app);
            return Result.failure();
        }
    }

    /**
     * Plans the next nightly backup, or cancels it if it's off or there's no folder.
     * [replace]: the time or switch changed, so replace the planned run; otherwise
     * (keyboard start) only plan one if none is planned yet.
     */
    static void schedule(Context context, boolean replace) {
        Context app = context.getApplicationContext();
        try {
            if (!isEnabled(app) || !SettingsBackup.isFolderPicked(app)) {
                WorkManager.getInstance(app).cancelUniqueWork(WORK_NAME);
                return;
            }
            scheduleNext(app, replace ? ExistingWorkPolicy.REPLACE : ExistingWorkPolicy.KEEP);
        } catch (Exception e) {
            Log.w(TAG, "Could not plan the nightly backup", e);
        }
    }

    private static void scheduleNext(Context app, ExistingWorkPolicy policy) {
        int minutes = prefs(app).getInt(SettingsBackup.PREF_TIME, SettingsBackup.DEFAULT_TIME);
        Calendar now = Calendar.getInstance();
        Calendar next = (Calendar) now.clone();
        next.set(Calendar.HOUR_OF_DAY, minutes / 60);
        next.set(Calendar.MINUTE, minutes % 60);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (!next.after(now)) next.add(Calendar.DAY_OF_MONTH, 1);
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(BackupWorker.class)
                .setInitialDelay(next.getTimeInMillis() - now.getTimeInMillis(),
                        TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(app).enqueueUniqueWork(WORK_NAME, policy, request);
    }

    private static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(SettingsBackup.PREF_DAILY, true);
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
