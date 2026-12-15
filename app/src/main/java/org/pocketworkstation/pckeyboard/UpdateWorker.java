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
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/**
 * The daily update check: once a day, when there's a network, asks GitHub for a new
 * version and shows a notification if there is one ({@link Updater#checkAndNotify}).
 */
public class UpdateWorker extends Worker {
    private static final String TAG = "HK/UpdateWorker";
    private static final String WORK_NAME = "update_check_daily";

    public UpdateWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context app = getApplicationContext();
        if (Updater.isAutoCheckOn(app)) Updater.checkAndNotify(app);
        return Result.success(); // a failed check simply waits for tomorrow's
    }

    /**
     * Plans the daily check, or cancels it when "Check for updates automatically" is off.
     * [replace]: the switch changed; otherwise only plan it if none is planned yet.
     */
    static void schedule(Context context, boolean replace) {
        Context app = context.getApplicationContext();
        try {
            WorkManager wm = WorkManager.getInstance(app);
            if (!Updater.isAutoCheckOn(app)) {
                wm.cancelUniqueWork(WORK_NAME);
                return;
            }
            PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                    UpdateWorker.class, 1, TimeUnit.DAYS)
                    .setConstraints(new Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build())
                    // Not right away: the Updates screen checks by itself when it opens.
                    .setInitialDelay(1, TimeUnit.HOURS)
                    .build();
            wm.enqueueUniquePeriodicWork(WORK_NAME, replace
                    ? ExistingPeriodicWorkPolicy.UPDATE : ExistingPeriodicWorkPolicy.KEEP, request);
        } catch (Exception e) {
            Log.w(TAG, "Could not plan the update check", e);
        }
    }
}
