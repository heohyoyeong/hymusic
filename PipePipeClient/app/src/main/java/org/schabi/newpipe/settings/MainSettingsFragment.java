package org.schabi.newpipe.settings;

import android.os.Bundle;

import androidx.preference.ListPreference;

import org.schabi.newpipe.util.NavigationHelper;

import kr.moonwave.music.HyLanguage;

public class MainSettingsFragment extends BasePreferenceFragment {
    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        addPreferencesFromResourceRegistry();
        final ListPreference language = findPreference("hy_language");
        language.setValue(HyLanguage.code(requireContext()));
        language.setOnPreferenceChangeListener((preference, value) -> {
            final var host = requireActivity();
            if (!HyLanguage.select(host, (String) value)) return false;
            // Let the list dialog finish closing before rebuilding its host.
            host.getWindow().getDecorView().post(() -> {
                if (!host.isFinishing() && !host.isDestroyed()) host.recreate();
            });
            return true;
        });
        findPreference("hy_about").setOnPreferenceClickListener(preference -> {
            NavigationHelper.openAbout(requireActivity());
            return true;
        });
    }
}
