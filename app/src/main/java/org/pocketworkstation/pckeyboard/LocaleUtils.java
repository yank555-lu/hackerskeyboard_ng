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

import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;
import android.util.DisplayMetrics;

import java.util.Locale;

/**
 * Locale helpers.
 *
 * The keyboard loads the layout and dictionary of the input language by switching the
 * locale of its own Resources for a moment and switching back afterwards. Android has
 * deprecated doing that in place (Resources.updateConfiguration); the replacement,
 * createConfigurationContext, would mean passing a separate Context to every keyboard
 * and dictionary loader. Until that is worth the rework, the old calls live here only.
 */
final class LocaleUtils {
    private LocaleUtils() {
    }

    /** The main locale of a configuration (replaces the deprecated Configuration.locale). */
    static Locale getLocale(Configuration conf) {
        return conf.getLocales().get(0);
    }

    /**
     * Switches the resources to the given locale. Returns the previous locales, to hand
     * to {@link #restoreResources} when done.
     */
    @SuppressWarnings("deprecation")
    static LocaleList switchResources(Resources res, Locale locale, DisplayMetrics metrics) {
        Configuration conf = res.getConfiguration();
        LocaleList saved = conf.getLocales();
        conf.setLocale(locale);
        res.updateConfiguration(conf, metrics);
        return saved;
    }

    /** Puts back the locales returned by {@link #switchResources}. */
    @SuppressWarnings("deprecation")
    static void restoreResources(Resources res, LocaleList saved, DisplayMetrics metrics) {
        Configuration conf = res.getConfiguration();
        conf.setLocales(saved);
        res.updateConfiguration(conf, metrics);
    }

    /**
     * Same as new Locale(language). Kept on purpose: the newer Locale.Builder rejects some
     * of the codes the keyboard uses, and Locale.of needs Android 16.
     */
    @SuppressWarnings("deprecation")
    static Locale make(String language) {
        return new Locale(language);
    }

    /** Same as new Locale(language, country), see {@link #make(String)}. */
    @SuppressWarnings("deprecation")
    static Locale make(String language, String country) {
        return new Locale(language, country);
    }
}
