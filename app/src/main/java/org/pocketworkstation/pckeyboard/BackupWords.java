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
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.provider.UserDictionary.Words;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/**
 * The user's words in a backup (only in encrypted ones, see {@link SettingsBackup}): the added
 * ones, which are in Android's personal dictionary, and what the keyboard learned while typing.
 * Restoring only adds to what is on the device. Runs on a background thread.
 */
final class BackupWords {
    private static final String ADDED = "added";     // [word, frequency, locale, shortcut]
    private static final String LEARNED = "learned"; // [word, frequency, locale]
    private static final String PAIRS = "pairs";     // [word, next word, frequency, locale]

    private static final String[] ADDED_COLUMNS =
            { Words.WORD, Words.FREQUENCY, Words.LOCALE, Words.SHORTCUT };

    private BackupWords() {}

    static JSONObject toJson(Context context) throws JSONException {
        final JSONArray added = new JSONArray();
        try (Cursor c = queryAdded(context)) {
            while (c != null && c.moveToNext()) {
                added.put(new JSONArray().put(c.getString(0)).put(c.getInt(1))
                        .put(orNull(c.getString(2))).put(orNull(c.getString(3))));
            }
        }
        return new JSONObject().put(ADDED, added)
                .put(LEARNED, AutoDictionary.toJson(context))
                .put(PAIRS, UserBigramDictionary.toJson(context));
    }

    /**
     * Adds the words of a backup. False if Android refused the added ones: it only lets
     * keyboards that are switched on use the personal dictionary.
     */
    static boolean restore(Context context, JSONObject words) throws JSONException {
        AutoDictionary.addFrom(context, words.getJSONArray(LEARNED));
        UserBigramDictionary.addFrom(context, words.getJSONArray(PAIRS));

        final Set<String> known = new HashSet<>();
        try (Cursor c = queryAdded(context)) {
            while (c != null && c.moveToNext()) known.add(c.getString(0) + "\n" + c.getString(2));
        }
        final ContentResolver resolver = context.getContentResolver();
        final JSONArray added = words.getJSONArray(ADDED);
        for (int i = 0; i < added.length(); i++) {
            final JSONArray row = added.getJSONArray(i);
            final String word = row.getString(0);
            final String locale = row.isNull(2) ? null : row.getString(2);
            if (!known.add(word + "\n" + locale)) continue;
            final ContentValues values = new ContentValues();
            values.put(Words.WORD, word);
            values.put(Words.FREQUENCY, row.getInt(1));
            values.put(Words.LOCALE, locale);
            values.put(Words.SHORTCUT, row.isNull(3) ? null : row.getString(3));
            values.put(Words.APP_ID, 0);
            if (resolver.insert(Words.CONTENT_URI, values) == null) return false;
        }
        return true;
    }

    private static Cursor queryAdded(Context context) {
        return context.getContentResolver().query(Words.CONTENT_URI, ADDED_COLUMNS,
                null, null, null);
    }

    private static Object orNull(String text) {
        return text == null ? JSONObject.NULL : text;
    }
}
