/*
 * Copyright (C) 2010 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.pocketworkstation.pckeyboard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small helpers shared by the keyboard and its settings. */
public class LatinIMEUtil {

    // One background thread for dictionary loading and database writes. Tasks run one
    // after another, in the order they were started, like AsyncTask.execute() did.
    private static final ExecutorService sBackground = Executors.newSingleThreadExecutor();

    private LatinIMEUtil() {}

    /** Runs a task on the background thread (replaces the deprecated AsyncTask). */
    public static void runInBackground(Runnable task) {
        sBackground.execute(task);
    }

    /** Copies everything from one stream to the other; closes neither. */
    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
    }

    /** Reads the whole stream as UTF-8 text; doesn't close it. */
    static String readText(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        copy(in, out);
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
