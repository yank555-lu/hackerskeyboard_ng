package org.pocketworkstation.pckeyboard;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import android.content.SharedPreferences;
import android.os.Build;
import android.content.res.Resources;
import android.util.Log;

/**
 * Global current settings for the keyboard.
 * 
 * <p>
 * Yes, globals are evil. But the persisted shared preferences are global data
 * by definition, and trying to hide this by propagating the current manually
 * just adds a lot of complication. This is especially annoying due to Views
 * getting constructed in a way that doesn't support adding additional
 * constructor arguments, requiring post-construction method calls, which is
 * error-prone and fragile.
 * 
 * <p>
 * The comments below indicate which class is responsible for updating the
 * value, and for recreating keyboards or views as necessary. Other classes
 * MUST treat the fields as read-only values, and MUST NOT attempt to save
 * these values or results derived from them across re-initializations.

 * 
 * @author klaus.weidner@gmail.com
 */
public final class GlobalKeyboardSettings {
    protected static final String TAG = "HK/Globals";

    /* Simple prefs updated by this class */
    //
    // Read by Keyboard
    public int popupKeyboardFlags = 0x1;
    public float topRowScale = 1.0f;
    //
    // Read by LatinKeyboardView
    public boolean showTouchPos = false;
    //
    // Read by LatinIME
    public String suggestedPunctuation = "!?,.";
    public int keyboardModePortrait = 0;
    public int keyboardModeLandscape = 2;
    public boolean compactModeEnabled = true;  // always on
    public int ctrlAOverride = 0;
    public int chordingCtrlKey = 0;
    public int chordingAltKey = 0;
    public int chordingMetaKey = 0;
    public float keyClickVolume = 0.0f;
    public int keyClickMethod = 0;
    public boolean capsLock = true;
    public boolean shiftLockModifiers = false;
    //
    // Read by KeyboardSwitcher, LatinKeyboardBaseView, CandidateView and the emoji panel.
    // Black-and-white look without animations, for e-ink screens.
    public boolean einkMode = false;
    //
    // Read by LatinKeyboardBaseView
    public float labelScalePref = 1.0f;
    //
    // Read by CandidateView
    public float candidateScalePref = 1.0f;
    //
    // Read by PointerTracker
    public int sendSlideKeys = 0;
    //
    // Read by LatinIME and LatinKeyboard: the settings key opens the emoji panel
    // (a long press then opens the settings).
    public boolean settingsKeyOpensEmoji = false;
    // "Fn key opens": Fn keys (default) or the number pad; a long press does the other.
    public boolean fnKeyOpensNumpad = false;
    // Read by LatinIME: skin tone for all emoji, 0 = default yellow, 1-5 = light to dark.
    public int emojiSkinTone = 0;
    
    // Read by LatinIME (each one used to be read in three places there)
    public boolean connectbotTabHack = true;
    public boolean fullscreenOverride = false;
    public boolean forceKeyboardOn = false;
    public int heightPortrait = 40;   // percent of the screen height, 15-75
    public int heightLandscape = 40;
    public String swipeUpAction = "";
    public String swipeDownAction = "";
    public String swipeLeftAction = "";
    public String swipeRightAction = "";
    public String volUpAction = "";
    public String volDownAction = "";
    public int vibrateLen = 0;
    public int popupDuration = 0;

    /* Updated by LatinIME */
    //
    // Read by KeyboardSwitcher
    public int keyboardMode = 0;
    public boolean useExtension = false;
    //
    // Read by LatinKeyboardView and KeyboardSwitcher
    public float keyboardHeightPercent = 40.0f; // percent of screen height
    //
    // Read by LatinKeyboardBaseView (settings, see initPrefs)
    public int hintMode = 0;
    public int renderMode = 0;
    //
    // Read by PointerTracker (setting, see initPrefs)
    public int longpressTimeout = 400;
    //
    // Read by LatinIMESettings
    // These are cached values for informational display, don't use for other purposes
    public String editorPackageName; 
    public String editorFieldName; 
    public int editorFieldId; 
    public int editorInputType;

    /* Updated by KeyboardSwitcher */
    //
    // Used by LatinKeyboardBaseView and LatinIME

    /* Updated by LanguageSwitcher */
    //
    // Used by Keyboard and KeyboardSwitcher
    public Locale inputLocale = Locale.getDefault();

    // Auto pref implementation follows
    private Map<String, BooleanPref> mBoolPrefs = new HashMap<String, BooleanPref>();
    private Map<String, StringPref> mStringPrefs = new HashMap<String, StringPref>();
    public static final int FLAG_PREF_NONE = 0;
    public static final int FLAG_PREF_NEED_RELOAD = 0x1;
    public static final int FLAG_PREF_NEW_PUNC_LIST = 0x2;
    public static final int FLAG_PREF_RECREATE_INPUT_VIEW = 0x4;
    public static final int FLAG_PREF_RESET_KEYBOARDS = 0x8;
    public static final int FLAG_PREF_RESET_MODE_OVERRIDE = 0x10;
    private int mCurrentFlags = 0;
    
    private interface BooleanPref {
        void set(boolean val);
        boolean getDefault();
        int getFlags();
    }

    private interface StringPref {
        void set(String val);
        String getDefault();
        int getFlags();
    }

    public static final String PREF_EINK_MODE = "pref_eink_mode";

    /** True on devices known to have an e-ink screen (Onyx Boox). */
    public static boolean isEinkDevice() {
        return "onyx".equalsIgnoreCase(Build.MANUFACTURER)
                || "onyx".equalsIgnoreCase(Build.BRAND)
                || "boox".equalsIgnoreCase(Build.BRAND);
    }

    /**
     * Saves the e-ink mode default (on for e-ink devices, off elsewhere) the first time,
     * so the switch in Settings shows the state that is really in use.
     */
    public static void ensureEinkDefault(SharedPreferences prefs) {
        if (!prefs.contains(PREF_EINK_MODE)) {
            prefs.edit().putBoolean(PREF_EINK_MODE, isEinkDevice()).apply();
        }
    }

    public void initPrefs(SharedPreferences prefs, Resources resources) {
        final Resources res = resources;

        addStringPref("pref_keyboard_mode_portrait", new StringPref() {
            public void set(String val) { keyboardModePortrait = Integer.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_keyboard_mode_portrait); }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS | FLAG_PREF_RESET_MODE_OVERRIDE; }
        });

        addStringPref("pref_keyboard_mode_landscape", new StringPref() {
            public void set(String val) { keyboardModeLandscape = Integer.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_keyboard_mode_landscape); }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS | FLAG_PREF_RESET_MODE_OVERRIDE; }
        });

        addStringPref("pref_slide_keys_int", new StringPref() {
            public void set(String val) { sendSlideKeys = Integer.valueOf(val); }
            public String getDefault() { return "0"; }
            public int getFlags() { return FLAG_PREF_NONE; }
        });

        addStringPref("pref_settings_key_action", new StringPref() {
            public void set(String val) { settingsKeyOpensEmoji = "emoji".equals(val); }
            public String getDefault() { return "settings"; }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });
        addStringPref("pref_fn_key_action", new StringPref() {
            public void set(String val) { fnKeyOpensNumpad = "numpad".equals(val); }
            public String getDefault() { return "fn"; }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });
        addStringPref("pref_emoji_skin_tone", new StringPref() {
            public void set(String val) {
                try {
                    emojiSkinTone = Integer.parseInt(val);
                } catch (NumberFormatException e) {
                    emojiSkinTone = 0;
                }
            }
            public String getDefault() { return "0"; }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addBooleanPref(PREF_EINK_MODE, new BooleanPref() {
            public void set(boolean val) { einkMode = val; }
            public boolean getDefault() { return isEinkDevice(); }
            public int getFlags() { return FLAG_PREF_RECREATE_INPUT_VIEW; }
        });
        addBooleanPref("pref_touch_pos", new BooleanPref() {
            public void set(boolean val) { showTouchPos = val; }
            public boolean getDefault() { return false; }
            public int getFlags() { return FLAG_PREF_NONE; }
        });

        addStringPref("pref_popup_content", new StringPref() {
            public void set(String val) { popupKeyboardFlags = Integer.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_popup_content); }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });

        addStringPref("pref_suggested_punctuation", new StringPref() {
            public void set(String val) { suggestedPunctuation = val; }
            public String getDefault() { return res.getString(R.string.suggested_punctuations_default); }
            public int getFlags() { return FLAG_PREF_NEW_PUNC_LIST; }
        });

        addStringPref("pref_label_scale_v2", new StringPref() {
            public void set(String val) { labelScalePref = Float.valueOf(val); }
            public String getDefault() { return "1.0"; }
            public int getFlags() { return FLAG_PREF_RECREATE_INPUT_VIEW; }
        });

        addStringPref("pref_candidate_scale", new StringPref() {
            public void set(String val) { candidateScalePref = Float.valueOf(val); }
            public String getDefault() { return "1.0"; }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });

        addStringPref("pref_top_row_scale", new StringPref() {
            public void set(String val) { topRowScale = Float.valueOf(val); }
            public String getDefault() { return "1.0"; }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });

        addStringPref("pref_ctrl_a_override", new StringPref() {
            public void set(String val) { ctrlAOverride = Integer.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_ctrl_a_override); }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });

        addStringPref("pref_chording_ctrl_key", new StringPref() {
            public void set(String val) { chordingCtrlKey = Integer.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_chording_ctrl_key); }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });

        addStringPref("pref_chording_alt_key", new StringPref() {
            public void set(String val) { chordingAltKey = Integer.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_chording_alt_key); }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });

        addStringPref("pref_chording_meta_key", new StringPref() {
            public void set(String val) { chordingMetaKey = Integer.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_chording_meta_key); }
            public int getFlags() { return FLAG_PREF_RESET_KEYBOARDS; }
        });

        addStringPref("pref_click_volume", new StringPref() {
            public void set(String val) { keyClickVolume = Float.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_click_volume); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });

        addStringPref("pref_click_method", new StringPref() {
            public void set(String val) { keyClickMethod = Integer.valueOf(val); }
            public String getDefault() { return res.getString(R.string.default_click_method); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });

        addBooleanPref("pref_caps_lock", new BooleanPref() {
            public void set(boolean val) { capsLock = val; }
            public boolean getDefault() { return res.getBoolean(R.bool.default_caps_lock); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });

        addBooleanPref("pref_shift_lock_modifiers", new BooleanPref() {
            public void set(boolean val) { shiftLockModifiers = val; }
            public boolean getDefault() { return res.getBoolean(R.bool.default_shift_lock_modifiers); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });

        // Settings LatinIME used to read itself.
        addBooleanPref(LatinIME.PREF_CONNECTBOT_TAB_HACK, new BooleanPref() {
            public void set(boolean val) { connectbotTabHack = val; }
            public boolean getDefault() { return res.getBoolean(R.bool.default_connectbot_tab_hack); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addBooleanPref(LatinIME.PREF_FULLSCREEN_OVERRIDE, new BooleanPref() {
            public void set(boolean val) { fullscreenOverride = val; }
            public boolean getDefault() { return res.getBoolean(R.bool.default_fullscreen_override); }
            public int getFlags() { return FLAG_PREF_NEED_RELOAD; }
        });
        addBooleanPref(LatinIME.PREF_FORCE_KEYBOARD_ON, new BooleanPref() {
            public void set(boolean val) { forceKeyboardOn = val; }
            public boolean getDefault() { return res.getBoolean(R.bool.default_force_keyboard_on); }
            public int getFlags() { return FLAG_PREF_NEED_RELOAD; }
        });
        addStringPref(LatinIME.PREF_HEIGHT_PORTRAIT, new StringPref() {
            public void set(String val) { heightPortrait = heightPercent(val, getDefault()); }
            public String getDefault() { return res.getString(R.string.default_height_portrait); }
            public int getFlags() { return FLAG_PREF_NEED_RELOAD; }
        });
        addStringPref(LatinIME.PREF_HEIGHT_LANDSCAPE, new StringPref() {
            public void set(String val) { heightLandscape = heightPercent(val, getDefault()); }
            public String getDefault() { return res.getString(R.string.default_height_landscape); }
            public int getFlags() { return FLAG_PREF_NEED_RELOAD; }
        });
        addStringPref(LatinIME.PREF_HINT_MODE, new StringPref() {
            public void set(String val) { hintMode = LatinIME.getIntFromString(val, 0); }
            public String getDefault() { return res.getString(R.string.default_hint_mode); }
            public int getFlags() { return FLAG_PREF_NEED_RELOAD; }
        });
        addStringPref(LatinIME.PREF_LONGPRESS_TIMEOUT, new StringPref() {
            public void set(String val) { longpressTimeout = intOr(val, getDefault()); }
            public String getDefault() { return res.getString(R.string.default_long_press_duration); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addStringPref(LatinIME.PREF_RENDER_MODE, new StringPref() {
            public void set(String val) { renderMode = intOr(val, getDefault()); }
            public String getDefault() { return res.getString(R.string.default_render_mode); }
            public int getFlags() { return FLAG_PREF_NEED_RELOAD; }
        });
        addStringPref(LatinIME.PREF_SWIPE_UP, new StringPref() {
            public void set(String val) { swipeUpAction = val; }
            public String getDefault() { return res.getString(R.string.default_swipe_up); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addStringPref(LatinIME.PREF_SWIPE_DOWN, new StringPref() {
            public void set(String val) { swipeDownAction = val; }
            public String getDefault() { return res.getString(R.string.default_swipe_down); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addStringPref(LatinIME.PREF_SWIPE_LEFT, new StringPref() {
            public void set(String val) { swipeLeftAction = val; }
            public String getDefault() { return res.getString(R.string.default_swipe_left); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addStringPref(LatinIME.PREF_SWIPE_RIGHT, new StringPref() {
            public void set(String val) { swipeRightAction = val; }
            public String getDefault() { return res.getString(R.string.default_swipe_right); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addStringPref(LatinIME.PREF_VOL_UP, new StringPref() {
            public void set(String val) { volUpAction = val; }
            public String getDefault() { return res.getString(R.string.default_vol_up); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addStringPref(LatinIME.PREF_VOL_DOWN, new StringPref() {
            public void set(String val) { volDownAction = val; }
            public String getDefault() { return res.getString(R.string.default_vol_down); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addStringPref(LatinIME.PREF_VIBRATE_LEN, new StringPref() {
            public void set(String val) { vibrateLen = intOr(val, getDefault()); }
            public String getDefault() { return res.getString(R.string.vibrate_duration_ms); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });
        addStringPref(LatinIME.PREF_POPUP_DURATION, new StringPref() {
            public void set(String val) { popupDuration = intOr(val, getDefault()); }
            public String getDefault() { return res.getString(R.string.popup_duration_ms); }
            public int getFlags() { return FLAG_PREF_NONE; }
        });

        // Set initial values
        for (String key : mBoolPrefs.keySet()) {
            BooleanPref pref = mBoolPrefs.get(key);
            pref.set(prefs.getBoolean(key, pref.getDefault()));
        }
        for (String key : mStringPrefs.keySet()) {
            StringPref pref = mStringPrefs.get(key);
            pref.set(prefs.getString(key, pref.getDefault()));
        }
    }
    
    public void sharedPreferenceChanged(SharedPreferences prefs, String key) {
        boolean found = false;
        mCurrentFlags = FLAG_PREF_NONE;
        BooleanPref bPref = mBoolPrefs.get(key);
        if (bPref != null) {
            found = true;
            bPref.set(prefs.getBoolean(key, bPref.getDefault()));
            mCurrentFlags |= bPref.getFlags(); 
        }
        StringPref sPref = mStringPrefs.get(key);
        if (sPref != null) {
            found = true;
            sPref.set(prefs.getString(key, sPref.getDefault()));
            mCurrentFlags |= sPref.getFlags(); 
        }
        //if (!found) Log.i(TAG, "sharedPreferenceChanged: unhandled key=" + key);
    }
    
    public boolean hasFlag(int flag) {
        if ((mCurrentFlags & flag) != 0) {
            mCurrentFlags &= ~flag;
            return true;
        }
        return false;
    }
    
    public int unhandledFlags() {
        return mCurrentFlags;
    }

    /** A whole number from a setting such as "400" or "35.0"; the default if it has none. */
    private static int intOr(String val, String def) {
        return LatinIME.getIntFromString(val, LatinIME.getIntFromString(def, 0));
    }

    /** A keyboard height setting in percent, kept between 15 and 75. */
    private static int heightPercent(String val, String def) {
        return Math.max(15, Math.min(75, intOr(val, def)));
    }

    private void addBooleanPref(String key, BooleanPref setter) {
        mBoolPrefs.put(key, setter);
    }

    private void addStringPref(String key, StringPref setter) {
        mStringPrefs.put(key, setter);
    }
}
