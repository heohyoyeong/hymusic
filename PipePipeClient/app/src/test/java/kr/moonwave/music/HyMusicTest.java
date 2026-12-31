package kr.moonwave.music;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.preference.PreferenceManager;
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
import org.schabi.newpipe.R;
import org.schabi.newpipe.databinding.ActivityMainBinding;
import org.schabi.newpipe.settings.YouTubeAccountSettingsFragment;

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
        PreferenceManager.getDefaultSharedPreferences(app).edit()
                .putString(app.getString(R.string.app_language_key), "ko").commit();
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

    private void checkTabs(ModeTabs tabs, boolean video, int width) {
        int w = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        tabs.measure(w, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        tabs.layout(0, 0, width, tabs.getMeasuredHeight());
        assertEquals(2, tabs.getChildCount());
        assertEquals(main.d(60), tabs.getHeight() - tabs.getPaddingTop());
        var left = (TextView) tabs.getChildAt(0);
        var right = (TextView) tabs.getChildAt(1);
        assertEquals("음악", left.getText().toString());
        assertEquals("영상", right.getText().toString());
        assertEquals(!video, left.isSelected());
        assertEquals(video, right.isSelected());
        assertEquals(0, left.getLeft());
        assertEquals(left.getRight(), right.getLeft());
        assertEquals(width, right.getRight());
        assertTrue(Math.abs(left.getWidth() - right.getWidth()) <= 1);
        for (View tab : new View[]{left, right}) {
            assertTrue(tab.isClickable());
            assertTrue(tab.isFocusable());
            assertEquals(main.d(60), tab.getHeight());
        }
    }

    @Test public void musicUsesOnlyTwoEqualTabsOutsideTheScrollView() {
        ModeTabs tabs = main.findViewById(R.id.hy_mode_tabs);
        assertNotNull(tabs);
        assertSame(main.root.getParent().getParent(), tabs.getParent());
        assertNull(find(main.getWindow().getDecorView(), "로그인"));
        for (int width : new int[]{320, 591, 1080, 1600}) checkTabs(tabs, false, width);
    }

    private ActivityMainBinding videoLayout() {
        var context = new android.view.ContextThemeWrapper(main, R.style.DarkTheme_YouTube);
        return ActivityMainBinding.inflate(android.view.LayoutInflater.from(context));
    }

    @Test public void videoHasTheSameTabsAndIndependentContentAndPlayer() {
        var screen = videoLayout();
        var tabs = screen.hyModeTabs;
        int[] taps = new int[2];
        tabs.bind(true, () -> taps[0]++, () -> taps[1]++);
        for (int width : new int[]{320, 591, 1080, 1600}) checkTabs(tabs, true, width);
        assertTrue(tabs.getChildAt(0).performClick());
        assertTrue(tabs.getChildAt(1).performClick());
        assertArrayEquals(new int[]{1, 1}, taps);
        assertSame(screen.fragmentHolder.getParent(), screen.fragmentPlayerHolder.getParent());
        assertSame(tabs.getParent(), screen.fragmentHolder.getParent().getParent());
        assertTrue(screen.fragmentPlayerHolder.getParent() instanceof
                androidx.coordinatorlayout.widget.CoordinatorLayout);
        assertNotNull(com.google.android.material.bottomsheet.BottomSheetBehavior
                .from(screen.fragmentPlayerHolder));
        screen.toolbarLayout.getRoot().setVisibility(View.GONE);
        assertEquals(View.VISIBLE, tabs.getVisibility());
        ModeTabs.setFullscreen(screen.getRoot(), true);
        assertEquals(View.GONE, tabs.getVisibility());
        ModeTabs.setFullscreen(screen.getRoot(), false);
        assertEquals(View.VISIBLE, tabs.getVisibility());
    }

    private void tapAt(View root, float x, float y) {
        long time = android.os.SystemClock.uptimeMillis();
        for (int action : new int[]{android.view.MotionEvent.ACTION_DOWN,
                android.view.MotionEvent.ACTION_UP}) {
            var event = android.view.MotionEvent.obtain(time, time + action * 30L, action, x, y, 0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try {
                assertTrue(root.dispatchTouchEvent(event));
            } finally {
                event.recycle();
            }
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void wholeVideoHeaderAcceptsTapsEvenBeyondTheTextAndRoundedBackground() {
        var screen = videoLayout();
        var root = screen.getRoot();
        var tabs = screen.hyModeTabs;
        int[] taps = new int[2];
        tabs.bind(true, () -> taps[0]++, () -> taps[1]++);
        // A real window is required for Button's posted click callbacks.
        main.setContentView(root);
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(root.isAttachedToWindow());
        int width = tabs.getWidth();
        assertTrue(width > main.d(100));
        assertEquals(tabs.getBottom(), ((View) screen.fragmentHolder.getParent()).getTop());
        int y = tabs.getTop() + tabs.getPaddingTop() + main.d(30);
        tapAt(root, tabs.getPaddingLeft() + main.d(4), y);
        assertArrayEquals(new int[]{1, 0}, taps);
        tapAt(root, tabs.getChildAt(0).getRight() - 2, y);
        assertArrayEquals(new int[]{2, 0}, taps);
        tapAt(root, tabs.getChildAt(1).getLeft() + 2, y);
        tapAt(root, width - tabs.getPaddingRight() - main.d(4), y);
        assertArrayEquals(new int[]{2, 2}, taps);
    }

    @Test public void statusBarAndCutoutDoNotReduceOrDoubleTheTouchArea() {
        var tabs = videoLayout().hyModeTabs;
        tabs.bind(true, () -> {}, () -> {});
        var insets = new android.view.WindowInsets.Builder()
                .setInsets(android.view.WindowInsets.Type.statusBars(),
                        android.graphics.Insets.of(0, 44, 0, 0))
                .setInsets(android.view.WindowInsets.Type.displayCutout(),
                        android.graphics.Insets.of(24, 32, 12, 0)).build();
        tabs.dispatchApplyWindowInsets(insets);
        tabs.dispatchApplyWindowInsets(insets);
        assertEquals(44, tabs.getPaddingTop());
        assertEquals(24, tabs.getPaddingLeft());
        assertEquals(12, tabs.getPaddingRight());
        assertEquals(main.d(60), tabs.getChildAt(0).getLayoutParams().height);
    }

    @Test public void videoSettingsLoginLeadsDirectlyToYouTube() throws Exception {
        String ns = "http://schemas.android.com/apk/res/android";
        int rows = 0;
        try (var xml = main.getResources().getXml(R.xml.main_settings)) {
            while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (xml.getEventType() != org.xmlpull.v1.XmlPullParser.START_TAG
                        || xml.getDepth() != 2) continue;
                rows++;
                if (!"hy_login".equals(xml.getAttributeValue(ns, "key"))) continue;
                assertTrue(rows <= 6);
                assertEquals(R.string.login_title, xml.getAttributeResourceValue(ns, "title", 0));
                assertEquals(YouTubeAccountSettingsFragment.class.getName(),
                        xml.getAttributeValue(ns, "fragment"));
                return;
            }
        }
        fail("Login missing from video settings");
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
