package com.buddyapps.minenotes;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;

import java.io.File;
import java.util.Locale;

/** Central language and first-run state. Notes and attachments are never touched here. */
public final class I18n {
    public static final String PREFS_NAME = "notecraft";
    public static final String KEY_LANGUAGE = "language";
    public static final String KEY_FIRST_RUN_COMPLETE = "first_run_complete";
    public static final String KEY_ONBOARDING_CREATED = "onboarding_note_created";
    public static final String[] LANGUAGES = {"tr", "en", "es", "ru"};

    private I18n() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isSupported(String language) {
        if (language == null) return false;
        for (String item : LANGUAGES) if (item.equals(language)) return true;
        return false;
    }

    public static String getLanguage(Context context) {
        String saved = prefs(context).getString(KEY_LANGUAGE, "");
        if (isSupported(saved)) return saved;
        String system = Locale.getDefault().getLanguage();
        if (isSupported(system)) return system;
        return "en";
    }

    public static Locale localeFor(String language) {
        return new Locale(isSupported(language) ? language : "en");
    }

    /** Wraps an activity/widget context so resources follow the saved app language. */
    public static Context wrap(Context context) {
        Locale locale = localeFor(getLanguage(context));
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                Configuration.class.getMethod("setLocale", Locale.class).invoke(configuration, locale);
            } catch (Exception ignored) {
                configuration.locale = locale;
            }
        } else {
            configuration.locale = locale;
        }
        if (Build.VERSION.SDK_INT >= 17) configuration.setLayoutDirection(locale);
        return context.createConfigurationContext(configuration);
    }

    public static boolean hasExistingData(Context context) {
        if (new File(context.getFilesDir(), "notecraft/notebooks.json").exists()) return true;
        SharedPreferences preferences = prefs(context);
        return preferences.contains(KEY_LANGUAGE) || preferences.contains(KEY_ONBOARDING_CREATED);
    }

    /** Existing installations must not be sent through first launch after an update. */
    public static void migrateExistingInstall(Context context) {
        SharedPreferences preferences = prefs(context);
        if (hasExistingData(context) && !preferences.getBoolean(KEY_FIRST_RUN_COMPLETE, false)) {
            preferences.edit()
                    .putBoolean(KEY_FIRST_RUN_COMPLETE, true)
                    .putBoolean(KEY_ONBOARDING_CREATED, true)
                    .apply();
        }
    }

    public static boolean isFirstRun(Context context) {
        return !prefs(context).getBoolean(KEY_FIRST_RUN_COMPLETE, false);
    }

    public static void completeFirstRun(Context context, String language) {
        prefs(context).edit()
                .putString(KEY_LANGUAGE, language)
                .putBoolean(KEY_FIRST_RUN_COMPLETE, true)
                .apply();
    }

    public static boolean isOnboardingCreated(Context context) {
        return prefs(context).getBoolean(KEY_ONBOARDING_CREATED, false);
    }

    public static String noteCount(Context context, int count) {
        return context.getString(count == 1 ? R.string.note_count_one : R.string.note_count, count);
    }

    public static void markOnboardingCreated(Context context) {
        prefs(context).edit().putBoolean(KEY_ONBOARDING_CREATED, true).apply();
    }
}
