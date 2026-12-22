package org.pocketworkstation.pckeyboard;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import android.content.SharedPreferences;
import android.os.Build;
import android.content.res.Resources;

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

    /** A setting that is read when the keyboard starts and followed when it changes. */
    private static final class Pref<T> {
        final T defaultValue;
        final int flags;
        final Consumer<T> setter;

        Pref(T defaultValue, int flags, Consumer<T> setter) {
            this.defaultValue = defaultValue;
            this.flags = flags;
            this.setter = setter;
        }
    }

    private final Map<String, Pref<Boolean>> mBoolPrefs = new HashMap<>();
    private final Map<String, Pref<String>> mStringPrefs = new HashMap<>();
    public static final int FLAG_PREF_NONE = 0;
    public static final int FLAG_PREF_NEED_RELOAD = 0x1;
    public static final int FLAG_PREF_NEW_PUNC_LIST = 0x2;
    public static final int FLAG_PREF_RECREATE_INPUT_VIEW = 0x4;
    public static final int FLAG_PREF_RESET_KEYBOARDS = 0x8;
    public static final int FLAG_PREF_RESET_MODE_OVERRIDE = 0x10;
    private int mCurrentFlags = 0;
    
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

    public void initPrefs(SharedPreferences prefs, Resources res) {
        final int modeFlags = FLAG_PREF_RESET_KEYBOARDS | FLAG_PREF_RESET_MODE_OVERRIDE;
        final String heightPortraitDefault = res.getString(R.string.default_height_portrait);
        final String heightLandscapeDefault = res.getString(R.string.default_height_landscape);
        final String renderModeDefault = res.getString(R.string.default_render_mode);
        final String longPressDefault = res.getString(R.string.default_long_press_duration);
        final String vibrateDefault = res.getString(R.string.vibrate_duration_ms);
        final String popupDurationDefault = res.getString(R.string.popup_duration_ms);

        // Layout
        addString("pref_keyboard_mode_portrait", res.getString(R.string.default_keyboard_mode_portrait),
                modeFlags,
                val -> keyboardModePortrait = Integer.parseInt(val));
        addString("pref_keyboard_mode_landscape", res.getString(R.string.default_keyboard_mode_landscape),
                modeFlags,
                val -> keyboardModeLandscape = Integer.parseInt(val));
        addString(LatinIME.PREF_HEIGHT_PORTRAIT, heightPortraitDefault, FLAG_PREF_NEED_RELOAD,
                val -> heightPortrait = heightPercent(val, heightPortraitDefault));
        addString(LatinIME.PREF_HEIGHT_LANDSCAPE, heightLandscapeDefault, FLAG_PREF_NEED_RELOAD,
                val -> heightLandscape = heightPercent(val, heightLandscapeDefault));
        addString("pref_top_row_scale", "1.0", FLAG_PREF_RESET_KEYBOARDS,
                val -> topRowScale = Float.parseFloat(val));
        addBoolean(LatinIME.PREF_FULLSCREEN_OVERRIDE, res.getBoolean(R.bool.default_fullscreen_override),
                FLAG_PREF_NEED_RELOAD,
                val -> fullscreenOverride = val);
        addBoolean(LatinIME.PREF_FORCE_KEYBOARD_ON, res.getBoolean(R.bool.default_force_keyboard_on),
                FLAG_PREF_NEED_RELOAD,
                val -> forceKeyboardOn = val);

        // Look
        addBoolean(PREF_EINK_MODE, isEinkDevice(), FLAG_PREF_RECREATE_INPUT_VIEW,
                val -> einkMode = val);
        addString("pref_label_scale_v2", "1.0", FLAG_PREF_RECREATE_INPUT_VIEW,
                val -> labelScalePref = Float.parseFloat(val));
        addString("pref_candidate_scale", "1.0", FLAG_PREF_RESET_KEYBOARDS,
                val -> candidateScalePref = Float.parseFloat(val));
        addString(LatinIME.PREF_HINT_MODE, res.getString(R.string.default_hint_mode),
                FLAG_PREF_NEED_RELOAD,
                val -> hintMode = getInt(val, 0));
        addString(LatinIME.PREF_RENDER_MODE, renderModeDefault, FLAG_PREF_NEED_RELOAD,
                val -> renderMode = intOr(val, renderModeDefault));
        addBoolean("pref_touch_pos", false, FLAG_PREF_NONE,
                val -> showTouchPos = val);

        // Keys
        addString("pref_settings_key_action", "settings", FLAG_PREF_RESET_KEYBOARDS,
                val -> settingsKeyOpensEmoji = "emoji".equals(val));
        addString("pref_fn_key_action", "fn", FLAG_PREF_RESET_KEYBOARDS,
                val -> fnKeyOpensNumpad = "numpad".equals(val));
        addString("pref_emoji_skin_tone", "0", FLAG_PREF_NONE,
                val -> emojiSkinTone = getInt(val, 0));
        addString("pref_popup_content", res.getString(R.string.default_popup_content),
                FLAG_PREF_RESET_KEYBOARDS,
                val -> popupKeyboardFlags = Integer.parseInt(val));
        addString("pref_suggested_punctuation", res.getString(R.string.suggested_punctuations_default),
                FLAG_PREF_NEW_PUNC_LIST,
                val -> suggestedPunctuation = val);
        addString("pref_ctrl_a_override", res.getString(R.string.default_ctrl_a_override),
                FLAG_PREF_RESET_KEYBOARDS,
                val -> ctrlAOverride = Integer.parseInt(val));
        addString("pref_chording_ctrl_key", res.getString(R.string.default_chording_ctrl_key),
                FLAG_PREF_RESET_KEYBOARDS,
                val -> chordingCtrlKey = Integer.parseInt(val));
        addString("pref_chording_alt_key", res.getString(R.string.default_chording_alt_key),
                FLAG_PREF_RESET_KEYBOARDS,
                val -> chordingAltKey = Integer.parseInt(val));
        addString("pref_chording_meta_key", res.getString(R.string.default_chording_meta_key),
                FLAG_PREF_RESET_KEYBOARDS,
                val -> chordingMetaKey = Integer.parseInt(val));
        addBoolean("pref_caps_lock", res.getBoolean(R.bool.default_caps_lock), FLAG_PREF_NONE,
                val -> capsLock = val);
        addBoolean("pref_shift_lock_modifiers", res.getBoolean(R.bool.default_shift_lock_modifiers),
                FLAG_PREF_NONE,
                val -> shiftLockModifiers = val);
        addBoolean(LatinIME.PREF_CONNECTBOT_TAB_HACK, res.getBoolean(R.bool.default_connectbot_tab_hack),
                FLAG_PREF_NONE,
                val -> connectbotTabHack = val);

        // Gestures
        addString("pref_slide_keys_int", "0", FLAG_PREF_NONE,
                val -> sendSlideKeys = Integer.parseInt(val));
        addString(LatinIME.PREF_LONGPRESS_TIMEOUT, longPressDefault, FLAG_PREF_NONE,
                val -> longpressTimeout = intOr(val, longPressDefault));
        addString(LatinIME.PREF_SWIPE_UP, res.getString(R.string.default_swipe_up), FLAG_PREF_NONE,
                val -> swipeUpAction = val);
        addString(LatinIME.PREF_SWIPE_DOWN, res.getString(R.string.default_swipe_down),
                FLAG_PREF_NONE,
                val -> swipeDownAction = val);
        addString(LatinIME.PREF_SWIPE_LEFT, res.getString(R.string.default_swipe_left),
                FLAG_PREF_NONE,
                val -> swipeLeftAction = val);
        addString(LatinIME.PREF_SWIPE_RIGHT, res.getString(R.string.default_swipe_right),
                FLAG_PREF_NONE,
                val -> swipeRightAction = val);
        addString(LatinIME.PREF_VOL_UP, res.getString(R.string.default_vol_up), FLAG_PREF_NONE,
                val -> volUpAction = val);
        addString(LatinIME.PREF_VOL_DOWN, res.getString(R.string.default_vol_down), FLAG_PREF_NONE,
                val -> volDownAction = val);

        // Sound and vibration, key preview
        addString("pref_click_volume", res.getString(R.string.default_click_volume), FLAG_PREF_NONE,
                val -> keyClickVolume = Float.parseFloat(val));
        addString("pref_click_method", res.getString(R.string.default_click_method), FLAG_PREF_NONE,
                val -> keyClickMethod = Integer.parseInt(val));
        addString(LatinIME.PREF_VIBRATE_LEN, vibrateDefault, FLAG_PREF_NONE,
                val -> vibrateLen = intOr(val, vibrateDefault));
        addString(LatinIME.PREF_POPUP_DURATION, popupDurationDefault, FLAG_PREF_NONE,
                val -> popupDuration = intOr(val, popupDurationDefault));

        // Set initial values
        for (String key : mBoolPrefs.keySet()) load(prefs, key);
        for (String key : mStringPrefs.keySet()) load(prefs, key);
    }

    private void addBoolean(String key, boolean defaultValue, int flags, Consumer<Boolean> setter) {
        mBoolPrefs.put(key, new Pref<>(defaultValue, flags, setter));
    }

    private void addString(String key, String defaultValue, int flags, Consumer<String> setter) {
        mStringPrefs.put(key, new Pref<>(defaultValue, flags, setter));
    }

    /** Reads one setting; returns the flags that say what to do after a change. */
    private int load(SharedPreferences prefs, String key) {
        final Pref<Boolean> bool = mBoolPrefs.get(key);
        if (bool != null) {
            bool.setter.accept(prefs.getBoolean(key, bool.defaultValue));
            return bool.flags;
        }
        final Pref<String> string = mStringPrefs.get(key);
        if (string != null) {
            string.setter.accept(prefs.getString(key, string.defaultValue));
            return string.flags;
        }
        return FLAG_PREF_NONE;
    }

    public void sharedPreferenceChanged(SharedPreferences prefs, String key) {
        mCurrentFlags = load(prefs, key);
    }

    /** Reads the keyboard heights again, undoing changes made with a swipe or a volume key. */
    void loadHeights(SharedPreferences prefs) {
        load(prefs, LatinIME.PREF_HEIGHT_PORTRAIT);
        load(prefs, LatinIME.PREF_HEIGHT_LANDSCAPE);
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

    private static final Pattern NUMBER_RE = Pattern.compile("(\\d+).*");

    private static int getInt(String val, int defVal) {
        Matcher num = NUMBER_RE.matcher(val);
        return num.matches() ? Integer.parseInt(num.group(1)) : defVal;
    }

    /** A whole number from a setting such as "400" or "35.0"; the default if it has none. */
    private static int intOr(String val, String def) {
        return getInt(val, getInt(def, 0));
    }

    /** A keyboard height setting in percent of the screen. */
    private static int heightPercent(String val, String def) {
        return limitHeight(intOr(val, def));
    }

    /** Keeps a keyboard height between 15 and 75 percent, like its slider in the settings. */
    static int limitHeight(int percent) {
        return Math.max(15, Math.min(75, percent));
    }
}
