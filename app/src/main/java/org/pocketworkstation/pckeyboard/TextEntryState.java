/*
 * Copyright (C) 2008 The Android Open Source Project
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

/** Follows where the user is in typing a word: in the word, after an accepted suggestion... */
public class TextEntryState {

    public enum State {
        UNKNOWN,
        START,
        IN_WORD,
        ACCEPTED_DEFAULT,
        PICKED_SUGGESTION,
        PUNCTUATION_AFTER_ACCEPTED,
        SPACE_AFTER_ACCEPTED,
        SPACE_AFTER_PICKED,
        UNDO_COMMIT
    }

    private static State sState = State.UNKNOWN;

    public static State getState() {
        return sState;
    }

    public static void reset() {
        sState = State.START;
    }

    /** The keyboard replaced the typed word by its best suggestion. */
    public static void acceptedDefault(CharSequence typedWord) {
        if (typedWord != null) sState = State.ACCEPTED_DEFAULT;
    }

    /**
     * State.ACCEPTED_DEFAULT changes to other sub-states in {@link #typedCharacter} and
     * should be restored after processing each of them.
     */
    public static void backToAcceptedDefault(CharSequence typedWord) {
        if (typedWord == null) return;
        if (sState == State.SPACE_AFTER_ACCEPTED || sState == State.PUNCTUATION_AFTER_ACCEPTED
                || sState == State.IN_WORD) {
            sState = State.ACCEPTED_DEFAULT;
        }
    }

    /** The user picked a suggestion, or the typed word itself, in the suggestion bar. */
    public static void acceptedSuggestion() {
        sState = State.PICKED_SUGGESTION;
    }

    public static void typedCharacter(char c, boolean isSeparator) {
        final boolean isSpace = c == ' ';
        if (!isSpace && !isSeparator) {
            sState = State.IN_WORD;
            return;
        }
        switch (sState) {
            case ACCEPTED_DEFAULT:
            case SPACE_AFTER_PICKED:
                sState = isSpace ? State.SPACE_AFTER_ACCEPTED : State.PUNCTUATION_AFTER_ACCEPTED;
                break;
            case PICKED_SUGGESTION:
                sState = isSpace ? State.SPACE_AFTER_PICKED : State.PUNCTUATION_AFTER_ACCEPTED;
                break;
            case UNDO_COMMIT:
                sState = State.ACCEPTED_DEFAULT;
                break;
            default:
                sState = State.START;
                break;
        }
    }

    public static void backspace() {
        if (sState == State.ACCEPTED_DEFAULT) {
            sState = State.UNDO_COMMIT;
        } else if (sState == State.UNDO_COMMIT) {
            sState = State.IN_WORD;
        }
    }
}
