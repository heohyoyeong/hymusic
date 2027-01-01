package org.schabi.newpipe.local.subscription;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Reads a complete subscriptions.list snapshot for the account that granted youtube.readonly. */
final class YouTubeSubscriptionsApi {
    private static final int PAGE_SIZE = 50;
    private static final int MAX_PAGES = 100;
    private static final int MAX_PAGE_BYTES = 512 * 1024;
    private static final Pattern CHANNEL_ID = Pattern.compile("UC[A-Za-z0-9_-]{22}");
    private static final HttpUrl ENDPOINT = HttpUrl.get(
            "https://youtube.googleapis.com/youtube/v3/subscriptions").newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("mine", "true")
            .addQueryParameter("maxResults", String.valueOf(PAGE_SIZE))
            .addQueryParameter("fields", "nextPageToken,pageInfo(totalResults),"
                    + "items(snippet(resourceId(channelId),title,thumbnails(default(url))))")
            .build();

    // Do not reuse the video client's cookies, cache, request logging or interceptors.
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();

    private YouTubeSubscriptionsApi() { }

    static final class Failure extends IOException {
        public final int status;
        public final boolean quota;

        private Failure(final int status, final boolean quota) {
            super(status == 0 ? "Incomplete subscription data" : "Subscription HTTP " + status);
            this.status = status;
            this.quota = quota;
        }
    }

    private static Failure invalid() {
        return new Failure(0, false);
    }

    static List<GoogleSubscriptions.Channel> fetch(final String token) throws IOException {
        return fetch(token, CLIENT);
    }

    static List<GoogleSubscriptions.Channel> fetch(final String token, final Call.Factory calls)
            throws IOException {
        if (token == null || !token.matches("[A-Za-z0-9._~+/-]+=*")) {
            throw new Failure(401, false);
        }

        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
        final Map<String, GoogleSubscriptions.Channel> channels = new LinkedHashMap<>();
        final Set<String> tokens = new HashSet<>();
        String next = null;
        int expected = -1;
        int received = 0;
        for (int page = 0; page < MAX_PAGES; page++) {
            final HttpUrl url = next == null ? ENDPOINT : ENDPOINT.newBuilder()
                    .addQueryParameter("pageToken", next).build();
            final JsonObject result = request(calls, token, url, deadline);
            // NanoJSON returns an empty array for a missing key. Only a real [] means no channels.
            if (!(result.get("pageInfo") instanceof JsonObject info)
                    || !(result.get("items") instanceof JsonArray items)
                    || !(info.get("totalResults") instanceof Integer total)
                    || total < 0 || total > PAGE_SIZE * MAX_PAGES
                    || (expected >= 0 && total != expected)
                    || items.size() > PAGE_SIZE) {
                throw invalid();
            }
            expected = total;
            received += items.size();
            for (final Object value : items) {
                if (!(value instanceof JsonObject item)) throw invalid();
                final GoogleSubscriptions.Channel channel = parse(item.getObject("snippet"));
                channels.putIfAbsent(channel.id, channel);
            }

            if (!result.containsKey("nextPageToken")) {
                if (received != expected) throw invalid();
                return new ArrayList<>(channels.values());
            }
            next = result.getString("nextPageToken");
            if (received >= expected || items.isEmpty() || next == null || next.trim().isEmpty()
                    || next.length() > 4096 || !tokens.add(next)) {
                throw invalid();
            }
        }
        throw invalid();
    }

    private static GoogleSubscriptions.Channel parse(final JsonObject snippet) throws Failure {
        if (snippet == null || snippet.getObject("resourceId") == null) throw invalid();
        final String id = snippet.getObject("resourceId").getString("channelId");
        final String title = snippet.getString("title");
        if (id == null || !CHANNEL_ID.matcher(id).matches()
                || title == null || title.trim().isEmpty() || title.length() > 512) {
            throw invalid();
        }
        final String thumbnail = snippet.getObject("thumbnails", new JsonObject())
                .getObject("default", new JsonObject()).getString("url", "");
        final HttpUrl image = thumbnail.isEmpty() ? null : HttpUrl.parse(thumbnail);
        final String safeThumbnail = image != null && image.isHttps()
                && image.username().isEmpty() && image.password().isEmpty() ? image.toString() : "";
        return new GoogleSubscriptions.Channel(id, title.trim(), safeThumbnail);
    }

    private static JsonObject request(final Call.Factory calls, final String token,
                                      final HttpUrl url, final long deadline) throws IOException {
        final Request request = new Request.Builder().url(url)
                .header("Authorization", "Bearer " + token)
                .header("Cache-Control", "no-store")
                .build();
        final long remaining = deadline - System.nanoTime();
        if (remaining <= 0 || Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Subscription request interrupted");
        }
        final Call call = calls.newCall(request);
        call.timeout().timeout(Math.min(remaining, TimeUnit.SECONDS.toNanos(20)),
                TimeUnit.NANOSECONDS);
        try (Response response = call.execute()) {
            final int status = response.code();
            if (status != 200) {
                throw new Failure(status, status == 429 || status == 403 && quota(response.body()));
            }
            return json(response.body());
        } catch (final Failure failure) {
            throw failure;
        } catch (final IOException error) {
            // Network exceptions can contain the request URL or server-provided text.
            throw new IOException("Subscription request failed");
        }
    }

    private static JsonObject json(final ResponseBody body) throws IOException {
        if (body.source().request(MAX_PAGE_BYTES + 1L)) throw invalid();
        try {
            return JsonParser.object().from(body.byteStream());
        } catch (final JsonParserException error) {
            throw invalid();
        }
    }

    private static boolean quota(final ResponseBody body) {
        try {
            final JsonObject error = json(body).getObject("error");
            if (error == null) return false;
            if ("RESOURCE_EXHAUSTED".equals(error.getString("status"))) return true;
            for (final Object value : error.getArray("errors", new JsonArray())) {
                if (value instanceof JsonObject item) {
                    switch (item.getString("reason", "")) {
                        case "quotaExceeded":
                        case "dailyLimitExceeded":
                        case "rateLimitExceeded":
                        case "userRateLimitExceeded":
                            return true;
                        default:
                            break;
                    }
                }
            }
        } catch (final IOException ignored) {
            // Preserve the HTTP status even if the error body is unavailable.
        }
        return false;
    }
}
