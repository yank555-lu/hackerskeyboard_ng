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

import java.io.Serializable;
import java.util.Objects;

/** A word the keyboard is learning, with the language of the layout it was typed with. */
final class LearnedWord implements Serializable {
    private static final long serialVersionUID = 1;

    final String word;
    final String locale;

    LearnedWord(String word, String locale) {
        this.word = word;
        this.locale = locale;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LearnedWord && word.equals(((LearnedWord) other).word)
                && locale.equals(((LearnedWord) other).locale);
    }

    @Override
    public int hashCode() {
        return Objects.hash(word, locale);
    }
}
