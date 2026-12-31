package org.schabi.newpipe.settings;

import static org.schabi.newpipe.util.Localization.assureCorrectAppLanguage;

import android.content.Context;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import org.schabi.newpipe.R;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.plugin.PluginManifest;
import org.schabi.newpipe.plugin.PluginManager;
import org.schabi.newpipe.databinding.SettingsLayoutBinding;
import org.schabi.newpipe.util.DeviceUtils;
import org.schabi.newpipe.util.ThemeHelper;
import org.schabi.newpipe.views.FocusOverlayView;

/*
 * Created by Christian Schabesberger on 31.08.15.
 *
 * Copyright (C) Christian Schabesberger 2015 <chris.schabesberger@mailbox.org>
 * SettingsActivity.java is part of NewPipe.
 *
 * NewPipe is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NewPipe is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NewPipe.  If not, see <http://www.gnu.org/licenses/>.
 */

public class SettingsActivity extends AppCompatActivity implements
        PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {
    public static final String EXTRA_CONTENT_FILTER = "content_filter";
    public static final String EXTRA_PLUGINS = "plugins";
    public static final String EXTRA_EXOPLAYER = "exoplayer";
    /** Opens the account settings of the service with this id. */
    public static final String EXTRA_ACCOUNT_SERVICE_ID = "account_service_id";
    @Override
    protected void attachBaseContext(final Context base) {
        super.attachBaseContext(kr.moonwave.music.HyLanguage.localized(base));
    }

    @Override
    protected void onCreate(final Bundle savedInstanceBundle) {
        setTheme(ThemeHelper.getSettingsThemeStyle(this));
        assureCorrectAppLanguage(this);

        super.onCreate(savedInstanceBundle);
        final SettingsLayoutBinding settingsLayoutBinding =
                SettingsLayoutBinding.inflate(getLayoutInflater());
        setContentView(settingsLayoutBinding.getRoot());

        setSupportActionBar(settingsLayoutBinding.settingsToolbarLayout.toolbar);

        if (savedInstanceBundle == null) {
            final Fragment initialFragment;
            if (getIntent().hasExtra(EXTRA_ACCOUNT_SERVICE_ID)) {
                initialFragment = createAccountSettingsFragment(
                        getIntent().getIntExtra(EXTRA_ACCOUNT_SERVICE_ID, -1));
            } else if (getIntent().getBooleanExtra(EXTRA_PLUGINS, false)) {
                initialFragment = new PluginSettingsFragment();
            } else if (getIntent().getBooleanExtra(EXTRA_EXOPLAYER, false)) {
                initialFragment = new ExoPlayerSettingsFragment();
            } else if (getIntent().getBooleanExtra(EXTRA_CONTENT_FILTER, false)) {
                initialFragment = new FilterSettingsFragment();
            } else {
                initialFragment = new MainSettingsFragment();
            }
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.settings_fragment_holder, initialFragment)
                    .commit();
        }

        if (DeviceUtils.isTv(this)) {
            FocusOverlayView.setupFocusObserver(this);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(final Menu menu) {
        final ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setDisplayShowTitleEnabled(true);
        }

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(final MenuItem item) {
        final int id = item.getItemId();
        if (id == android.R.id.home) {
            if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
                finish();
            } else {
                getSupportFragmentManager().popBackStack();
            }
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onPreferenceStartFragment(@NonNull final PreferenceFragmentCompat caller,
                                             final Preference preference) {
        final Fragment fragment = instantiateFragment(preference.getFragment());
        // preferences created at runtime, such as service instances, pass their arguments here
        fragment.setArguments(preference.getExtras());
        showSettingsFragment(fragment);
        return true;
    }

    /**
     * @return the fragment where the user logs in to the service, or the account overview when
     * the service has no login screen
     */
    private static Fragment createAccountSettingsFragment(final int serviceId) {
        final java.util.function.Supplier<Fragment> factory = accountSettingsFactory(serviceId);
        return factory == null ? new AccountSettingsFragment() : factory.get();
    }

    public static boolean hasAccountSettings(final int serviceId) {
        return accountSettingsFactory(serviceId) != null;
    }

    @Nullable
    private static java.util.function.Supplier<Fragment> accountSettingsFactory(final int serviceId) {
        if (serviceId == ServiceList.YouTube.getServiceId()) {
            return YouTubeAccountSettingsFragment::new;
        } else if (serviceId == ServiceList.BiliBili.getServiceId()) {
            return BiliBiliAccountSettingsFragment::new;
        } else if (serviceId == ServiceList.NicoNico.getServiceId()) {
            return NicoNicoAccountSettingsFragment::new;
        }
        final PluginManifest manifest = PluginManager.INSTANCE.getLoadedManifest(serviceId);
        if (manifest != null && manifest.getLogin() != null) {
            return () -> PluginAccountSettingsFragment.Companion.newInstance(serviceId);
        }
        return null;
    }

    private Fragment instantiateFragment(@NonNull final String className) {
        return getSupportFragmentManager()
                .getFragmentFactory()
                .instantiate(this.getClassLoader(), className);
    }

    private void showSettingsFragment(final Fragment fragment) {
        getSupportFragmentManager().beginTransaction()
                .setCustomAnimations(R.animator.custom_fade_in, R.animator.custom_fade_out,
                        R.animator.custom_fade_in, R.animator.custom_fade_out)
                .replace(R.id.settings_fragment_holder, fragment)
                .addToBackStack(null)
                .commit();
    }

}
