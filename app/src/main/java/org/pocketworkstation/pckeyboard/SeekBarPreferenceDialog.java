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

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceDialogFragmentCompat;

/** The slider dialog of a {@link SeekBarPreference}. */
public class SeekBarPreferenceDialog extends PreferenceDialogFragmentCompat {

    static SeekBarPreferenceDialog newInstance(String key) {
        SeekBarPreferenceDialog dialog = new SeekBarPreferenceDialog();
        Bundle args = new Bundle(1);
        args.putString(ARG_KEY, key);
        dialog.setArguments(args);
        return dialog;
    }

    private SeekBarPreference getSeekBarPreference() {
        return (SeekBarPreference) getPreference();
    }

    @Override
    protected void onBindDialogView(@NonNull View view) {
        super.onBindDialogView(view);
        getSeekBarPreference().bindDialogView(view);
    }

    @Override
    public void onDialogClosed(boolean positiveResult) {
        getSeekBarPreference().dialogClosed(positiveResult);
    }
}
