package kr.moonwave.music;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.schabi.newpipe.MainActivity;
import org.schabi.newpipe.settings.SettingsActivity;
import org.schabi.newpipe.extractor.ServiceList;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class HyMusicTest {
    private ActivityController<Main> screen;
    private ServiceController<Player> service;
    private Main main;
    private Player player;

    @Before public void open() {
        // Use a phone profile and a plain Application to avoid starting the online services.
        org.robolectric.util.ReflectionHelpers.setStaticField(
                org.schabi.newpipe.util.DeviceUtils.class, "isFireTV", Boolean.FALSE);
        Application app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("songs", 0).edit().clear()
                .putString("list", "[[\"track\",\"content://local/42\"]]")
                .putBoolean("shuffle", true).commit();
        service = Robolectric.buildService(Player.class).create();
        player = service.get();
        shadowOf(app).setComponentNameAndServiceForBindService(
                new ComponentName(app, Player.class), player.onBind(new Intent()));
        screen = Robolectric.buildActivity(Main.class, new Intent(app, Main.class)).setup();
        main = screen.get();
        shadowOf(Looper.getMainLooper()).idle();
    }

    @After public void close() {
        if (screen != null) screen.pause().stop().destroy();
        if (service != null) service.destroy();
    }

    private View find(View node, String text) {
        if (node instanceof TextView t && text.contentEquals(t.getText())) return node;
        if (node instanceof ViewGroup g) {
            for (int i = 0; i < g.getChildCount(); i++) {
                View child = find(g.getChildAt(i), text);
                if (child != null) return child;
            }
        }
        return null;
    }

    private Intent tap(String label) {
        View button = find(main.getWindow().getDecorView(), label);
        assertNotNull(label, button);
        assertTrue(button.performClick());
        Intent intent = shadowOf(main).getNextStartedActivity();
        assertNotNull(intent);
        assertEquals(main.getPackageName(), intent.getComponent().getPackageName());
        assertNull(intent.getData());
        return intent;
    }

    @Test public void upgradePreservesLocalLibraryAndReturnDoesNotAutoplay() {
        assertSame(player, main.p);
        assertEquals("content://local/42", player.list.get(0).uri);
        assertTrue(player.order.shuffle);
        main.prefs().edit().putString("dest", "content://provider/tree/Music").commit();
        assertEquals("content://provider/tree/Music", main.folder());
        assertFalse(main.launchPending);
        assertNull(player.mp);
        assertNull(shadowOf(main).getNextStartedActivity());
    }

    @Test public void videoReusesTheGrantedMusicFolder() {
        var uri = android.net.Uri.parse("content://provider/tree/Music");
        String key = main.getString(org.schabi.newpipe.R.string.download_path_video_key);
        var settings = androidx.preference.PreferenceManager.getDefaultSharedPreferences(main);
        settings.edit().remove(key).commit();
        main.prefs().edit().putString("dest",uri.toString()).commit();
        main.getContentResolver().takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        main.offerVideoFolder();
        assertEquals(uri.toString(), settings.getString(key,null));
    }

    @Test public void videoDoesNotAdoptMissingGrantOrReplaceExplicitFolder() {
        String key = main.getString(org.schabi.newpipe.R.string.download_path_video_key);
        var settings = androidx.preference.PreferenceManager.getDefaultSharedPreferences(main);
        settings.edit().remove(key).commit();
        main.prefs().edit().putString("dest","content://provider/tree/Music").commit();
        main.offerVideoFolder();
        assertNull(settings.getString(key, null));
        settings.edit().putString(key, "content://provider/tree/Movies").commit();
        main.offerVideoFolder();
        assertEquals("content://provider/tree/Movies", settings.getString(key, null));
    }

    @Test public void videoUsesBuiltInPipePipe() {
        main.launchPending = true;
        Intent intent = tap("영상");
        assertEquals(MainActivity.class.getName(), intent.getComponent().getClassName());
        assertTrue(intent.getBooleanExtra("hymusic.open.video", false));
        assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0);
        assertFalse(main.launchPending);
    }

    @Test public void accountOpensBuiltInSettingsForYouTubeOnly() {
        Intent intent = tap("로그인");
        assertEquals(SettingsActivity.class.getName(), intent.getComponent().getClassName());
        assertEquals(1, intent.getExtras().size());
        assertEquals(ServiceList.YouTube.getServiceId(),
                intent.getIntExtra(SettingsActivity.EXTRA_ACCOUNT_SERVICE_ID, -1));
    }

    @Test public void emptyLibraryShowsImportInsteadOfIdlePlayer() {
        player.list.clear();
        player.index = -1;
        player.revision++;
        main.render();
        assertEquals(View.GONE, main.panel.getVisibility());
        assertNotNull(find(main.getWindow().getDecorView(), "+ 가져오기"));
        assertNotNull(find(main.getWindow().getDecorView(), "영상"));
    }

    @Test public void localVideoControlOnlyAppearsForVideo() {
        player.index = 0;
        player.list.get(0).title = "Local.mp3";
        main.render();
        assertEquals(View.GONE, main.mode.getVisibility());
        player.list.get(0).title = "Local.MP4";
        main.render();
        assertEquals(View.VISIBLE, main.mode.getVisibility());
        assertTrue(main.mode.performClick());
        assertEquals(View.VISIBLE, main.video.getVisibility());
        player.list.get(0).title = "Local.m4a";
        main.render();
        assertEquals(View.GONE, main.mode.getVisibility());
        assertEquals(View.GONE, main.video.getVisibility());
    }

    @Test public void videoDrawerHasOnlyFiveDestinations() {
        android.widget.PopupMenu nav = new android.widget.PopupMenu(main, main.root);
        nav.inflate(org.schabi.newpipe.R.menu.drawer_items);
        int[] ids = {org.schabi.newpipe.R.id.hy_downloads, org.schabi.newpipe.R.id.hy_bookmarks,
                org.schabi.newpipe.R.id.hy_subscriptions, org.schabi.newpipe.R.id.hy_history,
                org.schabi.newpipe.R.id.hy_settings};
        assertEquals(ids.length, nav.getMenu().size());
        for (int i = 0; i < ids.length; i++) {
            assertEquals(ids[i], nav.getMenu().getItem(i).getItemId());
        }
    }

    @Test public void defaultHomeIsCompactAndCustomTabsArePreserved() throws Exception {
        var tabs = org.schabi.newpipe.settings.tabs.TabsJsonHelper.getTabsFromJson(null);
        assertEquals(1, tabs.size());
        var custom = new java.util.ArrayList<>(tabs);
        custom.add(org.schabi.newpipe.settings.tabs.Tab.Type.BOOKMARKS.getTab());
        String serialized = org.schabi.newpipe.settings.tabs.TabsJsonHelper.getJsonToSave(custom);
        assertEquals(2, org.schabi.newpipe.settings.tabs.TabsJsonHelper.getTabsFromJson(serialized).size());
    }

    @Test public void localLicenseIsAvailableWithoutPromotion() throws Exception {
        var res = main.getResources();
        try (var stream = res.openRawResource(org.schabi.newpipe.R.raw.hy_gpl)) {
            assertTrue(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                    .contains("GNU GENERAL PUBLIC LICENSE"));
        }
        for (String name : new String[]{"donation_title", "donation_url", "sponsor_promote",
                "subscription_kofi_title", "donation_dialog_message", "proxy_token_summary"}) {
            assertEquals(0, res.getIdentifier(name, "string", main.getPackageName()));
        }
    }

    @Test public void shuffleVisitsEveryItemOnce() {
        Order order = new Order();
        for (int size = 0; size <= 100; size++) {
            java.util.Set<Integer> seen = new java.util.HashSet<>();
            int next = order.startShuffled(size);
            while (next != -1) {
                assertTrue(next >= 0 && next < size && seen.add(next));
                next = order.move(next, 1, false);
            }
            assertEquals(size, seen.size());
        }
    }
}
