package org.schabi.newpipe.local.subscription;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.*;

public class YouTubeSubscriptionsApiTest {
    private static final String TOKEN = "fake.access-token";
    private static final String FIRST = "UCabcdefghijklmnopqrstuv";
    private static final String SECOND = "UCABCDEFGHIJKLMNOPQRSTUV";

    private static String item(final String id, final String title, final String image) {
        return "{\"snippet\":{\"resourceId\":{\"channelId\":\"" + id + "\"},\"title\":\""
                + title + "\",\"thumbnails\":{\"default\":{\"url\":\"" + image + "\"}}}}";
    }

    private static String page(final int count, final String token, final String... items) {
        return "{\"pageInfo\":{\"totalResults\":" + count + "},"
                + (token == null ? "" : "\"nextPageToken\":\"" + token + "\",")
                + "\"items\":[" + String.join(",", items) + "]}";
    }

    private static Response reply(final Request request, final int status, final String json) {
        return new Response.Builder().protocol(Protocol.HTTP_1_1).request(request)
                .code(status).message("fixture").body(ResponseBody.create(json, null)).build();
    }

    // The application interceptor always returns a fixture without proceeding to the network.
    private static OkHttpClient fixture(final int status, final String json) {
        return new OkHttpClient.Builder().addInterceptor(chain ->
                reply(chain.request(), status, json)).build();
    }

    private static YouTubeSubscriptionsApi.Failure rejected(final int status, final String json) {
        return assertThrows(YouTubeSubscriptionsApi.Failure.class,
                () -> YouTubeSubscriptionsApi.fetch(TOKEN, fixture(status, json)));
    }

    @Test public void fetchesAllPagesWithEncodedTokensAndDeduplicatesByChannelId()
            throws IOException {
        final List<Request> calls = new ArrayList<>();
        final String first = item(FIRST, "음악", "https://example.org/avatar");
        final String second = item(SECOND, "Видео", "http://example.org/avatar");
        final String next = "a+b/c=&mine=false";
        final OkHttpClient fake = new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.add(chain.request());
            assertTrue(calls.size() <= 2);
            return reply(chain.request(), 200, calls.size() == 1
                    ? page(3, next, first) : page(3, null, first, second));
        }).build();

        final List<GoogleSubscriptions.Channel> result = YouTubeSubscriptionsApi.fetch(TOKEN, fake);
        assertEquals(2, calls.size());
        assertNull(calls.get(0).url().queryParameter("pageToken"));
        assertEquals(next, calls.get(1).url().queryParameter("pageToken"));
        for (final Request request : calls) {
            assertTrue(request.url().isHttps());
            assertEquals("youtube.googleapis.com", request.url().host());
            assertEquals("/youtube/v3/subscriptions", request.url().encodedPath());
            assertEquals("GET", request.method());
            assertEquals("snippet", request.url().queryParameter("part"));
            assertEquals("50", request.url().queryParameter("maxResults"));
            assertEquals(List.of("true"), request.url().queryParameterValues("mine"));
            assertEquals("Bearer " + TOKEN, request.header("Authorization"));
            assertEquals("no-store", request.header("Cache-Control"));
            assertNull(request.header("Cookie"));
            assertFalse(request.url().toString().contains(TOKEN));
        }
        assertEquals(2, result.size());
        assertEquals(FIRST, result.get(0).id);
        assertEquals("음악", result.get(0).title);
        assertEquals("https://example.org/avatar", result.get(0).thumbnail);
        assertEquals(SECOND, result.get(1).id);
        assertEquals("Видео", result.get(1).title);
        assertEquals("", result.get(1).thumbnail);
    }

    @Test public void onlyExplicitlyEmptyListClearsPreviousSnapshot() throws IOException {
        assertTrue(YouTubeSubscriptionsApi.fetch(TOKEN, fixture(200, page(0, null))).isEmpty());
        assertEquals(0, rejected(200, "{}").status);
        assertEquals(0, rejected(200, "{\"pageInfo\":{\"totalResults\":0}}").status);
        assertEquals(0, rejected(200, "{\"pageInfo\":{\"totalResults\":0},\"items\":null}").status);
        assertEquals(0, rejected(200, "{\"pageInfo\":{\"totalResults\":0},\"items\":{}}").status);
        assertEquals(0, rejected(200, page(1, null)).status);
        assertEquals(0, rejected(200, page(1, "next")).status);
    }

    @Test public void rejectsMalformedOrTruncatedSnapshots() {
        final String first = item(FIRST, "First", "");
        assertEquals(0, rejected(200, page(2, null, first)).status);
        assertEquals(0, rejected(200, page(2, null, first, "{}")).status);
        assertEquals(0, rejected(200, page(1, null, item("bad", "No ID", ""))).status);
        assertEquals(0, rejected(200, page(1, null, item(FIRST, "  ", ""))).status);
        assertEquals(0, rejected(200, "{\"items\":[").status);
        assertEquals(0, rejected(200, page(1, null, item(FIRST, "x".repeat(530000), ""))).status);
    }

    @Test public void rejectsRepeatedContinuationTokens() {
        final AtomicInteger calls = new AtomicInteger();
        final OkHttpClient fake = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertTrue(calls.incrementAndGet() <= 2);
            return reply(chain.request(), 200, page(10, "same", item(FIRST, "First", "")));
        }).build();
        assertThrows(YouTubeSubscriptionsApi.Failure.class,
                () -> YouTubeSubscriptionsApi.fetch(TOKEN, fake));
        assertEquals(2, calls.get());
    }

    @Test public void serverFailureOnSecondPageNeverReturnsPartialResult() {
        final OkHttpClient fake = new OkHttpClient.Builder().addInterceptor(chain ->
                chain.request().url().queryParameter("pageToken") == null
                        ? reply(chain.request(), 200, page(2, "next", item(FIRST, "First", "")))
                        : reply(chain.request(), 401, "private details")).build();
        final var error = assertThrows(YouTubeSubscriptionsApi.Failure.class,
                () -> YouTubeSubscriptionsApi.fetch(TOKEN, fake));
        assertEquals(401, error.status);
        assertFalse(error.quota);
        assertFalse(error.getMessage().contains("private"));
        assertNull(error.getCause());
    }

    @Test public void distinguishesQuotaFailuresFromOtherErrorsAndRejectsRedirects() {
        assertTrue(rejected(403, "{\"error\":{\"errors\":[{\"reason\":\"quotaExceeded\"}]}}").quota);
        assertTrue(rejected(429, "").quota);
        assertFalse(rejected(403, "{\"error\":{\"errors\":[{\"reason\":\"forbidden\"}]}}").quota);
        assertEquals(403, rejected(403, "not json").status);
        assertEquals(302, rejected(302, "").status);
    }

    @Test public void transportErrorsDoNotExposeSensitiveData() {
        final OkHttpClient fake = new OkHttpClient.Builder().addInterceptor(chain -> {
            throw new IOException("details " + TOKEN);
        }).build();
        final IOException error = assertThrows(IOException.class,
                () -> YouTubeSubscriptionsApi.fetch(TOKEN, fake));
        assertFalse(error instanceof YouTubeSubscriptionsApi.Failure);
        assertFalse(error.getMessage().contains(TOKEN));
        assertNull(error.getCause());
    }
}
