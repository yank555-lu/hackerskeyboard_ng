/*
 * Copyright (C) 2009 Google Inc.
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

import android.view.inputmethod.InputConnection;

import java.util.regex.Pattern;

/** Reads words from the text field through its InputConnection. */
public class EditingUtil {
    /**
     * Number of characters we want to look back in order to identify the previous word
     */
    private static final int LOOKBACK_CHARACTER_NUM = 15;

    private static final Pattern SPACES = Pattern.compile("\\s+");

    private EditingUtil() {}

    /** The word before the one at the cursor, or null if there is none in this sentence. */
    public static CharSequence getPreviousWord(InputConnection connection,
            String sentenceSeparators) {
        CharSequence prev = connection.getTextBeforeCursor(LOOKBACK_CHARACTER_NUM, 0);
        if (prev == null) return null;
        String[] words = SPACES.split(prev);
        if (words.length < 2) return null;
        String word = words[words.length - 2];
        if (word.isEmpty()) return null;
        final char last = word.charAt(word.length() - 1);
        // Marks that stand alone, as in "Test ?! ", aren't a word either.
        if (word.codePoints().noneMatch(Character::isLetterOrDigit)) return null;
        return sentenceSeparators.indexOf(last) >= 0 ? null : word;
    }
}
