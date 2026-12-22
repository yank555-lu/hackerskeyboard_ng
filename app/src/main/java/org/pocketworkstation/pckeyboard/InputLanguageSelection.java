/*
 * Copyright (C) 2008-2009 Google Inc.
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.SharedPreferences.Editor;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import androidx.fragment.app.Fragment;
import androidx.preference.CheckBoxPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceManager;

public class InputLanguageSelection extends PrefActivityBase {
    @Override
    protected void onCreate(android.os.Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Back arrow in the title bar, like on the other settings screens.
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
    private static final String[] BLACKLIST_LANGUAGES = {
        "ko", "ja", "zh"
    };

    // Languages for which auto-caps should be disabled
    public static final Set<String> NOCAPS_LANGUAGES = new HashSet<String>();
    static {
        NOCAPS_LANGUAGES.add("ar");
        NOCAPS_LANGUAGES.add("iw");
        NOCAPS_LANGUAGES.add("th");
    }

    // Languages which should not use dead key logic. The modifier is entered after the base character.
    public static final Set<String> NODEADKEY_LANGUAGES = new HashSet<String>();
    static {
        NODEADKEY_LANGUAGES.add("ar");
        NODEADKEY_LANGUAGES.add("iw"); // TODO: currently no niqqud in the keymap?
        NODEADKEY_LANGUAGES.add("th");
    }

    // Languages which should not auto-add space after completions
    public static final Set<String> NOAUTOSPACE_LANGUAGES = new HashSet<String>();
    static {
        NOAUTOSPACE_LANGUAGES.add("th");
    }

    // Run the GetLanguages.sh script to update the following lists based on
    // the available keyboard resources and dictionaries.
    private static final String[] KBD_LOCALIZATIONS = {
        "ar", "bg", "bg_ST", "ca", "cs", "cs_QY", "da", "de", "de_NE",
        "el", "en", "en_CX", "en_DV", "en_GB", "es", "es_LA", "es_US",
        "fa", "fi", "fr", "fr_CA", "fr_CH", "he", "hr", "hu", "hu_QY", "hy",
        "in", "it", "iw", "ja", "ka", "ko", "lb", "lo", "lt", "lv", "nb", "nl",
        "pl", "pt", "pt_PT", "rm", "ro", "ru", "ru_PH", "si", "sk", "sk_QY",
        "sl", "sr", "sv", "ta", "th", "tl", "tr", "uk", "vi", "zh_CN", "zh_TW"
    };

    private static final String[] KBD_5_ROW = {
        "ar", "bg", "bg_ST", "cs", "cs_QY", "da", "de", "de_NE", "el",
        "en", "en_CX", "en_DV", "en_GB", "es", "es_LA", "fa", "fi", "fr",
        "fr_CA", "fr_CH", "he", "hr", "hu", "hu_QY", "hy", "it", "iw", "lb",
        "lo", "lt", "nb", "pt_PT", "ro", "ru", "ru_PH", "si", "sk", "sk_QY",
        "sl", "sr", "sv", "ta", "th", "tr", "uk"
    };

    private static final String[] KBD_4_ROW = {
        "ar", "bg", "bg_ST", "cs", "cs_QY", "da", "de", "de_NE", "el",
        "en", "en_CX", "en_DV", "es", "es_LA", "es_US", "fa", "fr", "fr_CA",
        "fr_CH", "he", "hr", "hu", "hu_QY", "iw", "lb", "nb", "ru", "ru_PH",
        "sk", "sk_QY", "sl", "sr", "sv", "tr", "uk"
    };

    private static String getLocaleName(Locale l) {
        String lang = l.getLanguage();
        String country = l.getCountry();
        if (lang.equals("en") && country.equals("DV")) {
            return "English (Dvorak)";
        } else if (lang.equals("en") && country.equals("EX")) {
                return "English (4x11)";
        } else if (lang.equals("en") && country.equals("CX")) {
                return "English (Carpalx)";
        } else if (lang.equals("es") && country.equals("LA")) {
            return "Español (Latinoamérica)";
        } else if (lang.equals("cs") && country.equals("QY")) {
            return "Čeština (QWERTY)";
        } else if (lang.equals("de") && country.equals("NE")) {
            return "Deutsch (Neo2)";
        } else if (lang.equals("hu") && country.equals("QY")) {
            return "Magyar (QWERTY)";
        } else if (lang.equals("sk") && country.equals("QY")) {
            return "Slovenčina (QWERTY)";
        } else if (lang.equals("ru") && country.equals("PH")) {
            return "Русский (Phonetic)";
        } else if (lang.equals("bg")) {
            if (country.equals("ST")) {
                return "български език (Standard)";
            } else {
                return "български език (Phonetic)";
            }
        } else {
            return LanguageSwitcher.toTitleCase(l.getDisplayName(l));
        }
    }
    
    @Override
    protected Fragment createFragment() {
        return new SettingsFragment();
    }

    /** Lists every keyboard language as a checkbox; the choice is saved when leaving. */
    public static class SettingsFragment extends PrefFragmentBase {
        private List<Locale> mAvailableLanguages = new ArrayList<>();

        @Override
        protected int getPreferencesXml() {
            return R.xml.language_prefs;
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            super.onCreatePreferences(savedInstanceState, rootKey);
            // Get the settings preferences
            SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(requireContext());
            String selectedLanguagePref = sp.getString(LatinIME.PREF_SELECTED_LANGUAGES, "");
            mAvailableLanguages = getAvailableLanguages();

            // Compatibility hack for v1.22 and older - if a selected language 5-code isn't
            // found in the current list of available languages, try adding the 2-letter
            // language code. For example, "en_US" is no longer listed, so use "en" instead.
            Set<String> availableLanguages = new HashSet<String>();
            for (Locale locale : mAvailableLanguages) availableLanguages.add(get5Code(locale));
            Set<String> languageSelections = new HashSet<String>();
            for (String spec : selectedLanguagePref.split(",")) {
                if (availableLanguages.contains(spec)) {
                    languageSelections.add(spec);
                } else if (spec.length() > 2) {
                    String lang = spec.substring(0, 2);
                    if (availableLanguages.contains(lang)) languageSelections.add(lang);
                }
            }

            PreferenceGroup parent = getPreferenceScreen();
            List<CheckBoxPreference> prefs = new ArrayList<>(mAvailableLanguages.size());
            for (Locale locale : mAvailableLanguages) {
                CheckBoxPreference pref = new CheckBoxPreference(requireContext());
                pref.setTitle(getLocaleName(locale) + " [" + locale + "]");
                String fivecode = get5Code(locale);
                String language = locale.getLanguage();
                pref.setChecked(languageSelections.contains(fivecode));
                if (arrayContains(KBD_5_ROW, fivecode) || arrayContains(KBD_5_ROW, language)) {
                    addToSummary(pref, "5-row");
                }
                if (arrayContains(KBD_4_ROW, fivecode) || arrayContains(KBD_4_ROW, language)) {
                    addToSummary(pref, "4-row");
                }
                pref.setIconSpaceReserved(false);
                parent.addPreference(pref);
                prefs.add(pref);
            }
            markDictionaries(prefs);
        }

        private static void addToSummary(Preference pref, String text) {
            CharSequence summary = pref.getSummary();
            pref.setSummary(TextUtils.isEmpty(summary) ? text : summary + ", " + text);
        }

        /**
         * Adds "dictionary available" to the languages that have one. In the background,
         * because it opens the dictionary of every language.
         */
        private void markDictionaries(final List<CheckBoxPreference> prefs) {
            final Context app = requireContext().getApplicationContext();
            final String text = getString(R.string.has_dictionary);
            final List<Locale> locales = mAvailableLanguages;
            final Handler main = new Handler(Looper.getMainLooper());
            LatinIMEUtil.runInBackground(() -> {
                for (int i = 0; i < locales.size(); i++) {
                    if (!hasDictionary(app, locales.get(i))) continue;
                    final Preference pref = prefs.get(i);
                    main.post(() -> addToSummary(pref, text));
                }
            });
        }

        private static boolean hasDictionary(Context context, Locale locale) {
            Configuration conf = new Configuration(context.getResources().getConfiguration());
            conf.setLocale(locale);
            Context localized = context.createConfigurationContext(conf);
            BinaryDictionary dictionary = new BinaryDictionary(localized,
                    LatinIME.getDictionary(localized.getResources()), Suggest.DIC_MAIN);
            // Is the dictionary larger than a placeholder? Arbitrarily chose a lower limit of
            // 4000-5000 words, whereas the LARGE_DICTIONARY is about 20000+ words.
            boolean found = dictionary.getSize() > Suggest.LARGE_DICTIONARY_THRESHOLD / 4;
            dictionary.close();
            if (found) return true;
            BinaryDictionary plugin = PluginManager.getDictionary(context, locale.getLanguage());
            if (plugin == null) return false;
            plugin.close();
            return true;
        }

        private static String get5Code(Locale locale) {
            String country = locale.getCountry();
            return locale.getLanguage()
                    + (TextUtils.isEmpty(country) ? "" : "_" + country);
        }

        @Override
        public void onPause() {
            super.onPause();
            // Save the selected languages
            String checkedLanguages = "";
            PreferenceGroup parent = getPreferenceScreen();
            int count = parent.getPreferenceCount();
            for (int i = 0; i < count; i++) {
                CheckBoxPreference pref = (CheckBoxPreference) parent.getPreference(i);
                if (pref.isChecked()) {
                    Locale locale = mAvailableLanguages.get(i);
                    checkedLanguages += get5Code(locale) + ",";
                }
            }
            if (checkedLanguages.length() < 1) checkedLanguages = null; // Save null
            SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(requireContext());
            Editor editor = sp.edit();
            editor.putString(LatinIME.PREF_SELECTED_LANGUAGES, checkedLanguages);
            editor.apply();
        }
    }

    /** All keyboard languages, sorted by their code. */
    private static List<Locale> getAvailableLanguages() {
        String[] codes = KBD_LOCALIZATIONS.clone();
        Arrays.sort(codes);
        List<Locale> locales = new ArrayList<>(codes.length);
        for (String code : codes) { // "zz" or "zz_YY"
            String language = code.substring(0, 2);
            // Exclude languages that are not relevant to LatinIME
            if (arrayContains(BLACKLIST_LANGUAGES, language)) continue;
            locales.add(code.length() > 2
                    ? LocaleUtils.make(language, code.substring(3)) : LocaleUtils.make(language));
        }
        return locales;
    }

    static boolean arrayContains(String[] array, String value) {
        for (int i = 0; i < array.length; i++) {
            if (array[i].equalsIgnoreCase(value)) return true;
        }
        return false;
    }
}
