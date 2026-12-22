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

import android.content.SharedPreferences;
import android.content.res.Resources;
import androidx.preference.PreferenceManager;
import android.util.Log;

import java.lang.ref.SoftReference;
import java.util.Arrays;
import java.util.HashMap;

public class KeyboardSwitcher implements
        SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String TAG = "PCKeyboardKbSw";

    public static final int MODE_NONE = 0;
    public static final int MODE_TEXT = 1;
    public static final int MODE_SYMBOLS = 2;
    public static final int MODE_PHONE = 3;
    public static final int MODE_URL = 4;
    public static final int MODE_EMAIL = 5;
    public static final int MODE_IM = 6;
    public static final int MODE_WEB = 7;

    // Main keyboard layouts without the settings key
    public static final int KEYBOARDMODE_NORMAL = R.id.mode_normal;
    public static final int KEYBOARDMODE_URL = R.id.mode_url;
    public static final int KEYBOARDMODE_EMAIL = R.id.mode_email;
    public static final int KEYBOARDMODE_IM = R.id.mode_im;
    public static final int KEYBOARDMODE_WEB = R.id.mode_webentry;
    // Main keyboard layouts with the settings key
    public static final int KEYBOARDMODE_NORMAL_WITH_SETTINGS_KEY = R.id.mode_normal_with_settings_key;
    public static final int KEYBOARDMODE_URL_WITH_SETTINGS_KEY = R.id.mode_url_with_settings_key;
    public static final int KEYBOARDMODE_EMAIL_WITH_SETTINGS_KEY = R.id.mode_email_with_settings_key;
    public static final int KEYBOARDMODE_IM_WITH_SETTINGS_KEY = R.id.mode_im_with_settings_key;
    public static final int KEYBOARDMODE_WEB_WITH_SETTINGS_KEY = R.id.mode_webentry_with_settings_key;

    // Symbols keyboard layout without the settings key
    public static final int KEYBOARDMODE_SYMBOLS = R.id.mode_symbols;
    // Symbols keyboard layout with the settings key
    public static final int KEYBOARDMODE_SYMBOLS_WITH_SETTINGS_KEY = R.id.mode_symbols_with_settings_key;

    public static final String DEFAULT_LAYOUT_ID = "0";
    public static final String PREF_KEYBOARD_LAYOUT = "pref_keyboard_layout";
    private static final int[] THEMES = new int[] {
        R.layout.input_ics,
        R.layout.input_gingerbread,
        R.layout.input_stone_bold,
        R.layout.input_trans_neon,
        R.layout.input_material_dark,
        R.layout.input_material_light,
        R.layout.input_ics_darker,
        R.layout.input_material_black,
        R.layout.input_plain_black,
    };

    // Tables which contains resource ids for each character theme color
    private static final int KBD_PHONE = R.xml.kbd_phone;
    private static final int KBD_PHONE_SYMBOLS = R.xml.kbd_phone_symbols;
    private static final int KBD_SYMBOLS = R.xml.kbd_symbols;
    private static final int KBD_SYMBOLS_SHIFT = R.xml.kbd_symbols_shift;
    private static final int KBD_QWERTY = R.xml.kbd_qwerty;
    private static final int KBD_FULL = R.xml.kbd_full;
    private static final int KBD_FULL_FN = R.xml.kbd_full_fn;
    private static final int KBD_COMPACT = R.xml.kbd_compact;
    private static final int KBD_COMPACT_FN = R.xml.kbd_compact_fn;

    private LatinKeyboardView mInputView;
    private LatinIME mInputMethodService;

    private KeyboardId mSymbolsId;
    private KeyboardId mSymbolsShiftedId;

    private KeyboardId mCurrentId;
    private final HashMap<KeyboardId, SoftReference<LatinKeyboard>> mKeyboards = new HashMap<KeyboardId, SoftReference<LatinKeyboard>>();

    private int mMode = MODE_NONE;
    /** One of the MODE_XXX values */
    private int mImeOptions;
    private boolean mIsSymbols;
    private int mFullMode;
    /**
     * mIsAutoCompletionActive indicates that auto completed word will be input
     * instead of what user actually typed.
     */
    private boolean mIsAutoCompletionActive;
    private boolean mHasVoice;
    private boolean mVoiceOnPrimary;
    private boolean mPreferSymbols;

    private static final int AUTO_MODE_SWITCH_STATE_ALPHA = 0;
    private static final int AUTO_MODE_SWITCH_STATE_SYMBOL_BEGIN = 1;
    private static final int AUTO_MODE_SWITCH_STATE_SYMBOL = 2;
    // The following states are used only on the distinct multi-touch panel
    // devices.
    private static final int AUTO_MODE_SWITCH_STATE_MOMENTARY = 3;
    private static final int AUTO_MODE_SWITCH_STATE_CHORDING = 4;
    private int mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_ALPHA;

    // Indicates whether or not we have the settings key
    private boolean mHasSettingsKey;
    private static final int SETTINGS_KEY_MODE_AUTO = R.string.settings_key_mode_auto;
    private static final int SETTINGS_KEY_MODE_ALWAYS_SHOW = R.string.settings_key_mode_always_show;
    // NOTE: No need to have SETTINGS_KEY_MODE_ALWAYS_HIDE here because it's not
    // being referred to
    // in the source code now.
    // Default is SETTINGS_KEY_MODE_AUTO.
    private static final int DEFAULT_SETTINGS_KEY_MODE = SETTINGS_KEY_MODE_AUTO;

    private int mLastDisplayWidth;
    private LanguageSwitcher mLanguageSwitcher;

    private int mLayoutId;

    private static final KeyboardSwitcher sInstance = new KeyboardSwitcher();

    public static KeyboardSwitcher getInstance() {
        return sInstance;
    }

    private KeyboardSwitcher() {
        // Intentional empty constructor for singleton.
    }

    public static void init(LatinIME ims) {
        sInstance.mInputMethodService = ims;

        final SharedPreferences prefs = PreferenceManager
                .getDefaultSharedPreferences(ims);
        sInstance.mLayoutId = Integer.valueOf(prefs.getString(
                PREF_KEYBOARD_LAYOUT, DEFAULT_LAYOUT_ID));

        sInstance.updateSettingsKeyState(prefs);
        prefs.registerOnSharedPreferenceChangeListener(sInstance);

        sInstance.mSymbolsId = sInstance.makeSymbolsId(false);
        sInstance.mSymbolsShiftedId = sInstance.makeSymbolsShiftedId(false);
    }

    /** The keyboard service stops: don't react to changed settings any more. */
    static void destroy(LatinIME ims) {
        PreferenceManager.getDefaultSharedPreferences(ims)
                .unregisterOnSharedPreferenceChangeListener(sInstance);
    }

    /**
     * Sets the input locale, when there are multiple locales for input. If no
     * locale switching is required, then the locale should be set to null.
     *
     * @param locale
     *            the current input locale, or null for default locale with no
     *            locale button.
     */
    public void setLanguageSwitcher(LanguageSwitcher languageSwitcher) {
        mLanguageSwitcher = languageSwitcher;
        languageSwitcher.getInputLocale(); // for side effect
    }

    private KeyboardId makeSymbolsId(boolean hasVoice) {
        if (mFullMode == 1) {
            return new KeyboardId(KBD_COMPACT_FN, KEYBOARDMODE_SYMBOLS, true, hasVoice);
        } else if (mFullMode == 2) {
            return new KeyboardId(KBD_FULL_FN, KEYBOARDMODE_SYMBOLS, true, hasVoice);
        }
        return symbolsId(KBD_SYMBOLS, hasVoice);
    }

    private KeyboardId makeSymbolsShiftedId(boolean hasVoice) {
        return mFullMode > 0 ? null : symbolsId(KBD_SYMBOLS_SHIFT, hasVoice);
    }

    /** A symbols page of the 4-row layouts. */
    private KeyboardId symbolsId(int xml, boolean hasVoice) {
        return new KeyboardId(xml, mHasSettingsKey ? KEYBOARDMODE_SYMBOLS_WITH_SETTINGS_KEY
                : KEYBOARDMODE_SYMBOLS, false, hasVoice);
    }

    public void makeKeyboards(boolean forceCreate) {
        mFullMode = LatinIME.sKeyboardSettings.keyboardMode;
        mSymbolsId = makeSymbolsId(mHasVoice && !mVoiceOnPrimary);
        mSymbolsShiftedId = makeSymbolsShiftedId(mHasVoice && !mVoiceOnPrimary);

        if (forceCreate)
            mKeyboards.clear();
        // Configuration change is coming after the keyboard gets recreated. So
        // don't rely on that.
        // If keyboards have already been made, check if we have a screen width
        // change and
        // create the keyboard layouts again at the correct orientation
        int displayWidth = mInputMethodService.getMaxWidth();
        if (displayWidth == mLastDisplayWidth)
            return;
        mLastDisplayWidth = displayWidth;
        if (!forceCreate)
            mKeyboards.clear();
    }

    /**
     * Represents the parameters necessary to construct a new LatinKeyboard,
     * which also serve as a unique identifier for each keyboard type.
     */
    private static class KeyboardId {
        // TODO: should have locale and portrait/landscape orientation?
        public final int mXml;
        public final int mKeyboardMode;
        /** A KEYBOARDMODE_XXX value */
        public final boolean mEnableShiftLock;
        public final boolean mHasVoice;
        public final float mKeyboardHeightPercent;
        public final boolean mUsingExtension;

        private final int mHashCode;

        public KeyboardId(int xml, int mode, boolean enableShiftLock,
                boolean hasVoice) {
            this.mXml = xml;
            this.mKeyboardMode = mode;
            this.mEnableShiftLock = enableShiftLock;
            this.mHasVoice = hasVoice;
            this.mKeyboardHeightPercent = LatinIME.sKeyboardSettings.keyboardHeightPercent;
            this.mUsingExtension = LatinIME.sKeyboardSettings.useExtension;

            this.mHashCode = Arrays.hashCode(new Object[] { xml, mode,
                    enableShiftLock, hasVoice });
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof KeyboardId && equals((KeyboardId) other);
        }

        private boolean equals(KeyboardId other) {
            return other != null
                    && other.mXml == this.mXml
                    && other.mKeyboardMode == this.mKeyboardMode
                    && other.mUsingExtension == this.mUsingExtension
                    && other.mEnableShiftLock == this.mEnableShiftLock
                    && other.mHasVoice == this.mHasVoice;
        }

        @Override
        public int hashCode() {
            return mHashCode;
        }
    }

    public void setVoiceMode(boolean enableVoice, boolean voiceOnPrimary) {
        if (enableVoice != mHasVoice || voiceOnPrimary != mVoiceOnPrimary) {
            mKeyboards.clear();
        }
        mHasVoice = enableVoice;
        mVoiceOnPrimary = voiceOnPrimary;
        setKeyboardMode(mMode, mImeOptions, mHasVoice, mIsSymbols);
    }

    private boolean hasVoiceButton(boolean isSymbols) {
        return mHasVoice && (isSymbols != mVoiceOnPrimary);
    }

    // Mode the field had before the user switched to the number pad by hand (Fn key);
    // -1 when the number pad wasn't opened by hand.
    private int mModeBeforeNumpad = -1;

    /**
     * Switches by hand between the number pad and the letters, in any field. Back from
     * the number pad goes to the field's own layout, or to the letters in a number field.
     */
    public void toggleNumberPad() {
        int mode;
        if (mMode == MODE_PHONE) {
            mode = mModeBeforeNumpad >= 0 && mModeBeforeNumpad != MODE_PHONE
                    ? mModeBeforeNumpad : MODE_TEXT;
            mModeBeforeNumpad = -1;
        } else {
            mModeBeforeNumpad = mMode;
            mode = MODE_PHONE;
        }
        mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_ALPHA;
        mPreferSymbols = false;
        setKeyboardMode(mode, mImeOptions, mHasVoice, false);
    }

    public void setKeyboardMode(int mode, int imeOptions, boolean enableVoice) {
        mModeBeforeNumpad = -1;
        mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_ALPHA;
        mPreferSymbols = mode == MODE_SYMBOLS;
        if (mode == MODE_SYMBOLS) {
            mode = MODE_TEXT;
        }
        try {
            setKeyboardMode(mode, imeOptions, enableVoice, mPreferSymbols);
        } catch (RuntimeException e) {
            Log.e(TAG, "Got exception: " + mode + "," + imeOptions + ","
                    + mPreferSymbols + " msg=" + e.getMessage());
        }
    }

    private void setKeyboardMode(int mode, int imeOptions, boolean enableVoice,
            boolean isSymbols) {
        if (mInputView == null)
            return;
        mMode = mode;
        mImeOptions = imeOptions;
        if (enableVoice != mHasVoice) {
            mKeyboards.clear();
            mHasVoice = enableVoice;
        }
        mIsSymbols = isSymbols;

        mInputView.setPreviewEnabled(mInputMethodService.getPopupOn());

        KeyboardId id = getKeyboardId(mode, isSymbols);
        LatinKeyboard keyboard = getKeyboard(id);

        if (mode == MODE_PHONE) {
            mInputView.setPhoneKeyboard(keyboard);
        }

        mCurrentId = id;
        mInputView.setKeyboard(keyboard);
        keyboard.setShiftState(Keyboard.SHIFT_OFF);
        keyboard.setImeOptions(mMode, imeOptions);
        keyboard.updateSymbolIcons(mIsAutoCompletionActive);
    }

    private LatinKeyboard getKeyboard(KeyboardId id) {
        SoftReference<LatinKeyboard> ref = mKeyboards.get(id);
        LatinKeyboard keyboard = (ref == null) ? null : ref.get();
        if (keyboard == null) {
            Resources orig = mInputMethodService.getResources();
            android.os.LocaleList saveLocales = LocaleUtils.switchResources(
                    orig, LatinIME.sKeyboardSettings.inputLocale, null);
            keyboard = new LatinKeyboard(mInputMethodService, id.mXml,
                    id.mKeyboardMode, id.mKeyboardHeightPercent);
            keyboard.setVoiceMode(hasVoiceButton(id.mXml == R.xml.kbd_symbols), mHasVoice);
            keyboard.setLanguageSwitcher(mLanguageSwitcher, mIsAutoCompletionActive);
            if (id.mEnableShiftLock) {
                keyboard.enableShiftLock();
            }
            mKeyboards.put(id, new SoftReference<LatinKeyboard>(keyboard));

            LocaleUtils.restoreResources(orig, saveLocales, null);
        }
        return keyboard;
    }

    private KeyboardId getKeyboardId(int mode, boolean isSymbols) {
        final boolean hasVoice = hasVoiceButton(isSymbols);
        if (mode == MODE_PHONE) {
            return new KeyboardId(isSymbols ? KBD_PHONE_SYMBOLS : KBD_PHONE, 0, false, hasVoice);
        }
        if (mFullMode > 0) {
            return new KeyboardId(mFullMode == 1 ? KBD_COMPACT : KBD_FULL,
                    KEYBOARDMODE_NORMAL, true, hasVoice);
        }
        if (isSymbols) return symbolsId(KBD_SYMBOLS, hasVoice);
        return new KeyboardId(KBD_QWERTY, lettersMode(mode), true, hasVoice);
    }

    /** The rows of the 4-row letters to use in this kind of field. */
    private int lettersMode(int mode) {
        switch (mode) {
        case MODE_URL:
            return mHasSettingsKey ? KEYBOARDMODE_URL_WITH_SETTINGS_KEY : KEYBOARDMODE_URL;
        case MODE_EMAIL:
            return mHasSettingsKey ? KEYBOARDMODE_EMAIL_WITH_SETTINGS_KEY : KEYBOARDMODE_EMAIL;
        case MODE_IM:
            return mHasSettingsKey ? KEYBOARDMODE_IM_WITH_SETTINGS_KEY : KEYBOARDMODE_IM;
        case MODE_WEB:
            return mHasSettingsKey ? KEYBOARDMODE_WEB_WITH_SETTINGS_KEY : KEYBOARDMODE_WEB;
        default:
            return mHasSettingsKey ? KEYBOARDMODE_NORMAL_WITH_SETTINGS_KEY : KEYBOARDMODE_NORMAL;
        }
    }

    public int getKeyboardMode() {
        return mMode;
    }

    /** Are the letters showing (not symbols, the Fn layer or the number pad)? */
    public boolean isAlphabetMode() {
        if (mCurrentId == null) return false;
        final int xml = mCurrentId.mXml;
        return xml == KBD_QWERTY || xml == KBD_FULL || xml == KBD_COMPACT;
    }

    public void setShiftState(int shiftState) {
        if (mInputView != null) {
            mInputView.setShiftState(shiftState);
        }
    }

    public void setFn(boolean useFn) {
        if (mInputView == null) return;
        int oldShiftState = mInputView.getShiftState();
        if (useFn) {
            LatinKeyboard kbd = getKeyboard(mSymbolsId);
            kbd.enableShiftLock();
            mCurrentId = mSymbolsId;
            mInputView.setKeyboard(kbd);
            mInputView.setShiftState(oldShiftState);
        } else {
            // Return to default keyboard state
            setKeyboardMode(mMode, mImeOptions, mHasVoice, false);
            mInputView.setShiftState(oldShiftState);
        }
    }

    public void setCtrlIndicator(boolean active) {
        if (mInputView == null) return;
        mInputView.setCtrlIndicator(active);
    }

    public void setAltIndicator(boolean active) {
        if (mInputView == null) return;
        mInputView.setAltIndicator(active);
    }
    
    public void setMetaIndicator(boolean active) {
        if (mInputView == null) return;
        mInputView.setMetaIndicator(active);
    }
    
    public void toggleShift() {
        if (isAlphabetMode())
            return;
        if (mFullMode > 0) {
            boolean shifted = mInputView.isShiftAll();
            mInputView.setShiftState(shifted ? Keyboard.SHIFT_OFF : Keyboard.SHIFT_ON);
            return;
        }
        // The shifted page has an ALT_SYM key with a caps lock style light, which follows the
        // shift state.
        if (mCurrentId.equals(mSymbolsShiftedId)) {
            showSymbolsPage(mSymbolsId, Keyboard.SHIFT_OFF);
        } else {
            showSymbolsPage(mSymbolsShiftedId, Keyboard.SHIFT_LOCKED);
        }
    }

    private void showSymbolsPage(KeyboardId id, int shiftState) {
        LatinKeyboard keyboard = getKeyboard(id);
        mCurrentId = id;
        mInputView.setKeyboard(keyboard);
        keyboard.enableShiftLock();
        keyboard.setShiftState(shiftState);
        keyboard.setImeOptions(mMode, mImeOptions);
    }

    public void onCancelInput() {
        // Snap back to the previous keyboard mode if the user cancels sliding
        // input.
        if (mAutoModeSwitchState == AUTO_MODE_SWITCH_STATE_MOMENTARY
                && getPointerCount() == 1)
            mInputMethodService.changeKeyboardMode();
    }

    public void toggleSymbols() {
        setKeyboardMode(mMode, mImeOptions, mHasVoice, !mIsSymbols);
        if (mIsSymbols && !mPreferSymbols) {
            mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_SYMBOL_BEGIN;
        } else {
            mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_ALPHA;
        }
    }

    public boolean hasDistinctMultitouch() {
        return mInputView != null && mInputView.hasDistinctMultitouch();
    }

    public void setAutoModeSwitchStateMomentary() {
        mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_MOMENTARY;
    }

    /** Is the number pad (or its symbols page) showing? */
    public boolean isNumberPad() {
        return mMode == MODE_PHONE;
    }

    public boolean isInMomentaryAutoModeSwitchState() {
        return mAutoModeSwitchState == AUTO_MODE_SWITCH_STATE_MOMENTARY;
    }

    public boolean isInChordingAutoModeSwitchState() {
        return mAutoModeSwitchState == AUTO_MODE_SWITCH_STATE_CHORDING;
    }

    public boolean isVibrateAndSoundFeedbackRequired() {
        return mInputView != null && !mInputView.isInSlidingKeyInput();
    }

    private int getPointerCount() {
        return mInputView == null ? 0 : mInputView.getPointerCount();
    }

    /**
     * Updates state machine to figure out when to automatically snap back to
     * the previous mode.
     */
    public void onKey(int key) {
        // Switch back to alpha mode if user types one or more non-space/enter
        // characters
        // followed by a space/enter
        switch (mAutoModeSwitchState) {
        case AUTO_MODE_SWITCH_STATE_MOMENTARY:
            // Only distinct multi touch devices can be in this state.
            // On non-distinct multi touch devices, mode change key is handled
            // by {@link onKey},
            // not by {@link onPress} and {@link onRelease}. So, on such
            // devices,
            // {@link mAutoModeSwitchState} starts from {@link
            // AUTO_MODE_SWITCH_STATE_SYMBOL_BEGIN},
            // or {@link AUTO_MODE_SWITCH_STATE_ALPHA}, not from
            // {@link AUTO_MODE_SWITCH_STATE_MOMENTARY}.
            if (key == LatinKeyboard.KEYCODE_MODE_CHANGE) {
                // Detected only the mode change key has been pressed, and then
                // released.
                if (mIsSymbols) {
                    mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_SYMBOL_BEGIN;
                } else {
                    mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_ALPHA;
                }
            } else if (getPointerCount() == 1) {
                // Snap back to the previous keyboard mode if the user pressed
                // the mode change key
                // and slid to other key, then released the finger.
                // If the user cancels the sliding input, snapping back to the
                // previous keyboard
                // mode is handled by {@link #onCancelInput}.
                mInputMethodService.changeKeyboardMode();
            } else {
                // Chording input is being started. The keyboard mode will be
                // snapped back to the
                // previous mode in {@link onReleaseSymbol} when the mode change
                // key is released.
                mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_CHORDING;
            }
            break;
        case AUTO_MODE_SWITCH_STATE_SYMBOL_BEGIN:
            if (key != LatinIME.ASCII_SPACE && key != LatinIME.ASCII_ENTER
                    && key >= 0) {
                mAutoModeSwitchState = AUTO_MODE_SWITCH_STATE_SYMBOL;
            }
            break;
        case AUTO_MODE_SWITCH_STATE_SYMBOL:
            // Snap back to alpha keyboard mode if user types one or more
            // non-space/enter
            // characters followed by a space/enter.
            if (key == LatinIME.ASCII_ENTER || key == LatinIME.ASCII_SPACE) {
                mInputMethodService.changeKeyboardMode();
            }
            break;
        }
    }

    public LatinKeyboardView getInputView() {
        return mInputView;
    }

    public void recreateInputView() {
        changeLatinKeyboardView(mLayoutId);
    }

    /** The layout for a theme, or the black-and-white e-ink layout while e-ink mode is on. */
    private static int themeLayout(int theme) {
        return LatinIME.sKeyboardSettings.einkMode ? R.layout.input_eink : THEMES[theme];
    }

    private void changeLatinKeyboardView(int theme) {
        if (mInputView != null) mInputView.closing();
        if (theme >= THEMES.length) theme = Integer.parseInt(DEFAULT_LAYOUT_ID);
        mInputView = (LatinKeyboardView) mInputMethodService.getLayoutInflater()
                .inflate(themeLayout(theme), null);
        mInputView.setOnKeyboardActionListener(mInputMethodService);
        mInputView.setPadding(0, 0, 0, 0);
        mLayoutId = theme;
        mInputMethodService.mHandler.post(() -> {
            if (mInputView != null) mInputMethodService.setInputView(mInputView);
            mInputMethodService.updateInputViewShown();
        });
    }

    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences,
            String key) {
        if (PREF_KEYBOARD_LAYOUT.equals(key)) {
            changeLatinKeyboardView(Integer.parseInt(sharedPreferences
                    .getString(key, DEFAULT_LAYOUT_ID)));
        } else if (LatinIMESettings.PREF_SETTINGS_KEY.equals(key)) {
            updateSettingsKeyState(sharedPreferences);
            recreateInputView();
        }
    }

    public void onAutoCompletionStateChanged(boolean isAutoCompletion) {
        if (isAutoCompletion != mIsAutoCompletionActive) {
            LatinKeyboardView keyboardView = getInputView();
            mIsAutoCompletionActive = isAutoCompletion;
            keyboardView.invalidateKey(((LatinKeyboard) keyboardView
                    .getKeyboard())
                    .onAutoCompletionStateChanged(isAutoCompletion));
        }
    }

    private void updateSettingsKeyState(SharedPreferences prefs) {
        Resources resources = mInputMethodService.getResources();
        final String settingsKeyMode = prefs.getString(
                LatinIMESettings.PREF_SETTINGS_KEY, resources
                        .getString(DEFAULT_SETTINGS_KEY_MODE));
        // "Automatic" shows it too, only "Always hide" doesn't.
        mHasSettingsKey = settingsKeyMode.equals(resources.getString(SETTINGS_KEY_MODE_ALWAYS_SHOW))
                || settingsKeyMode.equals(resources.getString(SETTINGS_KEY_MODE_AUTO));
    }
}
