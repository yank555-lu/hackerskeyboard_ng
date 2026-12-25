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

import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.generators.SCrypt;
import org.bouncycastle.crypto.macs.HMac;
import org.bouncycastle.crypto.modes.ChaCha20Poly1305;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.HKDFParameters;
import org.bouncycastle.crypto.params.KeyParameter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Locks and unlocks data with a password, in the open "age" format
 * (https://age-encryption.org/v1), so a backup can also be opened without the keyboard:
 * {@code age -d backup.json.age > backup.json}. The same format as in Shopp-y and Health-y.
 *
 * A file is a few lines of text followed by the data:
 * - the password is turned into a key by scrypt, which is slow on purpose, against guessing;
 * - that key locks a random "file key", from which all other keys are made (HKDF);
 * - the data is locked in 64 KB pieces (ChaCha20-Poly1305), each with a check code, so any
 *   change to the file, or a missing piece, is noticed.
 */
final class AgeFile {
    private static final String VERSION = "age-encryption.org/v1";
    private static final String SCRYPT_LABEL = "age-encryption.org/v1/scrypt";

    /** scrypt's cost, as a power of two: 2^16 takes 64 MB of memory and about a second. */
    private static final int WORK_FACTOR = 16;
    /** Other files can ask for more work, but not for more memory than Android gives an app. */
    private static final int MAX_WORK_FACTOR = 18;
    private static final int PIECE = 64 * 1024;
    private static final int TAG = 16;

    private AgeFile() {}

    /** The password doesn't fit the file. */
    static final class WrongPasswordException extends IOException {
        WrongPasswordException() {
            super("Wrong password");
        }
    }

    static boolean isEncrypted(byte[] file) {
        final byte[] start = bytes(VERSION);
        return file.length > start.length
                && Arrays.equals(start, Arrays.copyOf(file, start.length));
    }

    static byte[] encrypt(byte[] data, String password) throws IOException {
        final byte[] fileKey = random(16);
        final byte[] salt = random(16);
        final byte[] nonce = random(16);
        final byte[] lockedKey = crypt(true, passwordKey(password, salt, WORK_FACTOR),
                new byte[12], fileKey, 0, fileKey.length);
        final String header = VERSION + "\n-> scrypt " + base64(salt) + " " + WORK_FACTOR + "\n"
                + base64(lockedKey) + "\n---";
        final ByteArrayOutputStream out = new ByteArrayOutputStream(data.length + 1024);
        out.write(bytes(header + " " + base64(headerMac(fileKey, header)) + "\n"));
        out.write(nonce);
        cryptPieces(true, hkdf(fileKey, nonce, "payload"), data, 0, out);
        return out.toByteArray();
    }

    /** Throws {@link WrongPasswordException}, or IOException when the file is damaged. */
    static byte[] decrypt(byte[] file, String password) throws IOException {
        // The four lines of the header: version, salt and work factor, locked key, check code.
        final String[] lines = new String[4];
        int at = 0;
        for (int i = 0; i < lines.length; i++) {
            int end = at;
            while (end < file.length && file[end] != '\n') end++;
            if (end == file.length) throw damaged();
            lines[i] = new String(file, at, end - at, StandardCharsets.UTF_8);
            at = end + 1;
        }
        final String[] recipient = lines[1].split(" ");
        if (!lines[0].equals(VERSION) || !lines[3].startsWith("--- ")) throw damaged();
        if (recipient.length != 4 || !lines[1].startsWith("-> scrypt ")) {
            throw new IOException("Not locked with a password");
        }
        if (!recipient[3].matches("[1-9][0-9]?")
                || Integer.parseInt(recipient[3]) > MAX_WORK_FACTOR) {
            throw damaged();
        }
        final byte[] key = passwordKey(password, unbase64(recipient[2]),
                Integer.parseInt(recipient[3]));
        final byte[] lockedKey = unbase64(lines[2]);
        final byte[] fileKey = crypt(false, key, new byte[12], lockedKey, 0, lockedKey.length);
        if (fileKey == null) throw new WrongPasswordException();
        final String header = lines[0] + "\n" + lines[1] + "\n" + lines[2] + "\n---";
        if (!MessageDigest.isEqual(headerMac(fileKey, header), unbase64(lines[3].substring(4)))
                || file.length < at + 16 + TAG) {
            throw damaged();
        }
        final byte[] nonce = Arrays.copyOfRange(file, at, at + 16);
        final ByteArrayOutputStream out = new ByteArrayOutputStream(file.length);
        cryptPieces(false, hkdf(fileKey, nonce, "payload"), file, at + 16, out);
        return out.toByteArray();
    }

    /** Every piece has its own number, and the last one a mark: none can be moved or cut off. */
    private static void cryptPieces(boolean encrypt, byte[] key, byte[] data, int from,
            ByteArrayOutputStream out) throws IOException {
        final int size = encrypt ? PIECE : PIECE + TAG;
        int at = from;
        for (long number = 0; ; number++) {
            final int n = Math.min(size, data.length - at);
            final boolean last = at + n == data.length;
            final byte[] nonce = ByteBuffer.allocate(12)
                    .putLong(3, number).put(11, (byte) (last ? 1 : 0)).array();
            final byte[] piece = crypt(encrypt, key, nonce, data, at, n);
            if (piece == null) throw damaged();
            out.write(piece);
            if (last) return;
            at += n;
        }
    }

    /** Null when the check code doesn't fit: wrong key or changed data. */
    private static byte[] crypt(boolean encrypt, byte[] key, byte[] nonce, byte[] data, int from,
            int size) {
        final ChaCha20Poly1305 cipher = new ChaCha20Poly1305();
        cipher.init(encrypt, new AEADParameters(new KeyParameter(key), TAG * 8, nonce));
        final byte[] out = new byte[cipher.getOutputSize(size)];
        try {
            cipher.doFinal(out, cipher.processBytes(data, from, size, out, 0));
            return out;
        } catch (InvalidCipherTextException e) {
            return null;
        }
    }

    private static byte[] passwordKey(String password, byte[] salt, int workFactor) {
        final byte[] label = bytes(SCRYPT_LABEL);
        final byte[] labelAndSalt = Arrays.copyOf(label, label.length + salt.length);
        System.arraycopy(salt, 0, labelAndSalt, label.length, salt.length);
        return SCrypt.generate(bytes(password), labelAndSalt, 1 << workFactor, 8, 1, 32);
    }

    private static byte[] hkdf(byte[] key, byte[] salt, String info) {
        final HKDFBytesGenerator generator = new HKDFBytesGenerator(new SHA256Digest());
        generator.init(new HKDFParameters(key, salt, bytes(info)));
        final byte[] out = new byte[32];
        generator.generateBytes(out, 0, out.length);
        return out;
    }

    private static byte[] headerMac(byte[] fileKey, String header) {
        final HMac mac = new HMac(new SHA256Digest());
        mac.init(new KeyParameter(hkdf(fileKey, null, "header")));
        final byte[] text = bytes(header);
        mac.update(text, 0, text.length);
        final byte[] out = new byte[mac.getMacSize()];
        mac.doFinal(out, 0);
        return out;
    }

    private static byte[] random(int size) {
        final byte[] out = new byte[size];
        new SecureRandom().nextBytes(out);
        return out;
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String base64(byte[] data) {
        return Base64.getEncoder().withoutPadding().encodeToString(data);
    }

    private static byte[] unbase64(String text) throws IOException {
        try {
            return Base64.getDecoder().decode(text);
        } catch (IllegalArgumentException e) {
            throw damaged();
        }
    }

    private static IOException damaged() {
        return new IOException("The file is damaged");
    }
}
