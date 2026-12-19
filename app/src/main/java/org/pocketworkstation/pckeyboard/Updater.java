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
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In-app updates, like in Shopp-y: asks GitHub for the latest release in the public
 * releases repo, and downloads and installs its APK. Android only installs it over
 * this app if it's signed with the same key, so an update can't come from anyone else.
 *
 * This is the only code in the app that uses the internet, and only after the user
 * switched on "Use the internet for updates" ({@link #PREF_ONLINE}). It never runs
 * from the keyboard itself: only from the settings and the daily {@link UpdateWorker}.
 */
public final class Updater {
    private static final String TAG = "HK/Updater";

    /** Public repo the Release workflow publishes to. */
    static final String REPO = "yank555-lu/hackerskeyboard_ng-releases";
    static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases";

    /**
     * Setting "Use the internet for updates", off by default: until the user agrees, the
     * app never goes online, and "Check now" opens the releases page in the browser.
     */
    static final String PREF_ONLINE = "pref_update_online";
    /** Setting "Check for updates automatically" (daily check + notification). */
    static final String PREF_AUTO_CHECK = "pref_update_check";
    static final String EXTRA_OPEN_UPDATES = "org.pocketworkstation.pckeyboard.OPEN_UPDATES";

    private static final String CHANNEL = "updates";
    private static final int NOTIFICATION_ID = 100;
    private static final String STATE_PREFS = "updates";
    private static final int TIMEOUT_MS = 20_000;

    /** A version published on GitHub. */
    static final class Release {
        final String version;
        final String notes;
        final String apkUrl;

        Release(String version, String notes, String apkUrl) {
            this.version = version;
            this.notes = notes;
            this.apkUrl = apkUrl;
        }
    }

    /** What the Updates screen shows. */
    enum Status { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, FAILED }

    /** Called on the main thread whenever the status changes. */
    interface Listener {
        void onUpdateStatusChanged();
    }

    private static final Handler sMain = new Handler(Looper.getMainLooper());
    private static final List<Listener> sListeners = new ArrayList<>();
    private static volatile Status sStatus = Status.IDLE;
    private static volatile Release sRelease;
    private static volatile int sPercent;
    private static volatile String sError = "";

    private Updater() {}

    static Status status() { return sStatus; }
    static Release release() { return sRelease; }
    static int percent() { return sPercent; }
    static String error() { return sError; }

    static void addListener(Listener l) { sListeners.add(l); }
    static void removeListener(Listener l) { sListeners.remove(l); }

    private static void setStatus(Status status) {
        sStatus = status;
        sMain.post(() -> {
            for (Listener l : new ArrayList<>(sListeners)) l.onUpdateStatusChanged();
        });
    }

    /** Has the user agreed that the app may go online for updates? */
    static boolean isOnlineAllowed(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_ONLINE, false);
    }

    /** Daily automatic checks: only when the internet is allowed and the switch is on. */
    static boolean isAutoCheckOn(Context context) {
        return isOnlineAllowed(context) && PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_AUTO_CHECK, true);
    }

    /** The installed version name, e.g. "v3.2.4 NG (Yank555.lu)" or "v3.2.5-dev NG (Yank555.lu)". */
    static String installedVersion(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    private static final Pattern VERSION = Pattern.compile("(\\d+(?:\\.\\d+)*)");

    /** The leading version numbers of a name or tag: "v3.2.4-ng" gives "3.2.4". */
    private static String numbers(String name) {
        if (name == null) return "0";
        Matcher m = VERSION.matcher(name);
        return m.find() ? m.group(1) : "0";
    }

    /**
     * Compares "1.2.3"-style versions number by number. A test build ("-dev") counts
     * as older than the release with the same numbers, so that release is offered
     * over it (both share one versionCode, so Android installs it).
     */
    static boolean isNewer(String candidate, String installed) {
        String[] a = numbers(candidate).split("\\.");
        String[] b = numbers(installed).split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? Integer.parseInt(a[i]) : 0;
            int y = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return installed != null && installed.contains("-dev")
                && (candidate == null || !candidate.contains("-dev"));
    }

    /**
     * Asks GitHub for the latest release and returns it if it's newer than the
     * installed app. Blocks: call it from a background thread.
     */
    static Release check(Context context) {
        if (!isOnlineAllowed(context)) { // the user hasn't agreed to go online
            sRelease = null;
            setStatus(Status.IDLE);
            return null;
        }
        setStatus(Status.CHECKING);
        HttpURLConnection conn = null;
        try {
            conn = open("https://api.github.com/repos/" + REPO + "/releases/latest");
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            int code = conn.getResponseCode();
            Release latest = null;
            if (code == HttpURLConnection.HTTP_OK) {
                latest = parse(readAll(conn.getInputStream()));
            } else if (code != HttpURLConnection.HTTP_NOT_FOUND) { // 404: no releases yet
                throw new IllegalStateException("GitHub answered " + code);
            }
            Release newer = latest != null
                    && isNewer(latest.version, installedVersion(context)) ? latest : null;
            sRelease = newer;
            setStatus(newer != null ? Status.AVAILABLE : Status.UP_TO_DATE);
            return newer;
        } catch (Exception e) {
            Log.w(TAG, "Update check failed", e);
            fail(e);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Release parse(String body) throws Exception {
        JSONObject json = new JSONObject(body);
        JSONArray assets = json.optJSONArray("assets");
        if (assets == null) return null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (asset.optString("name").endsWith(".apk")) {
                return new Release(numbers(json.optString("tag_name")),
                        json.optString("body").trim(),
                        asset.getString("browser_download_url"));
            }
        }
        return null; // a release without an APK
    }

    /** Daily check: shows a notification when there's a new version. */
    @SuppressLint("MissingPermission") // checked: areNotificationsEnabled()
    static void checkAndNotify(Context context) {
        Release release = check(context);
        if (release == null) return;
        // One notification per new version, not one every day.
        SharedPreferences state = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        if (release.version.equals(state.getString("notified_version", null))) return;
        NotificationManagerCompat nm = NotificationManagerCompat.from(context);
        if (!nm.areNotificationsEnabled()) return;
        state.edit().putString("notified_version", release.version).apply();

        context.getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, context.getString(R.string.title_updates),
                        NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(context, LatinIMESettings.class)
                .putExtra(EXTRA_OPEN_UPDATES, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, NOTIFICATION_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            nm.notify(NOTIFICATION_ID, new NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification_update)
                    .setContentTitle(context.getString(R.string.update_available, release.version))
                    .setContentText(context.getString(R.string.update_tap_to_install))
                    .setContentIntent(tap)
                    .setAutoCancel(true)
                    .build());
        } catch (SecurityException e) {
            Log.w(TAG, "Not allowed to show the update notification", e);
        }
    }

    /** Android asks the user once to allow this app to install updates. */
    static boolean canInstall(Context context) {
        return context.getPackageManager().canRequestPackageInstalls();
    }

    static Intent installPermissionIntent(Context context) {
        return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + context.getPackageName()));
    }

    /**
     * Downloads the release's APK and hands it to Android's installer, which asks the
     * user to confirm. Blocks: call it from a background thread.
     */
    static void downloadAndInstall(Context context, Release release) {
        if (!isOnlineAllowed(context)) return;
        sPercent = 0;
        setStatus(Status.DOWNLOADING);
        HttpURLConnection conn = null;
        try {
            File dir = new File(context.getCacheDir(), "updates");
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();
            dir.mkdirs();
            File apk = new File(dir, "hackerskeyboard-ng-" + release.version + ".apk");

            // GitHub answers with a redirect to its download server; HttpURLConnection
            // follows it by itself (both are https).
            conn = open(release.apkUrl);
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("Download failed (" + conn.getResponseCode() + ")");
            }
            long total = conn.getContentLengthLong();
            try (InputStream in = conn.getInputStream();
                 OutputStream out = new FileOutputStream(apk)) {
                byte[] buffer = new byte[64 * 1024];
                long done = 0;
                int n;
                while ((n = in.read(buffer)) > 0) {
                    out.write(buffer, 0, n);
                    done += n;
                    if (total > 0) {
                        int percent = (int) (done * 100 / total);
                        if (percent != sPercent) {
                            sPercent = percent;
                            setStatus(Status.DOWNLOADING);
                        }
                    }
                }
            }

            PackageInstaller installer = context.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(context.getPackageName());
            int sessionId = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(sessionId)) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("hackerskeyboard-ng.apk", 0, apk.length())) {
                    byte[] buffer = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
                    session.fsync(out);
                }
                // The system fills in the result, so this PendingIntent must be mutable.
                int flags = PendingIntent.FLAG_UPDATE_CURRENT
                        | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                PendingIntent callback = PendingIntent.getBroadcast(context, sessionId,
                        new Intent(context, InstallReceiver.class).setPackage(context.getPackageName()),
                        flags);
                session.commit(callback.getIntentSender());
            }
            // Android now shows "Update this app?"; until then the update is still available.
            setStatus(Status.AVAILABLE);
        } catch (Exception e) {
            Log.w(TAG, "Update download/install failed", e);
            fail(e);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static void fail(String message) {
        sError = message;
        setStatus(Status.FAILED);
    }

    private static void fail(Exception e) {
        fail(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS * 3);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "HackersKeyboardNG-Updater");
        return conn;
    }

    private static String readAll(InputStream in) throws Exception {
        try (InputStream input = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int n;
            while ((n = input.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** Receives the installer's answer and shows Android's "Update this app?" screen. */
    public static class InstallReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, @NonNull Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = Build.VERSION.SDK_INT >= 33
                        ? intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class)
                        : legacyIntentExtra(intent);
                if (confirm != null) {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                // On success the app is replaced and restarts as the new version.
                String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                fail(message != null ? message : "Install failed");
            }
        }

        @SuppressWarnings("deprecation")
        private static Intent legacyIntentExtra(Intent intent) {
            return intent.getParcelableExtra(Intent.EXTRA_INTENT);
        }
    }
}
