package org.schabi.newpipe.local.subscription;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import io.reactivex.rxjava3.core.BackpressureStrategy;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import io.reactivex.rxjava3.subjects.Subject;

/** A replaceable Google snapshot, deliberately separate from the local subscription database. */
public final class GoogleSubscriptions {
    private static final String FILE = "hy_youtube_subscriptions";
    private static final String ACCOUNT = "account";
    private static final String UPDATED = "updated";
    private static final String COUNT = "count";
    private static final String CHANNELS = "channels";
    private static final String NEEDS_CONSENT = "needs_consent";
    private static final long MAX_AGE = TimeUnit.DAYS.toMillis(7);
    private static final long REFRESH_INTERVAL = TimeUnit.HOURS.toMillis(6);
    private static final AtomicLong VERSION = new AtomicLong();
    private static final Subject<Long> CHANGES =
            BehaviorSubject.createDefault(0L).toSerialized();

    private GoogleSubscriptions() { }

    public static final class Channel {
        public final String id;
        public final String title;
        public final String thumbnail;

        public Channel(String id, String title, String thumbnail) {
            this.id = id;
            this.title = title;
            this.thumbnail = thumbnail;
        }

        public String url() {
            return "https://www.youtube.com/channel/" + id;
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static Flowable<Long> changes() {
        return CHANGES.toFlowable(BackpressureStrategy.LATEST);
    }

    static String account(Context ctx) {
        return prefs(ctx).getString(ACCOUNT, "");
    }

    static boolean needsConsent(Context ctx) {
        return prefs(ctx).getBoolean(NEEDS_CONSENT, false);
    }

    static long updated(Context ctx) {
        return prefs(ctx).getLong(UPDATED, 0L);
    }

    static int count(Context ctx) {
        return prefs(ctx).getInt(COUNT, 0);
    }

    static boolean due(Context ctx, long now) {
        if (account(ctx).isEmpty() || needsConsent(ctx)) return false;
        long time = updated(ctx);
        return time == 0 || now < time || now - time >= REFRESH_INTERVAL;
    }

    static synchronized void connect(Context ctx, String name) {
        if (name.isEmpty()) throw new IllegalArgumentException("Missing account");
        boolean changed = !account(ctx).equals(name);
        SharedPreferences.Editor editor = prefs(ctx).edit();
        if (changed) editor.clear();
        editor.putString(ACCOUNT, name).remove(NEEDS_CONSENT).apply();
        if (changed) CHANGES.onNext(VERSION.incrementAndGet());
    }

    static synchronized void disconnect(Context ctx) {
        prefs(ctx).edit().clear().apply();
        CHANGES.onNext(VERSION.incrementAndGet());
    }

    static synchronized void requireConsent(Context ctx) {
        String name = account(ctx);
        if (name.isEmpty()) return;
        prefs(ctx).edit().clear().putString(ACCOUNT, name).putBoolean(NEEDS_CONSENT, true).apply();
        CHANGES.onNext(VERSION.incrementAndGet());
    }

    static synchronized void expire(Context ctx, long now) {
        long time = updated(ctx);
        if (time != 0 && (now < time || now - time >= MAX_AGE)) {
            prefs(ctx).edit().remove(CHANNELS).remove(COUNT).remove(UPDATED).apply();
            CHANGES.onNext(VERSION.incrementAndGet());
        }
    }

    /** Called on the IO dispatcher. Never store a Google token or a partial page. */
    static void store(Context ctx, List<Channel> list, long nowMillis) {
        save(ctx, encode(list), list.size(), nowMillis);
    }

    static String encode(List<Channel> list) {
        JSONArray rows = new JSONArray();
        for (Channel c : list) rows.put(new JSONArray().put(c.id).put(c.title).put(c.thumbnail));
        return rows.toString();
    }

    static synchronized void save(Context ctx, String json, int count, long nowMillis) {
        boolean changed = !json.equals(prefs(ctx).getString(CHANNELS, null));
        prefs(ctx).edit().putString(CHANNELS, json).putInt(COUNT, count)
                .putLong(UPDATED, nowMillis).apply();
        if (changed) CHANGES.onNext(VERSION.incrementAndGet());
    }

    public static List<Channel> channels(Context ctx) {
        final String json;
        synchronized (GoogleSubscriptions.class) {
            long now = System.currentTimeMillis();
            long time = updated(ctx);
            if (time == 0 || now < time || now - time >= MAX_AGE) return Collections.emptyList();
            json = prefs(ctx).getString(CHANNELS, "[]");
        }
        try {
            JSONArray rows = new JSONArray(json);
            List<Channel> channels = new ArrayList<>(rows.length());
            for (int i = 0; i < rows.length(); i++) {
                JSONArray row = rows.getJSONArray(i);
                channels.add(new Channel(row.getString(0), row.getString(1), row.getString(2)));
            }
            return Collections.unmodifiableList(channels);
        } catch (JSONException invalid) {
            return Collections.emptyList();
        }
    }

    public static List<String> channelIds(Context ctx) {
        List<String> result = new ArrayList<>();
        for (Channel channel : channels(ctx)) result.add(channel.id);
        return result;
    }
}
