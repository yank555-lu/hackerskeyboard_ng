/*
 * Copyright (C) 2026 Jean-Pierre Rasquin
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
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

/**
 * Base for all settings screens: an AppCompat activity that shows one settings
 * fragment (see {@link PrefFragmentBase}) and keeps it clear of the system bars.
 */
public abstract class PrefActivityBase extends AppCompatActivity {

    /** The settings fragment this screen shows. */
    protected abstract Fragment createFragment();

    /** The app language this screen was built with (see {@link AppLanguage}). */
    private String mLanguage;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mLanguage = AppLanguage.current(this);
        // After a rotation the fragment manager restores the fragment by itself.
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(android.R.id.content, createFragment())
                    .commit();
        }
        EdgeToEdge.apply(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The app language was changed (or restored) on another screen: rebuild this one.
        if (!AppLanguage.current(this).equals(mLanguage)) recreate();
    }
}
