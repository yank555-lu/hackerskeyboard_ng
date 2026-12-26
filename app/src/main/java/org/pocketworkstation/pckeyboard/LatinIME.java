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


import com.google.android.voiceime.VoiceRecognitionTrigger;


import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.inputmethodservice.InputMethodService;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.os.Vibrator;
import androidx.preference.PreferenceManager;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.PrintWriterPrinter;
import android.util.Printer;
import android.view.HapticFeedbackConstants;
import android.graphics.drawable.Drawable;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.CompletionInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * Input method implementation for Qwerty'ish keyboard.
 */
public class LatinIME extends InputMethodService implements
        ComposeSequencing,
        LatinKeyboardBaseView.OnKeyboardActionListener,
        SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String TAG = "PCKeyboardIME";
    private static final String NOTIFICATION_CHANNEL_ID = "PCKeyboard";
    private static final int NOTIFICATION_ONGOING_ID = 1001;
    private static final String PREF_VIBRATE_ON = "vibrate_on";
    static final String PREF_VIBRATE_LEN = "vibrate_len";
    private static final String PREF_SOUND_ON = "sound_on";
    private static final String PREF_POPUP_ON = "popup_on";
    static final String PREF_CONTACTS_SUGGESTIONS = "pref_contacts_suggestions";
    static final String PREF_POPUP_DURATION = "pref_popup_duration";
    private static final String PREF_AUTO_CAP = "auto_cap";
    private static final String PREF_QUICK_FIXES = "quick_fixes";
    private static final String PREF_SHOW_SUGGESTIONS = "show_suggestions";
    private static final String PREF_AUTO_COMPLETE = "auto_complete";
    private static final String PREF_VOICE_MODE = "voice_mode";

    public static final String PREF_SELECTED_LANGUAGES = "selected_languages";
    public static final String PREF_INPUT_LANGUAGE = "input_language";
    static final String PREF_FULLSCREEN_OVERRIDE = "fullscreen_override";
    static final String PREF_FORCE_KEYBOARD_ON = "force_keyboard_on";
    static final String PREF_KEYBOARD_NOTIFICATION = "keyboard_notification";
    static final String PREF_CONNECTBOT_TAB_HACK = "connectbot_tab_hack";
    static final String PREF_SUGGESTIONS_IN_LANDSCAPE = "suggestions_in_landscape";
    private static final String PREF_TOUCH_TO_CORRECT = "recorrection_enabled";
    static final String PREF_HEIGHT_PORTRAIT = "settings_height_portrait";
    static final String PREF_HEIGHT_LANDSCAPE = "settings_height_landscape";
    static final String PREF_HINT_MODE = "pref_hint_mode";
    static final String PREF_LONGPRESS_TIMEOUT = "pref_long_press_duration";
    static final String PREF_RENDER_MODE = "pref_render_mode";
    static final String PREF_SWIPE_UP = "pref_swipe_up";
    static final String PREF_SWIPE_DOWN = "pref_swipe_down";
    static final String PREF_SWIPE_LEFT = "pref_swipe_left";
    static final String PREF_SWIPE_RIGHT = "pref_swipe_right";
    static final String PREF_VOL_UP = "pref_vol_up";
    static final String PREF_VOL_DOWN = "pref_vol_down";

    private static final int MSG_UPDATE_SUGGESTIONS = 0;
    private static final int MSG_TOUCHED_WORD = 1;

    // How many continuous deletes at which to start deleting at a higher speed.
    private static final int DELETE_ACCELERATE_AT = 20;
    // Key events coming any faster than this are long-presses.
    private static final int QUICK_PRESS = 200;

    static final int ASCII_ENTER = '\n';
    static final int ASCII_SPACE = ' ';
    static final int ASCII_PERIOD = '.';

    private LinearLayout mCandidateViewContainer;
    private CandidateView mCandidateView;
    private Suggest mSuggest;
    private CompletionInfo[] mCompletions;

    /* package */KeyboardSwitcher mKeyboardSwitcher;

    private UserDictionary mUserDictionary;
    private UserBigramDictionary mUserBigramDictionary;
    private ContactsDictionary mContactsDictionary;
    private AutoDictionary mAutoDictionary;

    private Resources mResources;

    private String mInputLocale;
    private String mSystemLocale;
    private LanguageSwitcher mLanguageSwitcher;

    private StringBuilder mComposing = new StringBuilder();
    private WordComposer mWord = new WordComposer();
    private int mCommittedLength;
    private boolean mPredicting;
    private CharSequence mBestWord;
    private boolean mPredictionOnForMode;
    private boolean mPredictionOnPref;    
    private boolean mCompletionOn;
    private boolean mHasDictionary;
    private boolean mAutoSpace;
    private boolean mJustAddedAutoSpace;
    /** Marks that stand apart from the word in this layout's language: "Test : ", "Test ?! ". */
    private String mDetachedMarks = "";
    /** Such marks can also follow these. */
    private static final String AFTER_WORD = ")]\"'\u201c\u201d\u2019\u00bb%\u20ac";
    /** What {@link #spaceBeforeMarks} just wrote, or null after any other key. */
    private String mJustSpacedMarks;
    private boolean mAutoCorrectEnabled;
    private boolean mAutoCorrectOn;
    private boolean mModFn;
    // Saved shift state when leaving alphabet mode, or when applying multitouch shift
    private int mSavedShiftState;
    private boolean mVibrateOn;
    private boolean mSoundOn;
    private boolean mPopupOn;
    private boolean mAutoCapPref;
    private boolean mAutoCapActive;
    private boolean mDeadKeysActive;
    private boolean mQuickFixes;
    private boolean mShowSuggestions;
    private boolean mIsShowingHint;
    private boolean mKeyboardNotification;
    private boolean mSuggestionsInLandscape;
    private boolean mSuggestionForceOn;
    private boolean mSuggestionForceOff;

    public static final GlobalKeyboardSettings sKeyboardSettings = new GlobalKeyboardSettings(); 
    static LatinIME sInstance;
    
    private int mNumKeyboardModes = 3;
    private int mKeyboardModeOverridePortrait;
    private int mKeyboardModeOverrideLandscape;
    private int mCorrectionMode;
    private boolean mEnableVoice = true;
    private boolean mVoiceOnPrimary;
    private int mOrientation;
    private List<CharSequence> mSuggestPuncList;
    // Last known cursor position, to tell whether the cursor was moved away from the word.
    private int mLastSelectionStart;
    // The shift state is already right for the letter just typed; the app's report that the
    // cursor moved past it needs no second look.
    private boolean mShiftStateKnown;
    // A setting has changed since loadSettings() read them.
    private boolean mSettingsChanged = true;

    // Opened again later than this, the keyboard has the height from the settings again.
    private static final long KEEP_HEIGHT_MS = 30_000;
    // The height was changed with a swipe or a volume key.
    private boolean mHeightChanged;
    // "Touch to correct words", and the word whose suggestions are shown because the cursor
    // is in it (null: none).
    private static final int TOUCHED_WORD_DELAY_MS = 200;
    private boolean mTouchToCorrect;
    private String mTouchedWord;
    // When the keyboard was last closed (SystemClock.elapsedRealtime), 0 while it is open.
    private long mClosedAt;

    // Input type is such that we should not auto-correct
    private boolean mInputTypeNoAutoCorrect;

    // Indicates whether the suggestion strip is to be on in landscape
    private boolean mJustAccepted;
    private CharSequence mJustRevertedSeparator;
    private int mDeleteCount;
    private long mLastKeyTime;

    // Modifier keys state
    private ModifierKeyState mShiftKeyState = new ModifierKeyState();
    private final Modifier mCtrl = new Modifier(KeyEvent.KEYCODE_CTRL_LEFT,
            KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON,
            () -> sKeyboardSettings.chordingCtrlKey, on -> mKeyboardSwitcher.setCtrlIndicator(on));
    private final Modifier mAlt = new Modifier(KeyEvent.KEYCODE_ALT_LEFT,
            KeyEvent.META_ALT_ON | KeyEvent.META_ALT_LEFT_ON,
            () -> sKeyboardSettings.chordingAltKey, on -> mKeyboardSwitcher.setAltIndicator(on));
    private final Modifier mMeta = new Modifier(KeyEvent.KEYCODE_META_LEFT,
            KeyEvent.META_META_ON | KeyEvent.META_META_LEFT_ON,
            () -> sKeyboardSettings.chordingMetaKey, on -> mKeyboardSwitcher.setMetaIndicator(on));

    // Compose sequence handling
    private boolean mComposeMode = false;
    private ComposeSequence mComposeBuffer = new ComposeSequence(this);
    private ComposeSequence mDeadAccentBuffer = new DeadAccentSequence(this);

    private AudioManager mAudioManager;
    // Align sound effect volume on music volume
    private final float FX_VOLUME = -1.0f;
    private final float FX_VOLUME_RANGE_DB = 72.0f;
    private boolean mSilentMode;

    /* package */String mWordSeparators;
    private String mSentenceSeparators;

    // Keeps track of most recently inserted text (multi-character key) for
    // reverting
    private CharSequence mEnteredText;
    private boolean mRefreshKeyboardRequired;

    private PluginManager mPluginManager;
    private NotificationReceiver mNotificationReceiver;

    private VoiceRecognitionTrigger mVoiceRecognitionTrigger;
    private static boolean sEmojiPreloaded;

    /* package */Handler mHandler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            if (msg.what == MSG_UPDATE_SUGGESTIONS) updateSuggestions();
            if (msg.what == MSG_TOUCHED_WORD) showTouchedWord();
        }
    };

    @Override
    public void onCreate() {
        Log.i("PCKeyboard", "onCreate(), os.version=" + System.getProperty("os.version"));
        KeyboardSwitcher.init(this);
        super.onCreate();
        sInstance = this;
        mResources = getResources();
        final Configuration conf = mResources.getConfiguration();
        mOrientation = conf.orientation;
        final SharedPreferences prefs = PreferenceManager
                .getDefaultSharedPreferences(this);
        mLanguageSwitcher = new LanguageSwitcher(this);
        mLanguageSwitcher.loadLocales(prefs);
        // Make sure the nightly backup and the daily update check are planned. In the
        // background: setting up WorkManager would delay the keyboard's first appearance.
        final Context appContext = getApplicationContext();
        LatinIMEUtil.runInBackground(() -> {
            BackupWorker.schedule(appContext, false);
            UpdateWorker.schedule(appContext, false); // the daily update check
        });
        mKeyboardSwitcher = KeyboardSwitcher.getInstance();
        mKeyboardSwitcher.setLanguageSwitcher(mLanguageSwitcher);
        Locale systemLocale = LocaleUtils.getLocale(conf);
        mSystemLocale = systemLocale.toString();
        String inputLanguage = mLanguageSwitcher.getInputLanguage();
        if (inputLanguage == null) {
            inputLanguage = systemLocale.toString();
        }
        Resources res = getResources();
        mKeyboardNotification = prefs.getBoolean(PREF_KEYBOARD_NOTIFICATION,
                res.getBoolean(R.bool.default_keyboard_notification));
        mSuggestionsInLandscape = prefs.getBoolean(PREF_SUGGESTIONS_IN_LANDSCAPE,
                res.getBoolean(R.bool.default_suggestions_in_landscape));
        GlobalKeyboardSettings.ensureEinkDefault(prefs);
        // "Drawing method" used to have a third choice (2 = hardware layer); it is now
        // simply "Hardware" (0).
        if ("2".equals(prefs.getString(PREF_RENDER_MODE, null))) {
            prefs.edit().putString(PREF_RENDER_MODE, "0").apply();
        }
        sKeyboardSettings.initPrefs(prefs, res);

        mVoiceRecognitionTrigger = new VoiceRecognitionTrigger(this);
        
        updateKeyboardOptions();

        PluginManager.getPluginDictionaries(getApplicationContext());
        mPluginManager = new PluginManager(this);
        final IntentFilter pFilter = new IntentFilter();
        pFilter.addDataScheme("package");
        pFilter.addAction("android.intent.action.PACKAGE_ADDED");
        pFilter.addAction("android.intent.action.PACKAGE_REPLACED");
        pFilter.addAction("android.intent.action.PACKAGE_REMOVED");
        registerReceiver(mPluginManager, pFilter);

        initSuggest(inputLanguage);

        mOrientation = conf.orientation;

        // register to receive ringer mode changes for silent mode
        IntentFilter filter = new IntentFilter(
                AudioManager.RINGER_MODE_CHANGED_ACTION);
        registerReceiver(mReceiver, filter);
        prefs.registerOnSharedPreferenceChangeListener(this);
        setNotification(mKeyboardNotification);
    }

    private int getKeyboardModeNum(int origMode, int override) {
        if (mNumKeyboardModes == 2 && origMode == 2) origMode = 1; // skip "compact". FIXME!
        int num = (origMode + override) % mNumKeyboardModes;
        if (mNumKeyboardModes == 2 && num == 1) num = 2; // skip "compact". FIXME!
        return num;
    }
    
    private void updateKeyboardOptions() {
        boolean isPortrait = isPortrait();
        int kbMode;
        mNumKeyboardModes = sKeyboardSettings.compactModeEnabled ? 3 : 2; // FIXME!
        if (isPortrait) {
            kbMode = getKeyboardModeNum(sKeyboardSettings.keyboardModePortrait, mKeyboardModeOverridePortrait);
        } else {
            kbMode = getKeyboardModeNum(sKeyboardSettings.keyboardModeLandscape, mKeyboardModeOverrideLandscape);
        }
        // Convert overall keyboard height to per-row percentage
        int screenHeightPercent = isPortrait ? sKeyboardSettings.heightPortrait : sKeyboardSettings.heightLandscape;
        LatinIME.sKeyboardSettings.keyboardMode = kbMode;
        LatinIME.sKeyboardSettings.keyboardHeightPercent = (float) screenHeightPercent;
    }

    private void createNotificationChannel() {
        final Context texts = AppLanguage.texts(this);
        CharSequence name = texts.getString(R.string.notification_channel_name);
        String description = texts.getString(R.string.notification_channel_description);
        NotificationChannel channel = new NotificationChannel(NOTIFICATION_CHANNEL_ID, name,
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(description);
        // Register the channel with the system; you can't change the importance
        // or other notification behaviors after this
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private boolean canPostNotifications() {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this,
                android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Shows or removes the "Show Hacker's Keyboard" notification; no change if it's there. */
    private void setNotification(boolean visible) {
        if (visible == (mNotificationReceiver != null)) return;
        final NotificationManagerCompat notifications = NotificationManagerCompat.from(this);
        if (!visible) {
            notifications.cancel(NOTIFICATION_ONGOING_ID);
            unregisterReceiver(mNotificationReceiver);
            mNotificationReceiver = null;
            return;
        }
        // Android 13+: without the notification permission there's nothing to show yet.
        // Leave everything unregistered so the next call (when the keyboard opens) tries again.
        if (!canPostNotifications()) return;

        createNotificationChannel();
        mNotificationReceiver = new NotificationReceiver(this);
        // Android 14+: receivers for our own broadcasts must say they're not for other apps.
        ContextCompat.registerReceiver(this, mNotificationReceiver,
                new IntentFilter(NotificationReceiver.ACTION_SHOW),
                ContextCompat.RECEIVER_NOT_EXPORTED);

        // Tapping the notification shows the keyboard. The intent names our own package
        // so it reaches the non-exported receiver above.
        PendingIntent showKeyboard = PendingIntent.getBroadcast(this, 1,
                new Intent(NotificationReceiver.ACTION_SHOW).setPackage(getPackageName()),
                PendingIntent.FLAG_IMMUTABLE);
        // The "Settings" button opens the settings screen directly. Since Android 12 an
        // activity may no longer be started from a broadcast receiver after a notification
        // tap, so this can't go through NotificationReceiver any more.
        PendingIntent openSettings = PendingIntent.getActivity(this, 2, settingsIntent(),
                PendingIntent.FLAG_IMMUTABLE);

        final Context texts = AppLanguage.texts(this);
        final String title = texts.getString(R.string.notification_title);
        notifications.notify(NOTIFICATION_ONGOING_ID,
                new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                        .setSmallIcon(R.drawable.icon_hk_notification)
                        .setColor(0xff220044)
                        .setTicker(title)
                        .setContentTitle(title)
                        .setContentText(texts.getString(R.string.notification_text))
                        .setContentIntent(showKeyboard)
                        .setOngoing(true)
                        .addAction(R.drawable.icon_hk_notification,
                                texts.getString(R.string.notification_action_settings), openSettings)
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .build());
    }

    private Intent settingsIntent() {
        // A keyboard isn't an activity, so the settings need a task of their own.
        return new Intent(this, LatinIMESettings.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private boolean isPortrait() {
        return (mOrientation == Configuration.ORIENTATION_PORTRAIT);
    }

    private boolean suggestionsDisabled() {
        if (mSuggestionForceOff) return true;
        if (mSuggestionForceOn) return false;
        return !(mSuggestionsInLandscape || isPortrait());
    }

    /** The words in the databases changed (backup restored, words deleted): read them again. */
    static void reloadWords() {
        if (sInstance != null) sInstance.initSuggest(sInstance.mInputLocale);
    }

    private void initSuggest(String locale) {
        mInputLocale = locale;

        Resources orig = getResources();
        Locale saveLocale = LocaleUtils.getLocale(orig.getConfiguration());
        android.os.LocaleList saveLocales = LocaleUtils.switchResources(
                orig, LocaleUtils.make(locale), orig.getDisplayMetrics());
        SharedPreferences sp = PreferenceManager
                .getDefaultSharedPreferences(this);
        mQuickFixes = sp.getBoolean(PREF_QUICK_FIXES, getResources()
                .getBoolean(R.bool.default_quick_fixes));

        mSuggest = new Suggest();
        loadDictionaries();
        updateAutoTextEnabled(saveLocale);
        if (mUserDictionary != null)
            mUserDictionary.close();
        mUserDictionary = new UserDictionary(this, mInputLocale);
        if (mAutoDictionary != null) {
            mAutoDictionary.close();
        }
        mAutoDictionary = new AutoDictionary(this, this, mInputLocale,
                Suggest.DIC_AUTO);
        if (mUserBigramDictionary != null) {
            mUserBigramDictionary.close();
        }
        mUserBigramDictionary = new UserBigramDictionary(this, this,
                mInputLocale, Suggest.DIC_USER);
        mSuggest.setUserBigramDictionary(mUserBigramDictionary);
        mSuggest.setUserDictionary(mUserDictionary);
        updateContactsDictionary();
        mSuggest.setAutoDictionary(mAutoDictionary);
        updateCorrectionMode();
        mWordSeparators = mResources.getString(R.string.word_separators);
        mSentenceSeparators = mResources
                .getString(R.string.sentence_separators);
        mDetachedMarks = mResources.getString(R.string.detached_marks);
        initSuggestPuncList();

        LocaleUtils.restoreResources(orig, saveLocales, orig.getDisplayMetrics());
    }

    /** Opens the word lists chosen in the settings; suggestions start once they are read. */
    private void loadDictionaries() {
        final Context app = getApplicationContext();
        final Suggest suggest = mSuggest;
        final List<String> languages = Dictionaries.languagesFor(
                PreferenceManager.getDefaultSharedPreferences(this), mInputLocale.substring(0, 2));
        LatinIMEUtil.runInBackground(() -> {
            final List<BinaryDictionary> dictionaries = Dictionaries.load(app, languages);
            mHandler.post(() -> {
                suggest.setMainDictionaries(dictionaries);
                if (suggest == mSuggest) updateCorrectionMode();
            });
        });
    }

    /**
     * Names from the contacts as suggestions (setting "Suggest names from contacts"), only
     * while the setting is on and the contacts permission is granted.
     */
    private void updateContactsDictionary() {
        boolean wanted = PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean(PREF_CONTACTS_SUGGESTIONS, false)
                && ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_CONTACTS)
                        == PackageManager.PERMISSION_GRANTED;
        if (wanted && mContactsDictionary == null) {
            try {
                mContactsDictionary = new ContactsDictionary(this, Suggest.DIC_CONTACTS);
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not read the contacts", e);
            }
        } else if (!wanted && mContactsDictionary != null) {
            mContactsDictionary.close();
            mContactsDictionary = null;
        }
        if (mSuggest != null) mSuggest.setContactsDictionary(mContactsDictionary);
    }

    @Override
    public void onDestroy() {
        if (sInstance == this) sInstance = null;
        PreferenceManager.getDefaultSharedPreferences(this)
                .unregisterOnSharedPreferenceChangeListener(this);
        KeyboardSwitcher.destroy(this);
        mHandler.removeCallbacksAndMessages(null);
        if (mUserDictionary != null) mUserDictionary.close();
        if (mAutoDictionary != null) mAutoDictionary.close();
        if (mUserBigramDictionary != null) mUserBigramDictionary.close();
        if (mContactsDictionary != null) mContactsDictionary.close();
        unregisterReceiver(mReceiver);
        unregisterReceiver(mPluginManager);
        if (mNotificationReceiver != null) {
            unregisterReceiver(mNotificationReceiver);
            mNotificationReceiver = null;
        }
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration conf) {
        Log.i("PCKeyboard", "onConfigurationChanged()");
        // The keys get rebuilt for the new size; the emoji panel would keep the old one.
        hideEmojiPanel();
        // If the system locale changes and is different from the saved
        // locale (mSystemLocale), then reload the input locale list from the
        // latin ime settings (shared prefs) and reset the input locale
        // to the first one.
        final String systemLocale = LocaleUtils.getLocale(conf).toString();
        if (!TextUtils.equals(systemLocale, mSystemLocale)) {
            mSystemLocale = systemLocale;
            if (mLanguageSwitcher != null) {
                mLanguageSwitcher.loadLocales(PreferenceManager
                        .getDefaultSharedPreferences(this));
                toggleLanguage(true, true);
            } else {
                reloadKeyboards();
            }
        }
        // If orientation changed while predicting, commit the change
        if (conf.orientation != mOrientation) {
            InputConnection ic = getCurrentInputConnection();
            commitTyped(ic, true);
            if (ic != null)
                ic.finishComposingText(); // For voice input
            mOrientation = conf.orientation;
            reloadKeyboards();
            removeCandidateViewContainer();
        }
        super.onConfigurationChanged(conf);
    }

    @Override
    public View onCreateInputView() {
        setCandidatesViewShown(false);  // Workaround for "already has a parent" when reconfiguring
        mKeyboardSwitcher.recreateInputView();
        mKeyboardSwitcher.makeKeyboards(true);
        mKeyboardSwitcher.setKeyboardMode(KeyboardSwitcher.MODE_TEXT, 0, mEnableVoice);
        View inputView = mKeyboardSwitcher.getInputView();
        addNavigationBarSpace(inputView);
        return inputView;
    }

    @Override
    public void setInputView(View view) {
        super.setInputView(view);
        // Called when the keyboard view is recreated (e.g. after a theme change).
        addNavigationBarSpace(view);
        applyOnyxRefresh(view, false);
    }

    /**
     * Onyx Boox: gives the whole keyboard window (keys, suggestions, emoji panel) the
     * refresh mode chosen in Settings, and optionally clears ghosting once. Runs after the
     * view is attached, so the window's root view is known. Does nothing on other devices.
     */
    private void applyOnyxRefresh(View view, boolean cleanUp) {
        if (view == null || !OnyxRefresh.available()) return;
        view.post(() -> {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
            View root = view.getRootView();
            OnyxRefresh.apply(root, prefs);
            if (cleanUp) OnyxRefresh.cleanUp(root, prefs);
        });
    }

    /**
     * Since Android 15 the keyboard is drawn behind the navigation bar, whose handle and
     * buttons would then sit on top of the keys. This adds the navigation bar's size as
     * extra space below the keys (or beside them, if the keyboard window reaches under a
     * bar on the side). Older Android versions already keep the keyboard
     * clear of the navigation bar, so nothing changes there.
     */
    private void addNavigationBarSpace(View view) {
        if (view == null || Build.VERSION.SDK_INT < 35) return;
        // Remember the view's own padding once, so repeated calls don't add up.
        if (view.getTag(R.id.base_padding) == null) {
            view.setTag(R.id.base_padding, new int[] {
                    view.getPaddingLeft(), view.getPaddingRight(), view.getPaddingBottom() });
        }
        final int[] base = (int[]) view.getTag(R.id.base_padding);
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            androidx.core.graphics.Insets nav =
                    insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            int bottom = nav.bottom;
            if (bottom > 0) {
                // Below a keyboard Android shows a strip with a "hide" and a "switch
                // keyboard" button. With gesture navigation that strip is taller than the
                // reported handle area, so use Android's own navigation bar height.
                bottom = Math.max(bottom, getSystemNavigationBarFrameHeight());
            }
            v.setPadding(base[0] + nav.left, v.getPaddingTop(), base[1] + nav.right,
                    base[2] + bottom);
            // If the keyboard window reaches under a bar on the left, the keys (laid out
            // in the usable width, see Keyboard.getUsableScreenWidth) start right of it.
            if (v instanceof LatinKeyboardBaseView) {
                ((LatinKeyboardBaseView) v).setSideInsetLeft(nav.left);
            }
            return insets;
        });
        ViewCompat.requestApplyInsets(view);
    }

    /** Android's standard navigation bar height (0 if the device doesn't say). */
    private int getSystemNavigationBarFrameHeight() {
        Resources sys = Resources.getSystem();
        int id = sys.getIdentifier("navigation_bar_frame_height", "dimen", "android");
        if (id == 0) id = sys.getIdentifier("navigation_bar_height", "dimen", "android");
        return id != 0 ? sys.getDimensionPixelSize(id) : 0;
    }


    @Override
    public View onCreateCandidatesView() {
        if (mCandidateViewContainer == null) {
            mCandidateViewContainer = (LinearLayout) getLayoutInflater().inflate(
                    R.layout.candidates, null);
            mCandidateView = (CandidateView) mCandidateViewContainer
            .findViewById(R.id.candidates);
            mCandidateView.setPadding(0, 0, 0, 0);
            mCandidateView.setService(this);
            applyEinkToCandidates();
            setCandidatesView(mCandidateViewContainer);
        }
        return mCandidateViewContainer;
    }

    /** White suggestion strip in e-ink mode, the normal dark one otherwise. */
    private void applyEinkToCandidates() {
        if (mCandidateViewContainer == null) return;
        if (sKeyboardSettings.einkMode) {
            mCandidateViewContainer.setBackgroundColor(getResources().getColor(R.color.eink_white, null));
        } else {
            mCandidateViewContainer.setBackgroundResource(R.drawable.keyboard_suggest_strip);
        }
        if (mCandidateView != null) mCandidateView.invalidate();
    }

    private void removeCandidateViewContainer() {
        if (mCandidateViewContainer != null) {
            mCandidateViewContainer.removeAllViews();
            ViewParent parent = mCandidateViewContainer.getParent();
            if (parent != null && parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(mCandidateViewContainer);
            }
            mCandidateViewContainer = null;
            mCandidateView = null;
        }
        resetPrediction();
    }

    private void resetPrediction() {
        mComposing.setLength(0);
        mPredicting = false;
        mDeleteCount = 0;
        mJustAddedAutoSpace = false;
    }
    
    @Override
    public void onStartInputView(EditorInfo attribute, boolean restarting) {
        // Shows the notification if it's enabled but couldn't be shown before
        // (e.g. the notification permission was only granted later).
        setNotification(mKeyboardNotification);
        sKeyboardSettings.editorPackageName = attribute.packageName;
        sKeyboardSettings.editorFieldName = attribute.fieldName;
        sKeyboardSettings.editorFieldId = attribute.fieldId;
        sKeyboardSettings.editorInputType = attribute.inputType;

        LatinKeyboardView inputView = mKeyboardSwitcher.getInputView();
        // In landscape mode, this method gets called without the input view
        // being created.
        if (inputView == null) {
            return;
        }
        applyOnyxRefresh(inputView, true);
        // Load the emoji list and search words in the background the first time the
        // keyboard shows, so the emoji panel opens without a pause.
        if (!sEmojiPreloaded) {
            sEmojiPreloaded = true;
            EmojiData.preload(this, inputLanguage());
        }

        if (mRefreshKeyboardRequired) {
            mRefreshKeyboardRequired = false;
            toggleLanguage(true, true);
        }

        restoreHeightAfterPause();
        mKeyboardSwitcher.makeKeyboards(false);

        TextEntryState.reset();

        final int variation = attribute.inputType & EditorInfo.TYPE_MASK_VARIATION;
        final boolean isPassword = variation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD
                || variation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD;

        if (mVoiceRecognitionTrigger != null) {
            mVoiceRecognitionTrigger.onStartInputView();
        }
        
        mInputTypeNoAutoCorrect = false;
        mPredictionOnForMode = false;
        mCompletionOn = false;
        mCompletions = null;
        mCtrl.on = false;
        mAlt.on = false;
        mMeta.on = false;
        mModFn = false;
        mEnteredText = null;
        mSuggestionForceOn = false;
        mSuggestionForceOff = false;
        mKeyboardModeOverridePortrait = 0;
        mKeyboardModeOverrideLandscape = 0;
        sKeyboardSettings.useExtension = false;

        int mode = KeyboardSwitcher.MODE_TEXT;
        switch (attribute.inputType & EditorInfo.TYPE_MASK_CLASS) {
        case EditorInfo.TYPE_CLASS_NUMBER:
        case EditorInfo.TYPE_CLASS_DATETIME:
        case EditorInfo.TYPE_CLASS_PHONE:
            mode = KeyboardSwitcher.MODE_PHONE;
            break;
        case EditorInfo.TYPE_CLASS_TEXT:
            // Make sure that passwords are not displayed in candidate view
            mPredictionOnForMode = !isPassword;
            mAutoSpace = variation != EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    && variation != EditorInfo.TYPE_TEXT_VARIATION_PERSON_NAME
                    && mLanguageSwitcher.allowAutoSpace();
            if (variation == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS) {
                mPredictionOnForMode = false;
                mode = KeyboardSwitcher.MODE_EMAIL;
            } else if (variation == EditorInfo.TYPE_TEXT_VARIATION_URI) {
                mPredictionOnForMode = false;
                mode = KeyboardSwitcher.MODE_URL;
            } else if (variation == EditorInfo.TYPE_TEXT_VARIATION_SHORT_MESSAGE) {
                mode = KeyboardSwitcher.MODE_IM;
            } else if (variation == EditorInfo.TYPE_TEXT_VARIATION_FILTER) {
                mPredictionOnForMode = false;
            } else if (variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT) {
                mode = KeyboardSwitcher.MODE_WEB;
                // If it's a browser edit field and auto correct is not ON explicitly, then
                // disable auto correction, but keep suggestions on.
                if ((attribute.inputType & EditorInfo.TYPE_TEXT_FLAG_AUTO_CORRECT) == 0) {
                    mInputTypeNoAutoCorrect = true;
                }
            }

            // If NO_SUGGESTIONS is set, don't do prediction.
            if ((attribute.inputType & EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) {
                mPredictionOnForMode = false;
                mInputTypeNoAutoCorrect = true;
            }
            // If it's not multiline and the autoCorrect flag is not set, then don't correct
            if ((attribute.inputType & EditorInfo.TYPE_TEXT_FLAG_AUTO_CORRECT) == 0
                    && (attribute.inputType & EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) == 0) {
                mInputTypeNoAutoCorrect = true;
            }
            if ((attribute.inputType & EditorInfo.TYPE_TEXT_FLAG_AUTO_COMPLETE) != 0) {
                mPredictionOnForMode = false;
                mCompletionOn = isFullscreenMode();
            }
            break;
        }
        mKeyboardSwitcher.setKeyboardMode(mode, attribute.imeOptions, mEnableVoice);
        inputView.closing();
        resetPrediction();
        if (mSettingsChanged) loadSettings();
        updateShiftKeyState(attribute);

        mPredictionOnPref = (mCorrectionMode > 0 || mShowSuggestions);
        setCandidatesViewShownInternal(isCandidateStripVisible()
                || mCompletionOn, false /* needsInputViewShown */);
        updateSuggestions();

        // If the dictionary is not big enough, don't auto correct
        mHasDictionary = mSuggest.hasMainDictionary();

        updateCorrectionMode();

        inputView.setPreviewEnabled(getPopupOn());
        applyEinkToCandidates();
        inputView.setPreviewDuration(sKeyboardSettings.popupDuration);
        inputView.setProximityCorrectionEnabled(true);
    }

    @Override
    public void onFinishInput() {
        super.onFinishInput();

        onAutoCompletionStateChanged(false);

        if (mKeyboardSwitcher.getInputView() != null) {
            mKeyboardSwitcher.getInputView().closing();
        }
        if (mAutoDictionary != null)
            mAutoDictionary.flushPendingWrites();
        if (mUserBigramDictionary != null)
            mUserBigramDictionary.flushPendingWrites();
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        super.onFinishInputView(finishingInput);
        mClosedAt = SystemClock.elapsedRealtime();
        // Next time the keyboard opens, it starts with the keys again.
        hideEmojiPanel();
        // Remove penging messages related to update suggestions
        mHandler.removeMessages(MSG_UPDATE_SUGGESTIONS);
        mHandler.removeMessages(MSG_TOUCHED_WORD);
        mTouchedWord = null;
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd,
            int newSelStart, int newSelEnd, int candidatesStart,
            int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                candidatesStart, candidatesEnd);

        // If the current selection in the text view changes, we should
        // clear whatever candidate text we have.
        if ((((mComposing.length() > 0 && mPredicting))
                && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd) && mLastSelectionStart != newSelStart)) {
            mComposing.setLength(0);
            mPredicting = false;
            postUpdateSuggestions();
            TextEntryState.reset();
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                ic.finishComposingText();
            }
        } else if (!mPredicting && !mJustAccepted) {
            switch (TextEntryState.getState()) {
            case ACCEPTED_DEFAULT:
                TextEntryState.reset();
                // fall through
            case SPACE_AFTER_PICKED:
                mJustAddedAutoSpace = false; // The user moved the cursor.
                break;
            }
        }
        mJustAccepted = false;
        if (mTouchToCorrect && !mPredicting && newSelStart != oldSelStart
                && newSelStart == newSelEnd && isPredictionOn()) {
            mHandler.removeMessages(MSG_TOUCHED_WORD);
            mHandler.sendEmptyMessageDelayed(MSG_TOUCHED_WORD, TOUCHED_WORD_DELAY_MS);
        }
        // This is needed to have AutoCaps work properly for cursor, home, end ... keys
        final boolean pastTypedLetter = mShiftStateKnown
                && newSelStart == oldSelStart + 1 && newSelEnd == newSelStart;
        mShiftStateKnown = false;
        if (!pastTypedLetter) updateShiftKeyState(getCurrentInputEditorInfo());

        // Make a note of the cursor position
        mLastSelectionStart = newSelStart;
    }

    @Override
    public void hideWindow() {
        onAutoCompletionStateChanged(false);

        super.hideWindow();
    }

    @Override
    public void onDisplayCompletions(CompletionInfo[] completions) {
        if (mCompletionOn) {
            mCompletions = completions;
            if (completions == null) {
                clearSuggestions();
                return;
            }

            List<CharSequence> stringList = new ArrayList<CharSequence>();
            for (int i = 0; i < completions.length; i++) {
                CompletionInfo ci = completions[i];
                if (ci != null)
                    stringList.add(ci.getText());
            }
            // When in fullscreen mode, show completions generated by the
            // application
            setSuggestions(stringList, true, true, true);
            mBestWord = null;
            setCandidatesViewShown(true);
        }
    }

    private void setCandidatesViewShownInternal(boolean shown,
            boolean needsInputViewShown) {
        // TODO: Remove this if we support candidates with hard keyboard
        // The emoji panel and its search take the strip's place. The app can start the input again
        // while they are open, e.g. after sending a message.
        boolean visible = shown
        && mEmojiPanel == null && mEmojiSearchFrame == null
        && onEvaluateInputViewShown()
        && mKeyboardSwitcher.getInputView() != null
        && isPredictionOn()
        && (needsInputViewShown
                ? mKeyboardSwitcher.getInputView().isShown()
                        : true);
        if (visible) {
            if (mCandidateViewContainer == null) {
                onCreateCandidatesView();
                setNextSuggestions();
            }
        } else {
            if (mCandidateViewContainer != null) {
                removeCandidateViewContainer();
                commitTyped(getCurrentInputConnection(), true);
            }
        }
        super.setCandidatesViewShown(visible);
        syncCandidatesAreaVisibility();
    }

    private View mCandidatesFrame; // Android's candidatesArea, remembered once found

    /**
     * Android keeps the suggestion bar inside a container ("fullscreenArea") whose visibility
     * it only copies from the bar at certain moments, e.g. when the keyboard window opens.
     * When the bar is switched on after that, the container stays invisible and so does the
     * bar. Outside fullscreen mode the container should simply match the bar, which is what
     * this does.
     */
    private void syncCandidatesAreaVisibility() {
        if (mCandidateViewContainer != null
                && mCandidateViewContainer.getParent() instanceof View) {
            mCandidatesFrame = (View) mCandidateViewContainer.getParent();
        }
        if (mCandidatesFrame == null || isFullscreenMode()) return;
        if (!(mCandidatesFrame.getParent() instanceof View)) return;
        View area = (View) mCandidatesFrame.getParent(); // Android's fullscreenArea
        int vis = mCandidatesFrame.getVisibility();
        if (area.getVisibility() != vis) {
            area.setVisibility(vis);
        }
    }

    @Override
    public void onFinishCandidatesView(boolean finishingInput) {
        super.onFinishCandidatesView(finishingInput);
        if (mCandidateViewContainer != null) {
            removeCandidateViewContainer();
        }
    }

    @Override
    public boolean onEvaluateInputViewShown() {
        // Always ask super: it also keeps track of a connected keyboard.
        final boolean wanted = super.onEvaluateInputViewShown();
        return sKeyboardSettings.forceKeyboardOn || wanted;
    }
    
    @Override
    public void setCandidatesViewShown(boolean shown) {
        setCandidatesViewShownInternal(shown, true /* needsInputViewShown */);
    }

    @Override
    public void onComputeInsets(InputMethodService.Insets outInsets) {
        super.onComputeInsets(outInsets);
        if (!isFullscreenMode()) {
            outInsets.contentTopInsets = outInsets.visibleTopInsets;
        }
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float displayHeight = dm.heightPixels;
        // If the display is more than X inches high, don't go to fullscreen
        // mode
        float dimen = getResources().getDimension(
                R.dimen.max_height_for_fullscreen);
        if (displayHeight > dimen || sKeyboardSettings.fullscreenOverride || isConnectbot()) {
            return false;
        } else {
            return super.onEvaluateFullscreenMode();
        }
    }

    public boolean isKeyboardVisible() {
        return (mKeyboardSwitcher != null
                && mKeyboardSwitcher.getInputView() != null
                && mKeyboardSwitcher.getInputView().isShown());
    }

    /** What a volume key should do instead of the volume, or null. */
    private String volumeKeyAction(int keyCode) {
        final String action = keyCode == KeyEvent.KEYCODE_VOLUME_UP
                ? sKeyboardSettings.volUpAction : sKeyboardSettings.volDownAction;
        return action.equals("none") || !isKeyboardVisible() ? null : action;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
        case KeyEvent.KEYCODE_BACK:
            if (event.getRepeatCount() == 0
                    && mKeyboardSwitcher.getInputView() != null) {
                if (mKeyboardSwitcher.getInputView().handleBack()) {
                    return true;
                }
            }
            break;
        case KeyEvent.KEYCODE_VOLUME_UP:
        case KeyEvent.KEYCODE_VOLUME_DOWN:
            if (volumeKeyAction(keyCode) != null) return true;
            break;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        switch (keyCode) {
        case KeyEvent.KEYCODE_DPAD_DOWN:
        case KeyEvent.KEYCODE_DPAD_UP:
        case KeyEvent.KEYCODE_DPAD_LEFT:
        case KeyEvent.KEYCODE_DPAD_RIGHT:
            LatinKeyboardView inputView = mKeyboardSwitcher.getInputView();
            // Enable shift key and DPAD to do selections
            if (inputView != null && inputView.isShown()
                    && inputView.getShiftState() == Keyboard.SHIFT_ON) {
                event = new KeyEvent(event.getDownTime(), event.getEventTime(),
                        event.getAction(), event.getKeyCode(), event
                                .getRepeatCount(), event.getDeviceId(), event
                                .getScanCode(), KeyEvent.META_SHIFT_LEFT_ON
                                | KeyEvent.META_SHIFT_ON);
                InputConnection ic = getCurrentInputConnection();
                if (ic != null)
                    ic.sendKeyEvent(event);
                return true;
            }
            break;
        case KeyEvent.KEYCODE_VOLUME_UP:
        case KeyEvent.KEYCODE_VOLUME_DOWN:
            final String action = volumeKeyAction(keyCode);
            if (action != null) return doSwipeAction(action);
            break;
        }
        return super.onKeyUp(keyCode, event);
    }

    /** Makes the keyboards again (size, layout or language changed) and shows the new one. */
    private void reloadKeyboards() {
        remakeKeyboards();
        if (mKeyboardSwitcher.getInputView() != null
                && mKeyboardSwitcher.getKeyboardMode() != KeyboardSwitcher.MODE_NONE) {
            mKeyboardSwitcher.setVoiceMode(mEnableVoice, mVoiceOnPrimary);
        }
    }

    private void remakeKeyboards() {
        mKeyboardSwitcher.setLanguageSwitcher(mLanguageSwitcher);
        updateKeyboardOptions();
        mKeyboardSwitcher.makeKeyboards(true);
    }

    private void commitTyped(InputConnection inputConnection, boolean manual) {
        if (mPredicting) {
            mPredicting = false;
            if (mComposing.length() > 0) {
                if (inputConnection != null) {
                    inputConnection.commitText(mComposing, 1);
                }
                mCommittedLength = mComposing.length();
                mSuggest.wordWritten(mComposing);
                if (manual) {
                    TextEntryState.reset();
                } else {
                    TextEntryState.acceptedSuggestion();
                }
                addToDictionaries(mComposing,
                        AutoDictionary.FREQUENCY_FOR_TYPED);
            }
            updateSuggestions();
        }
    }

    public void updateShiftKeyState(EditorInfo attr) {
        updateShiftKeyState(attr, false);
    }

    /**
     * Sets Shift for the next letter (automatic capitals).
     *
     * @param afterLetter a letter or digit was just typed. The next one can then only be an
     *            automatic capital in an all-capitals field, so the app needn't be asked.
     */
    private void updateShiftKeyState(EditorInfo attr, boolean afterLetter) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (attr != null && mKeyboardSwitcher.isAlphabetMode()) {
            final int oldState = getShiftState();
            final boolean isCapsLock = oldState == Keyboard.SHIFT_CAPS_LOCKED
                    || oldState == Keyboard.SHIFT_LOCKED;
            int newState = Keyboard.SHIFT_OFF;
            if (mShiftKeyState.isChording()) {
                newState = mSavedShiftState == Keyboard.SHIFT_LOCKED
                        ? Keyboard.SHIFT_CAPS : Keyboard.SHIFT_ON;
            } else if (isCapsLock) {
                newState = getCapsOrShiftLockState();
            } else if (afterLetter ? isAllCapsField(attr) : getCursorCapsMode(ic, attr) != 0) {
                newState = Keyboard.SHIFT_CAPS;
            }
            mKeyboardSwitcher.setShiftState(newState);
        }
        mShiftStateKnown = afterLetter;
        // Clear modifiers other than shift, to avoid them getting stuck
        ic.clearMetaKeyStates(KeyEvent.META_FUNCTION_ON
                | KeyEvent.META_ALT_MASK
                | KeyEvent.META_CTRL_MASK
                | KeyEvent.META_META_MASK
                | KeyEvent.META_SYM_ON);
    }

    private boolean isAllCapsField(EditorInfo attr) {
        return mAutoCapActive && (attr.inputType & TextUtils.CAP_MODE_CHARACTERS) != 0;
    }

    private int getShiftState() {
        if (mKeyboardSwitcher != null) {
            LatinKeyboardView view = mKeyboardSwitcher.getInputView();
            if (view != null) {
                return view.getShiftState();
            }
        }
        return Keyboard.SHIFT_OFF;
    }

    private boolean isShiftCapsMode() {
        if (mKeyboardSwitcher != null) {
            LatinKeyboardView view = mKeyboardSwitcher.getInputView();
            if (view != null) {
                return view.isShiftCaps();
            }
        }
        return false;
    }

    private int getCursorCapsMode(InputConnection ic, EditorInfo attr) {
        int caps = 0;
        EditorInfo ei = getCurrentInputEditorInfo();
        if (mAutoCapActive && ei != null && ei.inputType != EditorInfo.TYPE_NULL) {
            caps = ic.getCursorCapsMode(attr.inputType);
        }
        return caps;
    }

    private void swapPunctuationAndSpace() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null)
            return;
        CharSequence lastTwo = ic.getTextBeforeCursor(2, 0);
        if (lastTwo != null && lastTwo.length() == 2
                && lastTwo.charAt(0) == ASCII_SPACE
                && isSentenceSeparator(lastTwo.charAt(1))) {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(2, 0);
            ic.commitText(lastTwo.charAt(1) + " ", 1);
            ic.endBatchEdit();
            updateShiftKeyState(getCurrentInputEditorInfo());
            mJustAddedAutoSpace = true;
        }
    }

    private void reswapPeriodAndSpace() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null)
            return;
        CharSequence lastThree = ic.getTextBeforeCursor(3, 0);
        if (lastThree != null && lastThree.length() == 3
                && lastThree.charAt(0) == ASCII_PERIOD
                && lastThree.charAt(1) == ASCII_SPACE
                && lastThree.charAt(2) == ASCII_PERIOD) {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(3, 0);
            ic.commitText(" ..", 1);
            ic.endBatchEdit();
            updateShiftKeyState(getCurrentInputEditorInfo());
        }
    }

    private void doubleSpace() {
        if (mCorrectionMode == Suggest.CORRECTION_NONE)
            return;
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null)
            return;
        CharSequence lastThree = ic.getTextBeforeCursor(3, 0);
        if (lastThree != null && lastThree.length() == 3
                && Character.isLetterOrDigit(lastThree.charAt(0))
                && lastThree.charAt(1) == ASCII_SPACE
                && lastThree.charAt(2) == ASCII_SPACE) {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(2, 0);
            ic.commitText(". ", 1);
            ic.endBatchEdit();
            updateShiftKeyState(getCurrentInputEditorInfo());
            mJustAddedAutoSpace = true;
        }
    }

    /**
     * The space after "Test:" or "Test?!" makes it "Test : " or "Test ?! ". Waiting for it
     * leaves https://, 10:30 and :) alone. Called in place of sending the space, as some apps
     * (Compose) would not show it here before the batch ends. Returns false if there is
     * nothing to do.
     */
    private boolean spaceBeforeMarks(InputConnection ic) {
        if (mDetachedMarks.isEmpty() || ic == null || !isPredictionOn()) return false;
        CharSequence before = ic.getTextBeforeCursor(8, 0);
        if (before == null) return false;
        int start = before.length();
        while (start > 0 && mDetachedMarks.indexOf(before.charAt(start - 1)) >= 0) start--;
        if (start == before.length() || start == 0) return false;
        final char last = before.charAt(start - 1);
        if (!Character.isLetterOrDigit(last) && AFTER_WORD.indexOf(last) < 0) return false;

        final CharSequence marks = before.subSequence(start, before.length());
        mJustSpacedMarks = " " + marks + " ";
        ic.beginBatchEdit();
        ic.deleteSurroundingText(marks.length(), 0);
        ic.commitText(mJustSpacedMarks, 1);
        ic.endBatchEdit();
        return true;
    }

    /** Backspace right after {@link #spaceBeforeMarks} takes only its change back. */
    private boolean undoSpaceBeforeMarks(InputConnection ic) {
        final String spaced = mJustSpacedMarks;
        mJustSpacedMarks = null;
        if (spaced == null || !sameAsTextBeforeCursor(ic, spaced)) return false;
        ic.beginBatchEdit();
        ic.deleteSurroundingText(spaced.length(), 0);
        ic.commitText(spaced.substring(1), 1);
        ic.endBatchEdit();
        TextEntryState.reset();
        updateShiftKeyState(getCurrentInputEditorInfo());
        return true;
    }

    private void maybeRemovePreviousPeriod(CharSequence text) {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null || text.length() == 0)
            return;

        // When the text's first character is '.', remove the previous period
        // if there is one.
        CharSequence lastOne = ic.getTextBeforeCursor(1, 0);
        if (lastOne != null && lastOne.length() == 1
                && lastOne.charAt(0) == ASCII_PERIOD
                && text.charAt(0) == ASCII_PERIOD) {
            ic.deleteSurroundingText(1, 0);
        }
    }

    private void removeTrailingSpace() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null)
            return;

        CharSequence lastOne = ic.getTextBeforeCursor(1, 0);
        if (lastOne != null && lastOne.length() == 1
                && lastOne.charAt(0) == ASCII_SPACE) {
            ic.deleteSurroundingText(1, 0);
        }
    }

    public boolean addWordToDictionary(String word) {
        suggestionFeedback();
        mUserDictionary.addWord(word, 128);
        // Suggestion strip should be updated after the operation of adding word
        // to the
        // user dictionary
        postUpdateSuggestions();
        return true;
    }

    private boolean isAlphabet(int code) {
        return Character.isLetter(code);
    }

    private void onOptionKeyPressed() {
        // The settings key can open the emoji panel instead (setting "Settings key opens").
        if (sKeyboardSettings.settingsKeyOpensEmoji) {
            showEmojiPanel();
            return;
        }
        openSettingsFromKey();
    }

    private void openSettingsFromKey() {
        // The keyboard picker is a button in the navigation bar, so open the settings
        // directly.
        startActivity(settingsIntent());
    }

    // A long press opens whichever of settings and emoji the key doesn't open on a tap.
    // (It used to open Android's keyboard picker, which is also in the navigation bar.)
    private void onOptionKeyLongPressed() {
        if (sKeyboardSettings.settingsKeyOpensEmoji) {
            openSettingsFromKey();
        } else {
            showEmojiPanel();
        }
    }

    // ---- Emoji panel ----

    private EmojiPanel mEmojiPanel;
    // Emoji search: a strip above the normal keys, in a frame holding both.
    private EmojiSearchBar mEmojiSearch;
    private LinearLayout mEmojiSearchFrame;
    // Height of the suggestion strip above the keys when the panel was opened, 0 without it.
    private int mEmojiStripHeight;

    private Drawable keyboardBackground(View keys) {
        return keys.getBackground() == null ? null
                : keys.getBackground().getConstantState().newDrawable(getResources());
    }

    private String inputLanguage() {
        return sKeyboardSettings.inputLocale == null ? "en"
                : sKeyboardSettings.inputLocale.getLanguage();
    }

    private void commitEmoji(String emoji) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(emoji, 1);
    }

    /**
     * Replaces the keys with the emoji panel. It also takes the place of the suggestion strip,
     * so the keyboard window keeps its size: when it shrank, the app could stay as short as
     * before, with the wallpaper showing in between.
     */
    void showEmojiPanel() {
        LatinKeyboardView keys = mKeyboardSwitcher.getInputView();
        if (keys == null || mEmojiPanel != null) return;
        if (mEmojiSearchFrame == null) { // not on the way back from the search
            mEmojiStripHeight = mCandidateViewContainer != null && mCandidateViewContainer.isShown()
                    && !isFullscreenMode() ? mCandidateViewContainer.getHeight() : 0;
        }
        closeEmojiSearchFrame();
        commitTyped(getCurrentInputConnection(), true);
        mEmojiPanel = new EmojiPanel(this, new EmojiPanel.Listener() {
            @Override
            public void onEmojiPicked(String emoji) {
                commitEmoji(emoji);
            }

            @Override
            public void onEmojiBackspace() {
                // Let the app delete a whole emoji (they can be several characters long).
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            }

            @Override
            public void onEmojiClose() {
                hideEmojiPanel();
            }

            @Override
            public void onEmojiSearch() {
                startEmojiSearch();
            }

            @Override
            public void onEmojiKey(int keyEventCode) {
                sendDownUpKeyEvents(keyEventCode);
            }
        }, keys.getHeight() + mEmojiStripHeight, keyboardBackground(keys), keys.getKeyBackgroundState(),
                keys.getKeyTextColor(),
                sKeyboardSettings.emojiSkinTone);
        setCandidatesViewShownInternal(false, false);
        setInputView(mEmojiPanel);
    }

    /**
     * Emoji search: the normal keys come back with a search strip above them. What is typed
     * goes into the search (see onKey/onText) until the strip's "←" goes back to the panel.
     */
    private void startEmojiSearch() {
        LatinKeyboardView keys = mKeyboardSwitcher.getInputView();
        if (keys == null) return;
        mEmojiPanel = null;
        detachFromParent(keys);
        mEmojiSearch = new EmojiSearchBar(this, new EmojiSearchBar.Listener() {
            @Override
            public void onEmojiPicked(String emoji) {
                commitEmoji(emoji);
            }

            @Override
            public void onEmojiSearchClose() {
                showEmojiPanel();
            }
        }, keyboardBackground(keys), keys.getKeyTextColor(), inputLanguage(),
                sKeyboardSettings.emojiSkinTone);
        mEmojiSearchFrame = new LinearLayout(this);
        mEmojiSearchFrame.setOrientation(LinearLayout.VERTICAL);
        mEmojiSearchFrame.addView(mEmojiSearch, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                mEmojiStripHeight > 0 ? mEmojiStripHeight : mEmojiSearch.preferredHeight()));
        mEmojiSearchFrame.addView(keys, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        // Plain setInputView: the keys inside already keep clear of the navigation bar.
        super.setInputView(mEmojiSearchFrame);
    }

    /** Ends emoji search without changing the input view. */
    private void closeEmojiSearchFrame() {
        if (mEmojiSearchFrame == null) return;
        View keys = mKeyboardSwitcher.getInputView();
        if (keys != null && keys.getParent() == mEmojiSearchFrame) {
            mEmojiSearchFrame.removeView(keys);
        }
        mEmojiSearchFrame = null;
        mEmojiSearch = null;
    }

    private static void detachFromParent(View v) {
        ViewParent p = v.getParent();
        if (p instanceof ViewGroup) ((ViewGroup) p).removeView(v);
    }

    /** Back from the emoji panel or emoji search to the keys. */
    void hideEmojiPanel() {
        if (mEmojiPanel == null && mEmojiSearchFrame == null) return;
        mEmojiPanel = null;
        closeEmojiSearchFrame();
        View keys = mKeyboardSwitcher.getInputView();
        if (keys != null) {
            detachFromParent(keys);
            setInputView(keys);
            setCandidatesViewShown(isCandidateStripVisible() || mCompletionOn);
        }
    }

    /** While emoji search is open, typing goes into the search. True if the key was used. */
    private boolean emojiSearchKey(int primaryCode) {
        if (mEmojiSearch == null) return false;
        if (primaryCode == Keyboard.KEYCODE_DELETE) {
            mEmojiSearch.backspace();
            return true;
        }
        if (primaryCode == ASCII_ENTER) {
            mEmojiSearch.pickFirst();
            return true;
        }
        if (primaryCode > 0 && (Character.isLetterOrDigit(primaryCode) || primaryCode == ' ')) {
            mEmojiSearch.type(new String(Character.toChars(primaryCode)));
            return true;
        }
        return false; // shift, symbols, ... work as usual
    }

    private boolean isConnectbot() {
        EditorInfo ei = getCurrentInputEditorInfo();
        final String pkg = ei == null ? null : ei.packageName;
        if (pkg == null) return false;
        return ((pkg.equalsIgnoreCase("org.connectbot")
            || pkg.equalsIgnoreCase("org.woltage.irssiconnectbot")
            || pkg.equalsIgnoreCase("com.pslib.connectbot")
            || pkg.equalsIgnoreCase("sk.vx.connectbot")
        ) && ei.inputType == 0); // FIXME
    }

    private int getMetaState(boolean shifted) {
        int meta = 0;
        if (shifted) meta |= KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON;
        if (mCtrl.on) meta |= mCtrl.meta;
        if (mAlt.on) meta |= mAlt.meta;
        if (mMeta.on) meta |= mMeta.meta;
        return meta;
    }

    private static void sendKeyDown(InputConnection ic, int key, int meta) {
        long now = System.currentTimeMillis();
        if (ic != null) ic.sendKeyEvent(new KeyEvent(
                now, now, KeyEvent.ACTION_DOWN, key, 0, meta));
    }

    private static void sendKeyUp(InputConnection ic, int key, int meta) {
        long now = System.currentTimeMillis();
        if (ic != null) ic.sendKeyEvent(new KeyEvent(
                now, now, KeyEvent.ACTION_UP, key, 0, meta));
    }

    private void sendModifiedKeyDownUp(int key, boolean shifted) {
        InputConnection ic = getCurrentInputConnection();
        int meta = getMetaState(shifted);
        sendModifierKeysDown(shifted);
        sendKeyDown(ic, key, meta);
        sendKeyUp(ic, key, meta);
        sendModifierKeysUp(shifted);
    }

    private boolean isShiftMod() {
        if (mShiftKeyState.isChording()) return true;
        if (mKeyboardSwitcher != null) {
            LatinKeyboardView kb = mKeyboardSwitcher.getInputView();
            if (kb != null) return kb.isShiftAll();
        }
        return false;
    }

    private void sendModifiedKeyDownUp(int key) {
        sendModifiedKeyDownUp(key, isShiftMod());
    }

    private void sendShiftKey(InputConnection ic, boolean isDown) {
        int key = KeyEvent.KEYCODE_SHIFT_LEFT;
        int meta = KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON;
        if (isDown) {
            sendKeyDown(ic, key, meta);
        } else {
            sendKeyUp(ic, key, meta);
        }
    }

    /** Ctrl, Alt or Meta: applies to the next key after a tap, or to all keys while held. */
    private static final class Modifier {
        private final int mDefaultKey;
        /** KeyEvent.META_... flags of this modifier */
        final int meta;
        // Setting "chording": the key the app gets while the modifier is held down;
        // 0 = nothing until another key is pressed.
        private final IntSupplier mHeldKey;
        private final Consumer<Boolean> mIndicator;
        final ModifierKeyState state = new ModifierKeyState();
        boolean on;

        Modifier(int defaultKey, int meta, IntSupplier heldKey, Consumer<Boolean> indicator) {
            mDefaultKey = defaultKey;
            this.meta = meta;
            mHeldKey = heldKey;
            mIndicator = indicator;
        }

        /** Switches it on or off, with the light on its key. */
        void set(boolean val) {
            on = val;
            showIndicator();
        }

        void showIndicator() {
            mIndicator.accept(on);
        }

        void onPress(InputConnection ic) {
            set(!on);
            state.onPress();
            if (sentWhileHeld()) sendKey(ic, true);
        }

        void onRelease(InputConnection ic) {
            if (state.isChording()) set(false);
            if (sentWhileHeld()) sendKey(ic, false);
            state.onRelease();
        }

        /** Before another key: presses it for the app, unless that knows it's held. */
        void sendDown(InputConnection ic) {
            if (goesWithKey()) sendKey(ic, true);
        }

        /** After another key: releases it, and switches it off unless it's still held. */
        void finish(InputConnection ic, boolean sendKey) {
            if (!goesWithKey()) return;
            if (sendKey) sendKey(ic, false);
            if (!state.isChording()) set(false);
        }

        private boolean sentWhileHeld() {
            return mHeldKey.getAsInt() != 0;
        }

        private boolean goesWithKey() {
            return on && !(state.isChording() && sentWhileHeld());
        }

        private void sendKey(InputConnection ic, boolean isDown) {
            final int key = sentWhileHeld() ? mHeldKey.getAsInt() : mDefaultKey;
            if (isDown) {
                sendKeyDown(ic, key, meta);
            } else {
                sendKeyUp(ic, key, meta);
            }
        }
    }

    /** Is Ctrl, Alt or Meta on? */
    private boolean hasModifier() {
        return mCtrl.on || mAlt.on || mMeta.on;
    }

    private void sendModifierKeysDown(boolean shifted) {
        InputConnection ic = getCurrentInputConnection();
        if (shifted) sendShiftKey(ic, true);
        mCtrl.sendDown(ic);
        mAlt.sendDown(ic);
        mMeta.sendDown(ic);
    }

    private void handleModifierKeysUp(boolean shifted, boolean sendKey) {
        InputConnection ic = getCurrentInputConnection();
        mMeta.finish(ic, sendKey);
        mAlt.finish(ic, sendKey);
        mCtrl.finish(ic, sendKey);
        if (shifted) {
            if (sendKey) sendShiftKey(ic, false);
            if (!mShiftKeyState.isChording() && getShiftState() != Keyboard.SHIFT_LOCKED) {
                resetShift();
            }
        }
    }

    private void sendModifierKeysUp(boolean shifted) {
        handleModifierKeysUp(shifted, true);
    }

    private void sendSpecialKey(int code) {
        if (!isConnectbot()) {
            commitTyped(getCurrentInputConnection(), true);
            sendModifiedKeyDownUp(code);
            return;
        }

        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        final String seq = escapeSequence(code);
        if (sKeyboardSettings.connectbotTabHack && code >= -LatinKeyboardView.KEYCODE_FKEY_F1
                && code <= -LatinKeyboardView.KEYCODE_FKEY_F10) {
            // Special ConnectBot hack: Ctrl-1 to Ctrl-0 for F1-F10.
            final int number = code + LatinKeyboardView.KEYCODE_FKEY_F1 + 1;
            if (mAlt.on) commitEscape(ic);
            sendConnectbotCtrl(ic, KeyEvent.KEYCODE_0 + number % 10);
        } else if (seq != null) {
            if (mAlt.on) commitEscape(ic);
            commitEscape(ic);
            ic.commitText(seq, 1);
        } else {
            // send key code, let connectbot handle it
            sendDownUpKeyEvents(code);
        }
        handleModifierKeysUp(false, false);
    }

    /**
     * The VT escape sequence of a special key, without the leading Escape; null if it has none.
     * TODO(klausw): properly support xterm sequences for Ctrl/Alt modifiers? See
     * http://slackware.osuosl.org/slackware-12.0/source/l/ncurses/xterm.terminfo and the
     * output of "$ infocmp -1L".
     */
    private static String escapeSequence(int code) {
        switch (code) {
        case -LatinKeyboardView.KEYCODE_HOME: return "[1~";
        case -LatinKeyboardView.KEYCODE_END: return "[4~";
        case -LatinKeyboardView.KEYCODE_PAGE_UP: return "[5~";
        case -LatinKeyboardView.KEYCODE_PAGE_DOWN: return "[6~";
        case -LatinKeyboardView.KEYCODE_FKEY_F1: return "OP";
        case -LatinKeyboardView.KEYCODE_FKEY_F2: return "OQ";
        case -LatinKeyboardView.KEYCODE_FKEY_F3: return "OR";
        case -LatinKeyboardView.KEYCODE_FKEY_F4: return "OS";
        case -LatinKeyboardView.KEYCODE_FKEY_F5: return "[15~";
        case -LatinKeyboardView.KEYCODE_FKEY_F6: return "[17~";
        case -LatinKeyboardView.KEYCODE_FKEY_F7: return "[18~";
        case -LatinKeyboardView.KEYCODE_FKEY_F8: return "[19~";
        case -LatinKeyboardView.KEYCODE_FKEY_F9: return "[20~";
        case -LatinKeyboardView.KEYCODE_FKEY_F10: return "[21~";
        case -LatinKeyboardView.KEYCODE_FKEY_F11: return "[23~";
        case -LatinKeyboardView.KEYCODE_FKEY_F12: return "[24~";
        case -LatinKeyboardView.KEYCODE_FORWARD_DEL: return "[3~";
        case -LatinKeyboardView.KEYCODE_INSERT: return "[2~";
        default: return null;
        }
    }

    /** ConnectBot: Escape, also the prefix that stands for Alt. */
    private static void commitEscape(InputConnection ic) {
        ic.commitText("\u001b", 1);
    }

    /** ConnectBot takes a press on the trackball as Ctrl for the key after it. */
    private static void sendConnectbotCtrl(InputConnection ic, int keyCode) {
        for (int key : new int[] { KeyEvent.KEYCODE_DPAD_CENTER, keyCode }) {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        }
    }

    private final static int asciiToKeyCode[] = new int[127];
    private final static int KF_MASK = 0xffff;
    private final static int KF_SHIFTABLE = 0x10000;
    private final static int KF_UPPER = 0x20000;
    private final static int KF_LETTER = 0x40000;

    static {
        // Include RETURN in this set even though it's not printable.
        // Most other non-printable keys get handled elsewhere.
        asciiToKeyCode['\n'] = KeyEvent.KEYCODE_ENTER | KF_SHIFTABLE;

        // Non-alphanumeric ASCII codes which have their own keys
        // (on some keyboards)
        asciiToKeyCode[' '] = KeyEvent.KEYCODE_SPACE | KF_SHIFTABLE;
        asciiToKeyCode['#'] = KeyEvent.KEYCODE_POUND;
        asciiToKeyCode['\''] = KeyEvent.KEYCODE_APOSTROPHE;
        asciiToKeyCode['*'] = KeyEvent.KEYCODE_STAR;
        asciiToKeyCode['+'] = KeyEvent.KEYCODE_PLUS;
        asciiToKeyCode[','] = KeyEvent.KEYCODE_COMMA;
        asciiToKeyCode['-'] = KeyEvent.KEYCODE_MINUS;
        asciiToKeyCode['.'] = KeyEvent.KEYCODE_PERIOD;
        asciiToKeyCode['/'] = KeyEvent.KEYCODE_SLASH;
        asciiToKeyCode[';'] = KeyEvent.KEYCODE_SEMICOLON;
        asciiToKeyCode['='] = KeyEvent.KEYCODE_EQUALS;
        asciiToKeyCode['@'] = KeyEvent.KEYCODE_AT;
        asciiToKeyCode['['] = KeyEvent.KEYCODE_LEFT_BRACKET;
        asciiToKeyCode['\\'] = KeyEvent.KEYCODE_BACKSLASH;
        asciiToKeyCode[']'] = KeyEvent.KEYCODE_RIGHT_BRACKET;
        asciiToKeyCode['`'] = KeyEvent.KEYCODE_GRAVE;

        for (int i = 0; i <= 25; ++i) {
            asciiToKeyCode['a' + i] = KeyEvent.KEYCODE_A + i | KF_LETTER;
            asciiToKeyCode['A' + i] = KeyEvent.KEYCODE_A + i | KF_UPPER | KF_LETTER;
        }

        for (int i = 0; i <= 9; ++i) {
            asciiToKeyCode['0' + i] = KeyEvent.KEYCODE_0 + i;
        }
    }

    public void sendModifiableKeyChar(char ch) {
        // Support modified key events
        boolean modShift = isShiftMod();
        if ((modShift || hasModifier()) && ch > 0 && ch < 127) {
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            if (isConnectbot()) {
                if (mAlt.on) commitEscape(ic);
                if (mCtrl.on) {
                    int code = ch & 31;
                    if (code == 9) {
                        sendTab();
                    } else {
                        ic.commitText(Character.toString((char) code), 1);
                    }
                } else {
                    ic.commitText(Character.toString(ch), 1);
                }
                handleModifierKeysUp(false, false);
                return;
            }

            // Non-ConnectBot

            // Restrict Shift modifier to ENTER and SPACE, supporting Shift-Enter etc.
            // Note that most special keys such as DEL or cursor keys aren't handled
            // by this charcode-based method.

            int combinedCode = asciiToKeyCode[ch];
            if (combinedCode > 0) {
                int code = combinedCode & KF_MASK;
                boolean shiftable = (combinedCode & KF_SHIFTABLE) > 0;
                boolean upper = (combinedCode & KF_UPPER) > 0;
                boolean letter = (combinedCode & KF_LETTER) > 0;
                boolean shifted = modShift && (upper || shiftable);
                if (letter && !hasModifier()) {
                    // Try workaround for issue 179 where letters don't get upcased
                    ic.commitText(Character.toString(ch), 1);
                    handleModifierKeysUp(false, false);
                } else if ((ch == 'a' || ch == 'A') && mCtrl.on) {
                    // Special case for Ctrl-A to work around accidental select-all-then-replace.
                    if (sKeyboardSettings.ctrlAOverride == 0) {
                        // Ignore Ctrl-A, treat Ctrl-Alt-A as Ctrl-A.
                        if (mAlt.on) {
                            boolean isChordingAlt = mAlt.state.isChording();
                            mAlt.set(false);
                            sendModifiedKeyDownUp(code, shifted);
                            if (isChordingAlt) mAlt.set(true);
                        } else {
                            Toast.makeText(getApplicationContext(),
                                AppLanguage.texts(this)
                                .getString(R.string.toast_ctrl_a_override_info), Toast.LENGTH_LONG)
                                .show();
                            // Clear the Ctrl modifier (and others)
                            sendModifierKeysDown(shifted);
                            sendModifierKeysUp(shifted);
                            return;  // ignore the key
                        }

                    } else if (sKeyboardSettings.ctrlAOverride == 1) {
                        // Clear the Ctrl modifier (and others)
                        sendModifierKeysDown(shifted);
                        sendModifierKeysUp(shifted);
                        return;  // ignore the key
                    } else {
                        // Standard Ctrl-A behavior.
                        sendModifiedKeyDownUp(code, shifted);
                    }
                } else {
                    sendModifiedKeyDownUp(code, shifted);
                }
                return;
            }
        }

        if (ch >= '0' && ch <= '9') {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.clearMetaKeyStates(
                    KeyEvent.META_SHIFT_ON | KeyEvent.META_ALT_ON | KeyEvent.META_SYM_ON);
        }

        // Default handling for anything else, including unmodified ENTER and SPACE.
        sendKeyChar(ch);
    }

    private void sendTab() {
        InputConnection ic = getCurrentInputConnection();
        // FIXME: tab and ^I don't work in connectbot, hackish workaround
        if (ic != null && isConnectbot() && sKeyboardSettings.connectbotTabHack) {
            if (mAlt.on) commitEscape(ic);
            sendConnectbotCtrl(ic, KeyEvent.KEYCODE_I);
        } else {
            sendModifiedKeyDownUp(KeyEvent.KEYCODE_TAB);
        }
    }

    private void sendEscape() {
        if (isConnectbot()) {
            sendKeyChar((char) 27);
        } else {
            sendModifiedKeyDownUp(KeyEvent.KEYCODE_ESCAPE);
        }
    }

    private boolean processMultiKey(int primaryCode) {
        if (mDeadAccentBuffer.composeBuffer.length() > 0) {
            mDeadAccentBuffer.execute(primaryCode);
            mDeadAccentBuffer.clear();
            return true;
        }
        if (mComposeMode) {
            mComposeMode = mComposeBuffer.execute(primaryCode);
            return true;
        }
        return false;
    }

    // Implementation of KeyboardViewListener

    public void onKey(int primaryCode, int[] keyCodes, int x, int y) {
        if (emojiSearchKey(primaryCode)) return;
        if (primaryCode != Keyboard.KEYCODE_DELETE) mJustSpacedMarks = null;
        long when = SystemClock.uptimeMillis();
        if (primaryCode != Keyboard.KEYCODE_DELETE
                || when > mLastKeyTime + QUICK_PRESS) {
            mDeleteCount = 0;
        }
        mLastKeyTime = when;
        final boolean distinctMultiTouch = mKeyboardSwitcher
                .hasDistinctMultitouch();
        switch (primaryCode) {
        case Keyboard.KEYCODE_DELETE:
            if (processMultiKey(primaryCode)) {
                break;
            }
            handleBackspace();
            mDeleteCount++;
            break;
        // Shift, symbols, Ctrl, Alt and Meta are handled in onPress() when the device has a
        // distinct multi-touch panel.
        case Keyboard.KEYCODE_SHIFT:
            if (!distinctMultiTouch) handleShift();
            break;
        case Keyboard.KEYCODE_MODE_CHANGE:
            if (!distinctMultiTouch) changeKeyboardMode();
            break;
        case LatinKeyboardView.KEYCODE_CTRL_LEFT:
        case LatinKeyboardView.KEYCODE_ALT_LEFT:
        case LatinKeyboardView.KEYCODE_META_LEFT:
            if (!distinctMultiTouch) {
                final Modifier modifier = modifierOf(primaryCode);
                modifier.set(!modifier.on);
            }
            break;
        case LatinKeyboardView.KEYCODE_FN:
            if (sKeyboardSettings.fnKeyOpensNumpad) {
                // On the Fn layer (opened by a long press) a tap goes back to the letters.
                if (mModFn) {
                    setModFn(false);
                } else {
                    toggleNumberPad();
                }
            } else {
                // Fn switches panels on a tap (when lifted), like ?123; it isn't held like Shift.
                setModFn(!mModFn);
            }
            break;
        case LatinKeyboardView.KEYCODE_FN_LONGPRESS:
            // A long press does what a tap doesn't (setting "Fn key opens").
            if (sKeyboardSettings.fnKeyOpensNumpad) {
                setModFn(!mModFn);
            } else {
                toggleNumberPad();
            }
            break;
        case LatinKeyboardView.KEYCODE_NUMPAD_TOGGLE:
            toggleNumberPad();
            break;
        case Keyboard.KEYCODE_CANCEL:
            handleClose();
            break;
        case LatinKeyboardView.KEYCODE_OPTIONS:
            onOptionKeyPressed();
            break;
        case LatinKeyboardView.KEYCODE_OPTIONS_LONGPRESS:
            onOptionKeyLongPressed();
            break;
        case LatinKeyboardView.KEYCODE_EMOJI:
            showEmojiPanel();
            break;
        case LatinKeyboardView.KEYCODE_COMPOSE:
            mComposeMode = !mComposeMode;
            mComposeBuffer.clear();
            break;
        case LatinKeyboardView.KEYCODE_NEXT_LANGUAGE:
            toggleLanguage(false, true);
            break;
        case LatinKeyboardView.KEYCODE_PREV_LANGUAGE:
            toggleLanguage(false, false);
            break;
        case LatinKeyboardView.KEYCODE_VOICE:
            if (mVoiceRecognitionTrigger.isInstalled()) {
                mVoiceRecognitionTrigger.startVoiceRecognition();
            }
            break;
        case 9 /* Tab */:
            if (processMultiKey(primaryCode)) {
                break;
            }
            sendTab();
            break;
        case LatinKeyboardView.KEYCODE_ESCAPE:
            if (processMultiKey(primaryCode)) {
                break;
            }
            sendEscape();
            break;
        case LatinKeyboardView.KEYCODE_DPAD_UP:
        case LatinKeyboardView.KEYCODE_DPAD_DOWN:
        case LatinKeyboardView.KEYCODE_DPAD_LEFT:
        case LatinKeyboardView.KEYCODE_DPAD_RIGHT:
        case LatinKeyboardView.KEYCODE_DPAD_CENTER:
        case LatinKeyboardView.KEYCODE_HOME:
        case LatinKeyboardView.KEYCODE_END:
        case LatinKeyboardView.KEYCODE_PAGE_UP:
        case LatinKeyboardView.KEYCODE_PAGE_DOWN:
        case LatinKeyboardView.KEYCODE_FKEY_F1:
        case LatinKeyboardView.KEYCODE_FKEY_F2:
        case LatinKeyboardView.KEYCODE_FKEY_F3:
        case LatinKeyboardView.KEYCODE_FKEY_F4:
        case LatinKeyboardView.KEYCODE_FKEY_F5:
        case LatinKeyboardView.KEYCODE_FKEY_F6:
        case LatinKeyboardView.KEYCODE_FKEY_F7:
        case LatinKeyboardView.KEYCODE_FKEY_F8:
        case LatinKeyboardView.KEYCODE_FKEY_F9:
        case LatinKeyboardView.KEYCODE_FKEY_F10:
        case LatinKeyboardView.KEYCODE_FKEY_F11:
        case LatinKeyboardView.KEYCODE_FKEY_F12:
        case LatinKeyboardView.KEYCODE_FORWARD_DEL:
        case LatinKeyboardView.KEYCODE_INSERT:
        case LatinKeyboardView.KEYCODE_SYSRQ:
        case LatinKeyboardView.KEYCODE_BREAK:
        case LatinKeyboardView.KEYCODE_NUM_LOCK:
        case LatinKeyboardView.KEYCODE_SCROLL_LOCK:
            if (processMultiKey(primaryCode)) {
                break;
            }
            // send as plain keys, or as escape sequence if needed
            sendSpecialKey(-primaryCode);
            break;
        default:
            if (!mComposeMode && mDeadKeysActive && Character.getType(primaryCode) == Character.NON_SPACING_MARK) {
                if (!mDeadAccentBuffer.execute(primaryCode)) {
                    break; // pressing a dead key twice produces spacing equivalent
                }
                updateShiftKeyState(getCurrentInputEditorInfo());
                break;
            }
            if (processMultiKey(primaryCode)) {
                break;
            }
            if (primaryCode != ASCII_ENTER) {
                mJustAddedAutoSpace = false;
            }
            if (isWordSeparator(primaryCode)) {
                handleSeparator(primaryCode);
            } else {
                handleCharacter(primaryCode, keyCodes);
            }
            // Cancel the just reverted state
            mJustRevertedSeparator = null;
        }
        mKeyboardSwitcher.onKey(primaryCode);
        // Reset after any single keystroke
        mEnteredText = null;
    }

    public void onText(CharSequence text) {
        if (mEmojiSearch != null) {
            mEmojiSearch.type(text);
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null)
            return;
        if (mPredicting && text.length() == 1) {
            // If adding a single letter, treat it as a regular keystroke so
            // that completion works as expected.
            int c = text.charAt(0);
            if (!isWordSeparator(c)) {
                int[] codes = {c};
                handleCharacter(c, codes);
                return;
            }
        }
        ic.beginBatchEdit();
        if (mPredicting) {
            commitTyped(ic, true);
        }
        maybeRemovePreviousPeriod(text);
        ic.commitText(text, 1);
        ic.endBatchEdit();
        updateShiftKeyState(getCurrentInputEditorInfo());
        mKeyboardSwitcher.onKey(0); // dummy key code.
        mJustRevertedSeparator = null;
        mJustAddedAutoSpace = false;
        mEnteredText = text;
    }

    public void onCancel() {
        // User released a finger outside any key
        mKeyboardSwitcher.onCancelInput();
    }

    private void handleBackspace() {
        boolean deleteChar = false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || undoSpaceBeforeMarks(ic))
            return;

        ic.beginBatchEdit();

        if (mPredicting) {
            final int length = mComposing.length();
            if (length > 0) {
                mComposing.delete(length - 1, length);
                mWord.deleteLast();
                ic.setComposingText(mComposing, 1);
                if (mComposing.length() == 0) {
                    mPredicting = false;
                }
                postUpdateSuggestions();
            } else {
                ic.deleteSurroundingText(1, 0);
            }
        } else {
            deleteChar = true;
        }
        updateShiftKeyState(getCurrentInputEditorInfo());
        TextEntryState.backspace();
        if (TextEntryState.getState() == TextEntryState.State.UNDO_COMMIT) {
            revertLastWord(deleteChar);
            ic.endBatchEdit();
            return;
        } else if (mEnteredText != null
                && sameAsTextBeforeCursor(ic, mEnteredText)) {
            ic.deleteSurroundingText(mEnteredText.length(), 0);
        } else if (deleteChar) {
            if (mCandidateView != null
                    && mCandidateView.dismissAddToDictionaryHint()) {
                // Go back to the suggestion mode if the user canceled the
                // "Touch again to save".
                // NOTE: In gerenal, we don't revert the word when backspacing
                // from a manual suggestion pick. We deliberately chose a
                // different behavior only in the case of picking the first
                // suggestion (typed word). It's intentional to have made this
                // inconsistent with backspacing after selecting other
                // suggestions.
                revertLastWord(deleteChar);
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
                if (mDeleteCount > DELETE_ACCELERATE_AT) {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
                }
            }
        }
        mJustRevertedSeparator = null;
        ic.endBatchEdit();
    }

    // Number pad by hand (Fn key, long press on the number pad's *#( key). Fn is
    // switched off first, so the letters come back without the Fn layer.
    private void toggleNumberPad() {
        if (mModFn) setModFn(false);
        mKeyboardSwitcher.toggleNumberPad();
    }

    private void setModFn(boolean val) {
        mModFn = val;
        mKeyboardSwitcher.setFn(val);
        mCtrl.showIndicator();
        mAlt.showIndicator();
        mMeta.showIndicator();
    }

    private void startMultitouchShift() {
        int newState = Keyboard.SHIFT_ON;
        if (mKeyboardSwitcher.isAlphabetMode()) {
            mSavedShiftState = getShiftState();
            if (mSavedShiftState == Keyboard.SHIFT_LOCKED) newState = Keyboard.SHIFT_CAPS;
        }
        changeShift(newState);
    }

    private void commitMultitouchShift() {
        if (mKeyboardSwitcher.isAlphabetMode()) {
            changeShift(nextShiftState(mSavedShiftState));
        } // else do nothing, keyboard is already flipped
    }

    private void resetMultitouchShift() {
        int newState = Keyboard.SHIFT_OFF;
        if (mSavedShiftState == Keyboard.SHIFT_CAPS_LOCKED || mSavedShiftState == Keyboard.SHIFT_LOCKED) {
            newState = mSavedShiftState;
        }
        changeShift(newState);
    }

    private void resetShift() {
        changeShift(Keyboard.SHIFT_OFF);
    }

    private void handleShift() {
        changeShift(nextShiftState(getShiftState()));
    }

    private static int getCapsOrShiftLockState() {
        return sKeyboardSettings.capsLock ? Keyboard.SHIFT_CAPS_LOCKED : Keyboard.SHIFT_LOCKED;
    }
    
    // Rotate through shift states by successively pressing and releasing the Shift key.
    private static int nextShiftState(int prevState) {
        switch (prevState) {
        case Keyboard.SHIFT_OFF: return Keyboard.SHIFT_ON;
        case Keyboard.SHIFT_ON: return getCapsOrShiftLockState();
        default: return Keyboard.SHIFT_OFF;
        }
    }

    /** Sets Shift on the letters; elsewhere goes to the other symbols page. */
    private void changeShift(int newState) {
        if (mKeyboardSwitcher.isAlphabetMode()) {
            mKeyboardSwitcher.setShiftState(newState);
        } else {
            mKeyboardSwitcher.toggleShift();
        }
    }

    private void handleCharacter(int primaryCode, int[] keyCodes) {
        // A letter starts a new word, unless the cursor is in or next to one.
        if (!mPredicting && isAlphabet(primaryCode) && isPredictionOn()
                && !hasModifier() && !isCursorTouchingWord()) {
            mPredicting = true;
            mComposing.setLength(0);
            mWord.reset();
        }

        if (hasModifier()) {
            commitTyped(getCurrentInputConnection(), true); // sets mPredicting=false
        }

        if (mPredicting) {
            if (isShiftCapsMode()
                    && mKeyboardSwitcher.isAlphabetMode()
                    && mComposing.length() == 0) {
                // Show suggestions with initial caps if starting out shifted,
                // could be either auto-caps or manual shift.
                mWord.setFirstCharCapitalized(true);
            }
            mComposing.append((char) primaryCode);
            mWord.add(primaryCode, keyCodes);
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                // If it's the first letter, make note of auto-caps state
                if (mWord.size() == 1) {
                    mWord.setAutoCapitalized(getCursorCapsMode(ic,
                            getCurrentInputEditorInfo()) != 0);
                }
                ic.setComposingText(mComposing, 1);
            }
            postUpdateSuggestions();
        } else {
            sendModifiableKeyChar((char) primaryCode);
        }
        updateShiftKeyState(getCurrentInputEditorInfo(), Character.isLetterOrDigit(primaryCode));
        TextEntryState.typedCharacter((char) primaryCode,
                isWordSeparator(primaryCode));
    }

    private void handleSeparator(int primaryCode) {

        // Should dismiss the "Touch again to save" message when handling
        // separator
        if (mCandidateView != null
                && mCandidateView.dismissAddToDictionaryHint()) {
            postUpdateSuggestions();
        }

        boolean pickedDefault = false;
        // Handle separator
        InputConnection ic = getCurrentInputConnection();
        // Enter, Shift+space and keys with Ctrl, Alt or Meta are key events, which some apps (Compose)
        // handle at once while the edits of an open batch still wait: the word would come again
        // after the new line. So these keys get no batch.
        final boolean batch = ic != null && primaryCode != ASCII_ENTER && !hasModifier()
                && !(primaryCode == ASCII_SPACE && isShiftMod());
        if (batch) {
            ic.beginBatchEdit();
        }
        final boolean marksSpaced = !mPredicting && batch && primaryCode == ASCII_SPACE
                && spaceBeforeMarks(ic);
        if (mPredicting) {
            // In certain languages where single quote is a separator, it's
            // better
            // not to auto correct, but accept the typed word. For instance,
            // in Italian dov' should not be expanded to dove' because the
            // elision
            // requires the last vowel to be removed.
            if (mAutoCorrectOn
                    && primaryCode != '\''
                    && (mJustRevertedSeparator == null
                            || mJustRevertedSeparator.length() == 0
                            || mJustRevertedSeparator.charAt(0) != primaryCode)) {
                pickedDefault = pickDefaultSuggestion();
                // Picked the suggestion by the space key. We consider this
                // as "added an auto space" in autocomplete mode, but as manually
                // typed space in "quick fixes" mode.
                if (primaryCode == ASCII_SPACE) {
                    if (mAutoCorrectEnabled) {
                        mJustAddedAutoSpace = true;
                    } else {
                        TextEntryState.reset();
                    }
                }
            } else {
                commitTyped(ic, true);
            }
        }
        if (mJustAddedAutoSpace && primaryCode == ASCII_ENTER) {
            removeTrailingSpace();
            mJustAddedAutoSpace = false;
        }
        if (!marksSpaced) sendModifiableKeyChar((char) primaryCode);

        // Handle the case of ". ." -> " .." with auto-space if necessary
        // before changing the TextEntryState.
        if (TextEntryState.getState() == TextEntryState.State.PUNCTUATION_AFTER_ACCEPTED
                && primaryCode == ASCII_PERIOD) {
            reswapPeriodAndSpace();
        }

        TextEntryState.typedCharacter((char) primaryCode, true);
        if (TextEntryState.getState() == TextEntryState.State.PUNCTUATION_AFTER_ACCEPTED
                && primaryCode != ASCII_ENTER) {
            swapPunctuationAndSpace();
        } else if (isPredictionOn() && primaryCode == ASCII_SPACE) {
            doubleSpace();
        }
        if (pickedDefault) {
            TextEntryState.backToAcceptedDefault(mWord.getTypedWord());
        }
        updateShiftKeyState(getCurrentInputEditorInfo());
        if (batch) {
            ic.endBatchEdit();
        }
    }

    private void handleClose() {
        commitTyped(getCurrentInputConnection(), true);
        requestHideSelf(0);
        if (mKeyboardSwitcher != null) {
            LatinKeyboardView inputView = mKeyboardSwitcher.getInputView();
            if (inputView != null) {
                inputView.closing();
            }
        }
    }

    private void postUpdateSuggestions() {
        mHandler.removeMessages(MSG_UPDATE_SUGGESTIONS);
        mHandler.sendMessageDelayed(mHandler
                .obtainMessage(MSG_UPDATE_SUGGESTIONS), 100);
    }

    private boolean isPredictionOn() {
        return mPredictionOnForMode && isPredictionWanted();
    }

    private boolean isPredictionWanted() {
        return (mShowSuggestions || mSuggestionForceOn) && !suggestionsDisabled();
    }

    private boolean isCandidateStripVisible() {
        return isPredictionOn();
    }

    private void clearSuggestions() {
        setSuggestions(null, false, false, false);
    }

    private void setSuggestions(List<CharSequence> suggestions,
            boolean completions, boolean typedWordValid,
            boolean haveMinimalSuggestion) {

        if (mIsShowingHint) {
            setCandidatesViewShown(true);
            mIsShowingHint = false;
        }

        if (mCandidateView != null) {
            mCandidateView.setSuggestions(suggestions, completions,
                    typedWordValid, haveMinimalSuggestion);
        }
    }

    private void updateSuggestions() {
        LatinKeyboardView inputView = mKeyboardSwitcher.getInputView();
        ((LatinKeyboard) inputView.getKeyboard()).setPreferredLetters(null);

        // Check if we have a suggestion engine attached.
        if ((mSuggest == null || !isPredictionOn())) {
            return;
        }
        
        if (!mPredicting) {
            setNextSuggestions();
            return;
        }
        showSuggestions(mWord);
    }

    /** "Touch to correct words": suggestions for the finished word the cursor is in. */
    private void showTouchedWord() {
        if (mPredicting || !isPredictionOn()) return;
        final LatinKeyboardView inputView = mKeyboardSwitcher.getInputView();
        if (inputView == null || mSuggest == null) return;
        final String[] parts = wordAroundCursor();
        final String word = parts == null ? "" : parts[0] + parts[1];
        if (word.length() < 2 || !Character.isLetter(word.charAt(0))) {
            // The cursor left the word: back to the punctuation.
            if (mTouchedWord != null) setNextSuggestions();
            return;
        }
        final LatinKeyboard keyboard = (LatinKeyboard) inputView.getKeyboard();
        final WordComposer composer = new WordComposer();
        for (int i = 0; i < word.length(); i++) {
            composer.add(word.charAt(i), keyboard.codesNear(word.charAt(i)));
        }
        composer.setFirstCharCapitalized(Character.isUpperCase(word.charAt(0)));
        setSuggestions(mSuggest.getSuggestions(inputView, composer, false, null),
                false, isKnownWord(word), false);
        setCandidatesViewShown(true);
        mTouchedWord = word;
    }

    /** Puts the picked suggestion in the place of the touched word. */
    private void replaceTouchedWord(CharSequence suggestion) {
        final InputConnection ic = getCurrentInputConnection();
        final String[] parts = wordAroundCursor();
        final boolean unchanged = parts != null && (parts[0] + parts[1]).equals(mTouchedWord);
        mTouchedWord = null;
        if (unchanged) {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(parts[0].length(), parts[1].length());
            ic.commitText(suggestion, 1);
            ic.endBatchEdit();
            mSuggest.wordWritten(suggestion);
        }
        setNextSuggestions();
        updateShiftKeyState(getCurrentInputEditorInfo());
    }

    /** The parts of the word before and after the cursor; null if there is none to look at. */
    private String[] wordAroundCursor() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return null;
        final int max = BinaryDictionary.MAX_WORD_LENGTH;
        final CharSequence before = ic.getTextBeforeCursor(max, 0);
        final CharSequence after = ic.getTextAfterCursor(max, 0);
        if (before == null || after == null) return null;
        int start = before.length();
        while (start > 0 && isWordCharacter(before.charAt(start - 1))) start--;
        int end = 0;
        while (end < after.length() && isWordCharacter(after.charAt(end))) end++;
        if (before.length() - start + end >= max) return null; // not a normal word
        return new String[] { before.subSequence(start, before.length()).toString(),
                after.subSequence(0, end).toString() };
    }

    private void showSuggestions(WordComposer word) {
        mTouchedWord = null;
        // Suggest looks at the previous word for the first letter only, so ask the app only then.
        CharSequence prevWord = word.size() != 1 ? null : EditingUtil.getPreviousWord(
                getCurrentInputConnection(), mWordSeparators);
        List<CharSequence> stringList = mSuggest.getSuggestions(
                mKeyboardSwitcher.getInputView(), word, false, prevWord);

        int[] nextLettersFrequencies = mSuggest.getNextLettersFrequencies();

        ((LatinKeyboard) mKeyboardSwitcher.getInputView().getKeyboard())
                .setPreferredLetters(nextLettersFrequencies);

        boolean correctionAvailable = !mInputTypeNoAutoCorrect
                && mSuggest.hasMinimalCorrection();
        CharSequence typedWord = word.getTypedWord();
        // If we're in basic correct
        boolean typedWordValid = mSuggest.isValidWord(typedWord)
                || (preferCapitalization() && mSuggest.isValidWord(typedWord
                        .toString().toLowerCase()));
        if (mCorrectionMode == Suggest.CORRECTION_FULL) {
            correctionAvailable |= typedWordValid;
        }
        // Don't auto-correct words with multiple capital letter
        correctionAvailable &= !word.isMostlyCaps();

        showSuggestions(stringList, typedWord, typedWordValid,
                correctionAvailable);
    }

    private void showSuggestions(List<CharSequence> stringList,
            CharSequence typedWord, boolean typedWordValid,
            boolean correctionAvailable) {
        setSuggestions(stringList, false, typedWordValid, correctionAvailable);
        if (stringList.size() > 0) {
            if (correctionAvailable && !typedWordValid && stringList.size() > 1) {
                mBestWord = stringList.get(1);
            } else {
                mBestWord = typedWord;
            }
        } else {
            mBestWord = null;
        }
        setCandidatesViewShown(isCandidateStripVisible() || mCompletionOn);
    }

    private boolean pickDefaultSuggestion() {
        // Complete any pending candidate query first
        if (mHandler.hasMessages(MSG_UPDATE_SUGGESTIONS)) {
            mHandler.removeMessages(MSG_UPDATE_SUGGESTIONS);
            updateSuggestions();
        }
        if (mBestWord != null && mBestWord.length() > 0) {
            TextEntryState.acceptedDefault(mWord.getTypedWord());
            mJustAccepted = true;
            pickSuggestion(mBestWord);
            // Add the word to the auto dictionary if it's not a known word
            addToDictionaries(mBestWord, AutoDictionary.FREQUENCY_FOR_TYPED);
            return true;

        }
        return false;
    }

    public void pickSuggestionManually(int index, CharSequence suggestion) {
        suggestionFeedback();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.beginBatchEdit();
        }
        if (mCompletionOn && mCompletions != null && index >= 0
                && index < mCompletions.length) {
            CompletionInfo ci = mCompletions[index];
            if (ic != null) {
                ic.commitCompletion(ci);
            }
            mCommittedLength = suggestion.length();
            if (mCandidateView != null) {
                mCandidateView.clear();
            }
            updateShiftKeyState(getCurrentInputEditorInfo());
            if (ic != null) {
                ic.endBatchEdit();
            }
            return;
        }

        if (mTouchedWord != null) {
            replaceTouchedWord(suggestion);
            if (ic != null) ic.endBatchEdit();
            return;
        }

        // If this is a punctuation, apply it through the normal key press
        if (suggestion.length() == 1
                && (isWordSeparator(suggestion.charAt(0)) || isSuggestedPunctuation(suggestion
                        .charAt(0)))) {
            final char primaryCode = suggestion.charAt(0);
            onKey(primaryCode, new int[] { primaryCode },
                    LatinKeyboardBaseView.NOT_A_TOUCH_COORDINATE,
                    LatinKeyboardBaseView.NOT_A_TOUCH_COORDINATE);
            if (ic != null) {
                ic.endBatchEdit();
            }
            return;
        }
        mJustAccepted = true;
        pickSuggestion(suggestion);
        // Add the word to the auto dictionary if it's not a known word
        if (index == 0) {
            addToDictionaries(suggestion, AutoDictionary.FREQUENCY_FOR_PICKED);
        } else {
            addToBigramDictionary(suggestion, 1);
        }
        TextEntryState.acceptedSuggestion();
        // Follow it with a space
        if (mAutoSpace) {
            sendSpace();
            mJustAddedAutoSpace = true;
        }

        final boolean showingAddToDictionaryHint = index == 0
                && mCorrectionMode > 0 && !isKnownWord(suggestion);

        // Fool the state watcher so that a subsequent backspace will not do a revert.
        TextEntryState.typedCharacter((char) ASCII_SPACE, true);
        setNextSuggestions();
        if (showingAddToDictionaryHint) {
            mCandidateView.showAddToDictionaryHint(suggestion);
        }
        if (ic != null) {
            ic.endBatchEdit();
        }
    }

    /**
     * Commits the chosen word to the text field.
     *
     * @param suggestion
     *            the suggestion picked by the user to be committed to the text
     *            field
     */
    private void pickSuggestion(CharSequence suggestion) {
        LatinKeyboardView inputView = mKeyboardSwitcher.getInputView();
        mSuggest.wordWritten(suggestion);
        int shiftState = getShiftState();
        if (shiftState == Keyboard.SHIFT_LOCKED || shiftState == Keyboard.SHIFT_CAPS_LOCKED) {
            suggestion = suggestion.toString().toUpperCase(); // all UPPERCASE
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(suggestion, 1);
        }
        if (mWord.size() <= 1) mWord.reset();
        mPredicting = false;
        mCommittedLength = suggestion.length();
        ((LatinKeyboard) inputView.getKeyboard()).setPreferredLetters(null);
        setNextSuggestions();
        updateShiftKeyState(getCurrentInputEditorInfo());
    }

    /** Is it in one of the dictionaries, as written or in lower case? */
    private boolean isKnownWord(CharSequence word) {
        return mSuggest.isValidWord(word)
                || mSuggest.isValidWord(word.toString().toLowerCase());
    }

    private void setNextSuggestions() {
        mTouchedWord = null;
        setSuggestions(mSuggestPuncList, false, false, false);
    }

    private void addToDictionaries(CharSequence suggestion, int frequencyDelta) {
        checkAddToDictionary(suggestion, frequencyDelta, false);
    }

    private void addToBigramDictionary(CharSequence suggestion,
            int frequencyDelta) {
        checkAddToDictionary(suggestion, frequencyDelta, true);
    }

    /**
     * Adds to the UserBigramDictionary and/or AutoDictionary
     *
     * @param addToBigramDictionary
     *            true if it should be added to bigram dictionary if possible
     */
    private void checkAddToDictionary(CharSequence suggestion,
            int frequencyDelta, boolean addToBigramDictionary) {
        if (suggestion == null || suggestion.length() < 1)
            return;
        // Only auto-add to dictionary if auto-correct is ON. Otherwise we'll be
        // adding words in situations where the user or application really
        // didn't
        // want corrections enabled or learned.
        if (mCorrectionMode != Suggest.CORRECTION_FULL) return;
        if ((!addToBigramDictionary && mAutoDictionary.isValidWord(suggestion))
                || !isKnownWord(suggestion.toString())) {
            mAutoDictionary.addWord(suggestion.toString(), frequencyDelta);
        }

        if (mUserBigramDictionary != null) {
            CharSequence prevWord = EditingUtil.getPreviousWord(
                    getCurrentInputConnection(), mSentenceSeparators);
            if (!TextUtils.isEmpty(prevWord)) {
                mUserBigramDictionary.addBigrams(prevWord.toString(), suggestion.toString());
            }
        }
    }

    private boolean isCursorTouchingWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null)
            return false;
        return isWordCharacter(ic.getTextBeforeCursor(1, 0))
                || isWordCharacter(ic.getTextAfterCursor(1, 0));
    }

    private boolean isWordCharacter(CharSequence one) {
        return !TextUtils.isEmpty(one) && isWordCharacter(one.charAt(0));
    }

    private boolean isWordCharacter(char c) {
        return !isWordSeparator(c) && !isSuggestedPunctuation(c);
    }

    private boolean sameAsTextBeforeCursor(InputConnection ic, CharSequence text) {
        CharSequence beforeText = ic.getTextBeforeCursor(text.length(), 0);
        return TextUtils.equals(text, beforeText);
    }

    public void revertLastWord(boolean deleteChar) {
        final int length = mComposing.length();
        if (!mPredicting && length > 0) {
            final InputConnection ic = getCurrentInputConnection();
            mPredicting = true;
            mJustRevertedSeparator = ic.getTextBeforeCursor(1, 0);
            if (deleteChar)
                ic.deleteSurroundingText(1, 0);
            int toDelete = mCommittedLength;
            CharSequence toTheLeft = ic
                    .getTextBeforeCursor(mCommittedLength, 0);
            if (toTheLeft != null && toTheLeft.length() > 0
                    && isWordSeparator(toTheLeft.charAt(0))) {
                toDelete--;
            }
            ic.deleteSurroundingText(toDelete, 0);
            ic.setComposingText(mComposing, 1);
            TextEntryState.backspace();
            postUpdateSuggestions();
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            mJustRevertedSeparator = null;
        }
    }

    public boolean isWordSeparator(int code) {
        return mWordSeparators.contains(String.valueOf((char) code));
    }

    private boolean isSentenceSeparator(int code) {
        return mSentenceSeparators.contains(String.valueOf((char) code));
    }

    private void sendSpace() {
        sendModifiableKeyChar((char) ASCII_SPACE);
        updateShiftKeyState(getCurrentInputEditorInfo());
    }

    public boolean preferCapitalization() {
        return mWord.isFirstCharCapitalized();
    }

    void toggleLanguage(boolean reset, boolean next) {
        if (reset) {
            mLanguageSwitcher.reset();
        } else {
            if (next) {
                mLanguageSwitcher.next();
            } else {
                mLanguageSwitcher.prev();
            }
        }
        int currentKeyboardMode = mKeyboardSwitcher.getKeyboardMode();
        remakeKeyboards();
        mKeyboardSwitcher.setKeyboardMode(currentKeyboardMode, 0, mEnableVoice);
        initSuggest(mLanguageSwitcher.getInputLanguage());
        mLanguageSwitcher.persist();
        mAutoCapActive = mAutoCapPref && mLanguageSwitcher.allowAutoCap();
        mDeadKeysActive = mLanguageSwitcher.allowDeadKeys();
        updateShiftKeyState(getCurrentInputEditorInfo());
        setCandidatesViewShown(isPredictionOn());
    }

    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences,
            String key) {
        // Auto-backup of the settings (if set up), a minute after the last change.
        SettingsBackup.onSettingChanged(this, key);
        // The recent emoji list is saved on every emoji picked; nothing else uses it.
        if (EmojiData.PREF_RECENTS.equals(key)) return;
        mSettingsChanged = true;
        boolean needReload = false;
        Resources res = getResources();
        
        // Apply globally handled shared prefs
        sKeyboardSettings.sharedPreferenceChanged(sharedPreferences, key);
        if (sKeyboardSettings.hasFlag(GlobalKeyboardSettings.FLAG_PREF_NEED_RELOAD)) {
            needReload = true;
        }
        if (sKeyboardSettings.hasFlag(GlobalKeyboardSettings.FLAG_PREF_NEW_PUNC_LIST)) {
            initSuggestPuncList();
        }
        if (sKeyboardSettings.hasFlag(GlobalKeyboardSettings.FLAG_PREF_RECREATE_INPUT_VIEW)) {
            mKeyboardSwitcher.recreateInputView();
        }
        if (sKeyboardSettings.hasFlag(GlobalKeyboardSettings.FLAG_PREF_RESET_MODE_OVERRIDE)) {
            mKeyboardModeOverrideLandscape = 0;
            mKeyboardModeOverridePortrait = 0;
        }
        if (sKeyboardSettings.hasFlag(GlobalKeyboardSettings.FLAG_PREF_RESET_KEYBOARDS)) {
            toggleLanguage(true, true);
        }
        int unhandledFlags = sKeyboardSettings.unhandledFlags();
        if (unhandledFlags != GlobalKeyboardSettings.FLAG_PREF_NONE) {
            Log.w(TAG, "Not all flag settings handled, remaining=" + unhandledFlags);
        }

        if (PREF_CONTACTS_SUGGESTIONS.equals(key)) {
            updateContactsDictionary();
        } else if (Dictionaries.PREF_LANGUAGES.equals(key)) {
            loadDictionaries();
        } else if (PREF_SELECTED_LANGUAGES.equals(key)) {
            mLanguageSwitcher.loadLocales(sharedPreferences);
            mRefreshKeyboardRequired = true;
        } else if (PREF_KEYBOARD_NOTIFICATION.equals(key)) {
            mKeyboardNotification = sharedPreferences.getBoolean(
                    PREF_KEYBOARD_NOTIFICATION, res
                            .getBoolean(R.bool.default_keyboard_notification));
            setNotification(mKeyboardNotification);
        } else if (AppLanguage.PREF.equals(key) && mNotificationReceiver != null) {
            setNotification(false); // show it again in the new language
            setNotification(true);
        } else if (PREF_SUGGESTIONS_IN_LANDSCAPE.equals(key)) {
            mSuggestionsInLandscape = sharedPreferences.getBoolean(
                    PREF_SUGGESTIONS_IN_LANDSCAPE, res
                            .getBoolean(R.bool.default_suggestions_in_landscape));
            // Respect the suggestion settings in legacy Gingerbread mode,
            // in portrait mode, or if suggestions in landscape enabled.
            mSuggestionForceOff = false;
            mSuggestionForceOn = false;
            setCandidatesViewShown(isPredictionOn());
        } else if (PREF_SHOW_SUGGESTIONS.equals(key)) {
            mShowSuggestions = sharedPreferences.getBoolean(
                    PREF_SHOW_SUGGESTIONS, res.getBoolean(R.bool.default_suggestions));
            mSuggestionForceOff = false;
            mSuggestionForceOn = false;
            needReload = true;
        }

        updateKeyboardOptions();
        if (needReload) {
            mKeyboardSwitcher.makeKeyboards(true);
        }
    }

    /** Runs what a swipe or a volume key is set to; false if that's nothing. */
    private boolean doSwipeAction(String action) {
        if (TextUtils.isEmpty(action)) return false;
        switch (action) {
        case "none":
            return false;
        case "close":
            handleClose();
            break;
        case "settings":
            handleClose();
            openSettingsFromKey();
            break;
        case "suggestions":
            if (mSuggestionForceOn || mSuggestionForceOff) {
                mSuggestionForceOn = !mSuggestionForceOn;
                mSuggestionForceOff = !mSuggestionForceOn;
            } else if (isPredictionWanted()) {
                mSuggestionForceOff = true;
            } else {
                mSuggestionForceOn = true;
            }
            setCandidatesViewShown(isPredictionOn());
            break;
        case "lang_prev":
            toggleLanguage(false, false);
            break;
        case "lang_next":
            toggleLanguage(false, true);
            break;
        case "full_mode":
            if (isPortrait()) {
                mKeyboardModeOverridePortrait = (mKeyboardModeOverridePortrait + 1) % mNumKeyboardModes;
            } else {
                mKeyboardModeOverrideLandscape = (mKeyboardModeOverrideLandscape + 1) % mNumKeyboardModes;
            }
            toggleLanguage(true, true);
            break;
        case "extension":
            // The extra row on top (rows marked android:extension in the layouts)
            sKeyboardSettings.useExtension = !sKeyboardSettings.useExtension;
            reloadKeyboards();
            break;
        case "height_up":
            changeHeight(5);
            break;
        case "height_down":
            changeHeight(-5);
            break;
        default:
            Log.i(TAG, "Unsupported swipe action config: " + action);
        }
        return true;
    }

    /**
     * Makes the keyboard higher or lower for now; the height in the settings stays as it is
     * and comes back in restoreHeightAfterPause().
     */
    private void changeHeight(int percent) {
        if (isPortrait()) {
            sKeyboardSettings.heightPortrait =
                    GlobalKeyboardSettings.limitHeight(sKeyboardSettings.heightPortrait + percent);
        } else {
            sKeyboardSettings.heightLandscape =
                    GlobalKeyboardSettings.limitHeight(sKeyboardSettings.heightLandscape + percent);
        }
        mHeightChanged = true;
        reloadKeyboards();
        updateShiftKeyState(getCurrentInputEditorInfo());
    }

    /** Goes back to the height from the settings if the keyboard was closed for a while. */
    private void restoreHeightAfterPause() {
        final long closedAt = mClosedAt;
        mClosedAt = 0;
        if (!mHeightChanged || closedAt == 0
                || SystemClock.elapsedRealtime() - closedAt <= KEEP_HEIGHT_MS) return;
        mHeightChanged = false;
        sKeyboardSettings.loadHeights(PreferenceManager.getDefaultSharedPreferences(this));
        remakeKeyboards();
    }

    public boolean swipeRight() {
        return doSwipeAction(sKeyboardSettings.swipeRightAction);
    }

    public boolean swipeLeft() {
        return doSwipeAction(sKeyboardSettings.swipeLeftAction);
    }

    public boolean swipeDown() {
        return doSwipeAction(sKeyboardSettings.swipeDownAction);
    }

    public boolean swipeUp() {
        return doSwipeAction(sKeyboardSettings.swipeUpAction);
    }

    private Modifier modifierOf(int primaryCode) {
        switch (primaryCode) {
        case LatinKeyboardView.KEYCODE_CTRL_LEFT: return mCtrl;
        case LatinKeyboardView.KEYCODE_ALT_LEFT: return mAlt;
        case LatinKeyboardView.KEYCODE_META_LEFT: return mMeta;
        default: return null;
        }
    }

    public void onPress(int primaryCode) {
        if (mKeyboardSwitcher.isVibrateAndSoundFeedbackRequired()) {
            vibrate();
            playKeyClick(primaryCode);
        }
        if (mKeyboardSwitcher.hasDistinctMultitouch()) {
            final Modifier modifier = modifierOf(primaryCode);
            if (modifier != null) {
                modifier.onPress(getCurrentInputConnection());
                return;
            }
            if (primaryCode == Keyboard.KEYCODE_SHIFT) {
                mShiftKeyState.onPress();
                startMultitouchShift();
                return;
            }
            if (primaryCode == Keyboard.KEYCODE_MODE_CHANGE) {
                changeKeyboardMode();
                mKeyboardSwitcher.setAutoModeSwitchStateMomentary();
                return;
            }
        }
        mShiftKeyState.onOtherKeyPressed();
        mCtrl.state.onOtherKeyPressed();
        mAlt.state.onOtherKeyPressed();
        mMeta.state.onOtherKeyPressed();
    }

    // WARNING: Adding a chording modifier key? Make sure you also edit
    // PointerTracker.isModifierInternal(), otherwise it will force a release event instead of
    // chording.
    public void onRelease(int primaryCode) {
        // Reset any drag flags in the keyboard
        ((LatinKeyboard) mKeyboardSwitcher.getInputView().getKeyboard())
                .keyReleased();
        if (!mKeyboardSwitcher.hasDistinctMultitouch()) return;
        final Modifier modifier = modifierOf(primaryCode);
        if (modifier != null) {
            modifier.onRelease(getCurrentInputConnection());
        } else if (primaryCode == Keyboard.KEYCODE_SHIFT) {
            if (mShiftKeyState.isChording()) {
                resetMultitouchShift();
            } else {
                commitMultitouchShift();
            }
            mShiftKeyState.onRelease();
        } else if (primaryCode == Keyboard.KEYCODE_MODE_CHANGE) {
            // Snap back to the previous keyboard mode if the user chords the mode change key
            // and other key, then released the mode change key.
            if (mKeyboardSwitcher.isInChordingAutoModeSwitchState()) changeKeyboardMode();
        }
    }

    // receive ringer mode changes to detect silent mode
    private BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateRingerMode();
        }
    };

    // update flags for silent mode
    private void updateRingerMode() {
        if (mAudioManager == null) {
            mAudioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        }
        if (mAudioManager != null) {
            mSilentMode = (mAudioManager.getRingerMode() != AudioManager.RINGER_MODE_NORMAL);
        }
    }

    private float getKeyClickVolume() {
        if (mAudioManager == null) return 0.0f; // shouldn't happen
        
        // The volume calculations are poorly documented, this is the closest I could
        // find for explaining volume conversions:
        // http://developer.android.com/reference/android/media/MediaPlayer.html#setAuxEffectSendLevel(float)
        //
        //   Note that the passed level value is a raw scalar. UI controls should be scaled logarithmically:
        //   the gain applied by audio framework ranges from -72dB to 0dB, so an appropriate conversion 
        //   from linear UI input x to level is: x == 0 -> level = 0 0 < x <= R -> level = 10^(72*(x-R)/20/R)
        
        int method = sKeyboardSettings.keyClickMethod; // See click_method_values in strings.xml
        if (method == 0) return FX_VOLUME;
        
        float targetVol = sKeyboardSettings.keyClickVolume;

        if (method > 1) {
            // TODO(klausw): on some devices the media volume controls the click volume?
            // If that's the case, try to set a relative target volume.
            int mediaMax = mAudioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int mediaVol = mAudioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            float channelVol = (float) mediaVol / mediaMax;
            if (method == 2) {
                targetVol *= channelVol;
            } else if (method == 3) {
                if (channelVol == 0) return 0.0f; // Channel is silent, won't get audio
                targetVol = Math.min(targetVol / channelVol, 1.0f); // Cap at 1.0
            }
        }
        // Set absolute volume, treating the percentage as a logarithmic control
        float vol = (float) Math.pow(10.0, FX_VOLUME_RANGE_DB * (targetVol - 1) / 20);
        return vol;
    }
    
    private void playKeyClick(int primaryCode) {
        // if mAudioManager is null, we don't have the ringer state yet
        // mAudioManager will be set by updateRingerMode
        if (mAudioManager == null) {
            if (mKeyboardSwitcher.getInputView() != null) {
                updateRingerMode();
            }
        }
        if (mSoundOn && !mSilentMode) {
            // FIXME: Volume and enable should come from UI settings
            // FIXME: These should be triggered after auto-repeat logic
            int sound = AudioManager.FX_KEYPRESS_STANDARD;
            switch (primaryCode) {
            case Keyboard.KEYCODE_DELETE:
                sound = AudioManager.FX_KEYPRESS_DELETE;
                break;
            case ASCII_ENTER:
                sound = AudioManager.FX_KEYPRESS_RETURN;
                break;
            case ASCII_SPACE:
                sound = AudioManager.FX_KEYPRESS_SPACEBAR;
                break;
            }
            mAudioManager.playSoundEffect(sound, getKeyClickVolume());
        }
    }

    /** The suggestion row vibrates and clicks like a key, with the same settings. */
    private void suggestionFeedback() {
        vibrate();
        playKeyClick(0);
    }

    private void vibrate() {
        if (!mVibrateOn) {
            return;
        }
        vibrate(sKeyboardSettings.vibrateLen);
    }

    void vibrate(int len) {
        Vibrator v = getSystemService(Vibrator.class);
        if (v != null) {
            v.vibrate(android.os.VibrationEffect.createOneShot(
                    len, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
            return;
        }

        if (mKeyboardSwitcher.getInputView() != null) {
            mKeyboardSwitcher.getInputView().performHapticFeedback(
                    HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }
    
    /* package */void promoteToUserDictionary(String word, int frequency) {
        if (mUserDictionary.isValidWord(word))
            return;
        mUserDictionary.addWord(word, frequency);
    }

    /* package */WordComposer getCurrentWord() {
        return mWord;
    }

    /* package */boolean getPopupOn() {
        // No key preview bubble in e-ink mode: it would flash on every key press.
        return mPopupOn && !sKeyboardSettings.einkMode;
    }

    private void updateCorrectionMode() {
        mHasDictionary = mSuggest != null ? mSuggest.hasMainDictionary()
                : false;
        mAutoCorrectOn = (mAutoCorrectEnabled || mQuickFixes)
                && !mInputTypeNoAutoCorrect && mHasDictionary;
        mCorrectionMode = (mAutoCorrectOn && mAutoCorrectEnabled) ? Suggest.CORRECTION_FULL
                : (mAutoCorrectOn ? Suggest.CORRECTION_BASIC
                        : Suggest.CORRECTION_NONE);
        if (suggestionsDisabled()) {
            mAutoCorrectOn = false;
            mCorrectionMode = Suggest.CORRECTION_NONE;
        }
        if (mSuggest != null) {
            mSuggest.setCorrectionMode(mCorrectionMode);
        }
    }

    private void updateAutoTextEnabled(Locale systemLocale) {
        if (mSuggest == null)
            return;
        boolean different = !systemLocale.getLanguage().equalsIgnoreCase(
                mInputLocale.substring(0, 2));
        mSuggest.setAutoTextEnabled(!different && mQuickFixes);
    }

    private void loadSettings() {
        mSettingsChanged = false;
        // Get the settings preferences
        SharedPreferences sp = PreferenceManager
                .getDefaultSharedPreferences(this);
        mVibrateOn = sp.getBoolean(PREF_VIBRATE_ON, false);
        mSoundOn = sp.getBoolean(PREF_SOUND_ON, false);
        mPopupOn = sp.getBoolean(PREF_POPUP_ON, mResources
                .getBoolean(R.bool.default_popup_preview));
        mAutoCapPref = sp.getBoolean(PREF_AUTO_CAP, getResources().getBoolean(
                R.bool.default_auto_cap));
        mQuickFixes = sp.getBoolean(PREF_QUICK_FIXES, true);
        mTouchToCorrect = sp.getBoolean(PREF_TOUCH_TO_CORRECT,
                getResources().getBoolean(R.bool.default_recorrection_enabled));

        mShowSuggestions = sp.getBoolean(PREF_SHOW_SUGGESTIONS, mResources
                .getBoolean(R.bool.default_suggestions));

        final String voiceMode = sp.getString(PREF_VOICE_MODE,
                getString(R.string.voice_mode_main));
        boolean enableVoice = !voiceMode
                .equals(getString(R.string.voice_mode_off));
        boolean voiceOnPrimary = voiceMode
                .equals(getString(R.string.voice_mode_main));
        if (mKeyboardSwitcher != null
                && (enableVoice != mEnableVoice || voiceOnPrimary != mVoiceOnPrimary)) {
            mKeyboardSwitcher.setVoiceMode(enableVoice, voiceOnPrimary);
        }
        mEnableVoice = enableVoice;
        mVoiceOnPrimary = voiceOnPrimary;

        mAutoCorrectEnabled = sp.getBoolean(PREF_AUTO_COMPLETE, mResources
                .getBoolean(R.bool.enable_autocorrect))
                && mShowSuggestions;
        updateCorrectionMode();
        updateAutoTextEnabled(LocaleUtils.getLocale(mResources.getConfiguration()));
        mLanguageSwitcher.loadLocales(sp);
        mAutoCapActive = mAutoCapPref && mLanguageSwitcher.allowAutoCap();
        mDeadKeysActive = mLanguageSwitcher.allowDeadKeys();
    }

    private void initSuggestPuncList() {
        mSuggestPuncList = new ArrayList<CharSequence>();
        String suggestPuncs = sKeyboardSettings.suggestedPunctuation;
        String defaultPuncs = getResources().getString(R.string.suggested_punctuations_default);
        if (suggestPuncs.equals(defaultPuncs) || suggestPuncs.equals("")) {
            // Not user-configured, load the language-specific default.
            suggestPuncs = getResources().getString(R.string.suggested_punctuations);
        }
        if (suggestPuncs != null) {
            for (int i = 0; i < suggestPuncs.length(); i++) {
                mSuggestPuncList.add(suggestPuncs.subSequence(i, i + 1));
            }
        }
        setNextSuggestions();
    }

    private boolean isSuggestedPunctuation(int code) {
        return sKeyboardSettings.suggestedPunctuation.contains(String.valueOf((char) code));
    }

    public void changeKeyboardMode() {
        KeyboardSwitcher switcher = mKeyboardSwitcher;
        if (switcher.isAlphabetMode()) {
            mSavedShiftState = getShiftState();
        }
        switcher.toggleSymbols();
        if (switcher.isAlphabetMode()) {
            switcher.setShiftState(mSavedShiftState);
        }

        updateShiftKeyState(getCurrentInputEditorInfo());
    }

    @Override
    protected void dump(FileDescriptor fd, PrintWriter fout, String[] args) {
        super.dump(fd, fout, args);

        final Printer p = new PrintWriterPrinter(fout);
        p.println("LatinIME state :");
        p.println("  Keyboard mode = " + mKeyboardSwitcher.getKeyboardMode());
        p.println("  mComposing=" + mComposing.toString());
        p.println("  mPredictionOnForMode=" + mPredictionOnForMode);
        p.println("  mCorrectionMode=" + mCorrectionMode);
        p.println("  mPredicting=" + mPredicting);
        p.println("  mAutoCorrectOn=" + mAutoCorrectOn);
        p.println("  mAutoSpace=" + mAutoSpace);
        p.println("  mCompletionOn=" + mCompletionOn);
        p.println("  TextEntryState.state=" + TextEntryState.getState());
        p.println("  mSoundOn=" + mSoundOn);
        p.println("  mVibrateOn=" + mVibrateOn);
        p.println("  mPopupOn=" + mPopupOn);
        p.println("  sKeyboardSettings.popupDuration=" + sKeyboardSettings.popupDuration);
    }

    public void onAutoCompletionStateChanged(boolean isAutoCompletion) {
        mKeyboardSwitcher.onAutoCompletionStateChanged(isAutoCompletion);
    }

}
