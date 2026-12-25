package org.pocketworkstation.pckeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * The word lists for the suggestions. Most languages come with the app (assets/dict, made by
 * tools/dictionaries/generate.py); any number of them can be used at the same time, whatever
 * the keyboard layout. Add-on dictionary apps still work for the other layouts' languages.
 */
final class Dictionaries {
    private static final String TAG = "HK/Dictionaries";

    /**
     * The user's own languages, the preferred first: "lb,fr,de,en". Empty (the default) uses
     * the language of the current keyboard layout.
     */
    static final String PREF_LANGUAGES = "pref_dictionary_order";
    // Up to 3.6.1: a set of languages, used when the switch to follow the layout was off.
    private static final String OLD_PREF_LANGUAGES = "pref_dictionaries";
    private static final String OLD_PREF_FOLLOW_LAYOUT = "pref_dictionary_follow_layout";

    /** The languages that come with the app; the same as in R.array.dictionary_values. */
    private static final List<String> BUNDLED = Arrays.asList(
            "lb", "fr", "de", "en", "ar", "bg", "ca", "cs", "da", "el", "es", "fa", "fi", "he",
            "hr", "hu", "id", "it", "lt", "lv", "nb", "nl", "pl", "pt", "ro", "ru", "sk", "sl",
            "sr", "sv", "ta", "tl", "tr", "uk", "vi");
    /** The old set until the user changed it. */
    private static final List<String> OLD_LANGUAGES = Arrays.asList("lb", "fr", "de", "en");

    // Kept once loaded (about 0.5 to 1 MB each), so switching layouts doesn't read them again.
    private static final Map<String, BinaryDictionary> sLoaded = new HashMap<>();

    private Dictionaries() {}

    /** Android still uses the old codes of some languages. */
    private static String newCode(String language) {
        return "iw".equals(language) ? "he" : "in".equals(language) ? "id" : language;
    }

    /** Is there a word list for this language, bundled or as an add-on app? */
    static boolean isAvailable(String language) {
        return BUNDLED.contains(newCode(language)) || PluginManager.hasDictionary(language);
    }

    /** The user's own languages, the preferred first; none to follow the keyboard layout. */
    static List<String> chosen(SharedPreferences prefs) {
        List<String> result = new ArrayList<>();
        String languages = prefs.getString(PREF_LANGUAGES, null);
        if (languages != null) {
            Collections.addAll(result, languages.split(","));
            result.retainAll(BUNDLED);
        } else if (!prefs.getBoolean(OLD_PREF_FOLLOW_LAYOUT, true)) {
            result.addAll(BUNDLED);
            result.retainAll(prefs.getStringSet(OLD_PREF_LANGUAGES, new HashSet<>(OLD_LANGUAGES)));
        }
        return result;
    }

    /** Saves the user's own languages, the preferred first. */
    static void setChosen(SharedPreferences prefs, List<String> languages) {
        prefs.edit().putString(PREF_LANGUAGES, String.join(",", languages)).apply();
    }

    /** The languages to suggest words in while this layout language is in use. */
    static List<String> languagesFor(SharedPreferences prefs, String layoutLanguage) {
        List<String> result = chosen(prefs);
        // The bundled ones are chosen in the settings, add-on apps by installing them.
        if (!result.isEmpty() && BUNDLED.contains(newCode(layoutLanguage))) return result;
        if (isAvailable(layoutLanguage)) result.add(layoutLanguage);
        return result;
    }

    /** Opens the word lists. Reads files, so call it on the background thread. */
    static List<BinaryDictionary> load(Context context, List<String> languages) {
        List<BinaryDictionary> result = new ArrayList<>();
        for (String language : languages) {
            BinaryDictionary dictionary = load(context, language);
            if (dictionary != null) result.add(dictionary);
        }
        return Collections.unmodifiableList(result);
    }

    private static synchronized BinaryDictionary load(Context context, String code) {
        String language = newCode(code);
        if (!BUNDLED.contains(language)) return PluginManager.getDictionary(context, code);
        BinaryDictionary dictionary = sLoaded.get(language);
        if (dictionary == null) {
            try {
                InputStream in = context.getAssets().open("dict/" + language + ".dict");
                dictionary = new BinaryDictionary(new InputStream[] { in }, Suggest.DIC_MAIN);
            } catch (IOException e) {
                Log.w(TAG, "No dictionary for " + language, e);
                return null;
            }
            sLoaded.put(language, dictionary);
        }
        return dictionary;
    }
}
