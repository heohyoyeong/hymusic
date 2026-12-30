package org.schabi.newpipe.player;

import android.app.Application;

import androidx.room.Room;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.schabi.newpipe.database.AppDatabase;
import org.schabi.newpipe.database.Migrations;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class WatchTimeTest {
    @Test public void elapsedTimeExcludesPausesSeeksAndLongGaps() {
        List<Long> writes = new ArrayList<>();
        var clock = new WatchTimeCounter((url, elapsed) -> writes.add(elapsed));
        clock.sample("one", 0);
        clock.sample("one", 1000);
        clock.stop(1700);
        clock.stop(2000);
        clock.sample("one", 9000);
        clock.sample("one", 90000);
        clock.stop(90400);
        assertEquals(List.of(1700L, 400L), writes);
    }

    @Test public void batchesBelongToTheirOriginalStreamAndOptOutDiscardsPendingTime() {
        List<String> writes = new ArrayList<>();
        var clock = new WatchTimeCounter((url, elapsed) -> writes.add(url + elapsed));
        for (int i = 0; i <= 16; i++) clock.sample("a", 1000L * i);
        assertEquals(List.of("a15000"), writes);
        clock.sample("b", 17000);
        clock.sample("b", 18000);
        clock.reset();
        clock.stop(19000);
        assertEquals(List.of("a15000", "a2000"), writes);
    }

    @Test public void migrateReal902SchemaAndPreserveWatchTotalsAcrossReplays() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        String name = "hy-watched-upgrade.db";
        app.deleteDatabase(name);
        Path path = Path.of("schemas", AppDatabase.class.getName(), "902.json");
        if (!Files.exists(path)) path = Path.of("app").resolve(path);
        var schema = new JSONObject(Files.readString(path)).getJSONObject("database");
        try (var old = app.openOrCreateDatabase(name, 0, null)) {
            JSONArray tables = schema.getJSONArray("entities");
            for (int i = 0; i < tables.length(); i++) {
                JSONObject table = tables.getJSONObject(i);
                String key = table.getString("tableName");
                old.execSQL(table.getString("createSql").replace("${TABLE_NAME}", key));
                JSONArray indices = table.optJSONArray("indices");
                for (int k = 0; indices != null && k < indices.length(); k++) {
                    old.execSQL(indices.getJSONObject(k).getString("createSql")
                            .replace("${TABLE_NAME}", key));
                }
            }
            JSONArray setup = schema.getJSONArray("setupQueries");
            for (int i = 0; i < setup.length(); i++) old.execSQL(setup.getString(i));
            old.execSQL("INSERT INTO streams(uid,service_id,url,title,stream_type,duration,"
                    + "uploader,is_paid) VALUES (1,0,'url','title','VIDEO_STREAM',300,'author',0)");
            old.execSQL("INSERT INTO stream_history VALUES (1,1000,1),(1,2000,2)");
            old.execSQL("INSERT INTO stream_state(stream_id,progress_time) VALUES (1,267000)");
            old.setVersion(902);
        }

        AppDatabase db = Room.databaseBuilder(app, AppDatabase.class, name)
                .allowMainThreadQueries().addMigrations(Migrations.MIGRATION_902_903).build();
        try {
            var history = db.streamHistoryDAO();
            var before = history.recentStats(0, 10).get(0);
            assertEquals(0L, before.getWatchedMillis());
            assertEquals(267000L, before.getProgressMillis());
            assertEquals(3L, before.getWatchCount());
            assertTrue(history.recentStats(1, 10).isEmpty());
            assertEquals(0, history.addWatchedMillis(1, "url", 9000));
            assertEquals(1, history.addWatchedMillis(0, "url", 10000));
            var entry = history.getLatestEntry(1);
            assertEquals(10000L, entry.getWatchedMillis());
            history.delete(entry);
            entry.setAccessDate(entry.getAccessDate().plusMinutes(1));
            entry.setRepeatCount(entry.getRepeatCount() + 1L);
            history.insert(entry);
            assertEquals(1, history.addWatchedMillis(0, "url", 2000));
            var after = history.recentStats(0, 10).get(0);
            assertEquals(12000L, after.getWatchedMillis());
            assertEquals(4L, after.getWatchCount());
            history.deleteAll();
            assertEquals(0, history.addWatchedMillis(0, "url", 500));
            assertTrue(history.recentStats(0, 10).isEmpty());
        } finally {
            db.close();
            app.deleteDatabase(name);
        }
    }
}
