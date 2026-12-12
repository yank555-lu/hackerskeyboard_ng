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
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The emoji keyboard: shown instead of the keys while picking emoji.
 *
 * Normal mode: a search bar on top, a scrollable grid of the current category, and a row
 * with "ABC" (back to the keys), the category tabs and backspace.
 * Search mode: the search bar, one row of matching emoji and small letter keys for typing
 * the search words. Those letters go into the search, not into the app.
 *
 * Everything is plain views without animations, so it also works well on e-ink screens.
 */
@SuppressLint("ViewConstructor")
final class EmojiPanel extends LinearLayout {
    /** What the panel needs from the keyboard. */
    interface Listener {
        void onEmojiPicked(String emoji);
        void onEmojiBackspace();
        void onEmojiClose();
    }

    // Tab icons: Recent, then the categories of emoji.txt in order.
    private static final String[] TAB_ICONS = {
            "🕘", // 🕘 recent
            "😀", // 😀 smileys
            "👋", // 👋 people
            "🐻", // 🐻 animals & nature
            "🍔", // 🍔 food
            "🚗", // 🚗 travel
            "⚽",       // ⚽ activities
            "💡", // 💡 objects
            "🔣", // 🔣 symbols
            "🏳️", // 🏳️ flags
    };
    private static final int TAB_RECENT = 0;

    // Letter rows for the search keys, matching the keyboard language where it matters.
    private static final String[] ROWS_QWERTY = { "qwertyuiop", "asdfghjkl", "zxcvbnm" };
    private static final String[] ROWS_QWERTZ = { "qwertzuiop", "asdfghjkl", "yxcvbnm" };
    private static final String[] ROWS_AZERTY = { "azertyuiop", "qsdfghjklm", "wxcvbn" };

    private final Listener mListener;
    private final EmojiData mData;
    private final SharedPreferences mPrefs;
    private final String mLanguage;
    private final int mTextColor;
    private final int mSkinTone;
    private final int mEmojiSizePx;

    private final TextView mSearchBar;
    private final LinearLayout mContent;
    private final LinearLayout mTabRow;
    private final List<TextView> mTabs = new ArrayList<>();
    private final GridView mGrid;
    private final EmojiAdapter mGridAdapter = new EmojiAdapter();

    private int mCurrentTab;
    private boolean mSearching;
    private final StringBuilder mQuery = new StringBuilder();
    private LinearLayout mResultRow;
    private HorizontalScrollView mResultScroll;

    EmojiPanel(Context context, Listener listener, int height, Drawable background,
            int textColor, String language, int skinTone) {
        super(context);
        mListener = listener;
        mData = EmojiData.get(context);
        mPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        mLanguage = language;
        mTextColor = textColor;
        mSkinTone = skinTone;
        mEmojiSizePx = dp(30);

        setOrientation(VERTICAL);
        setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
        if (background != null) setBackground(background);

        // Search bar
        mSearchBar = new TextView(context);
        mSearchBar.setGravity(Gravity.CENTER_VERTICAL);
        mSearchBar.setPadding(dp(12), 0, dp(12), 0);
        mSearchBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        mSearchBar.setTextColor(textColor);
        mSearchBar.setSingleLine(true);
        mSearchBar.setOnClickListener(v -> { if (!mSearching) startSearch(); });
        addView(mSearchBar, new LayoutParams(LayoutParams.MATCH_PARENT, dp(40)));

        // Content: grid (normal) or results + letter keys (search)
        mContent = new LinearLayout(context);
        mContent.setOrientation(VERTICAL);
        addView(mContent, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        mGrid = new GridView(context);
        mGrid.setColumnWidth(dp(46));
        mGrid.setNumColumns(GridView.AUTO_FIT);
        mGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        mGrid.setVerticalSpacing(dp(2));
        mGrid.setOverScrollMode(OVER_SCROLL_NEVER); // no glow animation (e-ink)
        mGrid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        mGrid.setAdapter(mGridAdapter);
        mGrid.setOnItemClickListener((parent, view, position, id) ->
                pick(mGridAdapter.getItem(position)));

        // Bottom row: ABC, tabs, backspace
        mTabRow = new LinearLayout(context);
        mTabRow.setOrientation(HORIZONTAL);
        mTabRow.addView(textButton("ABC", 15, v -> mListener.onEmojiClose()),
                new LayoutParams(0, LayoutParams.MATCH_PARENT, 1.4f));
        for (int i = 0; i < TAB_ICONS.length; i++) {
            final int tab = i;
            TextView t = textButton(TAB_ICONS[i], 20, v -> selectTab(tab));
            mTabs.add(t);
            mTabRow.addView(t, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        }
        mTabRow.addView(backspaceButton(), new LayoutParams(0, LayoutParams.MATCH_PARENT, 1.4f));
        addView(mTabRow, new LayoutParams(LayoutParams.MATCH_PARENT, dp(44)));

        // Start on Recent if there are any, else on Smileys.
        showGrid();
        selectTab(mData.getRecents(mPrefs).isEmpty() ? 1 : TAB_RECENT);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    private int dimColor() {
        return (mTextColor & 0x00FFFFFF) | 0x33000000; // text color at 20%, for highlights
    }

    private TextView textButton(String label, int sizeSp, OnClickListener click) {
        TextView t = new TextView(getContext());
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(mTextColor);
        t.setSingleLine(true);
        t.setOnClickListener(click);
        return t;
    }

    /** Backspace that repeats while held, like the normal keyboard. */
    @SuppressLint("ClickableViewAccessibility")
    private TextView backspaceButton() {
        final TextView t = textButton("⌫", 20, null); // ⌫
        final Handler handler = new Handler(Looper.getMainLooper());
        final Runnable repeat = new Runnable() {
            @Override
            public void run() {
                backspace();
                handler.postDelayed(this, 60);
            }
        };
        t.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    backspace();
                    handler.postDelayed(repeat, 400);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(repeat);
                    return true;
                default:
                    return true;
            }
        });
        return t;
    }

    private void backspace() {
        if (mSearching) {
            if (mQuery.length() > 0) {
                mQuery.setLength(mQuery.length() - 1);
                updateSearch();
            }
        } else {
            mListener.onEmojiBackspace();
        }
    }

    private void pick(EmojiData.Emoji e) {
        if (e == null) return;
        mListener.onEmojiPicked(e.withTone(mSkinTone));
        mData.addRecent(mPrefs, e);
    }

    // ---- Normal mode ----

    private void showGrid() {
        mSearching = false;
        mQuery.setLength(0);
        mSearchBar.setText("🔍  " + getContext().getString(R.string.emoji_search_hint));
        mSearchBar.setAlpha(0.7f);
        mContent.removeAllViews();
        mContent.addView(mGrid, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        mTabRow.setVisibility(VISIBLE);
    }

    private void selectTab(int tab) {
        mCurrentTab = tab;
        for (int i = 0; i < mTabs.size(); i++) {
            mTabs.get(i).setBackgroundColor(i == tab ? dimColor() : Color.TRANSPARENT);
        }
        mGridAdapter.setEmoji(tab == TAB_RECENT ? mData.getRecents(mPrefs)
                : mData.getCategory(tab - 1));
        mGrid.setSelection(0);
    }

    // ---- Search mode ----

    private void startSearch() {
        mSearching = true;
        mQuery.setLength(0);
        mSearchBar.setAlpha(1f);
        mContent.removeAllViews();
        mTabRow.setVisibility(GONE);

        // One scrollable row of results
        mResultScroll = new HorizontalScrollView(getContext());
        mResultScroll.setOverScrollMode(OVER_SCROLL_NEVER);
        mResultScroll.setHorizontalScrollBarEnabled(false);
        mResultRow = new LinearLayout(getContext());
        mResultRow.setOrientation(HORIZONTAL);
        mResultScroll.addView(mResultRow);
        mContent.addView(mResultScroll, new LayoutParams(LayoutParams.MATCH_PARENT, dp(48)));

        // Letter keys
        String lang = mLanguage;
        String[] rows = lang.equals("fr") ? ROWS_AZERTY
                : (lang.equals("de") || lang.equals("lb") || lang.equals("cs")
                        || lang.equals("sk") || lang.equals("hu") || lang.equals("sl")
                        || lang.equals("hr")) ? ROWS_QWERTZ : ROWS_QWERTY;
        for (String row : rows) {
            LinearLayout r = keyRow();
            for (char c : row.toCharArray()) {
                final String letter = String.valueOf(c);
                r.addView(key(letter, v -> type(letter)), new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
            }
            mContent.addView(r, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        }
        LinearLayout bottom = keyRow();
        bottom.addView(key("ABC", v -> mListener.onEmojiClose()), new LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f));
        bottom.addView(key("←", v -> showGrid()), new LayoutParams(0, LayoutParams.MATCH_PARENT, 1.5f)); // ← back to the grid
        bottom.addView(key(" ", v -> type(" ")), new LayoutParams(0, LayoutParams.MATCH_PARENT, 5f));
        bottom.addView(backspaceButton(), new LayoutParams(0, LayoutParams.MATCH_PARENT, 2f));
        mContent.addView(bottom, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        updateSearch();
    }

    private LinearLayout keyRow() {
        LinearLayout r = new LinearLayout(getContext());
        r.setOrientation(HORIZONTAL);
        return r;
    }

    private TextView key(String label, OnClickListener click) {
        TextView t = textButton(label, 18, click);
        t.setBackgroundColor(dimColor());
        LayoutParams lp = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
        t.setLayoutParams(lp);
        // A small gap around each key.
        android.graphics.drawable.InsetDrawable bg = new android.graphics.drawable.InsetDrawable(
                new android.graphics.drawable.ColorDrawable(dimColor()), dp(2));
        t.setBackground(bg);
        return t;
    }

    private void type(String s) {
        if (s.equals(" ") && (mQuery.length() == 0 || mQuery.charAt(mQuery.length() - 1) == ' ')) {
            return;
        }
        mQuery.append(s);
        updateSearch();
    }

    private void updateSearch() {
        String q = mQuery.toString();
        mSearchBar.setText("🔍  " + (q.isEmpty()
                ? getContext().getString(R.string.emoji_search_hint) : q + "▏"));
        mResultRow.removeAllViews();
        List<EmojiData.Emoji> results = q.trim().isEmpty()
                ? mData.getRecents(mPrefs) : mData.search(getContext(), q, mLanguage);
        int shown = 0;
        for (final EmojiData.Emoji e : results) {
            if (shown++ >= 60) break;
            TextView t = emojiView(e);
            t.setOnClickListener(v -> pick(e));
            mResultRow.addView(t, new LayoutParams(dp(46), LayoutParams.MATCH_PARENT));
        }
        if (!q.trim().isEmpty() && results.isEmpty()) {
            TextView none = textButton(getContext().getString(R.string.emoji_no_results), 14, null);
            none.setAlpha(0.7f);
            none.setPadding(dp(12), 0, dp(12), 0);
            mResultRow.addView(none, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        }
        mResultScroll.scrollTo(0, 0);
    }

    // ---- Emoji cells ----

    private TextView emojiView(EmojiData.Emoji e) {
        TextView t = new TextView(getContext());
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, mEmojiSizePx);
        t.setTextColor(mTextColor);
        t.setIncludeFontPadding(false);
        t.setText(e.withTone(mSkinTone));
        return t;
    }

    private final class EmojiAdapter extends BaseAdapter {
        private List<EmojiData.Emoji> mItems = new ArrayList<>();

        void setEmoji(List<EmojiData.Emoji> items) {
            mItems = items;
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return mItems.size();
        }

        @Override
        public EmojiData.Emoji getItem(int position) {
            return position < mItems.size() ? mItems.get(position) : null;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            EmojiData.Emoji e = mItems.get(position);
            TextView t;
            if (convertView instanceof TextView) {
                t = (TextView) convertView;
                t.setText(e.withTone(mSkinTone));
            } else {
                t = emojiView(e);
                t.setLayoutParams(new GridView.LayoutParams(
                        GridView.LayoutParams.MATCH_PARENT, dp(46)));
            }
            return t;
        }
    }
}
