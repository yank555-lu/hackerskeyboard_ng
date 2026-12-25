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
import android.content.res.Configuration;
import android.os.LocaleList;

import androidx.preference.PreferenceManager;

import java.util.Locale;

/**
 * The "App language" setting: shows all texts in a chosen language instead of the system
 * language. The settings screens wrap their context with {@link #wrap} and recreate themselves
 * when the setting changes. The keyboard's own Resources are left alone, as they also load the
 * layouts of the input language (see {@link LocaleUtils}): it takes its texts from {@link #texts}.
 */
final class AppLanguage {
    /** "" = system language, else a language tag such as "lb". */
    static final String PREF = "app_language";

    private static String sTextsTag;
    private static Context sTexts;

    private AppLanguage() {}

    /** The chosen language tag, "" for the system language. */
    static String current(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getString(PREF, "");
    }

    /** For attachBaseContext: the context in the chosen language (or unchanged). */
    static Context wrap(Context base) {
        String tag = current(base);
        if (tag.isEmpty()) return base;
        Configuration conf = new Configuration(base.getResources().getConfiguration());
        conf.setLocales(new LocaleList(Locale.forLanguageTag(tag)));
        return base.createConfigurationContext(conf);
    }

    /** A context to take texts from, in the chosen language. Kept, as the keyboard asks often. */
    static synchronized Context texts(Context context) {
        String tag = current(context);
        if (tag.isEmpty()) return context;
        if (!tag.equals(sTextsTag)) {
            sTexts = wrap(context.getApplicationContext());
            sTextsTag = tag;
        }
        return sTexts;
    }
}
