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

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.format.DateFormat;
import android.util.Log;

import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Backs up all keyboard settings (and the recent emoji) to a JSON file in a folder the
 * user picked once (internal storage or SD card, through Android's folder picker), and
 * restores them. Each backup is a new file named with a timestamp; only the newest
 * "backups to keep" files are kept. With auto-backup on, a backup is made about a minute
 * after the last settings change.
 *
 * With "Encrypt backups" on, the files are locked with a password ({@link AgeFile}). Only then
 * they also hold the user's words ({@link BackupWords}).
 */
final class SettingsBackup {
    private static final String TAG = "HK/SettingsBackup";

    // Settings of the backup itself.
    static final String PREF_FOLDER = "backup_folder_uri";
    static final String PREF_AUTO = "backup_auto";
    static final String PREF_KEEP = "backup_keep";
    static final String PREF_KEEP_AUTO = "backup_keep_auto";
    static final String PREF_DAILY = "backup_daily";
    static final String PREF_TIME = "backup_time";
    static final String PREF_LAST = "backup_last_time";
    /** Set if the last backup was read back and is good (older versions didn't check). */
    static final String PREF_CHECKED = "backup_last_checked";
    /** Set while the last automatic backup failed. */
    static final String PREF_FAILED = "backup_last_failed";
    static final String PREF_ENCRYPT = "backup_encrypt";
    static final String DEFAULT_KEEP = "10";
    static final String DEFAULT_KEEP_AUTO = "5";
    /** Nightly backup time in minutes after midnight: 03:00. */
    static final int DEFAULT_TIME = 3 * 60;

    /** Not written to the file: the folder access is lost on uninstall anyway. */
    private static final Set<String> NOT_BACKED_UP = new HashSet<>(
            Arrays.asList(PREF_FOLDER, PREF_LAST, PREF_CHECKED, PREF_FAILED));

    /**
     * Things the keyboard saves by itself while typing. They are in every backup, but
     * don't start an auto-backup: that would mean many backups a day for nothing.
     */
    private static final Set<String> NO_AUTO_BACKUP = new HashSet<>(Arrays.asList(
            EmojiData.PREF_RECENTS, LatinIME.PREF_INPUT_LANGUAGE));

    private static final String FILE_PREFIX = "hackerskeyboard-settings-";

    /**
     * The kind of a backup, part of its file name, e.g. hackerskeyboard-settings-nightly-….json.
     * Backups after a change have their own "keep" count, so a busy day of changes can't
     * push out the nightly and manual ones (like in Shopp-y).
     */
    enum Kind {
        NIGHTLY("nightly-", R.string.backup_kind_nightly),
        MANUAL("manual-", R.string.backup_kind_manual),
        AUTO("auto-", R.string.backup_kind_auto);

        final String prefix;
        final int label;

        Kind(String tag, int label) {
            this.prefix = FILE_PREFIX + tag;
            this.label = label;
        }
    }
    private static final String FILE_SUFFIX = ".json";
    private static final String ENCRYPTED_SUFFIX = FILE_SUFFIX + ".age";
    private static final String MIME = "application/json";
    private static final String ENCRYPTED_MIME = "application/octet-stream";
    private static final int FORMAT_VERSION = 1;
    private static final long AUTO_DELAY_MS = 60_000;

    private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor();
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static boolean sRestoring;

    private SettingsBackup() {}

    /** One backup file in the folder. */
    static final class BackupFile {
        final String documentId;
        final String name;

        /** Null for backups made by early test builds (no kind in the name). */
        final Kind kind;

        BackupFile(String documentId, String name) {
            this.documentId = documentId;
            this.name = name;
            Kind k = null;
            for (Kind each : Kind.values()) {
                if (name.startsWith(each.prefix)) k = each;
            }
            this.kind = k;
        }

        boolean afterChange() {
            return kind == Kind.AUTO;
        }

        /** The timestamp part of the name, e.g. "2026-12-13_18-25-40" (sorts by age). */
        String timestamp() {
            String s = name.substring((kind != null ? kind.prefix : FILE_PREFIX).length());
            int end = s.indexOf(FILE_SUFFIX);
            return end < 0 ? s : s.substring(0, end);
        }

        /** For the restore list, e.g. "2026-12-13 18:25:40 (Nightly)". */
        String label(Context context) {
            String s = timestamp();
            int t = s.indexOf('_');
            s = t < 0 ? s : s.substring(0, t) + " " + s.substring(t + 1).replace('-', ':');
            if (name.endsWith(ENCRYPTED_SUFFIX)) s += " \uD83D\uDD12"; // a lock
            return kind == null ? s
                    : context.getString(R.string.backup_label_kind, s, context.getString(kind.label));
        }
    }

    // ---- Folder ----

    static Uri getFolder(Context context) {
        String s = prefs(context).getString(PREF_FOLDER, null);
        if (s == null) return null;
        Uri uri = Uri.parse(s);
        // Still allowed to use it? (The access is lost on uninstall or if revoked.)
        for (android.content.UriPermission p :
                context.getContentResolver().getPersistedUriPermissions()) {
            if (p.getUri().equals(uri) && p.isWritePermission()) return uri;
        }
        return null;
    }

    /** Remembers the folder the user picked and keeps access to it across restarts. */
    static void setFolder(Context context, Uri treeUri) {
        context.getContentResolver().takePersistableUriPermission(treeUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        prefs(context).edit().putString(PREF_FOLDER, treeUri.toString()).apply();
    }

    /** A readable name for the folder, e.g. "primary:Documents/Backups". */
    static String folderName(Uri treeUri) {
        if (treeUri == null) return null;
        String id = DocumentsContract.getTreeDocumentId(treeUri);
        return id.replaceFirst("^primary:", "Internal storage/").replace("//", "/");
    }

    /** A folder was picked, even if Android doesn't let us use it anymore. */
    static boolean isFolderPicked(Context context) {
        return prefs(context).contains(PREF_FOLDER);
    }

    // ---- State, for the settings and the notification ----

    static void setFailed(Context context) {
        prefs(context).edit().putBoolean(PREF_FAILED, true).apply();
    }

    /** What the user has to fix before backups can work, or null. */
    static String problem(Context context) {
        if (getFolder(context) == null) return context.getString(R.string.backup_folder_none);
        if (prefs(context).getBoolean(PREF_ENCRYPT, false)
                && BackupPassword.get(context).isEmpty()) {
            return context.getString(R.string.backup_password_missing);
        }
        return null;
    }

    /** "Last backup: ... · checked ✓", or null if there was none. */
    static String lastBackup(Context context) {
        long time = prefs(context).getLong(PREF_LAST, 0);
        if (time == 0) return null;
        Date date = new Date(time);
        String last = context.getString(R.string.backup_last,
                DateFormat.getDateFormat(context).format(date) + " "
                        + DateFormat.getTimeFormat(context).format(date));
        return prefs(context).getBoolean(PREF_CHECKED, false)
                ? last + " \u00b7 " + context.getString(R.string.backup_checked) : last;
    }

    /** {@link #lastBackup}, after "Backup failed" if the last automatic one did. */
    static String status(Context context) {
        String last = lastBackup(context);
        if (!prefs(context).getBoolean(PREF_FAILED, false)) return last;
        String failed = context.getString(R.string.backup_failed);
        return last == null ? failed : failed + " \u00b7 " + last;
    }

    // ---- Back up ----

    /**
     * Writes a new backup, checks it by reading it back, and deletes the oldest ones of the same kind beyond their
     * "keep" setting (nightly and manual ones share one count, after-change ones have their own).
     * Runs on the calling thread (not the main thread: it writes files).
     */
    static void backupNow(Context context, Kind kind) throws IOException, JSONException {
        Context app = context.getApplicationContext();
        Uri tree = getFolder(app);
        if (tree == null) throw new IOException("No backup folder");
        // Never falls back to an open file: without a password there's no backup.
        boolean encrypt = prefs(app).getBoolean(PREF_ENCRYPT, false);
        String password = encrypt ? BackupPassword.get(app) : "";
        if (encrypt && password.isEmpty()) throw new IOException("No backup password");
        JSONObject json = toJson(app);
        if (encrypt) json.put("words", BackupWords.toJson(app));
        byte[] plain = (encrypt ? json.toString() : json.toString(2))
                .getBytes(StandardCharsets.UTF_8);
        byte[] data = encrypt ? AgeFile.encrypt(plain, password) : plain;

        ContentResolver resolver = app.getContentResolver();
        String name = kind.prefix + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)
                .format(new Date()) + (encrypt ? ENCRYPTED_SUFFIX : FILE_SUFFIX);
        Uri dir = DocumentsContract.buildDocumentUriUsingTree(tree,
                DocumentsContract.getTreeDocumentId(tree));
        Uri file = DocumentsContract.createDocument(resolver, dir,
                encrypt ? ENCRYPTED_MIME : MIME, name);
        if (file == null) throw new IOException("Could not create " + name);
        try {
            try (OutputStream out = resolver.openOutputStream(file, "wt")) {
                if (out == null) throw new IOException("Could not write " + name);
                out.write(data);
            }
            // Check it: read it back, and open it like a restore would.
            byte[] written = readFile(app, file);
            if (!Arrays.equals(written, data)
                    || encrypt && !Arrays.equals(AgeFile.decrypt(written, password), plain)) {
                throw new IOException("The backup is damaged: " + name);
            }
        } catch (IOException | RuntimeException e) {
            // Don't offer a bad file for restoring. The older backups stay.
            try {
                DocumentsContract.deleteDocument(resolver, file);
            } catch (Exception ex) {
                Log.w(TAG, "Could not delete " + name, ex);
            }
            throw e;
        }
        prefs(app).edit().putLong(PREF_LAST, System.currentTimeMillis())
                .putBoolean(PREF_CHECKED, true).remove(PREF_FAILED).apply();
        BackupAlert.clear(app);
        deleteOldBackups(app, tree, kind == Kind.AUTO);
    }

    /**
     * Runs {@link #backupNow} in the background; reports success or the error.
     * Call on the main thread (it cancels a pending auto-backup).
     */
    static void backupInBackground(Context context, final Callback callback) {
        // This backup already holds every change made so far, so a pending
        // auto-backup would only write the same settings again.
        cancelAutoBackup(context);
        runInBackground(context, Kind.MANUAL, callback);
    }

    private static void runInBackground(Context context, final Kind kind,
            final Callback callback) {
        final Context app = context.getApplicationContext();
        sExecutor.execute(() -> {
            Exception error = null;
            try {
                backupNow(app, kind);
            } catch (Exception e) {
                Log.w(TAG, "Backup failed", e);
                error = e;
            }
            final Exception result = error;
            if (callback != null) sHandler.post(() -> callback.done(result));
        });
    }

    interface Callback {
        /** Called on the main thread; error is null on success. */
        void done(Exception error);
    }

    private static JSONObject toJson(Context context) throws JSONException {
        JSONObject settings = new JSONObject();
        for (Map.Entry<String, ?> e : prefs(context).getAll().entrySet()) {
            String key = e.getKey();
            Object v = e.getValue();
            if (NOT_BACKED_UP.contains(key) || v == null) continue;
            JSONObject item = new JSONObject();
            if (v instanceof Boolean) {
                item.put("type", "boolean");
            } else if (v instanceof Integer) {
                item.put("type", "int");
            } else if (v instanceof Long) {
                item.put("type", "long");
            } else if (v instanceof Float) {
                item.put("type", "float");
            } else if (v instanceof Set) {
                item.put("type", "stringset");
                JSONArray a = new JSONArray();
                for (Object s : (Set<?>) v) a.put(String.valueOf(s));
                v = a;
            } else {
                item.put("type", "string");
                v = String.valueOf(v);
            }
            item.put("value", v);
            settings.put(key, item);
        }
        JSONObject root = new JSONObject();
        root.put("format", FORMAT_VERSION);
        root.put("app", "Hacker's Keyboard NG");
        root.put("version", appVersion(context));
        root.put("created", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT)
                .format(new Date()));
        root.put("settings", settings);
        return root;
    }

    /** The installed version, e.g. "v2.5.0 NG (Yank555.lu)". */
    static String appVersion(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "unknown";
        }
    }

    private static void deleteOldBackups(Context context, Uri tree, boolean afterChange) {
        String def = afterChange ? DEFAULT_KEEP_AUTO : DEFAULT_KEEP;
        int keep;
        try {
            keep = Integer.parseInt(prefs(context).getString(
                    afterChange ? PREF_KEEP_AUTO : PREF_KEEP, def));
        } catch (NumberFormatException e) {
            keep = Integer.parseInt(def);
        }
        List<BackupFile> files = new ArrayList<>();
        for (BackupFile f : listBackups(context)) {
            if (f.afterChange() == afterChange) files.add(f);
        }
        for (int i = Math.max(keep, 1); i < files.size(); i++) {
            try {
                DocumentsContract.deleteDocument(context.getContentResolver(),
                        DocumentsContract.buildDocumentUriUsingTree(tree, files.get(i).documentId));
            } catch (Exception e) {
                Log.w(TAG, "Could not delete " + files.get(i).name, e);
            }
        }
    }

    // ---- List and restore ----

    /** The backups in the folder, newest first. Empty if there's no folder. */
    static List<BackupFile> listBackups(Context context) {
        List<BackupFile> result = new ArrayList<>();
        Uri tree = getFolder(context);
        if (tree == null) return result;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getTreeDocumentId(tree));
        try (Cursor c = context.getContentResolver().query(children, new String[] {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME }, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String name = c.getString(1);
                if (name != null && name.startsWith(FILE_PREFIX)
                        && (name.endsWith(FILE_SUFFIX) || name.endsWith(ENCRYPTED_SUFFIX))) {
                    result.add(new BackupFile(c.getString(0), name));
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not list backups", e);
        }
        // The timestamp in the name sorts by age.
        Collections.sort(result, (a, b) -> b.timestamp().compareTo(a.timestamp()));
        return result;
    }

    /** {@link #listBackups} without holding up the main thread; answers on the main thread. */
    static void listInBackground(Context context, final Consumer<List<BackupFile>> callback) {
        final Context app = context.getApplicationContext();
        sExecutor.execute(() -> {
            final List<BackupFile> backups = listBackups(app);
            sHandler.post(() -> callback.accept(backups));
        });
    }

    /** The settings were restored, but Android refused the added words. */
    static final class WordsMissingException extends IOException {}

    /**
     * Replaces all settings with the ones in the backup, and adds its words. The backup folder
     * itself is kept. The file is read in the background; the settings are applied on the main
     * thread, so the keyboard picks up the changes like any settings change. Reports success or
     * the error to the callback: {@link AgeFile.WrongPasswordException} if the file is locked
     * and the password doesn't fit ([password] null: the saved one).
     */
    static void restoreInBackground(Context context, final BackupFile backup,
            final String password, final Callback callback) {
        final Context app = context.getApplicationContext();
        sExecutor.execute(() -> {
            JSONObject root = null;
            Exception error = null;
            try {
                root = read(app, backup, password != null ? password : BackupPassword.get(app));
                // On a new device: go on with the same password, so the next backups can run.
                if (password != null && BackupPassword.get(app).isEmpty()) {
                    try {
                        BackupPassword.set(app, password);
                    } catch (GeneralSecurityException e) {
                        Log.w(TAG, "Could not save the password", e); // the restore can go on
                    }
                }
                if (root.has("words") && !BackupWords.restore(app, root.getJSONObject("words"))) {
                    error = new WordsMissingException();
                }
            } catch (Exception e) {
                Log.w(TAG, "Restore failed", e);
                root = null;
                error = e;
            }
            final JSONObject result = root;
            final Exception readError = error;
            sHandler.post(() -> {
                Exception e = readError;
                if (result != null) {
                    try {
                        apply(app, result.getJSONObject("settings"));
                        if (result.has("words")) LatinIME.reloadWords();
                    } catch (Exception ex) {
                        Log.w(TAG, "Restore failed", ex);
                        e = ex;
                    }
                }
                if (callback != null) callback.done(e);
            });
        });
    }

    private static byte[] readFile(Context context, Uri file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = context.getContentResolver().openInputStream(file)) {
            if (in == null) throw new IOException("Could not read " + file);
            LatinIMEUtil.copy(in, out);
        }
        return out.toByteArray();
    }

    private static JSONObject read(Context context, BackupFile backup, String password)
            throws IOException, JSONException {
        Uri tree = getFolder(context);
        if (tree == null) throw new IOException("No backup folder");
        byte[] data = readFile(context,
                DocumentsContract.buildDocumentUriUsingTree(tree, backup.documentId));
        if (AgeFile.isEncrypted(data)) {
            if (password.isEmpty()) throw new AgeFile.WrongPasswordException();
            data = AgeFile.decrypt(data, password);
        }
        return new JSONObject(new String(data, StandardCharsets.UTF_8));
    }

    /** Must run on the main thread (see {@link #onSettingChanged}). */
    private static void apply(Context context, JSONObject settings) throws JSONException {
        SharedPreferences prefs = prefs(context);
        SharedPreferences.Editor edit = prefs.edit();
        // Start from a clean slate, but keep the backup folder.
        for (String key : prefs.getAll().keySet()) {
            if (!NOT_BACKED_UP.contains(key)) edit.remove(key);
        }
        java.util.Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (NOT_BACKED_UP.contains(key)) continue;
            JSONObject item = settings.getJSONObject(key);
            switch (item.getString("type")) {
                case "boolean": edit.putBoolean(key, item.getBoolean("value")); break;
                case "int": edit.putInt(key, item.getInt("value")); break;
                case "long": edit.putLong(key, item.getLong("value")); break;
                case "float": edit.putFloat(key, (float) item.getDouble("value")); break;
                case "stringset": {
                    JSONArray a = item.getJSONArray("value");
                    Set<String> set = new HashSet<>();
                    for (int i = 0; i < a.length(); i++) set.add(a.getString(i));
                    edit.putStringSet(key, set);
                    break;
                }
                default: edit.putString(key, item.getString("value"));
            }
        }
        // An older, open backup doesn't switch the encryption off.
        if (prefs.getBoolean(PREF_ENCRYPT, false)) edit.putBoolean(PREF_ENCRYPT, true);
        // Restoring is not a change worth backing up again. commit() on the main thread
        // tells the listeners right away, while this flag is set.
        sRestoring = true;
        try {
            edit.commit();
        } finally {
            sRestoring = false;
            cancelAutoBackup(context);
        }
        // The nightly backup may be switched on/off or at another time now.
        BackupWorker.schedule(context, true);
    }

    // ---- Auto-backup ----

    /**
     * Called for every settings change (from the keyboard and the settings screens).
     * Schedules a backup about a minute after the last change, if auto-backup is on.
     */
    static void onSettingChanged(Context context, String key) {
        if (key == null) return;
        if (PREF_DAILY.equals(key) || PREF_TIME.equals(key) || PREF_FOLDER.equals(key)) {
            BackupWorker.schedule(context, true);
        }
        if (sRestoring || NOT_BACKED_UP.contains(key) || NO_AUTO_BACKUP.contains(key)) return;
        final Context app = context.getApplicationContext();
        SharedPreferences prefs = prefs(app);
        if (!prefs.getBoolean(PREF_AUTO, true) || prefs.getString(PREF_FOLDER, null) == null) {
            return;
        }
        // Planned through WorkManager, so it happens even if Android stops the keyboard
        // within the minute. Each change moves it a minute further.
        AutoBackupWorker.schedule(app, AUTO_DELAY_MS);
    }

    /** Sets the password and locks the backups with it from now on. */
    static void encryptWith(Context context, String password) throws GeneralSecurityException {
        BackupPassword.set(context, password);
        if (prefs(context).getBoolean(PREF_ENCRYPT, false)) {
            onSettingChanged(context, PREF_ENCRYPT); // a new password: make a backup with it soon
        } else {
            prefs(context).edit().putBoolean(PREF_ENCRYPT, true).apply();
        }
    }

    private static void cancelAutoBackup(Context context) {
        AutoBackupWorker.cancel(context);
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
