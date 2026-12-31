package kr.moonwave.music;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

import androidx.preference.PreferenceManager;

import org.schabi.newpipe.R;
import org.schabi.newpipe.util.Localization;

import java.util.Locale;

/** A shared UI language for the local player, video activities and services. */
public final class HyLanguage {
    private HyLanguage() { }

    private static boolean supported(final String code) {
        return "ko".equals(code) || "en".equals(code) || "ru".equals(code);
    }

    public static String code(final Context context) {
        final String stored = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(context.getString(R.string.app_language_key), "system");
        if (supported(stored)) return stored;
        if (stored != null && !"system".equals(stored)) {
            final String code = Locale.forLanguageTag(stored.replace('_', '-')).getLanguage();
            if (supported(code)) return code;
        }
        final String device = Resources.getSystem().getConfiguration().getLocales().get(0).getLanguage();
        return supported(device) ? device : "ko";
    }

    public static Locale locale(final Context context) {
        return Locale.forLanguageTag(code(context));
    }

    public static Context localized(final Context base) {
        final Locale target = locale(base);
        if (base.getResources().getConfiguration().getLocales().get(0).equals(target)) return base;
        final Configuration override = new Configuration();
        override.setLocale(target);
        return base.createConfigurationContext(override);
    }

    public static boolean select(final Context context, final String language) {
        if (!supported(language)) return false;
        final Context app = context.getApplicationContext();
        PreferenceManager.getDefaultSharedPreferences(app).edit()
                .putString(app.getString(R.string.app_language_key), language).apply();
        Localization.assureCorrectAppLanguage(app);
        Localization.initPrettyTime(Localization.resolvePrettyTime(app));
        return true;
    }
}
