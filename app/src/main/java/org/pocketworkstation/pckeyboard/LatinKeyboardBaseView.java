/*
 * Copyright (C) 2010 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.pocketworkstation.pckeyboard;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Paint.Align;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;

import org.pocketworkstation.pckeyboard.Keyboard.Key;

import android.os.Handler;
import android.os.Message;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.Log;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.widget.PopupWindow;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * A view that renders a virtual {@link LatinKeyboard}. It handles rendering of keys and
 * detecting key presses and touch movements.
 *
 * TODO: References to LatinKeyboard in this class should be replaced with ones to its base class.
 *
 * @attr ref R.styleable#LatinKeyboardBaseView_keyBackground
 * @attr ref R.styleable#LatinKeyboardBaseView_keyPreviewLayout
 * @attr ref R.styleable#LatinKeyboardBaseView_keyPreviewOffset
 * @attr ref R.styleable#LatinKeyboardBaseView_labelTextSize
 * @attr ref R.styleable#LatinKeyboardBaseView_keyTextSize
 * @attr ref R.styleable#LatinKeyboardBaseView_keyTextColor
 * @attr ref R.styleable#LatinKeyboardBaseView_verticalCorrection
 * @attr ref R.styleable#LatinKeyboardBaseView_popupLayout
 */
public class LatinKeyboardBaseView extends View implements PointerTracker.UIProxy {
    private static final String TAG = "HK/LatinKbdBaseView";

    public static final int NOT_A_TOUCH_COORDINATE = -1;

    public interface OnKeyboardActionListener {

        /**
         * Called when the user presses a key. This is sent before the
         * {@link #onKey} is called. For keys that repeat, this is only
         * called once.
         *
         * @param primaryCode
         *            the unicode of the key being pressed. If the touch is
         *            not on a valid key, the value will be zero.
         */
        void onPress(int primaryCode);

        /**
         * Called when the user releases a key. This is sent after the
         * {@link #onKey} is called. For keys that repeat, this is only
         * called once.
         *
         * @param primaryCode
         *            the code of the key that was released
         */
        void onRelease(int primaryCode);

        /**
         * Send a key press to the listener.
         *
         * @param primaryCode
         *            this is the key that was pressed
         * @param keyCodes
         *            the codes for all the possible alternative keys with
         *            the primary code being the first. If the primary key
         *            code is a single character such as an alphabet or
         *            number or symbol, the alternatives will include other
         *            characters that may be on the same key or adjacent
         *            keys. These codes are useful to correct for
         *            accidental presses of a key adjacent to the intended
         *            key.
         * @param x
         *            x-coordinate pixel of touched event. If onKey is not called by onTouchEvent,
         *            the value should be NOT_A_TOUCH_COORDINATE.
         * @param y
         *            y-coordinate pixel of touched event. If onKey is not called by onTouchEvent,
         *            the value should be NOT_A_TOUCH_COORDINATE.
         */
        void onKey(int primaryCode, int[] keyCodes, int x, int y);

        /**
         * Sends a sequence of characters to the listener.
         *
         * @param text
         *            the sequence of characters to be displayed.
         */
        void onText(CharSequence text);

        /**
         * Called when user released a finger outside any key.
         */
        void onCancel();

        /**
         * Called when the user quickly moves the finger from right to
         * left.
         */
        boolean swipeLeft();

        /**
         * Called when the user quickly moves the finger from left to
         * right.
         */
        boolean swipeRight();

        /**
         * Called when the user quickly moves the finger from up to down.
         */
        boolean swipeDown();

        /**
         * Called when the user quickly moves the finger from down to up.
         */
        boolean swipeUp();
    }

    // Timing constants
    private final int mKeyRepeatInterval;

    // Miscellaneous constants
    /* package */ static final int NOT_A_KEY = -1;
    private static final int NUMBER_HINT_VERTICAL_ADJUSTMENT_PIXEL = -1;

    // XML attribute
    private float mKeyTextSize;
    private float mLabelScale = 1.0f;
    private int mKeyTextColor;
    private int mKeyHintColor;
    private int mKeyCursorColor;
    private boolean mInvertSymbols;
    private boolean mRecolorSymbols;
    private Typeface mKeyTextStyle = Typeface.DEFAULT;
    private float mLabelTextSize;
    private int mShadowColor;
    private float mShadowRadius;
    private Drawable mKeyBackground;
    private int mBackgroundAlpha;
    private float mBackgroundDimAmount;
    private float mKeyHysteresisDistance;
    private float mVerticalCorrection;
    protected int mPreviewOffset;
    protected int mPreviewHeight;
    protected int mPopupLayout;

    // Main keyboard
    private Keyboard mKeyboard;
    private Key[] mKeys;
    // TODO this attribute should be gotten from Keyboard.
    private int mKeyboardVerticalGap;

    // Key preview popup
    protected TextView mPreviewText;
    protected PopupWindow mPreviewPopup;
    private Drawable mPreviewBackground;
    private Drawable mPreviewMoreBackground;
    protected int mPreviewTextSizeLarge;
    protected int[] mOffsetInWindow;
    protected int mOldPreviewKeyIndex = NOT_A_KEY;
    protected int mPopupDuration;
    protected boolean mShowPreview = true;
    protected int mPopupPreviewOffsetX;
    protected int mPopupPreviewOffsetY;
    protected int mWindowY;
    protected final int mDelayBeforePreview;
    protected final int mDelayBeforeSpacePreview;

    // Popup mini keyboard
    protected PopupWindow mMiniKeyboardPopup;
    protected LatinKeyboardBaseView mMiniKeyboard;
    protected View mMiniKeyboardContainer;
    protected View mMiniKeyboardParent;
    protected boolean mMiniKeyboardVisible;
    /** The key whose long press opened the popup, redrawn when it opens and closes. */
    private Key mMiniKeyboardOriginKey;
    protected final WeakHashMap<Key, Keyboard> mMiniKeyboardCacheMain = new WeakHashMap<Key, Keyboard>();
    protected final WeakHashMap<Key, Keyboard> mMiniKeyboardCacheShift = new WeakHashMap<Key, Keyboard>();
    protected final WeakHashMap<Key, Keyboard> mMiniKeyboardCacheCaps = new WeakHashMap<Key, Keyboard>();
    protected int mMiniKeyboardOriginX;
    protected int mMiniKeyboardOriginY;
    protected long mMiniKeyboardPopupTime;
    protected int[] mWindowOffset;
    protected final float mMiniKeyboardSlideAllowance;
    private MiniKeyboardKeyDetector mMiniKeyDetector;
    protected int mMiniKeyboardTrackerId;

    /** Listener for {@link OnKeyboardActionListener}. */
    private OnKeyboardActionListener mKeyboardActionListener;

    private final ArrayList<PointerTracker> mPointerTrackers = new ArrayList<PointerTracker>();
    private boolean mIgnoreMove = false;

    // TODO: Let the PointerTracker class manage this pointer queue
    private final PointerQueue mPointerQueue = new PointerQueue();

    private final boolean mHasDistinctMultitouch;
    private int mOldPointerCount = 1;

    protected KeyDetector mKeyDetector = new ProximityKeyDetector();

    // Swipe gesture detector
    private GestureDetector mGestureDetector;
    private final SwipeTracker mSwipeTracker = new SwipeTracker();
    private final int mSwipeThreshold;
    private final boolean mDisambiguateSwipe;

    // Drawing
    /** Notes if the keyboard just changed, so the key sizes are worked out again. */
    private boolean mKeyboardChanged;
    private final Paint mPaint;
    private final Paint mPaintHint;
    private final Rect mPadding;
    private final Rect mClipBounds = new Rect();
    private int mViewWidth;
    private int mSideInsetLeft = 0;
    // Key label text height in pixels, per font and text size (the label, small label and
    // hint fonts differ, so the size alone isn't enough).
    private final HashMap<Long, Integer> mTextHeightCache = new HashMap<Long, Integer>();
    // Label sizes depend only on the key sizes, so they are worked out once per keyboard
    // (see computeLabelSizes) instead of on every redraw.
    private boolean mLabelSizesValid = false;
    /** Text size of the letters layout and the view width it was computed for (Fn layer). */
    private float mLettersKeyTextSize;
    private int mLettersViewWidth;
    // Colour filters for recoloured symbols; the theme colours don't change, so made once.
    private PorterDuffColorFilter mIconColorFilter;
    private PorterDuffColorFilter mShadowColorFilter;
    // Shadows of recoloured icons, drawn once per icon and size and then reused.
    private final HashMap<Drawable, IconShadow> mIconShadows = new HashMap<Drawable, IconShadow>();

    private static final class IconShadow {
        final Bitmap bitmap;
        final int width, height, offsetX, offsetY;

        IconShadow(Bitmap bitmap, int width, int height, int offsetX, int offsetY) {
            this.bitmap = bitmap;
            this.width = width;
            this.height = height;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
        }
    }
    // Distance from horizontal center of the key, proportional to key label text height.
    private final float KEY_LABEL_VERTICAL_ADJUSTMENT_FACTOR = 0.55f;
    private final float KEY_LABEL_ALTHINT_HORIZONTAL_ADJUSTMENT_FACTOR = 0.70f;
    private final String KEY_LABEL_HEIGHT_REFERENCE_CHAR = "H";
    // The drawing method last applied to this view (see setRenderMode).
    private int mRenderMode = -1;

    private static final float[] INVERTING_MATRIX = {
            -1.f, 0, 0, 0, 255, // Red
            0, -1.f, 0, 0, 255, // Green
            0, 0, -1.f, 0, 255, // Blue
            0, 0, 0, 1.f, 0, // Alpha
    };
    private final ColorMatrixColorFilter mInvertingColorFilter = new ColorMatrixColorFilter(INVERTING_MATRIX);

    private final UIHandler mHandler = new UIHandler();

    class UIHandler extends Handler {
        UIHandler() {
            super(android.os.Looper.getMainLooper());
        }

        private static final int MSG_POPUP_PREVIEW = 1;
        private static final int MSG_DISMISS_PREVIEW = 2;
        private static final int MSG_REPEAT_KEY = 3;
        private static final int MSG_LONGPRESS_KEY = 4;

        private boolean mInKeyRepeat;

        @Override
        public void handleMessage(Message msg) {
            switch (msg.what) {
                case MSG_POPUP_PREVIEW:
                    showKey(msg.arg1, (PointerTracker)msg.obj);
                    break;
                case MSG_DISMISS_PREVIEW:
                    mPreviewPopup.dismiss();
                    break;
                case MSG_REPEAT_KEY: {
                    final PointerTracker tracker = (PointerTracker)msg.obj;
                    tracker.repeatKey(msg.arg1);
                    startKeyRepeatTimer(mKeyRepeatInterval, msg.arg1, tracker);
                    break;
                }
                case MSG_LONGPRESS_KEY: {
                    final PointerTracker tracker = (PointerTracker)msg.obj;
                    openPopupIfRequired(msg.arg1, tracker);
                    break;
                }
            }
        }

        public void popupPreview(long delay, int keyIndex, PointerTracker tracker) {
            removeMessages(MSG_POPUP_PREVIEW);
            if (mPreviewPopup.isShowing() && mPreviewText.getVisibility() == VISIBLE) {
                // Show right away, if it's already visible and finger is moving around
                showKey(keyIndex, tracker);
            } else {
                sendMessageDelayed(obtainMessage(MSG_POPUP_PREVIEW, keyIndex, 0, tracker),
                        delay);
            }
        }

        public void cancelPopupPreview() {
            removeMessages(MSG_POPUP_PREVIEW);
        }

        public void dismissPreview(long delay) {
            if (mPreviewPopup.isShowing()) {
                sendMessageDelayed(obtainMessage(MSG_DISMISS_PREVIEW), delay);
            }
        }

        public void cancelDismissPreview() {
            removeMessages(MSG_DISMISS_PREVIEW);
        }

        public void startKeyRepeatTimer(long delay, int keyIndex, PointerTracker tracker) {
            mInKeyRepeat = true;
            sendMessageDelayed(obtainMessage(MSG_REPEAT_KEY, keyIndex, 0, tracker), delay);
        }

        public void cancelKeyRepeatTimer() {
            mInKeyRepeat = false;
            removeMessages(MSG_REPEAT_KEY);
        }

        public boolean isInKeyRepeat() {
            return mInKeyRepeat;
        }

        public void startLongPressTimer(long delay, int keyIndex, PointerTracker tracker) {
            removeMessages(MSG_LONGPRESS_KEY);
            sendMessageDelayed(obtainMessage(MSG_LONGPRESS_KEY, keyIndex, 0, tracker), delay);
        }

        public void cancelLongPressTimer() {
            removeMessages(MSG_LONGPRESS_KEY);
        }

        public void cancelKeyTimers() {
            cancelKeyRepeatTimer();
            cancelLongPressTimer();
        }

        public void cancelAllMessages() {
            cancelKeyTimers();
            cancelPopupPreview();
            cancelDismissPreview();
        }
    }

    static class PointerQueue {
        private LinkedList<PointerTracker> mQueue = new LinkedList<PointerTracker>();

        public void add(PointerTracker tracker) {
            mQueue.add(tracker);
        }

        public int lastIndexOf(PointerTracker tracker) {
            LinkedList<PointerTracker> queue = mQueue;
            for (int index = queue.size() - 1; index >= 0; index--) {
                PointerTracker t = queue.get(index);
                if (t == tracker)
                    return index;
            }
            return -1;
        }

        public void releaseAllPointersOlderThan(PointerTracker tracker, long eventTime) {
            LinkedList<PointerTracker> queue = mQueue;
            int oldestPos = 0;
            for (PointerTracker t = queue.get(oldestPos); t != tracker; t = queue.get(oldestPos)) {
                if (t.isModifier()) {
                    oldestPos++;
                } else {
                    t.onUpEvent(t.getLastX(), t.getLastY(), eventTime);
                    t.setAlreadyProcessed();
                    queue.remove(oldestPos);
                }
                if (queue.isEmpty()) return;
            }
        }

        public void releaseAllPointersExcept(PointerTracker tracker, long eventTime) {
            for (PointerTracker t : mQueue) {
                if (t == tracker)
                    continue;
                t.onUpEvent(t.getLastX(), t.getLastY(), eventTime);
                t.setAlreadyProcessed();
            }
            mQueue.clear();
            if (tracker != null)
                mQueue.add(tracker);
        }

        public void remove(PointerTracker tracker) {
            mQueue.remove(tracker);
        }

        public boolean isInSlidingKeyInput() {
            for (final PointerTracker tracker : mQueue) {
                if (tracker.isInSlidingKeyInput())
                    return true;
            }
            return false;
        }
    }

    /**
     * Applies the "Drawing method" setting to this view: 1 = software (drawn by the CPU
     * into a bitmap), anything else = hardware (drawn by the GPU). Each view remembers its
     * own mode, so new views (theme change, long-press popups) get it too.
     */
    private void setRenderMode(int mode) {
        int layerType = mode == LAYER_TYPE_SOFTWARE ? LAYER_TYPE_SOFTWARE : LAYER_TYPE_NONE;
        if (layerType != mRenderMode) {
            setLayerType(layerType, null);
            mRenderMode = layerType;
        }
    }

    public LatinKeyboardBaseView(Context context, AttributeSet attrs) {
        this(context, attrs, R.attr.keyboardViewStyle);
    }

    public LatinKeyboardBaseView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);

        setRenderMode(LatinIME.sKeyboardSettings.renderMode);

        TypedArray a = context.obtainStyledAttributes(
                attrs, R.styleable.LatinKeyboardBaseView, defStyle, R.style.LatinKeyboardBaseView);

        int n = a.getIndexCount();
        for (int i = 0; i < n; i++) {
            int attr = a.getIndex(i);

            if (attr == R.styleable.LatinKeyboardBaseView_keyBackground) {
                mKeyBackground = a.getDrawable(attr);
            } else if (attr == R.styleable.LatinKeyboardBaseView_keyHysteresisDistance) {
                mKeyHysteresisDistance = a.getDimensionPixelOffset(attr, 0);
            } else if (attr == R.styleable.LatinKeyboardBaseView_verticalCorrection) {
                mVerticalCorrection = a.getDimensionPixelOffset(attr, 0);
            } else if (attr == R.styleable.LatinKeyboardBaseView_keyTextSize) {
                mKeyTextSize = a.getDimensionPixelSize(attr, 18);
            } else if (attr == R.styleable.LatinKeyboardBaseView_keyTextColor) {
                mKeyTextColor = a.getColor(attr, 0xFF000000);
            } else if (attr == R.styleable.LatinKeyboardBaseView_keyHintColor) {
                mKeyHintColor = a.getColor(attr, 0xFFBBBBBB);
            } else if (attr == R.styleable.LatinKeyboardBaseView_keyCursorColor) {
                mKeyCursorColor = a.getColor(attr, 0xFF000000);
            } else if (attr == R.styleable.LatinKeyboardBaseView_invertSymbols) {
                mInvertSymbols = a.getBoolean(attr, false);
            } else if (attr == R.styleable.LatinKeyboardBaseView_recolorSymbols) {
                mRecolorSymbols = a.getBoolean(attr, false);
            } else if (attr == R.styleable.LatinKeyboardBaseView_labelTextSize) {
                mLabelTextSize = a.getDimensionPixelSize(attr, 14);
            } else if (attr == R.styleable.LatinKeyboardBaseView_shadowColor) {
                mShadowColor = a.getColor(attr, 0);
            } else if (attr == R.styleable.LatinKeyboardBaseView_shadowRadius) {
                mShadowRadius = a.getFloat(attr, 0f);
            } else if (attr == R.styleable.LatinKeyboardBaseView_backgroundDimAmount) {
                // TODO: Use Theme (android.R.styleable.Theme_backgroundDimAmount)
                mBackgroundDimAmount = a.getFloat(attr, 0.5f);
            } else if (attr == R.styleable.LatinKeyboardBaseView_backgroundAlpha) {
                mBackgroundAlpha = a.getInteger(attr, 255);
            } else if (attr == R.styleable.LatinKeyboardBaseView_keyTextStyle) {
                int textStyle = a.getInt(attr, 0);
                switch (textStyle) {
                    case 0:
                        mKeyTextStyle = Typeface.DEFAULT;
                        break;
                    case 1:
                        mKeyTextStyle = Typeface.DEFAULT_BOLD;
                        break;
                    default:
                        mKeyTextStyle = Typeface.defaultFromStyle(textStyle);
                        break;
                }
            }
        }
        a.recycle();

        final Resources res = getResources();

        mShowPreview = false;
        mDelayBeforePreview = res.getInteger(R.integer.config_delay_before_preview);
        mDelayBeforeSpacePreview = res.getInteger(R.integer.config_delay_before_space_preview);

        mPopupLayout = 0;

        mPaint = new Paint();
        mPaint.setAntiAlias(true);
        mPaint.setTextAlign(Align.CENTER);
        mPaint.setAlpha(255);

        mPaintHint = new Paint();
        mPaintHint.setAntiAlias(true);
        mPaintHint.setTextAlign(Align.RIGHT);
        mPaintHint.setAlpha(255);
        mPaintHint.setTypeface(Typeface.DEFAULT_BOLD);

        mPadding = new Rect(0, 0, 0, 0);
        mKeyBackground.getPadding(mPadding);

        mSwipeThreshold = (int) (10 * res.getDisplayMetrics().density);
        // TODO: Refer frameworks/base/core/res/res/values/config.xml
        // TODO(klausw): turn off mDisambiguateSwipe if no swipe actions are set?
        mDisambiguateSwipe = res.getBoolean(R.bool.config_swipeDisambiguation);
        mMiniKeyboardSlideAllowance = res.getDimension(R.dimen.mini_keyboard_slide_allowance);

        GestureDetector.SimpleOnGestureListener listener =
                new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent me1, MotionEvent me2, float velocityX,
                    float velocityY) {
                final float absX = Math.abs(velocityX);
                final float absY = Math.abs(velocityY);
                float deltaX = me2.getX() - me1.getX();
                float deltaY = me2.getY() - me1.getY();
                mSwipeTracker.computeCurrentVelocity(1000);
                final float endingVelocityX = mSwipeTracker.getXVelocity();
                final float endingVelocityY = mSwipeTracker.getYVelocity();
                // Calculate swipe distance threshold based on screen width & height,
                // taking the smaller distance.
                int travelX = getWidth() / 3;
                int travelY = getHeight() / 3;
                int travelMin = Math.min(travelX, travelY);
                if (velocityX > mSwipeThreshold && absY < absX && deltaX > travelMin) {
                    if (mDisambiguateSwipe && endingVelocityX >= velocityX / 4) {
                        if (swipeRight()) return true;
                    }
                } else if (velocityX < -mSwipeThreshold && absY < absX && deltaX < -travelMin) {
                    if (mDisambiguateSwipe && endingVelocityX <= velocityX / 4) {
                        if (swipeLeft()) return true;
                    }
                } else if (velocityY < -mSwipeThreshold && absX < absY && deltaY < -travelMin) {
                    if (mDisambiguateSwipe && endingVelocityY <= velocityY / 4) {
                        if (swipeUp()) return true;
                    }
                } else if (velocityY > mSwipeThreshold && absX < absY / 2 && deltaY > travelMin) {
                    if (mDisambiguateSwipe && endingVelocityY >= velocityY / 4) {
                        if (swipeDown()) return true;
                    }
                }
                return false;
            }
        };

        final boolean ignoreMultitouch = true;
        mGestureDetector = new GestureDetector(getContext(), listener, null, ignoreMultitouch);
        mGestureDetector.setIsLongpressEnabled(false);

        mHasDistinctMultitouch = context.getPackageManager()
                .hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_DISTINCT);
        mKeyRepeatInterval = res.getInteger(R.integer.config_key_repeat_interval);
    }

    /** True for a keyboard whose hints always show, whatever the hint setting (number pad). */
    protected boolean alwaysShowHints() {
        return false;
    }

    private boolean showHints7Bit() {
        return LatinIME.sKeyboardSettings.hintMode >= 1 || alwaysShowHints();
    }

    private boolean showHintsAll() {
        return LatinIME.sKeyboardSettings.hintMode >= 2;
    }

    public void setOnKeyboardActionListener(OnKeyboardActionListener listener) {
        mKeyboardActionListener = listener;
        for (PointerTracker tracker : mPointerTrackers) {
            tracker.setOnKeyboardActionListener(listener);
        }
    }

    /**
     * Returns the {@link OnKeyboardActionListener} object.
     * @return the listener attached to this keyboard
     */
    protected OnKeyboardActionListener getOnKeyboardActionListener() {
        return mKeyboardActionListener;
    }

    /**
     * Attaches a keyboard to this view. The keyboard can be switched at any time and the
     * view will re-layout itself to accommodate the keyboard.
     * @see Keyboard
     * @see #getKeyboard()
     * @param keyboard the keyboard to display in this view
     */
    public void setKeyboard(Keyboard keyboard) {
        if (mKeyboard != null) {
            dismissKeyPreview();
        }
        // Remove any pending messages, except dismissing preview
        mHandler.cancelKeyTimers();
        mHandler.cancelPopupPreview();
        mKeyboard = keyboard;
        // Disable correctionX and correctionY, it doesn't seem to work as intended.
        // Keys are drawn shifted right by mSideInsetLeft (see setSideInsetLeft), so touches
        // are shifted back by the same amount to find the key under the finger.
        mKeys = mKeyDetector.setKeyboard(keyboard, -mSideInsetLeft, 0);
        mKeyboardVerticalGap = (int)getResources().getDimension(R.dimen.key_bottom_gap);
        for (PointerTracker tracker : mPointerTrackers) {
            tracker.setKeyboard(mKeys, mKeyHysteresisDistance);
        }
        mLabelScale = LatinIME.sKeyboardSettings.labelScalePref;
        requestLayout();
        mKeyboardChanged = true;
        invalidateAllKeys();
        computeProximityThreshold(keyboard);
        clearMiniKeyboardCaches();
        mLabelSizesValid = false;
        mIconShadows.clear();
        setRenderMode(LatinIME.sKeyboardSettings.renderMode);
        mIgnoreMove = true;
    }
    
    /** The key background of the current theme, to draw the emoji panel's keys alike. */
    public Drawable.ConstantState getKeyBackgroundState() {
        return mKeyBackground == null ? null : mKeyBackground.getConstantState();
    }

    /** The color of the key labels in the current theme (used by the emoji panel). */
    public int getKeyTextColor() {
        return mKeyTextColor;
    }

    /**
     * Space on the left that belongs to a navigation bar on the left side of the screen.
     * The keys are drawn to the right of it (via the view's left padding), and touch
     * positions are corrected to match.
     */
    public void setSideInsetLeft(int inset) {
        if (inset == mSideInsetLeft) return;
        mSideInsetLeft = inset;
        if (mKeyboard != null) setKeyboard(mKeyboard);
    }

    /**
     * Returns the current keyboard being displayed by this view.
     * @return the currently attached keyboard
     * @see #setKeyboard(Keyboard)
     */
    public Keyboard getKeyboard() {
        return mKeyboard;
    }

    /**
     * Return whether the device has distinct multi-touch panel.
     * @return true if the device has distinct multi-touch panel.
     */
    public boolean hasDistinctMultitouch() {
        return mHasDistinctMultitouch;
    }

    /**
     * Sets the state of the shift key of the keyboard, if any.
     * @param shiftState whether or not to enable the state of the shift key
     * @return true if the shift key state changed, false if there was no change
     */
    public boolean setShiftState(int shiftState) {
        if (mKeyboard != null) {
            if (!LatinIME.sKeyboardSettings.einkMode || mKeys == null || mKeys.length == 0) {
                if (mKeyboard.setShiftState(shiftState)) {
                    // The whole keyboard probably needs to be redrawn
                    invalidateAllKeys();
                    return true;
                }
                return false;
            }
            // E-ink mode: redraw only the keys that look different after the change
            // (letters, Shift itself), so digits, Ctrl, Space etc. don't flash.
            final Key[] keys = mKeys;
            final String[] before = new String[keys.length];
            for (int i = 0; i < keys.length; i++) before[i] = keyLook(keys[i]);
            if (mKeyboard.setShiftState(shiftState)) {
                for (int i = 0; i < keys.length; i++) {
                    if (!before[i].equals(keyLook(keys[i]))) invalidateKey(keys[i]);
                }
                return true;
            }
        }
        return false;
    }

    /** Everything about a key that its drawing depends on and that Shift can change. */
    private static String keyLook(Key key) {
        return key.getCaseLabel() + '\u0000' + key.isShifted() + '\u0000'
                + java.util.Arrays.toString(key.getCurrentDrawableState()) + '\u0000'
                + System.identityHashCode(key.icon);
    }

    public void setCtrlIndicator(boolean active) {
        if (mKeyboard != null) {
            invalidateKey(mKeyboard.setCtrlIndicator(active));
        }
    }
    
    public void setAltIndicator(boolean active) {
        if (mKeyboard != null) {
            invalidateKey(mKeyboard.setAltIndicator(active));
        }
    }

    public void setMetaIndicator(boolean active) {
        if (mKeyboard != null) {
            invalidateKey(mKeyboard.setMetaIndicator(active));
        }
    }

    /**
     * Returns the state of the shift key of the keyboard, if any.
     * @return true if the shift is in a pressed state, false otherwise. If there is
     * no shift key on the keyboard or there is no keyboard attached, it returns false.
     */
    public int getShiftState() {
        if (mKeyboard != null) {
            return mKeyboard.getShiftState();
        }
        return Keyboard.SHIFT_OFF;
    }
    
    public boolean isShiftCaps() {
        return getShiftState() != Keyboard.SHIFT_OFF;
    }

    public boolean isShiftAll() {
        int state = getShiftState();
        if (LatinIME.sKeyboardSettings.shiftLockModifiers) {
            return state == Keyboard.SHIFT_ON || state == Keyboard.SHIFT_LOCKED;
        } else {
            return state == Keyboard.SHIFT_ON;            
        }
    }

    /**
     * Enables or disables the key feedback popup. This is a popup that shows a magnified
     * version of the depressed key. By default the preview is enabled.
     * @param previewEnabled whether or not to enable the key feedback popup
     */
    public void setPreviewEnabled(boolean previewEnabled) {
        mShowPreview = previewEnabled;
    }

    /**
     * Sets for how long the key feedback popup is shown.
     * By default the preview lasts 10ms.
     * @param popupDuration the duration in ms to show the key feedback popup
     */
    public void setPreviewDuration(int popupDuration) { mPopupDuration = popupDuration; }

    public void setPopupParent(View v) {
        mMiniKeyboardParent = v;
    }

    public void setPopupOffset(int x, int y) {
        mPopupPreviewOffsetX = x;
        mPopupPreviewOffsetY = y;
        if (mPreviewPopup != null) mPreviewPopup.dismiss();
    }

    /**
     * When enabled, calls to {@link OnKeyboardActionListener#onKey} will include key
     * codes for adjacent keys.  When disabled, only the primary key code will be
     * reported.
     * @param enabled whether or not the proximity correction is enabled
     */
    public void setProximityCorrectionEnabled(boolean enabled) {
        mKeyDetector.setProximityCorrectionEnabled(enabled);
    }

    @Override
    public void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // Round up a little
        if (mKeyboard == null) {
            setMeasuredDimension(
                    getPaddingLeft() + getPaddingRight(), getPaddingTop() + getPaddingBottom());
        } else {
            int width = mKeyboard.getMinWidth() + getPaddingLeft() + getPaddingRight();
            setMeasuredDimension(
                    width, mKeyboard.getHeight() + getPaddingTop() + getPaddingBottom());
        }
    }

    /**
     * Compute the average distance between adjacent keys (horizontally and vertically)
     * and square it to get the proximity threshold. We use a square here and in computing
     * the touch distance from a key's center to avoid taking a square root.
     * @param keyboard
     */
    private void computeProximityThreshold(Keyboard keyboard) {
        if (keyboard == null) return;
        final Key[] keys = mKeys;
        if (keys == null) return;
        int length = keys.length;
        int dimensionSum = 0;
        for (int i = 0; i < length; i++) {
            Key key = keys[i];
            dimensionSum += Math.min(key.width, key.height + mKeyboardVerticalGap) + key.gap;
        }
        if (dimensionSum < 0 || length == 0) return;
        mKeyDetector.setProximityThreshold((int) (dimensionSum * 1.4f / length));
    }

    @Override
    public void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        mViewWidth = w;
        mLabelSizesValid = false;
    }

    private int getLabelHeight(Paint paint, int labelSize) {
        Typeface typeface = paint.getTypeface();
        long cacheKey = ((long) System.identityHashCode(typeface) << 32) | (labelSize & 0xFFFFFFFFL);
        Integer labelHeightValue = mTextHeightCache.get(cacheKey);
        if (labelHeightValue != null) {
            return labelHeightValue;
        } else {
            Rect textBounds = new Rect();
            paint.getTextBounds(KEY_LABEL_HEIGHT_REFERENCE_CHAR, 0, 1, textBounds);
            int labelHeight = textBounds.height();
            mTextHeightCache.put(cacheKey, labelHeight);
            return labelHeight;
        }
    }

    /**
     * Label text sizes: 60% of the median key's smaller side (labels like "Done": 3/4 of that).
     * The Fn layer has fewer, wider keys; it reuses the letters' sizes (same view width), so
     * keys both layers share (Esc, Ctrl, Del...) look the same.
     */
    private void computeLabelSizes(Key[] keys) {
        final int keyCount = keys.length;
        if (keyCount == 0) return;
        final LatinKeyboard latin = mKeyboard instanceof LatinKeyboard ? (LatinKeyboard) mKeyboard : null;
        if (latin != null && latin.isFnLayer() && mLettersKeyTextSize > 0
                && mLettersViewWidth == mViewWidth) {
            mKeyTextSize = mLettersKeyTextSize;
            mLabelTextSize = mKeyTextSize * 3 / 4;
            mLabelSizesValid = true;
            return;
        }
        int[] widths = new int[keyCount];
        int[] heights = new int[keyCount];
        for (int i = 0; i < keyCount; i++) {
            widths[i] = keys[i].width;
            heights[i] = keys[i].height;
        }
        java.util.Arrays.sort(widths);
        java.util.Arrays.sort(heights);
        int medianKeyWidth = widths[keyCount / 2];
        int medianKeyHeight = heights[keyCount / 2];
        mKeyTextSize = Math.min(medianKeyHeight * 6 / 10, medianKeyWidth * 6 / 10);
        mLabelTextSize = mKeyTextSize * 3 / 4;
        mLabelSizesValid = true;
        if (latin != null && latin.isLettersFullOrCompact()) {
            mLettersKeyTextSize = mKeyTextSize;
            mLettersViewWidth = mViewWidth;
        }
    }

    private Paint mShadowPaint;

    /** The blurred shadow of an icon, made the first time it's drawn at this size. */
    private IconShadow iconShadow(Drawable icon, int width, int height) {
        IconShadow shadow = mIconShadows.get(icon);
        if (shadow != null && shadow.width == width && shadow.height == height) return shadow;
        Paint blurPaint = new Paint();
        blurPaint.setMaskFilter(new BlurMaskFilter(mShadowRadius, BlurMaskFilter.Blur.OUTER));
        Bitmap tmpIcon = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        icon.draw(new Canvas(tmpIcon));
        int[] offsets = new int[2];
        Bitmap shadowBitmap = tmpIcon.extractAlpha(blurPaint, offsets);
        tmpIcon.recycle();
        shadow = new IconShadow(shadowBitmap, width, height, offsets[0], offsets[1]);
        mIconShadows.put(icon, shadow);
        return shadow;
    }

    @Override
    public void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mKeyboard == null) return;
        if (mKeyboardChanged) {
            // No invalidate() here: a new keyboard is always drawn completely.
            mKeyboard.setKeyboardWidth(mViewWidth);
            mKeyboardChanged = false;
            mLabelSizesValid = false;
            mIconShadows.clear();
        }
        // Scale the key labels based on the median key size (worked out once per keyboard).
        if (!mLabelSizesValid) computeLabelSizes(mKeys);

        mPaintHint.setColor(mKeyHintColor);
        if (mRecolorSymbols && !mInvertSymbols && mIconColorFilter == null) {
            mIconColorFilter = new PorterDuffColorFilter(mKeyTextColor, PorterDuff.Mode.SRC_ATOP);
            mShadowColorFilter = new PorterDuffColorFilter(mShadowColor, PorterDuff.Mode.SRC_ATOP);
        }

        final int paddingLeft = getPaddingLeft();
        final int paddingTop = getPaddingTop();
        // Hardware drawing: the whole view. Software drawing: the area that changed.
        canvas.getClipBounds(mClipBounds);
        for (Key key : mKeys) {
            final int x = key.x + paddingLeft;
            final int y = key.y + paddingTop;
            if (!mClipBounds.intersects(x, y, x + key.width, y + key.height)) continue;
            canvas.translate(x, y);
            drawKey(canvas, key);
            canvas.translate(-x, -y);
        }

        // Overlay a dark rectangle to dim the keyboard (not in e-ink mode, where the dim
        // amount is 0)
        if (mMiniKeyboardVisible && mBackgroundDimAmount > 0f) {
            mPaint.setColor((int) (mBackgroundDimAmount * 0xFF) << 24);
            canvas.drawRect(0, 0, getWidth(), getHeight(), mPaint);
        }
        if (LatinIME.sKeyboardSettings.showTouchPos) drawTouchPoints(canvas);
    }

    /** Draws one key; the canvas is already moved to its top left corner. */
    private void drawKey(Canvas canvas, Key key) {
        drawKeyBackground(canvas, key);
        // The letter in upper case if Shift is on
        final String label = key.getCaseLabel();
        if (label != null) drawLabelAndHints(canvas, key, label);
        // Usually there's no icon next to a label, except for number and popup hints.
        if (key.icon != null && (label == null || shouldDrawLabelAndIcon(key))) {
            drawIcon(canvas, key);
        }
    }

    private void drawKeyBackground(Canvas canvas, Key key) {
        final Drawable background = mKeyBackground;
        background.setState(key.getCurrentDrawableState());
        float yscale = 1.0f;
        final Rect bounds = background.getBounds();
        if (key.width != bounds.right || key.height != bounds.bottom) {
            int minHeight = background.getMinimumHeight();
            if (minHeight > key.height) {
                yscale = (float) key.height / minHeight;
                background.setBounds(0, 0, key.width, minHeight);
            } else {
                background.setBounds(0, 0, key.width, key.height);
            }
        }
        if (mBackgroundAlpha != 255) background.setAlpha(mBackgroundAlpha);
        if (yscale != 1.0f) {
            canvas.save();
            canvas.scale(1.0f, yscale);
            background.draw(canvas);
            canvas.restore();
        } else {
            background.draw(canvas);
        }
    }

    private void drawLabelAndHints(Canvas canvas, Key key, String label) {
        final Paint paint = mPaint;
        final Rect padding = mPadding;
        // For characters, use large font. For labels like "Done", use small font.
        final boolean isWord = label.length() > 1 && key.codes.length < 2;
        paint.setColor(key.isCursor ? mKeyCursorColor : mKeyTextColor);
        paint.setTypeface(isWord ? Typeface.DEFAULT : mKeyTextStyle);
        paint.setFakeBoldText(key.isCursor);
        int labelSize = (int) ((isWord ? mLabelTextSize : mKeyTextSize) * mLabelScale);
        paint.setTextSize(labelSize);
        // Words (ABC, NumL, SyRq...) shrink to fit 3/4 of the key's width.
        if (isWord) labelSize = fitText(paint, label, labelSize, key, 0.75f);
        final int labelHeight = getLabelHeight(paint, labelSize);

        // The hints go behind the main label: the shifted character (or a word like 123) in
        // the corner, and a second one below it.
        String hint = key.getHintLabel(showHints7Bit(), showHintsAll());
        final boolean showHint = !hint.isEmpty() && !(key.isShifted() && key.shiftLabel != null
                && hint.charAt(0) == key.shiftLabel.charAt(0));
        if (showHint) drawHint(canvas, key, hint, 12);
        String altHint = key.getAltHintLabel(showHints7Bit(), showHintsAll());
        final boolean showAltHint = !altHint.isEmpty() && !key.isShifted();
        if (showAltHint) drawHint(canvas, key, altHint, hint.isEmpty() ? 12 : 26);

        // Draw main key label, centred. With a second (lower) hint the label only moves
        // left as far as it must to clear the hints (narrow keys), never on wide keys.
        int centerX = (key.width + padding.left - padding.right) / 2;
        if (showAltHint) {
            final float hintWidth = Math.max(mPaintHint.measureText(altHint),
                    hint.isEmpty() ? 0f : mPaintHint.measureText(hint));
            final float room = key.width - padding.right - hintWidth - hintWidth / 2
                    - paint.measureText(label) / 2;
            if (centerX > room) {
                centerX = Math.max(Math.round(room),
                        Math.round(centerX * KEY_LABEL_ALTHINT_HORIZONTAL_ADJUSTMENT_FACTOR));
            }
        }
        final int centerY = (key.height + padding.top - padding.bottom) / 2;
        final float baseline = centerY + labelHeight * KEY_LABEL_VERTICAL_ADJUSTMENT_FACTOR;
        paint.setShadowLayer(mShadowRadius, 0, 0, mShadowColor);
        drawText(canvas, label, key.isDeadKey(), centerX, baseline, paint);
        paint.setShadowLayer(0, 0, 0, 0);
        if (key.isCursor) {
            // poor man's bold
            canvas.drawText(label, centerX + 0.5f, baseline, paint);
            canvas.drawText(label, centerX - 0.5f, baseline, paint);
            canvas.drawText(label, centerX, baseline + 0.5f, paint);
            canvas.drawText(label, centerX, baseline - 0.5f, paint);
        }
    }

    /** Draws a corner hint, its baseline at tenths/10 of its height from the top. */
    private void drawHint(Canvas canvas, Key key, String hint, int tenths) {
        final Paint paint = mPaintHint;
        // 60% of the key text; smaller on the number pad pages, whose big keys make the main
        // text (and so the hints) larger.
        int textSize = (int) (mKeyTextSize * (alwaysShowHints() ? 0.4f : 0.6f) * mLabelScale);
        paint.setTextSize(textSize);
        // Word hints (123, Fn, ABC) stay in the corner: at most 40% of the key's inner width,
        // so they don't run into the label.
        if (hint.length() > 1) textSize = fitText(paint, hint, textSize, key, 0.4f);
        final int baseline = mPadding.top + getLabelHeight(paint, textSize) * tenths / 10;
        drawText(canvas, hint, Character.getType(hint.charAt(0)) == Character.NON_SPACING_MARK,
                key.width - mPadding.right, baseline, paint);
    }

    /**
     * Shrinks the paint's text size so the text takes at most this fraction of the key's
     * inner width. Returns the size to use.
     */
    private int fitText(Paint paint, String text, int textSize, Key key, float fraction) {
        final float maxWidth = (key.width - mPadding.left - mPadding.right) * fraction;
        final float width = paint.measureText(text);
        if (width <= maxWidth) return textSize;
        final int fitted = (int) (textSize * maxWidth / width);
        paint.setTextSize(fitted);
        return fitted;
    }

    private static void drawText(Canvas canvas, String text, boolean isDeadKey, int x,
            float baseline, Paint paint) {
        if (isDeadKey) {
            // The accent on a placeholder circle
            canvas.drawText(Keyboard.DEAD_KEY_PLACEHOLDER_STRING, x, baseline, paint);
            text = DeadAccentSequence.getSpacing(text.charAt(0));
        }
        canvas.drawText(text, x, baseline, paint);
    }

    private void drawIcon(Canvas canvas, Key key) {
        final Drawable icon = key.icon;
        final int width, height, x, y;
        if (shouldDrawIconFully(key)) {
            // Special handing for the upper-right number hint icons
            width = key.width;
            height = key.height;
            x = 0;
            y = NUMBER_HINT_VERTICAL_ADJUSTMENT_PIXEL;
        } else {
            width = icon.getIntrinsicWidth();
            height = icon.getIntrinsicHeight();
            x = (key.width + mPadding.left - mPadding.right - width) / 2;
            y = (key.height + mPadding.top - mPadding.bottom - height) / 2;
        }
        canvas.translate(x, y);
        icon.setBounds(0, 0, width, height);
        final ColorFilter filter = mInvertSymbols ? mInvertingColorFilter
                : mRecolorSymbols ? mIconColorFilter : null;
        if (filter == null) {
            icon.draw(canvas);
        } else {
            // Re-color the icon to match the theme, and draw a shadow for it manually.
            if (filter == mIconColorFilter && mShadowRadius > 0) {
                IconShadow shadow = iconShadow(icon, key.width, key.height);
                if (mShadowPaint == null) mShadowPaint = new Paint();
                mShadowPaint.setColorFilter(mShadowColorFilter);
                canvas.drawBitmap(shadow.bitmap, shadow.offsetX, shadow.offsetY, mShadowPaint);
            }
            icon.setColorFilter(filter);
            icon.draw(canvas);
            icon.setColorFilter(null);
        }
        canvas.translate(-x, -y);
    }

    /** Debug setting "Show touch positions": where each finger started and is now. */
    private void drawTouchPoints(Canvas canvas) {
        final Paint paint = mPaint;
        for (PointerTracker tracker : mPointerTrackers) {
            int startX = tracker.getStartX();
            int startY = tracker.getStartY();
            int lastX = tracker.getLastX();
            int lastY = tracker.getLastY();
            paint.setAlpha(128);
            paint.setColor(0xFFFF0000);
            canvas.drawCircle(startX, startY, 3, paint);
            canvas.drawLine(startX, startY, lastX, lastY, paint);
            paint.setColor(0xFF0000FF);
            canvas.drawCircle(lastX, lastY, 3, paint);
            paint.setColor(0xFF00FF00);
            canvas.drawCircle((startX + lastX) / 2, (startY + lastY) / 2, 2, paint);
        }
    }

    private void dismissKeyPreview() {
        for (PointerTracker tracker : mPointerTrackers)
            tracker.updateKey(NOT_A_KEY);
        showPreview(NOT_A_KEY, null);
    }

    public void showPreview(int keyIndex, PointerTracker tracker) {
        int oldKeyIndex = mOldPreviewKeyIndex;
        mOldPreviewKeyIndex = keyIndex;
        final boolean isLanguageSwitchEnabled = (mKeyboard instanceof LatinKeyboard)
                && ((LatinKeyboard)mKeyboard).isLanguageSwitchEnabled();
        // We should re-draw popup preview when 1) we need to hide the preview, 2) we will show
        // the space key preview and 3) pointer moves off the space key to other letter key, we
        // should hide the preview of the previous key.
        final boolean hidePreviewOrShowSpaceKeyPreview = (tracker == null)
                || tracker.isSpaceKey(keyIndex) || tracker.isSpaceKey(oldKeyIndex);
        // If key changed and preview is on or the key is space (language switch is enabled)
        if (oldKeyIndex != keyIndex
                && (mShowPreview
                        || (hidePreviewOrShowSpaceKeyPreview && isLanguageSwitchEnabled))) {
            if (keyIndex == NOT_A_KEY) {
                mHandler.cancelPopupPreview();
                mHandler.dismissPreview(mPopupDuration);
            } else if (tracker != null) {
                int delay = mShowPreview ? mDelayBeforePreview : mDelayBeforeSpacePreview;
                mHandler.popupPreview(delay, keyIndex, tracker);
            }
        }
    }

    private void showKey(final int keyIndex, PointerTracker tracker) {
        Key key = tracker.getKey(keyIndex);
        if (key == null)
            return;
        // Should not draw hint icon in key preview
        Drawable icon = key.icon;
        if (icon != null && !shouldDrawLabelAndIcon(key)) {
            mPreviewText.setCompoundDrawables(null, null, null,
                    key.iconPreview != null ? key.iconPreview : icon);
            mPreviewText.setText(null);
        } else {
            mPreviewText.setCompoundDrawables(null, null, null, null);
            mPreviewText.setText(key.getCaseLabel());
            if (key.label.length() > 1 && key.codes.length < 2) {
                mPreviewText.setTextSize(TypedValue.COMPLEX_UNIT_PX, mKeyTextSize);
                mPreviewText.setTypeface(Typeface.DEFAULT_BOLD);
            } else {
                mPreviewText.setTextSize(TypedValue.COMPLEX_UNIT_PX, mPreviewTextSizeLarge);
                mPreviewText.setTypeface(mKeyTextStyle);
            }
        }
        mPreviewText.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int popupWidth = Math.max(mPreviewText.getMeasuredWidth(), key.width
                + mPreviewText.getPaddingLeft() + mPreviewText.getPaddingRight());
        final int popupHeight = mPreviewHeight;
        LayoutParams lp = mPreviewText.getLayoutParams();
        if (lp != null) {
            lp.width = popupWidth;
            lp.height = popupHeight;
        }

        int popupPreviewX = key.x - (popupWidth - key.width) / 2;
        int popupPreviewY = key.y - popupHeight + mPreviewOffset;

        mHandler.cancelDismissPreview();
        if (mOffsetInWindow == null) {
            mOffsetInWindow = new int[2];
            getLocationInWindow(mOffsetInWindow);
            mOffsetInWindow[0] += mPopupPreviewOffsetX; // Offset may be zero
            mOffsetInWindow[1] += mPopupPreviewOffsetY; // Offset may be zero
            int[] windowLocation = new int[2];
            getLocationOnScreen(windowLocation);
            mWindowY = windowLocation[1];
        }
        // Set the preview background state.
        // Retrieve and cache the popup keyboard if any.
        boolean hasPopup = (getLongPressKeyboard(key) != null);
        // Set background manually, the StateListDrawable doesn't work.
        if (mPreviewBackground == null) {
            mPreviewBackground = getResources().getDrawable(
                    R.drawable.keyboard_key_feedback_background_light, null);
            mPreviewMoreBackground = getResources().getDrawable(
                    R.drawable.keyboard_key_feedback_more_background_light, null);
        }
        mPreviewText.setBackground(hasPopup ? mPreviewMoreBackground : mPreviewBackground);
        popupPreviewX += mOffsetInWindow[0];
        popupPreviewY += mOffsetInWindow[1];

        // If the popup cannot be shown above the key, put it on the side
        if (popupPreviewY + mWindowY < 0) {
            // If the key you're pressing is on the left side of the keyboard, show the popup on
            // the right, offset by enough to see at least one key to the left/right.
            if (key.x + key.width <= getWidth() / 2) {
                popupPreviewX += (int) (key.width * 2.5);
            } else {
                popupPreviewX -= (int) (key.width * 2.5);
            }
            popupPreviewY += popupHeight;
        }

        if (mPreviewPopup.isShowing()) {
            mPreviewPopup.update(popupPreviewX, popupPreviewY, popupWidth, popupHeight);
        } else {
            mPreviewPopup.setWidth(popupWidth);
            mPreviewPopup.setHeight(popupHeight);
            mPreviewPopup.showAtLocation(mMiniKeyboardParent, Gravity.NO_GRAVITY,
                    popupPreviewX, popupPreviewY);
        }
        mPreviewText.setVisibility(VISIBLE);
    }

    /** Redraws the whole keyboard. */
    public void invalidateAllKeys() {
        invalidate();
    }

    /**
     * Redraws one key whose look changed (not its size or position). With hardware drawing the
     * system repaints the view as a whole but only refreshes this area; with software drawing
     * only the keys in this area are drawn.
     */
    // invalidate(l, t, r, b) is deprecated because hardware drawing may ignore the area.
    @SuppressWarnings("deprecation")
    public void invalidateKey(Key key) {
        if (key == null)
            return;
        final int left = key.x + getPaddingLeft();
        final int top = key.y + getPaddingTop();
        invalidate(left, top, left + key.width, top + key.height);
    }

    private boolean openPopupIfRequired(int keyIndex, PointerTracker tracker) {
        // Check if we have a popup layout specified first.
        if (mPopupLayout == 0) {
            return false;
        }

        Key popupKey = tracker.getKey(keyIndex);
        if (popupKey == null)
            return false;
        if (tracker.isInSlidingKeyInput())
            return false;
        boolean result = onLongPress(popupKey);
        if (result) {
            dismissKeyPreview();
            mMiniKeyboardTrackerId = tracker.mPointerId;
            // Mark this tracker "already processed" and remove it from the pointer queue
            tracker.setAlreadyProcessed();
            mPointerQueue.remove(tracker);
        }
        return result;
    }

    private void inflateMiniKeyboardContainer() {
        LayoutInflater inflater = (LayoutInflater)getContext().getSystemService(
                Context.LAYOUT_INFLATER_SERVICE);
        View container = inflater.inflate(mPopupLayout, null);

        mMiniKeyboard =
                (LatinKeyboardBaseView)container.findViewById(R.id.LatinKeyboardBaseView);
        mMiniKeyboard.setOnKeyboardActionListener(new OnKeyboardActionListener() {
            public void onKey(int primaryCode, int[] keyCodes, int x, int y) {
                mKeyboardActionListener.onKey(primaryCode, keyCodes, x, y);
                dismissPopupKeyboard();
            }

            public void onText(CharSequence text) {
                mKeyboardActionListener.onText(text);
                dismissPopupKeyboard();
            }

            public void onCancel() {
                mKeyboardActionListener.onCancel();
                dismissPopupKeyboard();
            }

            public boolean swipeLeft() {
                return false;
            }
            public boolean swipeRight() {
                return false;
            }
            public boolean swipeUp() {
                return false;
            }
            public boolean swipeDown() {
                return false;
            }
            public void onPress(int primaryCode) {
                mKeyboardActionListener.onPress(primaryCode);
            }
            public void onRelease(int primaryCode) {
                mKeyboardActionListener.onRelease(primaryCode);
            }
        });
        // Override default ProximityKeyDetector.
        mMiniKeyDetector = new MiniKeyboardKeyDetector(mMiniKeyboardSlideAllowance);
        mMiniKeyboard.mKeyDetector = mMiniKeyDetector;
        // Remove gesture detector on mini-keyboard
        mMiniKeyboard.mGestureDetector = null;

        mMiniKeyboard.setPopupParent(this);

        mMiniKeyboardContainer = container;
    }

    /**
     * The row above a key: its lowest keys that end above it, found by height only (the gaps
     * between keys mean there isn't always a key straight above). Null on the top row.
     */
    private Key keyInRowAbove(Key key) {
        Key above = null;
        for (Key k : mKeys) {
            if (k.y + k.height <= key.y && (above == null || k.y + k.height > above.y + above.height)) {
                above = k;
            }
        }
        return above;
    }

    private Keyboard getLongPressKeyboard(Key popupKey) {
        final WeakHashMap<Key, Keyboard> cache;
        if (popupKey.isDistinctCaps()) {
            cache = mMiniKeyboardCacheCaps;
        } else if (popupKey.isShifted()) {
            cache = mMiniKeyboardCacheShift;
        } else {
            cache = mMiniKeyboardCacheMain;
        }
        Keyboard kbd = cache.get(popupKey);
        if (kbd == null) {
            kbd = popupKey.getPopupKeyboard(getContext(), getPaddingLeft() + getPaddingRight());
            if (kbd != null) cache.put(popupKey, kbd);
        }
        return kbd;
    }

    /**
     * Called when a key is long pressed. By default this will open any popup keyboard associated
     * with this key through the attributes popupLayout and popupCharacters.
     * @param popupKey the key that was long pressed
     * @return true if the long press is handled, false otherwise. Subclasses should call the
     * method on the base class if the subclass doesn't wish to handle the call.
     */
    protected boolean onLongPress(Key popupKey) {
        // TODO if popupKey.popupCharacters has only one letter, send it as key without opening
        // mini keyboard.

        if (mPopupLayout == 0) return false; // No popups wanted

        return showPopupKeyboard(popupKey, getLongPressKeyboard(popupKey));
    }

    /**
     * Opens a one-key long-press popup whose key sends the given code, like any other
     * long-press popup (slide off to unselect, lift outside to do nothing).
     */
    protected boolean showActionPopup(Key popupKey, int code, CharSequence label, Drawable icon) {
        if (mPopupLayout == 0) return false;
        return showPopupKeyboard(popupKey, popupKey.getActionPopupKeyboard(getContext(),
                getPaddingLeft() + getPaddingRight(), code, label, icon));
    }

    private boolean showPopupKeyboard(Key popupKey, Keyboard kbd) {
        if (kbd == null) return false;

        if (mMiniKeyboardContainer == null) {
            inflateMiniKeyboardContainer();
        }
        if (mMiniKeyboard == null) return false;
        mMiniKeyboard.setKeyboard(kbd);
        mMiniKeyboardContainer.measure(MeasureSpec.makeMeasureSpec(getWidth(), MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(getHeight(), MeasureSpec.AT_MOST));

        if (mWindowOffset == null) {
            mWindowOffset = new int[2];
            getLocationInWindow(mWindowOffset);
        }

        // Get width of a key in the mini popup keyboard = "miniKeyWidth".
        // On the other hand, "popupKey.width" is width of the pressed key on the main keyboard.
        // We adjust the position of mini popup keyboard with the edge key in it:
        //  a) When we have the leftmost key in popup keyboard directly above the pressed key
        //     Right edges of both keys should be aligned for consistent default selection
        //  b) When we have the rightmost key in popup keyboard directly above the pressed key
        //     Left edges of both keys should be aligned for consistent default selection

        final List<Key> miniKeys = mMiniKeyboard.getKeyboard().getKeys();
        final int miniKeyWidth = miniKeys.size() > 0 ? miniKeys.get(0).width : 0;

        int popupX = popupKey.x + mWindowOffset[0];
        popupX += getPaddingLeft();
        if (shouldAlignLeftmost(popupKey)) {
            popupX += popupKey.width - miniKeyWidth;  // adjustment for a) described above
            popupX -= mMiniKeyboardContainer.getPaddingLeft();
        } else {
            popupX += miniKeyWidth;  // adjustment for b) described above
            popupX -= mMiniKeyboardContainer.getMeasuredWidth();
            popupX += mMiniKeyboardContainer.getPaddingRight();
        }
        // The popup's (bottom) row is centred on the row above the pressed key, whatever the
        // key heights (number pad, tablets), but the popup never reaches below that row, so it
        // never covers the row you're typing on. On the top row, a row of the same height is
        // assumed.
        final Key above = keyInRowAbove(popupKey);
        final int rowBottom = above != null ? above.y + above.height
                : popupKey.y - mKeyboard.getVerticalGap();
        final int rowCenter = above != null ? above.y + above.height / 2
                : rowBottom - popupKey.height / 2;
        final int top = mWindowOffset[1] + getPaddingTop();
        int popupY = Math.min(
                top + rowCenter - mMiniKeyboardContainer.getPaddingTop()
                        - mMiniKeyDetector.getBottomRowCenterY(),
                top + rowBottom - mMiniKeyboardContainer.getMeasuredHeight());
        final int x = popupX;
        final int y = popupY;

        int adjustedX = x;
        if (x < 0) {
            adjustedX = 0;
        } else if (x > (getMeasuredWidth() - mMiniKeyboardContainer.getMeasuredWidth())) {
            adjustedX = getMeasuredWidth() - mMiniKeyboardContainer.getMeasuredWidth();
        }
        mMiniKeyboardOriginX = adjustedX + mMiniKeyboardContainer.getPaddingLeft() - mWindowOffset[0];
        mMiniKeyboardOriginY = y + mMiniKeyboardContainer.getPaddingTop() - mWindowOffset[1];
        // The finger may stay anywhere in the pressed key's row (gap included) below the popup.
        mMiniKeyDetector.setRowBottom(popupKey.y + popupKey.height + mKeyboard.getVerticalGap()
                - mMiniKeyboardOriginY);
        mMiniKeyboard.setPopupOffset(adjustedX, y);
        mMiniKeyboard.setShiftState(getShiftState());
        // Mini keyboard needs no pop-up key preview displayed.
        mMiniKeyboard.setPreviewEnabled(false);
        mMiniKeyboardPopup.setContentView(mMiniKeyboardContainer);
        mMiniKeyboardPopup.setWidth(mMiniKeyboardContainer.getMeasuredWidth());
        mMiniKeyboardPopup.setHeight(mMiniKeyboardContainer.getMeasuredHeight());
        mMiniKeyboardPopup.showAtLocation(this, Gravity.NO_GRAVITY, adjustedX, y);
        mMiniKeyboardVisible = true;

        // Inject down event on the key to mini keyboard.
        long eventTime = SystemClock.uptimeMillis();
        mMiniKeyboardPopupTime = eventTime;
        MotionEvent downEvent = generateMiniKeyboardMotionEvent(MotionEvent.ACTION_DOWN, popupKey.x
                + popupKey.width / 2, popupKey.y + popupKey.height / 2, eventTime);
        mMiniKeyboard.onTouchEvent(downEvent);
        downEvent.recycle();

        mMiniKeyboardOriginKey = popupKey;
        redrawForMiniKeyboard();
        return true;
    }

    private boolean shouldDrawIconFully(Key key) {
        return isNumberAtEdgeOfPopupChars(key) || isLatinF1Key(key)
                || LatinKeyboard.hasPuncOrSmileysPopup(key);
    }

    private boolean shouldDrawLabelAndIcon(Key key) {
        // isNumberAtEdgeOfPopupChars(key) ||
        return isNonMicLatinF1Key(key)
                || LatinKeyboard.hasPuncOrSmileysPopup(key);
    }

    private boolean shouldAlignLeftmost(Key key) {
        return !key.popupReversed;
    }

    private boolean isLatinF1Key(Key key) {
        return (mKeyboard instanceof LatinKeyboard) && ((LatinKeyboard)mKeyboard).isF1Key(key);
    }

    private boolean isNonMicLatinF1Key(Key key) {
        return isLatinF1Key(key) && key.label != null;
    }

    private static boolean isNumberAtEdgeOfPopupChars(Key key) {
        return isNumberAtLeftmostPopupChar(key) || isNumberAtRightmostPopupChar(key);
    }

    /* package */ static boolean isNumberAtLeftmostPopupChar(Key key) {
        return key.popupCharacters != null && key.popupCharacters.length() > 0
                && isAsciiDigit(key.popupCharacters.charAt(0));
    }

    /* package */ static boolean isNumberAtRightmostPopupChar(Key key) {
        return key.popupCharacters != null && key.popupCharacters.length() > 0
                && isAsciiDigit(key.popupCharacters.charAt(key.popupCharacters.length() - 1));
    }

    private static boolean isAsciiDigit(char c) {
        return (c < 0x80) && Character.isDigit(c);
    }

    private MotionEvent generateMiniKeyboardMotionEvent(int action, int x, int y, long eventTime) {
        return MotionEvent.obtain(mMiniKeyboardPopupTime, eventTime, action,
                    x - mMiniKeyboardOriginX, y - mMiniKeyboardOriginY, 0);
    }

    /*package*/ boolean enableSlideKeyHack() {
        return false;
    }
    
    private PointerTracker getPointerTracker(final int id) {
        final ArrayList<PointerTracker> pointers = mPointerTrackers;
        final Key[] keys = mKeys;
        final OnKeyboardActionListener listener = mKeyboardActionListener;

        // Create pointer trackers until we can get 'id+1'-th tracker, if needed.
        for (int i = pointers.size(); i <= id; i++) {
            final PointerTracker tracker =
                new PointerTracker(i, mHandler, mKeyDetector, this, getResources(), enableSlideKeyHack());
            if (keys != null)
                tracker.setKeyboard(keys, mKeyHysteresisDistance);
            if (listener != null)
                tracker.setOnKeyboardActionListener(listener);
            pointers.add(tracker);
        }

        return pointers.get(id);
    }

    public boolean isInSlidingKeyInput() {
        if (mMiniKeyboardVisible) {
            return mMiniKeyboard.isInSlidingKeyInput();
        } else {
            return mPointerQueue.isInSlidingKeyInput();
        }
    }

    public int getPointerCount() {
        return mOldPointerCount;
    }

    @Override
    public boolean onTouchEvent(MotionEvent me) {
        final int action = me.getActionMasked();
        final int pointerCount = me.getPointerCount();
        final int oldPointerCount = mOldPointerCount;
        mOldPointerCount = pointerCount;
        
        // TODO: cleanup this code into a multi-touch to single-touch event converter class?
        // If the device does not have distinct multi-touch support panel, ignore all multi-touch
        // events except a transition from/to single-touch.
        if (!mHasDistinctMultitouch && pointerCount > 1 && oldPointerCount > 1) {
            return true;
        }

        // Track the last few movements to look for spurious swipes.
        mSwipeTracker.addMovement(me);

        // Gesture detector must be enabled only when mini-keyboard is not on the screen.
        if (!mMiniKeyboardVisible
                && mGestureDetector != null && mGestureDetector.onTouchEvent(me)) {
            dismissKeyPreview();
            mHandler.cancelKeyTimers();
            return true;
        }

        final long eventTime = me.getEventTime();
        final int index = me.getActionIndex();
        final int id = me.getPointerId(index);
        final int x = (int)me.getX(index);
        final int y = (int)me.getY(index);

        // Needs to be called after the gesture detector gets a turn, as it may have
        // displayed the mini keyboard
        if (mMiniKeyboardVisible) {
            final int miniKeyboardPointerIndex = me.findPointerIndex(mMiniKeyboardTrackerId);
            if (miniKeyboardPointerIndex >= 0 && miniKeyboardPointerIndex < pointerCount) {
                final int miniKeyboardX = (int)me.getX(miniKeyboardPointerIndex);
                final int miniKeyboardY = (int)me.getY(miniKeyboardPointerIndex);
                MotionEvent translated = generateMiniKeyboardMotionEvent(action,
                        miniKeyboardX, miniKeyboardY, eventTime);
                mMiniKeyboard.onTouchEvent(translated);
                translated.recycle();
            }
            return true;
        }

        if (mHandler.isInKeyRepeat()) {
            // It will keep being in the key repeating mode while the key is being pressed.
            if (action == MotionEvent.ACTION_MOVE) {
                return true;
            }
            final PointerTracker tracker = getPointerTracker(id);
            // Key repeating timer will be canceled if 2 or more keys are in action, and current
            // event (UP or DOWN) is non-modifier key.
            if (pointerCount > 1 && !tracker.isModifier()) {
                mHandler.cancelKeyRepeatTimer();
            }
            // Up event will pass through.
        }

        // TODO: cleanup this code into a multi-touch to single-touch event converter class?
        // Translate mutli-touch event to single-touch events on the device that has no distinct
        // multi-touch panel.
        if (!mHasDistinctMultitouch) {
            // Use only main (id=0) pointer tracker.
            PointerTracker tracker = getPointerTracker(0);
            if (pointerCount == 1 && oldPointerCount == 2) {
                // Multi-touch to single touch transition.
                // Send a down event for the latest pointer.
                tracker.onDownEvent(x, y, eventTime);
            } else if (pointerCount == 2 && oldPointerCount == 1) {
                // Single-touch to multi-touch transition.
                // Send an up event for the last pointer.
                tracker.onUpEvent(tracker.getLastX(), tracker.getLastY(), eventTime);
            } else if (pointerCount == 1 && oldPointerCount == 1) {
                tracker.onTouchEvent(action, x, y, eventTime);
            } else {
                Log.w(TAG, "Unknown touch panel behavior: pointer count is " + pointerCount
                        + " (old " + oldPointerCount + ")");
            }
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (!mIgnoreMove) {
                for (int i = 0; i < pointerCount; i++) {
                    PointerTracker tracker = getPointerTracker(me.getPointerId(i));
                    tracker.onMoveEvent((int)me.getX(i), (int)me.getY(i), eventTime);
                }
            }
        } else {
            PointerTracker tracker = getPointerTracker(id);
            switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                mIgnoreMove = false;
                onDownEvent(tracker, x, y, eventTime);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                mIgnoreMove = false;
                onUpEvent(tracker, x, y, eventTime);
                break;
            case MotionEvent.ACTION_CANCEL:
                onCancelEvent(tracker, x, y, eventTime);
                break;
            }
        }

        return true;
    }

    private void onDownEvent(PointerTracker tracker, int x, int y, long eventTime) {
        if (tracker.isOnModifierKey(x, y)) {
            // Before processing a down event of modifier key, all pointers already being tracked
            // should be released.
            mPointerQueue.releaseAllPointersExcept(null, eventTime);
        }
        tracker.onDownEvent(x, y, eventTime);
        mPointerQueue.add(tracker);
    }

    private void onUpEvent(PointerTracker tracker, int x, int y, long eventTime) {
        if (tracker.isModifier()) {
            // Before processing an up event of modifier key, all pointers already being tracked
            // should be released.
            mPointerQueue.releaseAllPointersExcept(tracker, eventTime);
        } else {
            int index = mPointerQueue.lastIndexOf(tracker);
            if (index >= 0) {
                mPointerQueue.releaseAllPointersOlderThan(tracker, eventTime);
            } else {
                Log.w(TAG, "onUpEvent: corresponding down event not found for pointer "
                        + tracker.mPointerId);
            }
        }
        tracker.onUpEvent(x, y, eventTime);
        mPointerQueue.remove(tracker);
    }

    private void onCancelEvent(PointerTracker tracker, int x, int y, long eventTime) {
        tracker.onCancelEvent(x, y, eventTime);
        mPointerQueue.remove(tracker);
    }

    protected boolean swipeRight() {
        return mKeyboardActionListener.swipeRight();
    }

    protected boolean swipeLeft() {
        return mKeyboardActionListener.swipeLeft();
    }

    /*package*/ boolean swipeUp() {
        return mKeyboardActionListener.swipeUp();
    }

    protected boolean swipeDown() {
        return mKeyboardActionListener.swipeDown();
    }

    public void closing() {
        if (mPreviewPopup != null) mPreviewPopup.dismiss();
        mHandler.cancelAllMessages();

        dismissPopupKeyboard();
        clearMiniKeyboardCaches();
    }

    private void clearMiniKeyboardCaches() {
        mMiniKeyboardCacheMain.clear();
        mMiniKeyboardCacheShift.clear();
        mMiniKeyboardCacheCaps.clear();
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        closing();
    }

    protected boolean popupKeyboardIsShowing() {
        return mMiniKeyboardPopup != null && mMiniKeyboardPopup.isShowing();
    }

    protected void dismissPopupKeyboard() {
        if (mMiniKeyboardPopup != null) {
            if (mMiniKeyboardPopup.isShowing()) {
                mMiniKeyboardPopup.dismiss();
            }
            mMiniKeyboardVisible = false;
            mPointerQueue.releaseAllPointersExcept(null, 0); // https://github.com/klausw/hackerskeyboard/issues/477
            redrawForMiniKeyboard();
            mMiniKeyboardOriginKey = null;
        }
    }

    /**
     * Redraw after the long-press popup opened or closed. Normally the whole keyboard is
     * dimmed, so everything is redrawn. Without dimming (e-ink mode) only the long-pressed
     * key changes, and redrawing just that key avoids a full e-ink refresh.
     */
    private void redrawForMiniKeyboard() {
        if (mBackgroundDimAmount > 0f || mMiniKeyboardOriginKey == null) {
            invalidateAllKeys();
        } else {
            invalidateKey(mMiniKeyboardOriginKey);
        }
    }

    public boolean handleBack() {
        if (mMiniKeyboardPopup != null && mMiniKeyboardPopup.isShowing()) {
            dismissPopupKeyboard();
            return true;
        }
        return false;
    }
}
