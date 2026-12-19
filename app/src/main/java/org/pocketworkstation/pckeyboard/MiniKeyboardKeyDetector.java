/*
 * Copyright (C) 2010 Google Inc.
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

import org.pocketworkstation.pckeyboard.Keyboard.Key;

class MiniKeyboardKeyDetector extends KeyDetector {
    private static final int MAX_NEARBY_KEYS = 1;

    private final float mSlideAllowance;
    private int mSlideAllowanceSquare;
    private int mSlideAllowanceSquareTop;
    /** Bottom edge of the popup's lowest keys, and the middle of that row. */
    private int mKeysBottom;
    private int mBottomRowCenterY;
    /**
     * Bottom edge of the long-pressed key's row, in popup coordinates. Below the popup the
     * finger may roam freely within that row; leaving it downwards cancels.
     */
    private int mRowBottom = Integer.MAX_VALUE;

    public MiniKeyboardKeyDetector(float slideAllowance) {
        super();
        mSlideAllowance = slideAllowance;
    }

    @Override
    public Key[] setKeyboard(Keyboard keyboard, float correctionX, float correctionY) {
        Key[] keys = super.setKeyboard(keyboard, correctionX, correctionY);
        int bottom = 0, centerY = 0, maxWidth = 0;
        for (Key key : keys) {
            if (key.y + key.height > bottom) {
                bottom = key.y + key.height;
                centerY = key.y + key.height / 2;
            }
            if (key.width > maxWidth) maxWidth = key.width;
        }
        mKeysBottom = bottom;
        mBottomRowCenterY = centerY;
        // The allowance is in inches, which relies on the screen size the device reports
        // (wrong on some tablets): never let it be smaller than one popup key.
        float allowance = Math.max(mSlideAllowance, maxWidth);
        mSlideAllowanceSquare = (int)(allowance * allowance);
        // Top slide allowance is slightly longer (sqrt(2) times) than other edges.
        mSlideAllowanceSquareTop = mSlideAllowanceSquare * 2;
        mRowBottom = Integer.MAX_VALUE;
        return keys;
    }

    /** Middle of the popup's lowest row of keys. */
    int getBottomRowCenterY() {
        return mBottomRowCenterY;
    }

    /** Sets the bottom edge of the long-pressed key's row, in popup coordinates. */
    void setRowBottom(int rowBottom) {
        mRowBottom = rowBottom;
    }

    @Override
    protected int getMaxNearbyKeys() {
        return MAX_NEARBY_KEYS;
    }

    @Override
    public int getKeyIndexAndNearbyCodes(int x, int y, int[] allKeys) {
        if (y > mRowBottom) return LatinKeyboardBaseView.NOT_A_KEY; // left the key row
        final Key[] keys = getKeys();
        final int touchX = getTouchX(x);
        // Below the popup only the sideways position counts.
        final int touchY = y >= mKeysBottom ? mBottomRowCenterY : getTouchY(y);
        int closestKeyIndex = LatinKeyboardBaseView.NOT_A_KEY;
        int closestKeyDist = (y < 0) ? mSlideAllowanceSquareTop : mSlideAllowanceSquare;
        final int keyCount = keys.length;
        for (int i = 0; i < keyCount; i++) {
            final Key key = keys[i];
            int dist = key.squaredDistanceFrom(touchX, touchY);
            if (dist < closestKeyDist) {
                closestKeyIndex = i;
                closestKeyDist = dist;
            }
        }
        if (allKeys != null && closestKeyIndex != LatinKeyboardBaseView.NOT_A_KEY)
            allKeys[0] = keys[closestKeyIndex].getPrimaryCode();
        return closestKeyIndex;
    }
}
