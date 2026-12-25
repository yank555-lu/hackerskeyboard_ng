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

import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

/**
 * Tells the user when an automatic backup failed for good (the workers try a few times first).
 * The next good backup takes the notification away again.
 */
final class BackupAlert {
    private static final String TAG = "HK/BackupAlert";

    /** Intent extra for {@link LatinIMESettings}: open the backup screen directly. */
    static final String EXTRA_OPEN_BACKUP = "org.pocketworkstation.pckeyboard.OPEN_BACKUP";

    private static final String CHANNEL = "backups";
    private static final int NOTIFICATION_ID = 101;

    private BackupAlert() {}

    @SuppressLint("MissingPermission") // checked: areNotificationsEnabled()
    static void show(Context app) {
        SettingsBackup.setFailed(app);
        Context context = AppLanguage.wrap(app);
        NotificationManagerCompat nm = NotificationManagerCompat.from(context);
        if (!nm.areNotificationsEnabled()) return;
        context.getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, context.getString(R.string.title_backup_settings),
                        NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(context, LatinIMESettings.class)
                .putExtra(EXTRA_OPEN_BACKUP, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, NOTIFICATION_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = SettingsBackup.problem(context);
        if (text == null) text = SettingsBackup.lastBackup(context);
        try {
            nm.notify(NOTIFICATION_ID, new NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification_backup)
                    .setContentTitle(context.getString(R.string.backup_failed))
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(tap)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true) // many changes in a row: don't ring for each
                    .build());
        } catch (SecurityException e) {
            Log.w(TAG, "Not allowed to show the backup notification", e);
        }
    }

    static void clear(Context context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID);
    }
}
