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

import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.ViewConfiguration;
import android.view.inputmethod.EditorInfo;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LatinKeyboard extends Keyboard {

    private static final int SPACE_LED_LENGTH_PERCENT = 80;

    private Drawable mOldShiftIcon;
    private final Drawable mSpaceIcon;
    private Key mShiftKey;
    private Key mEnterKey;
    private Key mF1Key;
    private boolean mIsLettersFullOrCompact;
    private final Drawable mHintIcon;
    private Key mSpaceKey;
    private Key m123Key;
    private final int[] mSpaceKeyIndexArray;
    private int mSpaceDragStartX;
    private int mSpaceDragLastDiff;
    private Locale mLocale;
    private LanguageSwitcher mLanguageSwitcher;
    private final Resources mRes;
    private final Context mContext;
    private int mMode;
    // Whether this keyboard has voice icon on it
    private boolean mHasVoiceButton;
    // Whether voice icon is enabled at all
    private boolean mVoiceEnabled;
    private final boolean mIsAlphaKeyboard;
    private final boolean mIsAlphaFullKeyboard;
    private final boolean mIsFnFullKeyboard;
    private CharSequence m123Label;
    private boolean mCurrentlyInSpace;
    private SlidingLocaleDrawable mSlidingLocaleIcon;
    private int[] mPrefLetterFrequencies;
    private int mPrefLetter;
    private int mPrefLetterX;
    private int mPrefLetterY;
    private int mPrefDistance;

    private static final float SPACEBAR_DRAG_THRESHOLD = 0.51f;
    private static final float OVERLAP_PERCENTAGE_LOW_PROB = 0.70f;
    private static final float OVERLAP_PERCENTAGE_HIGH_PROB = 0.85f;
    // Minimum width of space key preview (proportional to keyboard width)
    private static final float SPACEBAR_POPUP_MIN_RATIO = 0.4f;
    // Minimum width of space key preview (proportional to screen height)
    private static final float SPACEBAR_POPUP_MAX_RATIO = 0.4f;
    // Height in space key the language name will be drawn. (proportional to space key height)
    private static final float SPACEBAR_LANGUAGE_BASELINE = 0.6f;
    // If the full language name needs to be smaller than this value to be drawn on space key,
    // its short language name will be used instead.
    private static final float MINIMUM_SCALE_OF_LANGUAGE_NAME = 0.8f;

    private static int sSpacebarVerticalCorrection;

    public LatinKeyboard(Context context, int xmlLayoutResId, int mode, float kbHeightPercent) {
        super(context, 0, xmlLayoutResId, mode, kbHeightPercent);
        final Resources res = context.getResources();
        mContext = context;
        mMode = mode;
        mRes = res;
        mSpaceIcon = icon(R.drawable.sym_keyboard_space);
        mHintIcon = icon(R.drawable.hint_popup);
        sSpacebarVerticalCorrection = res.getDimensionPixelOffset(
                R.dimen.spacebar_vertical_correction);
        mIsAlphaKeyboard = xmlLayoutResId == R.xml.kbd_qwerty;
        mIsAlphaFullKeyboard = xmlLayoutResId == R.xml.kbd_full;
        mIsFnFullKeyboard = xmlLayoutResId == R.xml.kbd_full_fn || xmlLayoutResId == R.xml.kbd_compact_fn;
        mIsLettersFullOrCompact = mIsAlphaFullKeyboard || xmlLayoutResId == R.xml.kbd_compact;
        // Fn key label: ABC on the Fn layer (a tap goes back to the letters); otherwise
        // the corner hint names what a long press opens: Fn shows 123, and with
        // "Fn key opens: Number pad" the key reads 123 with an Fn hint.
        for (Key key : getKeys()) {
            if (key.codes == null || key.codes.length == 0) continue;
            if (key.codes[0] == LatinKeyboardView.KEYCODE_OPTIONS && key != mF1Key) {
                // The settings key of the 4-row layouts: show what a tap opens (settings or
                // emoji, setting "Settings key opens"), with the long-press hint.
                showSettingsKeyIcon(key);
                continue;
            }
            if (key.codes[0] != LatinKeyboardView.KEYCODE_FN) continue;
            if (mIsFnFullKeyboard) {
                key.label = "ABC";
            } else if (LatinIME.sKeyboardSettings.fnKeyOpensNumpad) {
                key.label = "123";
                key.fixedHint = "Fn"; // Fn is a long press
            } else {
                key.fixedHint = "123"; // the number pad is a long press
            }
        }
        // The index of space key is available only after Keyboard constructor has finished.
        mSpaceKeyIndexArray = new int[] { indexOf(LatinIME.ASCII_SPACE) };
    }

    // Loaded when a key needs them: most keyboards show only a few of these icons, and the
    // system keeps the loaded pictures, so asking again is cheap.
    private Drawable icon(int id) {
        return mRes.getDrawable(id, null);
    }

    /** A picture for the preview popup, which shows it at its own size. */
    private Drawable previewIcon(int id) {
        final Drawable icon = icon(id);
        setDefaultBounds(icon);
        return icon;
    }

    @Override
    protected Key createKeyFromXml(Resources res, Row parent, int x, int y,
            XmlResourceParser parser) {
        Key key = new LatinKey(res, parent, x, y, parser);
        if (key.popupResId == R.xml.popup_smileys) {
            // The old ":-)" key with text smileys becomes a key for the emoji panel.
            key.codes = new int[] { LatinKeyboardView.KEYCODE_EMOJI };
            key.text = null;
            key.label = null;
            key.popupResId = 0;
            key.popupCharacters = null;
            key.icon = res.getDrawable(R.drawable.sym_keyboard_emoji, null);
            key.iconPreview = null;
            return key;
        }
        if (key.codes == null) return key;
        switch (key.codes[0]) {
        case LatinIME.ASCII_ENTER:
            mEnterKey = key;
            break;
        case LatinKeyboardView.KEYCODE_F1:
            mF1Key = key;
            break;
        case LatinIME.ASCII_SPACE:
            mSpaceKey = key;
            break;
        case KEYCODE_MODE_CHANGE:
            m123Key = key;
            m123Label = key.label;
            break;
        }

        return key;
    }

    void setImeOptions(int mode, int options) {
        mMode = mode;
        if (mEnterKey == null) return;
        // Reset some of the rarely used attributes.
        mEnterKey.popupCharacters = null;
        mEnterKey.popupResId = 0;
        mEnterKey.text = null;
        switch (options & (EditorInfo.IME_MASK_ACTION | EditorInfo.IME_FLAG_NO_ENTER_ACTION)) {
            case EditorInfo.IME_ACTION_GO:
                setEnterLabel(R.string.label_go_key);
                break;
            case EditorInfo.IME_ACTION_NEXT:
                setEnterLabel(R.string.label_next_key);
                break;
            case EditorInfo.IME_ACTION_DONE:
                setEnterLabel(R.string.label_done_key);
                break;
            case EditorInfo.IME_ACTION_SEND:
                setEnterLabel(R.string.label_send_key);
                break;
            case EditorInfo.IME_ACTION_SEARCH:
                setEnterIcon(R.drawable.sym_keyboard_search,
                        R.drawable.sym_keyboard_feedback_search);
                break;
            default:
                // Keep Return key in IM mode, we have a dedicated smiley key.
                setEnterIcon(R.drawable.sym_keyboard_return,
                        R.drawable.sym_keyboard_feedback_return);
                break;
        }
    }

    private void setEnterLabel(int labelId) {
        mEnterKey.label = AppLanguage.texts(mContext).getString(labelId);
        mEnterKey.icon = null;
        mEnterKey.iconPreview = null;
    }

    private void setEnterIcon(int iconId, int previewId) {
        mEnterKey.label = null;
        mEnterKey.icon = icon(iconId);
        mEnterKey.iconPreview = previewIcon(previewId);
    }

    void enableShiftLock() {
        int index = getShiftKeyIndex();
        if (index >= 0) {
            mShiftKey = getKeys().get(index);
            mOldShiftIcon = mShiftKey.icon;
        }
    }

    @Override
    public boolean setShiftState(int shiftState) {
        if (mShiftKey != null) {
            // Tri-state LED tracks "on" and "lock" states, icon shows Caps state.
            mShiftKey.on = shiftState == SHIFT_ON || shiftState == SHIFT_LOCKED;
            mShiftKey.locked = shiftState == SHIFT_LOCKED || shiftState == SHIFT_CAPS_LOCKED;
            mShiftKey.icon = (shiftState == SHIFT_OFF || shiftState == SHIFT_ON || shiftState == SHIFT_LOCKED) ?
                    mOldShiftIcon : icon(R.drawable.sym_keyboard_shift_locked);
            return super.setShiftState(shiftState, false);
        } else {
            return super.setShiftState(shiftState, true);
        }
    }

    public void updateSymbolIcons(boolean isAutoCompletion) {
        updateDynamicKeys();
        updateSpaceBarForLocale(isAutoCompletion);
    }

    private void setDefaultBounds(Drawable drawable) {
        drawable.setBounds(0, 0, drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight());
    }

    /** The keys follow at the next updateSymbolIcons(). */
    public void setVoiceMode(boolean hasVoiceButton, boolean hasVoice) {
        mHasVoiceButton = hasVoiceButton;
        mVoiceEnabled = hasVoice;
    }

    private void updateDynamicKeys() {
        update123Key();
        updateF1Key();
    }

    private void update123Key() {
        // Update KEYCODE_MODE_CHANGE key only on alphabet mode, not on symbol mode.
        if (m123Key != null && mIsAlphaKeyboard) {
            if (mVoiceEnabled && !mHasVoiceButton) {
                m123Key.icon = icon(R.drawable.sym_keyboard_123_mic);
                m123Key.iconPreview = previewIcon(R.drawable.sym_keyboard_feedback_123_mic);
                m123Key.label = null;
            } else {
                m123Key.icon = null;
                m123Key.iconPreview = null;
                m123Key.label = m123Label;
            }
        }
    }

    /** Icon of what a long press on the settings key opens: the other of settings / emoji. */
    Drawable settingsKeyLongPressIcon() {
        return settingsKeyIcon(!LatinIME.sKeyboardSettings.settingsKeyOpensEmoji);
    }

    private Drawable settingsKeyIcon(boolean emoji) {
        return icon(emoji ? R.drawable.sym_keyboard_emoji : R.drawable.sym_keyboard_settings);
    }

    /** What a tap on the settings key opens (settings or emoji), with the long-press hint. */
    private void showSettingsKeyIcon(Key key) {
        final boolean emoji = LatinIME.sKeyboardSettings.settingsKeyOpensEmoji;
        key.icon = iconWithHint(key, settingsKeyIcon(emoji));
        key.iconPreview = emoji ? null
                : previewIcon(R.drawable.sym_keyboard_feedback_settings);
    }

    /** The Fn layer of the full or compact layout (its labels use the letters' text size). */
    boolean isFnLayer() {
        return mIsFnFullKeyboard;
    }

    /** The letters of the full or compact layout. */
    boolean isLettersFullOrCompact() {
        return mIsLettersFullOrCompact;
    }

    private void updateF1Key() {
        // Update KEYCODE_F1 key. Please note that some keyboard layouts have no F1 key.
        if (mF1Key == null)
            return;

        final boolean voice = mVoiceEnabled && mHasVoiceButton;
        if (mIsAlphaKeyboard && mMode == KeyboardSwitcher.MODE_URL) {
            setNonMicF1Key(mF1Key, "/", R.xml.popup_slash);
        } else if (mIsAlphaKeyboard && mMode == KeyboardSwitcher.MODE_EMAIL) {
            setNonMicF1Key(mF1Key, "@", R.xml.popup_at);
        } else if (voice || mIsFnFullKeyboard) {
            setMicF1Key(mF1Key);
        } else if (mIsAlphaFullKeyboard) {
            setSettingsF1Key(mF1Key);
        } else {
            setNonMicF1Key(mF1Key, ",", R.xml.popup_comma);
        }
    }

    private void setMicF1Key(Key key) {
        if (key.popupResId == 0) {
            key.popupResId = R.xml.popup_mic;
        } else {
            key.modifier = true;
            if (key.label != null) {
                key.popupCharacters = (key.popupCharacters == null) ?
                        key.label + key.shiftLabel.toString() :
                            key.label + key.shiftLabel.toString() + key.popupCharacters.toString();
            }
        }
        key.label = null;
        key.shiftLabel = null;
        key.codes = new int[] { LatinKeyboardView.KEYCODE_VOICE };
        key.icon = iconWithHint(key, icon(R.drawable.sym_keyboard_mic));
        key.iconPreview = previewIcon(R.drawable.sym_keyboard_feedback_mic);
    }

    private void setSettingsF1Key(Key key) {
        if (key.shiftLabel != null && key.label != null) {
            key.codes = new int[] { key.label.charAt(0) };
            return; // leave key otherwise unmodified
        }
        key.label = null;
        key.codes = new int[] { LatinKeyboardView.KEYCODE_OPTIONS };
        key.popupResId = R.xml.popup_mic;
        showSettingsKeyIcon(key);
    }

    private void setNonMicF1Key(Key key, String label, int popupResId) {
        if (key.shiftLabel != null) {
            key.codes = new int[] { key.label.charAt(0) };
            return; // leave key unmodified
        }
        key.label = label;
        key.codes = new int[] { label.charAt(0) };
        key.popupResId = popupResId;
        key.icon = mHintIcon;
        key.iconPreview = null;
    }

    public boolean isF1Key(Key key) {
        return key == mF1Key;
    }

    public static boolean hasPuncOrSmileysPopup(Key key) {
        return key.popupResId == R.xml.popup_punctuation || key.popupResId == R.xml.popup_smileys;
    }

    /**
     * @return a key which should be invalidated.
     */
    public Key onAutoCompletionStateChanged(boolean isAutoCompletion) {
        updateSpaceBarForLocale(isAutoCompletion);
        return mSpaceKey;
    }

    public boolean isLanguageSwitchEnabled() {
        return mLocale != null;
    }

    private void updateSpaceBarForLocale(boolean isAutoCompletion) {
        if (mSpaceKey == null) return;
        // Drawn here to show the language, or the light for the auto-completed word.
        mSpaceKey.icon = mLocale != null || isAutoCompletion
                ? new BitmapDrawable(mRes, drawSpaceBar(isAutoCompletion))
                : icon(R.drawable.sym_keyboard_space);
    }

    // Compute width of text with specified text size using paint.
    private static int getTextWidth(Paint paint, String text, float textSize, Rect bounds) {
        paint.setTextSize(textSize);
        paint.getTextBounds(text, 0, text.length(), bounds);
        return bounds.width();
    }

    /** The icon in the middle of the key, with the hint mark (a long press does more). */
    private Drawable iconWithHint(Key key, Drawable mainIcon) {
        final int width = key.width;
        final int height = key.height;
        final Drawable hintIcon = mHintIcon;
        Rect hintIconPadding = new Rect(0, 0, 0, 0);
        hintIcon.getPadding(hintIconPadding);
        final Bitmap buffer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(buffer);

        // Draw main icon at the center of the key visual
        // Assuming the hintIcon shares the same padding with the key's background drawable
        final int drawableX = (width + hintIconPadding.left - hintIconPadding.right
                - mainIcon.getIntrinsicWidth()) / 2;
        final int drawableY = (height + hintIconPadding.top - hintIconPadding.bottom
                - mainIcon.getIntrinsicHeight()) / 2;
        setDefaultBounds(mainIcon);
        canvas.translate(drawableX, drawableY);
        mainIcon.draw(canvas);
        canvas.translate(-drawableX, -drawableY);

        // Draw hint icon fully in the key
        hintIcon.setBounds(0, 0, width, height);
        hintIcon.draw(canvas);
        return new BitmapDrawable(mRes, buffer);
    }

    // Layout local language name and left and right arrow on space bar.
    private static String layoutSpaceBar(Paint paint, Locale locale, Drawable lArrow,
            Drawable rArrow, int width, int height, float origTextSize) {
        final float arrowWidth = lArrow.getIntrinsicWidth();
        final float arrowHeight = lArrow.getIntrinsicHeight();
        final float maxTextWidth = width - (arrowWidth + arrowWidth);
        final Rect bounds = new Rect();

        // Estimate appropriate language name text size to fit in maxTextWidth.
        String language = LanguageSwitcher.toTitleCase(locale.getDisplayLanguage(locale));
        int textWidth = getTextWidth(paint, language, origTextSize, bounds);
        // Assuming text width and text size are proportional to each other.
        float textSize = origTextSize * Math.min(maxTextWidth / textWidth, 1.0f);

        textWidth = getTextWidth(paint, language, textSize, bounds);
        // If text size goes too small or text does not fit, use short name
        final boolean useShortName = textSize / origTextSize < MINIMUM_SCALE_OF_LANGUAGE_NAME
                || textWidth > maxTextWidth;
        if (useShortName) {
            language = LanguageSwitcher.toTitleCase(locale.getLanguage());
            textWidth = getTextWidth(paint, language, origTextSize, bounds);
            textSize = origTextSize * Math.min(maxTextWidth / textWidth, 1.0f);
        }
        paint.setTextSize(textSize);

        // Place left and right arrow just before and after language text.
        final float baseline = height * SPACEBAR_LANGUAGE_BASELINE;
        final int top = (int)(baseline - arrowHeight);
        final float remains = (width - textWidth) / 2;
        lArrow.setBounds((int)(remains - arrowWidth), top, (int)remains, (int)baseline);
        rArrow.setBounds((int)(remains + textWidth), top, (int)(remains + textWidth + arrowWidth),
                (int)baseline);

        return language;
    }

    private Bitmap drawSpaceBar(boolean isAutoCompletion) {
        final int width = mSpaceKey.width;
        final int height = mSpaceIcon.getIntrinsicHeight();
        final Bitmap buffer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(buffer);

        // If application locales are explicitly selected.
        if (mLocale != null) {
            final Paint paint = new Paint();
            paint.setAntiAlias(true);
            paint.setTextAlign(Align.CENTER);

            final Drawable leftArrow = icon(R.drawable.sym_keyboard_language_arrows_left);
            final Drawable rightArrow = icon(R.drawable.sym_keyboard_language_arrows_right);
            Locale locale = mLanguageSwitcher.getInputLocale();
            final String language = layoutSpaceBar(paint, locale,
                    leftArrow, rightArrow, width, height,
                    getTextSizeFromTheme(android.R.style.TextAppearance_Small, 14));

            // Draw language text with shadow
            final int shadowColor = mRes.getColor(R.color.latinkeyboard_bar_language_shadow_white, null);
            final float baseline = height * SPACEBAR_LANGUAGE_BASELINE;
            final float descent = paint.descent();
            paint.setColor(shadowColor);
            canvas.drawText(language, width / 2, baseline - descent - 1, paint);
            paint.setColor(mRes.getColor(R.color.latinkeyboard_dim_color_white, null));

            canvas.drawText(language, width / 2, baseline - descent, paint);

            // Put arrows that are already layed out on either side of the text
            if (mLanguageSwitcher.getLocaleCount() > 1) {
                leftArrow.draw(canvas);
                rightArrow.draw(canvas);
            }
        }

        // Draw the spacebar icon at the bottom
        if (isAutoCompletion) {
            final int iconWidth = width * SPACE_LED_LENGTH_PERCENT / 100;
            final Drawable light = icon(R.drawable.sym_keyboard_space_led);
            final int iconHeight = light.getIntrinsicHeight();
            int x = (width - iconWidth) / 2;
            int y = height - iconHeight;
            light.setBounds(x, y, x + iconWidth, y + iconHeight);
            light.draw(canvas);
        } else {
            final int iconWidth = mSpaceIcon.getIntrinsicWidth();
            final int iconHeight = mSpaceIcon.getIntrinsicHeight();
            int x = (width - iconWidth) / 2;
            int y = height - iconHeight;
            mSpaceIcon.setBounds(x, y, x + iconWidth, y + iconHeight);
            mSpaceIcon.draw(canvas);
        }
        return buffer;
    }

    private int getSpacePreviewWidth() {
        return Math.min(
                Math.max(mSpaceKey.width, (int) (getMinWidth() * SPACEBAR_POPUP_MIN_RATIO)),
                (int) (getScreenHeight() * SPACEBAR_POPUP_MAX_RATIO));
    }

    /** Shows the language popup on the space bar, moved sideways by the finger. */
    private void updateLocaleDrag(int diff) {
        if (mSlidingLocaleIcon == null) {
            final Drawable space = previewIcon(R.drawable.sym_keyboard_feedback_space);
            final int width = getSpacePreviewWidth();
            final int height = space.getIntrinsicHeight();
            mSlidingLocaleIcon = new SlidingLocaleDrawable(space, width, height);
            mSlidingLocaleIcon.setBounds(0, 0, width, height);
        }
        mSlidingLocaleIcon.setDiff(diff);
        mSpaceKey.iconPreview = mSlidingLocaleIcon;
    }

    /** Back to the plain space bar in the popup. */
    private void endLocaleDrag() {
        if (mSlidingLocaleIcon != null) mSlidingLocaleIcon.setDiff(Integer.MAX_VALUE);
        if (mSpaceKey != null && mSpaceKey.iconPreview == mSlidingLocaleIcon) {
            mSpaceKey.iconPreview = previewIcon(R.drawable.sym_keyboard_feedback_space);
        }
    }

    public int getLanguageChangeDirection() {
        if (mSpaceKey == null || mLanguageSwitcher.getLocaleCount() < 2
                || Math.abs(mSpaceDragLastDiff) < getSpacePreviewWidth() * SPACEBAR_DRAG_THRESHOLD) {
            return 0; // No change
        }
        return mSpaceDragLastDiff > 0 ? 1 : -1;
    }

    public void setLanguageSwitcher(LanguageSwitcher switcher, boolean isAutoCompletion) {
        mLanguageSwitcher = switcher;
        Locale locale = mLanguageSwitcher.getLocaleCount() > 0
                ? mLanguageSwitcher.getInputLocale()
                : null;
        // If the language count is 1, don't show it.
        if (locale != null
                && mLanguageSwitcher.getLocaleCount() == 1) {
            locale = null;
        }
        mLocale = locale;
        updateSymbolIcons(isAutoCompletion);
    }

    void setPreferredLetters(int[] frequencies) {
        mPrefLetterFrequencies = frequencies;
        mPrefLetter = 0;
    }

    void keyReleased() {
        mCurrentlyInSpace = false;
        mSpaceDragLastDiff = 0;
        mPrefLetter = 0;
        mPrefLetterX = 0;
        mPrefLetterY = 0;
        mPrefDistance = Integer.MAX_VALUE;
        endLocaleDrag();
    }

    /**
     * Does the magic of locking the touch gesture into the spacebar when
     * switching input languages.
     */
    boolean isInside(LatinKey key, int x, int y) {
        final int code = key.codes[0];
        if (code == KEYCODE_SHIFT ||
                code == KEYCODE_DELETE) {
        	// Adjust target area for these keys
            y -= key.height / 10;
            if (code == KEYCODE_SHIFT) {
            	if (key.x == 0) {
            		x += key.width / 6;  // left shift
            	} else {
            		x -= key.width / 6;  // right shift
            	}
            }
            if (code == KEYCODE_DELETE) x -= key.width / 6;
        } else if (code == LatinIME.ASCII_SPACE) {
            y += LatinKeyboard.sSpacebarVerticalCorrection;
            if (mLanguageSwitcher.getLocaleCount() > 1) {
                if (mCurrentlyInSpace) {
                    int diff = x - mSpaceDragStartX;
                    if (Math.abs(diff - mSpaceDragLastDiff) > 0) {
                        updateLocaleDrag(diff);
                    }
                    mSpaceDragLastDiff = diff;
                    return true;
                } else {
                    boolean insideSpace = key.isInsideSuper(x, y);
                    if (insideSpace) {
                        mCurrentlyInSpace = true;
                        mSpaceDragStartX = x;
                        updateLocaleDrag(0);
                    }
                    return insideSpace;
                }
            }
        } else if (mPrefLetterFrequencies != null) {
            // New coordinate? Reset
            if (mPrefLetterX != x || mPrefLetterY != y) {
                mPrefLetter = 0;
                mPrefDistance = Integer.MAX_VALUE;
            }
            // Handle preferred next letter
            final int[] pref = mPrefLetterFrequencies;
            if (mPrefLetter > 0) {
                return mPrefLetter == code;
            } else {
                final boolean inside = key.isInsideSuper(x, y);
                int[] nearby = getNearestKeys(x, y);
                List<Key> nearbyKeys = getKeys();
                if (inside) {
                    // If it's a preferred letter
                    if (inPrefList(code, pref)) {
                        // Check if its frequency is much lower than a nearby key
                        mPrefLetter = code;
                        mPrefLetterX = x;
                        mPrefLetterY = y;
                        for (int i = 0; i < nearby.length; i++) {
                            Key k = nearbyKeys.get(nearby[i]);
                            if (k != key && inPrefList(k.codes[0], pref)) {
                                final int dist = distanceFrom(k, x, y);
                                if (dist < (int) (k.width * OVERLAP_PERCENTAGE_LOW_PROB) &&
                                        (pref[k.codes[0]] > pref[mPrefLetter] * 3))  {
                                    mPrefLetter = k.codes[0];
                                    mPrefDistance = dist;
                                    break;
                                }
                            }
                        }

                        return mPrefLetter == code;
                    }
                }

                // Get the surrounding keys and intersect with the preferred list
                // For all in the intersection
                //   if distance from touch point is within a reasonable distance
                //       make this the pref letter
                // If no pref letter
                // else return thiskey == prefletter;

                for (int i = 0; i < nearby.length; i++) {
                    Key k = nearbyKeys.get(nearby[i]);
                    if (inPrefList(k.codes[0], pref)) {
                        final int dist = distanceFrom(k, x, y);
                        if (dist < (int) (k.width * OVERLAP_PERCENTAGE_HIGH_PROB)
                                && dist < mPrefDistance)  {
                            mPrefLetter = k.codes[0];
                            mPrefLetterX = x;
                            mPrefLetterY = y;
                            mPrefDistance = dist;
                        }
                    }
                }
                // Didn't find any
                if (mPrefLetter == 0) {
                    return inside;
                } else {
                    return mPrefLetter == code;
                }
            }
        }

        // Lock into the spacebar
        if (mCurrentlyInSpace) return false;

        return key.isInsideSuper(x, y);
    }

    private boolean inPrefList(int code, int[] pref) {
        if (code < pref.length && code >= 0) return pref[code] > 0;
        return false;
    }

    private int distanceFrom(Key k, int x, int y) {
        if (y > k.y && y < k.y + k.height) {
            return Math.abs(k.x + k.width / 2 - x);
        } else {
            return Integer.MAX_VALUE;
        }
    }

    /**
     * What a letter could have been meant as: itself, without its accent, and the keys around
     * it. For words that weren't typed just now, so there is no touch point.
     */
    int[] codesNear(char letter) {
        final char lower = Character.toLowerCase(letter);
        final char base = Normalizer.normalize(String.valueOf(lower), Normalizer.Form.NFD).charAt(0);
        final List<Integer> codes = new ArrayList<>();
        codes.add((int) lower);
        if (base != lower) codes.add((int) base);
        for (Key key : getKeys()) {
            if (key.codes == null || key.codes.length == 0 || key.codes[0] != base) continue;
            for (Key other : getKeys()) {
                if (other.codes == null || other.codes.length == 0) continue;
                final int code = other.codes[0];
                if (code <= 0 || !Character.isLetter(code) || codes.contains(code)) continue;
                final double dx = (other.x + other.width / 2.0) - (key.x + key.width / 2.0);
                final double dy = other.y - key.y;
                if (Math.abs(dx) < 1.2 * key.width && Math.abs(dy) < 1.2 * key.height) {
                    codes.add(code);
                }
            }
            break;
        }
        final int[] result = new int[codes.size()];
        for (int i = 0; i < result.length; i++) result[i] = codes.get(i);
        return result;
    }

    @Override
    public int[] getNearestKeys(int x, int y) {
        if (mCurrentlyInSpace) {
            return mSpaceKeyIndexArray;
        } else {
            // Avoid dead pixels at edges of the keyboard
            return super.getNearestKeys(Math.max(0, Math.min(x, getMinWidth() - 1)),
                    Math.max(0, Math.min(y, getHeight() - 1)));
        }
    }

    private int indexOf(int code) {
        List<Key> keys = getKeys();
        int count = keys.size();
        for (int i = 0; i < count; i++) {
            if (keys.get(i).codes[0] == code) return i;
        }
        return -1;
    }

    private int getTextSizeFromTheme(int style, int defValue) {
        TypedArray array = mContext.getTheme().obtainStyledAttributes(
                style, new int[] { android.R.attr.textSize });
        int textSize = array.getDimensionPixelSize(0, defValue);
        array.recycle();
        return textSize;
    }

    // Drawable states of the functional keys (Ctrl, Esc...)
    private static final int[] KEY_STATE_FUNCTIONAL_NORMAL = {
            android.R.attr.state_single
    };
    private static final int[] KEY_STATE_FUNCTIONAL_PRESSED = {
            android.R.attr.state_single,
            android.R.attr.state_pressed
    };

    class LatinKey extends Key {

        public LatinKey(Resources res, Keyboard.Row parent, int x, int y,
                XmlResourceParser parser) {
            super(res, parent, x, y, parser);
        }

        // sticky is used for shift key.  If a key is not sticky and is modifier,
        // the key will be treated as functional.
        private boolean isFunctionalKey() {
            return !sticky && modifier;
        }

        /**
         * Overriding this method so that we can reduce the target area for certain keys.
         */
        @Override
        public boolean isInside(int x, int y) {
            return LatinKeyboard.this.isInside(this, x, y);
        }

        boolean isInsideSuper(int x, int y) {
            return super.isInside(x, y);
        }

        @Override
        public int[] getCurrentDrawableState() {
            if (isFunctionalKey()) {
                return pressed ? KEY_STATE_FUNCTIONAL_PRESSED : KEY_STATE_FUNCTIONAL_NORMAL;
            }
            return super.getCurrentDrawableState();
        }

        @Override
        public int squaredDistanceFrom(int x, int y) {
            // We should count vertical gap between rows to calculate the center of this Key.
            final int verticalGap = getVerticalGap();
            final int xDist = this.x + width / 2 - x;
            final int yDist = this.y + (height + verticalGap) / 2 - y;
            return xDist * xDist + yDist * yDist;
        }
    }

    /**
     * Animation to be displayed on the spacebar preview popup when switching
     * languages by swiping the spacebar. It draws the current, previous and
     * next languages and moves them by the delta of touch movement on the spacebar.
     */
    class SlidingLocaleDrawable extends Drawable {

        private final int mWidth;
        private final int mHeight;
        private final Drawable mBackground;
        private final TextPaint mTextPaint;
        private final int mMiddleX;
        private final Drawable mLeftDrawable;
        private final Drawable mRightDrawable;
        private final int mThreshold;
        private int mDiff;
        private boolean mHitThreshold;
        private String mCurrentLanguage;
        private String mNextLanguage;
        private String mPrevLanguage;

        public SlidingLocaleDrawable(Drawable background, int width, int height) {
            mBackground = background;
            mWidth = width;
            mHeight = height;
            mTextPaint = new TextPaint();
            mTextPaint.setTextSize(getTextSizeFromTheme(android.R.style.TextAppearance_Medium, 18));
            mTextPaint.setColor(mRes.getColor(R.color.latinkeyboard_transparent, null));
            mTextPaint.setTextAlign(Align.CENTER);
            mTextPaint.setAntiAlias(true);
            mMiddleX = (mWidth - mBackground.getIntrinsicWidth()) / 2;
            mLeftDrawable =
                    mRes.getDrawable(R.drawable.sym_keyboard_feedback_language_arrows_left, null);
            mRightDrawable =
                    mRes.getDrawable(R.drawable.sym_keyboard_feedback_language_arrows_right, null);
            mThreshold = ViewConfiguration.get(mContext).getScaledTouchSlop();
        }

        private void setDiff(int diff) {
            if (diff == Integer.MAX_VALUE) {
                mHitThreshold = false;
                mCurrentLanguage = null;
                return;
            }
            mDiff = diff;
            if (mDiff > mWidth) mDiff = mWidth;
            if (mDiff < -mWidth) mDiff = -mWidth;
            if (Math.abs(mDiff) > mThreshold) mHitThreshold = true;
            invalidateSelf();
        }

        private String getLanguageName(Locale locale) {
            return LanguageSwitcher.toTitleCase(locale.getDisplayLanguage(locale));
        }

        @Override
        public void draw(Canvas canvas) {
            canvas.save();
            if (mHitThreshold) {
                Paint paint = mTextPaint;
                final int width = mWidth;
                final int height = mHeight;
                final int diff = mDiff;
                final Drawable lArrow = mLeftDrawable;
                final Drawable rArrow = mRightDrawable;
                canvas.clipRect(0, 0, width, height);
                if (mCurrentLanguage == null) {
                    final LanguageSwitcher languageSwitcher = mLanguageSwitcher;
                    mCurrentLanguage = getLanguageName(languageSwitcher.getInputLocale());
                    mNextLanguage = getLanguageName(languageSwitcher.getNextInputLocale());
                    mPrevLanguage = getLanguageName(languageSwitcher.getPrevInputLocale());
                }
                // Draw language text with shadow
                final float baseline = mHeight * SPACEBAR_LANGUAGE_BASELINE - paint.descent();
                paint.setColor(mRes.getColor(R.color.latinkeyboard_feedback_language_text, null));
                canvas.drawText(mCurrentLanguage, width / 2 + diff, baseline, paint);
                canvas.drawText(mNextLanguage, diff - width / 2, baseline, paint);
                canvas.drawText(mPrevLanguage, diff + width + width / 2, baseline, paint);

                setDefaultBounds(lArrow);
                rArrow.setBounds(width - rArrow.getIntrinsicWidth(), 0, width,
                        rArrow.getIntrinsicHeight());
                lArrow.draw(canvas);
                rArrow.draw(canvas);
            }
            if (mBackground != null) {
                canvas.translate(mMiddleX, 0);
                mBackground.draw(canvas);
            }
            canvas.restore();
        }

        @Override
        @SuppressWarnings("deprecation") // still abstract in Drawable, so it must be implemented
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public void setAlpha(int alpha) {
            // Ignore
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            // Ignore
        }

        @Override
        public int getIntrinsicWidth() {
            return mWidth;
        }

        @Override
        public int getIntrinsicHeight() {
            return mHeight;
        }
    }
}
