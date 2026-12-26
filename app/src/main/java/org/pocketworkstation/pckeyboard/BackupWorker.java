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

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;
import androidx.work.BackoffPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.OutOfQuotaPolicy;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.Calendar;
import java.util.concurrent.TimeUnit;

/**
 * The nightly settings backup. An exact alarm ({@link Alarm}) starts it on time, because
 * Android holds back background work while the phone sleeps. In case the alarm gets lost,
 * WorkManager also has a run planned a bit later, which it keeps across reboots. Each run
 * plans the next night's one before it backs up.
 */
public class BackupWorker extends Worker {
    private static final String TAG = "HK/BackupWorker";
    private static final String WORK_NAME = "settings_backup_nightly";
    /** The planned run waits this long for the alarm, so they never run at the same time. */
    private static final long ALARM_HEAD_START_MS = TimeUnit.MINUTES.toMillis(10);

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
            // Not failure(): WorkManager would drop the next night's run along with this one.
            return Result.success();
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
                app.getSystemService(AlarmManager.class).cancel(alarmIntent(app));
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
                .setInitialDelay(next.getTimeInMillis() - now.getTimeInMillis()
                        + ALARM_HEAD_START_MS, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(app).enqueueUniqueWork(WORK_NAME, policy, request);

        AlarmManager alarms = app.getSystemService(AlarmManager.class);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(),
                    alarmIntent(app));
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(),
                    alarmIntent(app));
        }
    }

    private static PendingIntent alarmIntent(Context app) {
        return PendingIntent.getBroadcast(app, 0, new Intent(app, Alarm.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Starts the backup in place of the planned run. */
    private static void startNow(Context app) {
        OneTimeWorkRequest.Builder request = new OneTimeWorkRequest.Builder(BackupWorker.class)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES);
        // Before Android 12 this would need a notification while it runs.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST);
        }
        WorkManager.getInstance(app).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE,
                request.build());
    }

    /**
     * Gets the alarm at the backup time. Android forgets alarms when it restarts, and a new
     * time zone moves the backup time, so it plans the alarm again then and after an update.
     */
    public static class Alarm extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            String action = intent.getAction();
            if (action != null) {
                // After a restart keep the planned run: it may be last night's, still to be made.
                schedule(app, !Intent.ACTION_BOOT_COMPLETED.equals(action));
                return;
            }
            // Keeps the phone awake until WorkManager has started the backup.
            app.getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HackersKeyboard:backup")
                    .acquire(TimeUnit.SECONDS.toMillis(10));
            startNow(app);
        }
    }

    private static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(SettingsBackup.PREF_DAILY, true);
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
