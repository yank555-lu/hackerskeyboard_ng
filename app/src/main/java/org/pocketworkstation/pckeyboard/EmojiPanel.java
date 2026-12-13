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
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The emoji keyboard: shown instead of the keys while picking emoji.
 *
 * A search bar on top, a scrollable grid of the current category, and a row with "ABC"
 * (back to the keys), the category tabs and backspace. Tapping the search bar switches to
 * the normal keys with an {@link EmojiSearchBar} above them.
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
        void onEmojiSearch();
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
    /** Height of one emoji cell in the grid. */
    private static final int CELL_HEIGHT_DP = 46;

    private final Listener mListener;
    private final EmojiData mData;
    private final SharedPreferences mPrefs;
    private final int mTextColor;
    private final int mSkinTone;
    private final int mEmojiSizePx;

    private final TextView mSearchBar;
    private final LinearLayout mContent;
    private final LinearLayout mTabRow;
    private final List<TextView> mTabs = new ArrayList<>();
    private final GridView mGrid;
    private final EmojiAdapter mGridAdapter = new EmojiAdapter();

    private final int mHeight;
    private int mCurrentTab;
    private android.widget.PopupWindow mRemovePopup;

    EmojiPanel(Context context, Listener listener, int height, Drawable background,
            int textColor, int skinTone) {
        super(context);
        mListener = listener;
        mData = EmojiData.get(context);
        mPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        mTextColor = textColor;
        mSkinTone = skinTone;
        mEmojiSizePx = dp(30);
        mHeight = height;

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
        mSearchBar.setOnClickListener(v -> mListener.onEmojiSearch());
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
        // Long press on a recent emoji offers to remove it (e.g. one picked by mistake).
        mGrid.setOnItemLongClickListener((parent, view, position, id) -> {
            if (mCurrentTab != TAB_RECENT) return false;
            offerRemoveRecent(view, mGridAdapter.getItem(position));
            return true;
        });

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

    /**
     * Background for a highlighted item (selected tab, "Remove" button): a tint of the text
     * color, or in e-ink mode a thin black frame on white, since greys look muddy there.
     */
    private Drawable highlight() {
        if (LatinIME.sKeyboardSettings.einkMode) {
            android.graphics.drawable.GradientDrawable frame =
                    new android.graphics.drawable.GradientDrawable();
            frame.setColor(Color.WHITE);
            frame.setStroke(dp(2), Color.BLACK);
            frame.setCornerRadius(dp(3));
            return frame;
        }
        return new android.graphics.drawable.ColorDrawable(dimColor());
    }

    /**
     * Always exactly as tall as the keys it replaces (Android would otherwise let the panel
     * grow to fit all emoji); the grid scrolls inside.
     */
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec,
                MeasureSpec.makeMeasureSpec(mHeight, MeasureSpec.EXACTLY));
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
        mListener.onEmojiBackspace();
    }

    private void pick(EmojiData.Emoji e) {
        if (e == null) return;
        mListener.onEmojiPicked(e.withTone(mSkinTone));
        mData.addRecent(mPrefs, e);
    }

    // ---- Normal mode ----

    private void showGrid() {
        mSearchBar.setText("🔍  " + getContext().getString(R.string.emoji_search_hint));
        mSearchBar.setAlpha(0.7f);
        mContent.removeAllViews();
        mContent.addView(mGrid, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        mTabRow.setVisibility(VISIBLE);
    }

    private void selectTab(int tab) {
        mCurrentTab = tab;
        for (int i = 0; i < mTabs.size(); i++) {
            if (i == tab) {
                mTabs.get(i).setBackground(highlight());
            } else {
                mTabs.get(i).setBackgroundColor(Color.TRANSPARENT);
            }
        }
        mGridAdapter.setEmoji(tab == TAB_RECENT ? mData.getRecents(mPrefs)
                : mData.getCategory(tab - 1));
        // Start the new category at the top: setting the adapter again resets the scroll
        // position (setSelection alone is ignored while the grid is still laid out).
        mGrid.setAdapter(mGridAdapter);
        if (tab == TAB_RECENT) fitRecentsToPage(3);
    }

    /**
     * The Recent tab shows exactly one page, in whole rows: as many recents as there are
     * cells that fit in the grid (columns x rows). Needs the grid's size, so it runs after
     * layout; tries again a few times if the grid isn't laid out yet.
     */
    private void fitRecentsToPage(final int triesLeft) {
        mGrid.post(() -> {
            if (mCurrentTab != TAB_RECENT) return;
            int columns = mGrid.getNumColumns();
            int height = mGrid.getHeight() - mGrid.getPaddingTop() - mGrid.getPaddingBottom();
            if (columns <= 0 || height <= 0) {
                if (triesLeft > 0) fitRecentsToPage(triesLeft - 1);
                return;
            }
            int spacing = mGrid.getVerticalSpacing();
            int rows = Math.max(1, (height + spacing) / (dp(CELL_HEIGHT_DP) + spacing));
            List<EmojiData.Emoji> recents = mData.getRecents(mPrefs);
            int page = columns * rows;
            if (recents.size() > page) {
                mGridAdapter.setEmoji(new ArrayList<>(recents.subList(0, page)));
            }
        });
    }

    /** A small "Remove" button over the long-pressed recent emoji. */
    private void offerRemoveRecent(View anchor, final EmojiData.Emoji e) {
        if (e == null) return;
        if (mRemovePopup != null) mRemovePopup.dismiss();
        TextView remove = textButton(getContext().getString(R.string.emoji_remove_recent), 15, null);
        remove.setPadding(dp(16), dp(8), dp(16), dp(8));
        Drawable bg = getBackground() == null ? null
                : getBackground().getConstantState().newDrawable(getResources());
        android.graphics.drawable.LayerDrawable frame = new android.graphics.drawable.LayerDrawable(
                bg == null ? new Drawable[] { highlight() }
                        : new Drawable[] { bg, highlight() });
        remove.setBackground(frame);
        final android.widget.PopupWindow popup = new android.widget.PopupWindow(remove,
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false);
        popup.setAnimationStyle(0); // no animation (e-ink)
        popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        remove.setOnClickListener(v -> {
            popup.dismiss();
            mData.removeRecent(mPrefs, e);
            selectTab(TAB_RECENT);
        });
        mRemovePopup = popup;
        popup.showAsDropDown(anchor, 0, -anchor.getHeight() * 2);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (mRemovePopup != null) mRemovePopup.dismiss();
        super.onDetachedFromWindow();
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
                        GridView.LayoutParams.MATCH_PARENT, dp(CELL_HEIGHT_DP)));
            }
            return t;
        }
    }
}
