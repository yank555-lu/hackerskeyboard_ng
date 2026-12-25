/*
 * Copyright (C) 2026 Yank555.lu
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

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import java.util.List;

/**
 * Emoji search, shown in a strip above the normal keys (where the suggestions go).
 * While it's open, the letters typed on the keys go into the search instead of the app.
 * Layout: "←" (back to the emoji panel), the search words, then the matching emoji in a
 * row that scrolls sideways.
 */
@SuppressLint("ViewConstructor")
final class EmojiSearchBar extends LinearLayout {
    interface Listener {
        void onEmojiPicked(String emoji);
        void onEmojiSearchClose();
    }

    private static final int MAX_RESULTS = 60;

    private final Listener mListener;
    private final EmojiData mData;
    private final SharedPreferences mPrefs;
    private final String mLanguage;
    private final int mTextColor;
    private final int mSkinTone;
    private final TextView mQueryView;
    private final LinearLayout mResults;
    private final HorizontalScrollView mResultScroll;
    private final StringBuilder mQuery = new StringBuilder();

    EmojiSearchBar(Context context, Listener listener, Drawable background, int textColor,
            String language, int skinTone) {
        super(context);
        mListener = listener;
        mData = EmojiData.get(context);
        mPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        mLanguage = language;
        mTextColor = textColor;
        mSkinTone = skinTone;
        setOrientation(HORIZONTAL);
        if (background != null) setBackground(background);

        TextView back = new TextView(context);
        back.setText("←"); // ←
        back.setGravity(Gravity.CENTER);
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        back.setTextColor(textColor);
        back.setOnClickListener(v -> mListener.onEmojiSearchClose());
        addView(back, new LayoutParams(dp(44), LayoutParams.MATCH_PARENT));

        mQueryView = new TextView(context);
        mQueryView.setGravity(Gravity.CENTER_VERTICAL);
        mQueryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        mQueryView.setTextColor(textColor);
        mQueryView.setSingleLine(true);
        mQueryView.setEllipsize(TextUtils.TruncateAt.START);
        mQueryView.setMaxWidth(dp(160));
        mQueryView.setPadding(0, 0, dp(8), 0);
        addView(mQueryView, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));

        mResultScroll = new HorizontalScrollView(context);
        mResultScroll.setOverScrollMode(OVER_SCROLL_NEVER); // no glow animation (e-ink)
        mResultScroll.setHorizontalScrollBarEnabled(false);
        mResults = new LinearLayout(context);
        mResults.setOrientation(HORIZONTAL);
        mResultScroll.addView(mResults);
        addView(mResultScroll, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));

        update();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    /** Height of the strip, in pixels. */
    int preferredHeight() {
        return dp(48);
    }

    /** Adds typed text to the search. Only letters, digits and single spaces count. */
    void type(CharSequence text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                mQuery.append(Character.toLowerCase(c));
            } else if (c == ' ' && mQuery.length() > 0
                    && mQuery.charAt(mQuery.length() - 1) != ' ') {
                mQuery.append(' ');
            }
        }
        update();
    }

    void backspace() {
        if (mQuery.length() > 0) {
            mQuery.setLength(mQuery.length() - 1);
            update();
        }
    }

    /** Enter picks the best match. */
    void pickFirst() {
        if (mResults.getChildCount() > 0 && mResults.getChildAt(0).isClickable()) {
            mResults.getChildAt(0).performClick();
        }
    }

    private void update() {
        String q = mQuery.toString();
        mQueryView.setText("🔍 " + (q.isEmpty()
                ? AppLanguage.texts(getContext()).getString(R.string.emoji_search_hint)
                : q + "▏"));
        mQueryView.setAlpha(q.isEmpty() ? 0.7f : 1f);
        mResults.removeAllViews();
        List<EmojiData.Emoji> found = q.trim().isEmpty()
                ? mData.getRecents(mPrefs) : mData.search(getContext(), q, mLanguage);
        int shown = 0;
        for (final EmojiData.Emoji e : found) {
            if (shown++ >= MAX_RESULTS) break;
            TextView t = new TextView(getContext());
            t.setGravity(Gravity.CENTER);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(28));
            t.setTextColor(mTextColor);
            t.setIncludeFontPadding(false);
            t.setText(e.withTone(mSkinTone));
            t.setOnClickListener(v -> {
                mListener.onEmojiPicked(e.withTone(mSkinTone));
                mData.addRecent(mPrefs, e);
            });
            mResults.addView(t, new LayoutParams(dp(46), LayoutParams.MATCH_PARENT));
        }
        if (!q.trim().isEmpty() && found.isEmpty()) {
            TextView none = new TextView(getContext());
            none.setText(AppLanguage.texts(getContext()).getString(R.string.emoji_no_results));
            none.setGravity(Gravity.CENTER_VERTICAL);
            none.setTextColor(mTextColor);
            none.setAlpha(0.7f);
            mResults.addView(none, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        }
        mResultScroll.scrollTo(0, 0);
    }
}
