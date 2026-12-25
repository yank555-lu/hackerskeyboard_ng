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
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * The password that locks the backups. It's kept on the device, so nightly backups run by
 * themselves, but encrypted with a key that never leaves the device (Android Keystore). It's
 * never part of a backup: on a new device it's typed once, to restore.
 */
final class BackupPassword {
    private static final String TAG = "HK/BackupPassword";
    static final int MIN_LENGTH = 8;

    private static final String PREFS = "backup_password"; // not in the backed up settings
    private static final String KEY = "password";
    private static final String KEY_ALIAS = "backup_password";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private BackupPassword() {}

    /** The password, or "" when none is set or it can't be read (e.g. the key was reset). */
    static String get(Context context) {
        final String[] stored = prefs(context).getString(KEY, "").split(":");
        if (stored.length != 2) return "";
        try {
            final Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128,
                    Base64.decode(stored[0], Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(stored[1], Base64.NO_WRAP)),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.w(TAG, "Could not read the backup password", e);
            return "";
        }
    }

    static void set(Context context, String password) throws GeneralSecurityException {
        final Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, key());
        final byte[] locked = cipher.doFinal(password.getBytes(StandardCharsets.UTF_8));
        prefs(context).edit().putString(KEY, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP)
                + ":" + Base64.encodeToString(locked, Base64.NO_WRAP)).apply();
    }

    private static SecretKey key() throws GeneralSecurityException {
        final KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        try {
            store.load(null);
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException(e);
        }
        final SecretKey key = (SecretKey) store.getKey(KEY_ALIAS, null);
        if (key != null) return key;
        final KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
