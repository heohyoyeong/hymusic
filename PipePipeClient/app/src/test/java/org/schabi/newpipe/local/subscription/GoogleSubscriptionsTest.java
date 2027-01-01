package org.schabi.newpipe.local.subscription;

import android.app.Application;
import android.content.DialogInterface;
import android.os.Looper;
import androidx.appcompat.app.AlertDialog;
import org.robolectric.shadows.ShadowDialog;
import static org.robolectric.Shadows.shadowOf;
import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceFragmentCompat;

import org.junit.After;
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

import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import kr.moonwave.music.HyLanguage;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class GoogleSubscriptionsTest {
    private Context app;
    private static final String NAME = "unit@example.invalid";
    private static final String ID = "UCabcdefghijklmnopqrstuv";
    private static final List<GoogleSubscriptions.Channel> ONE = Collections.singletonList(
            new GoogleSubscriptions.Channel(ID, "테스트 채널", "https://example.invalid/thumb"));

    @Before public void setup() {
        app = RuntimeEnvironment.getApplication();
        ReflectionHelpers.setStaticField(DeviceUtils.class, "isTV", Boolean.FALSE);
        ReflectionHelpers.setStaticField(DeviceUtils.class, "isFireTV", Boolean.FALSE);
        GoogleSubscriptions.disconnect(app);
        HyLanguage.select(app, "ko");
    }

    @After public void after() {
        GoogleSubscriptions.disconnect(app);
    }

    @Test public void autoSyncRequiresConsentAndRespectsFreshness() {
        long now = System.currentTimeMillis();
        assertFalse(GoogleSubscriptions.due(app, now));
        GoogleSubscriptions.connect(app, NAME);
        assertTrue(GoogleSubscriptions.due(app, now));
        GoogleSubscriptions.store(app, ONE, now);
        assertEquals(NAME, GoogleSubscriptions.account(app));
        assertFalse(GoogleSubscriptions.due(app, now + TimeUnit.HOURS.toMillis(6) - 1));
        assertTrue(GoogleSubscriptions.due(app, now + TimeUnit.HOURS.toMillis(6)));
        assertEquals("테스트 채널", GoogleSubscriptions.channels(app).get(0).title);
        GoogleSubscriptions.requireConsent(app);
        assertTrue(GoogleSubscriptions.channels(app).isEmpty());
        assertFalse(GoogleSubscriptions.due(app, now));
        assertTrue(GoogleSubscriptions.needsConsent(app));
    }

    @Test public void replaceSnapshotAndDisconnectEmitOnlyRelevantChanges() {
        long now = System.currentTimeMillis();
        GoogleSubscriptions.connect(app, NAME);
        var changes = GoogleSubscriptions.changes().test();
        GoogleSubscriptions.store(app, ONE, now);
        assertEquals(Collections.singletonList(ID), GoogleSubscriptions.channelIds(app));
        GoogleSubscriptions.store(app, ONE, now);
        changes.assertValueCount(2);
        GoogleSubscriptions.store(app, Collections.emptyList(), now);
        assertEquals(0, GoogleSubscriptions.count(app));
        assertTrue(GoogleSubscriptions.channelIds(app).isEmpty());
        GoogleSubscriptions.store(app, ONE, now);
        GoogleSubscriptions.disconnect(app);
        changes.assertValueCount(5);
        changes.cancel();
        assertTrue(GoogleSubscriptions.channels(app).isEmpty());
        assertTrue(GoogleSubscriptions.account(app).isEmpty());
        assertEquals(0, GoogleSubscriptions.updated(app));
    }

    @Test public void switchAndExpiryDoNotExposePreviousAccount() {
        long now = System.currentTimeMillis();
        GoogleSubscriptions.connect(app, NAME);
        GoogleSubscriptions.store(app, ONE, now);
        GoogleSubscriptions.connect(app, "other@example.invalid");
        assertTrue(GoogleSubscriptions.channelIds(app).isEmpty());
        GoogleSubscriptions.store(app, ONE, now - TimeUnit.DAYS.toMillis(8));
        assertTrue(GoogleSubscriptions.channelIds(app).isEmpty());
        GoogleSubscriptions.expire(app, now);
        assertEquals(0, GoogleSubscriptions.count(app));
        assertTrue(GoogleSubscriptions.due(app, now));
    }

    @Test public void subscriptionScreenShowsConnectionWithoutFilePickerOrAutomaticPrompt() {
        try (var controller = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            SettingsActivity activity = controller.get();
            var host = new Fragment(R.layout.fragment_subscription);
            activity.getSupportFragmentManager().beginTransaction()
                    .replace(R.id.settings_fragment_holder, host).commitNow();
            var panel = host.getChildFragmentManager().findFragmentById(R.id.hy_subscription_panel);
            assertTrue(panel instanceof GoogleSubscriptionPanel);
            Button button = panel.requireView().findViewById(R.id.hy_sync_start);
            assertEquals("계정 연결", button.getText());
            assertEquals(View.GONE, panel.requireView().findViewById(R.id.hy_sync_manage).getVisibility());
            assertFalse(GoogleSubscriptions.due(app, System.currentTimeMillis()));
            assertTrue(button.performClick());
            AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
            assertTrue(dialog.isShowing());
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(GoogleSubscriptions.account(app).isEmpty());
            assertNull(shadowOf(activity).getNextStartedActivityForResult());
            button.performClick();
            dialog = (AlertDialog) ShadowDialog.getLatestDialog();
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            var request = shadowOf(activity).getNextStartedActivityForResult();
            assertNotNull(request);
            assertArrayEquals(new String[]{"com.google"},
                    request.intent.getStringArrayExtra("allowableAccountTypes"));
            assertTrue(GoogleSubscriptions.account(app).isEmpty());
        }
    }

    @Test public void loginSettingsOpensPanelAndDisplaysCachedCount() {
        GoogleSubscriptions.connect(app, NAME);
        GoogleSubscriptions.store(app, ONE, System.currentTimeMillis());
        try (var controller = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            var fm = controller.get().getSupportFragmentManager();
            fm.executePendingTransactions();
            var root = (PreferenceFragmentCompat) fm.findFragmentById(R.id.settings_fragment_holder);
            root.findPreference("hy_login").performClick();
            fm.executePendingTransactions();
            var account = (PreferenceFragmentCompat) fm.findFragmentById(R.id.settings_fragment_holder);
            account.findPreference("hy_google_subscriptions").performClick();
            fm.executePendingTransactions();
            var panel = fm.findFragmentById(R.id.settings_fragment_holder);
            assertTrue(panel instanceof GoogleSubscriptionPanel);
            TextView status = panel.requireView().findViewById(R.id.hy_sync_status);
            assertTrue(status.getText().toString().contains("채널 1개"));
            Button button = panel.requireView().findViewById(R.id.hy_sync_start);
            assertEquals("새로고침", button.getText());
            View manage = panel.requireView().findViewById(R.id.hy_sync_manage);
            assertEquals(View.VISIBLE, manage.getVisibility());
            manage.performClick();
            AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
            assertTrue(dialog.isShowing());
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(NAME, GoogleSubscriptions.account(app));
            assertEquals(1, GoogleSubscriptions.count(app));
        }
    }
}
