package kr.moonwave.music;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;

import androidx.preference.ListPreference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.schabi.newpipe.R;
import org.schabi.newpipe.settings.SettingsActivity;
import org.schabi.newpipe.util.DeviceUtils;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class LanguageSettingsTest {
    private Application app;
    private SharedPreferences preferences;

    @Before public void prepare() {
        app = RuntimeEnvironment.getApplication();
        ReflectionHelpers.setStaticField(DeviceUtils.class, "isFireTV", Boolean.FALSE);
        ReflectionHelpers.setStaticField(DeviceUtils.class, "isTV", Boolean.FALSE);
        preferences = PreferenceManager.getDefaultSharedPreferences(app);
        preferences.edit().clear().commit();
    }

    @Test public void languageSelectionUpdatesBothModesAndKeepsOtherSettings() {
        String key = app.getString(R.string.default_resolution_key);
        String folder = app.getString(R.string.download_path_video_key);
        preferences.edit().putString(key, "720p").putString(folder, "content://local/42").commit();
        String[][] labels = {
                {"ko", "음악", "영상", "앱 언어", "+ 가져오기"},
                {"ru", "Музыка", "Видео", "Язык приложения", "+ Добавить"},
                {"en", "Music", "Video", "App language", "+ Import"}
        };
        for (String[] choice : labels) {
            assertTrue(HyLanguage.select(app, choice[0]));
            Context screen = HyLanguage.localized(app);
            assertEquals(choice[0], HyLanguage.code(screen));
            assertEquals(choice[1], screen.getString(R.string.hy_music_label));
            assertEquals(choice[2], screen.getString(R.string.hy_video_label));
            assertEquals(choice[3], screen.getString(R.string.hy_language));
            assertEquals(choice[4], screen.getString(R.string.hy_local_import_files));
            assertEquals("720p", preferences.getString(key, ""));
            assertEquals("content://local/42", preferences.getString(folder, ""));
        }
    }

    @Test public void legacyRegionalCodesStillWorkAndInvalidInputIsIgnored() {
        String key = app.getString(R.string.app_language_key);
        preferences.edit().putString(key, "ko-KR").commit();
        assertEquals("ko", HyLanguage.code(app));
        preferences.edit().putString(key, "ru_RU").commit();
        assertEquals("ru", HyLanguage.code(app));
        assertFalse(HyLanguage.select(app, "de"));
        assertEquals("ru_RU", preferences.getString(key, ""));
    }

    private static PreferenceScreen screen(SettingsActivity host) {
        host.getSupportFragmentManager().executePendingTransactions();
        PreferenceFragmentCompat fragment = (PreferenceFragmentCompat) host
                .getSupportFragmentManager().findFragmentById(R.id.settings_fragment_holder);
        return fragment.getPreferenceScreen();
    }

    @Test public void compactSettingsOfferExactlyThreeLanguagesAndUpdateImmediately() {
        HyLanguage.select(app, "ko");
        try (var controller = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            PreferenceScreen root = screen(controller.get());
            assertEquals(6, root.getPreferenceCount());
            ListPreference language = (ListPreference) root.getPreference(0);
            assertEquals("앱 언어", language.getTitle());
            assertEquals("한국어", language.getSummary());
            assertArrayEquals(new String[]{"한국어", "English", "Русский"}, language.getEntries());
            assertArrayEquals(new String[]{"ko", "en", "ru"}, language.getEntryValues());
            language.performClick();
            var fragments = controller.get().getSupportFragmentManager();
            fragments.executePendingTransactions();
            var picker = (androidx.fragment.app.DialogFragment) fragments.getFragments()
                    .stream().filter(f -> f instanceof androidx.fragment.app.DialogFragment)
                    .findFirst().orElseThrow();
            var dialog = (androidx.appcompat.app.AlertDialog) picker.requireDialog();
            assertTrue(dialog.getListView().performItemClick(null, 2, 2));
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals("ru", HyLanguage.code(app));
            PreferenceScreen updated = screen(controller.get());
            assertEquals("Русский", updated.getPreference(0).getSummary());
            assertEquals("Качество и воспроизведение", updated.getPreference(1).getTitle());
        }
    }

    @Test public void qualityScreenKeepsExistingValueAndHasMatchingChoices() {
        HyLanguage.select(app, "ko");
        String key = app.getString(R.string.default_resolution_key);
        preferences.edit().putString(key, "720p").commit();
        try (var controller = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            screen(controller.get()).getPreference(1).performClick();
            PreferenceScreen quality = screen(controller.get());
            assertEquals(7, quality.getPreferenceCount());
            assertEquals("720p", quality.findPreference(key).getSummary());
            for (int i = 0; i < 6; i++) {
                ListPreference row = (ListPreference) quality.getPreference(i);
                assertEquals(row.getEntries().length, row.getEntryValues().length);
                assertNotNull(row.getEntry());
            }
        }
    }

    @Test public void downloadsUseLocalizedTitlesAndRespectTheAskSwitch() {
        HyLanguage.select(app, "ru");
        try (var controller = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            screen(controller.get()).getPreference(2).performClick();
            PreferenceScreen downloads = screen(controller.get());
            assertEquals("Загрузки", downloads.getTitle());
            assertEquals(4, downloads.getPreferenceCount());
            var video = downloads.findPreference(app.getString(R.string.download_path_video_key));
            var audio = downloads.findPreference(app.getString(R.string.download_path_audio_key));
            assertTrue(video.isEnabled());
            assertTrue(audio.isEnabled());
            downloads.findPreference(app.getString(R.string.downloads_storage_ask)).performClick();
            assertFalse(video.isEnabled());
            assertFalse(audio.isEnabled());
        }
    }
}
