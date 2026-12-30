package org.schabi.newpipe.player;

/** Count wall time between active playback events, never the media position or seek distance.
 * Called on the player thread. Reset the sampling window at discontinuities and long gaps.
 */
final class WatchTimeCounter {
    interface Sink {
        void add(String url, long elapsedMillis);
    }

    private final Sink sink;
    private String activeUrl;
    private long lastSample;
    private long pending;

    WatchTimeCounter(final Sink sink) {
        this.sink = sink;
    }

    void sample(final String url, final long now) {
        if (!url.equals(activeUrl)) {
            stop(now);
            activeUrl = url;
        } else {
            count(now);
            if (pending >= 15000) flush();
        }
        lastSample = now;
    }

    private void count(final long now) {
        final long elapsed = now - lastSample;
        // The normal ticker runs once per second. A long stall is not proof of playback.
        if (elapsed > 0 && elapsed <= 5000) pending += elapsed;
    }

    private void flush() {
        if (pending > 0) sink.add(activeUrl, pending);
        pending = 0;
    }

    void stop(final long now) {
        if (activeUrl != null) {
            count(now);
            flush();
            reset();
        }
    }

    void reset() {
        pending = 0;
        activeUrl = null;
        lastSample = 0;
    }
}
