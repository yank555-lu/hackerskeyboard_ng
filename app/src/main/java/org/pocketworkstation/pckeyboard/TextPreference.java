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
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.LeadingMarginSpan;
import android.util.AttributeSet;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

/**
 * A settings row that shows a longer text (its summary) in full, e.g. the About text.
 * A normal row cuts the summary off after 10 lines. Lines starting with "• " get a
 * hanging indent, so a bullet's second line lines up with its text.
 */
public class TextPreference extends Preference {

    public TextPreference(@NonNull Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        TextView summary = (TextView) holder.findViewById(android.R.id.summary);
        if (summary == null) return;
        summary.setMaxLines(Integer.MAX_VALUE);
        CharSequence text = summary.getText();
        if (text != null && !(text instanceof Spanned) && text.toString().contains(BULLET)) {
            summary.setText(hangingBullets(text.toString(),
                    (int) Math.ceil(summary.getPaint().measureText(BULLET))));
        }
    }

    private static final String BULLET = "\u2022 ";

    /** Indents the wrapped lines of each "• " paragraph by the width of the bullet. */
    static CharSequence hangingBullets(String text, int indent) {
        SpannableString result = new SpannableString(text);
        int start = 0;
        final int length = text.length();
        while (start < length) {
            int end = text.indexOf('\n', start);
            end = end < 0 ? length : end + 1;
            if (text.startsWith(BULLET, start)) {
                result.setSpan(new LeadingMarginSpan.Standard(0, indent), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            start = end;
        }
        return result;
    }
}
