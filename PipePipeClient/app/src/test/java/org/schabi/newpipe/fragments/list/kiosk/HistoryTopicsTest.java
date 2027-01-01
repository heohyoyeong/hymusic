package org.schabi.newpipe.fragments.list.kiosk;

import android.app.Application;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;
import androidx.room.Room;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.schabi.newpipe.R;
import org.schabi.newpipe.database.AppDatabase;
import org.schabi.newpipe.database.history.dao.SearchHistoryDAO;
import org.schabi.newpipe.database.history.model.SearchHistoryEntry;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.downloader.CancellableCall;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeSearchExtractor;
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.core.Single;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class HistoryTopicsTest {
    private static final int YOUTUBE = 0;
    private static final int OTHER = 1;
    private static final OffsetDateTime START = OffsetDateTime.parse("2025-01-01T00:00:00Z");

    private Application app;
    private AppDatabase db;
    private SearchHistoryDAO history;
    private SharedPreferences preferences;
    private String historyKey;
    private String recommendationsKey;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase.class)
                .allowMainThreadQueries().build();
        history = db.searchHistoryDAO();
        preferences = PreferenceManager.getDefaultSharedPreferences(app);
        historyKey = app.getString(R.string.enable_search_history_key);
        recommendationsKey = app.getString(R.string.hy_recommendations_key);
        preferences.edit().putBoolean(historyKey, true).remove(recommendationsKey)
                .putBoolean(app.getString(R.string.enable_watch_history_key), true).commit();
    }

    @After public void tearDown() {
        HomeRecommendations.retain(List.of());
        if (db != null) db.close();
    }

    private long add(int service, int seconds, String term) {
        return history.insert(new SearchHistoryEntry(START.plusSeconds(seconds), service, term));
    }

    private List<String> recent(int service, int limit) {
        return history.recentTerms(service, limit).timeout(5, TimeUnit.SECONDS).blockingFirst();
    }

    @Test public void latestTermsSortByTimeThenIdAndLimitWithinService() {
        add(YOUTUBE, 10, "바다");
        add(YOUTUBE, 20, "숲");
        add(YOUTUBE, 20, "산");
        add(YOUTUBE, 5, "하늘");
        add(OTHER, 30, "도시");
        assertEquals(List.of("산", "숲"), recent(YOUTUBE, 2));
        assertEquals(List.of("산", "숲", "바다", "하늘"), recent(YOUTUBE, 10));
        assertEquals(List.of("도시"), recent(OTHER, 10));
    }

    @Test public void repeatedTermUpdatesOnlyTheMatchingService() {
        long otherId = add(OTHER, 1, "여행");
        assertNull(history.findBySearch(YOUTUBE, "여행"));
        long youtubeId = add(YOUTUBE, 2, "여행");
        add(YOUTUBE, 3, "요리");
        SearchHistoryEntry entry = history.findBySearch(YOUTUBE, "여행");
        assertEquals(youtubeId, entry.getId());
        entry.setCreationDate(START.plusSeconds(4));
        assertEquals(1, history.update(entry));
        assertEquals(List.of("여행", "요리"), recent(YOUTUBE, 5));
        SearchHistoryEntry other = history.findBySearch(OTHER, "여행");
        assertEquals(otherId, other.getId());
        assertEquals(START.plusSeconds(1), other.getCreationDate());
    }

    @Test public void deletingOneQueryAndClearingHistoryRemoveTheCorrespondingTopics() {
        add(YOUTUBE, 1, "공원");
        add(YOUTUBE, 2, "박물관");
        add(YOUTUBE, 3, "공원");
        assertEquals(2, history.deleteAllWhereQuery("공원"));
        assertNull(history.findBySearch(YOUTUBE, "공원"));
        assertEquals(List.of("박물관"), recent(YOUTUBE, 5));
        assertEquals(1, history.deleteAll());
        assertTrue(recent(YOUTUBE, 5).isEmpty());
    }

    @Test public void disablingHistoryAlwaysDisablesRecommendations() {
        assertTrue(HomeRecommendations.enabled(app));
        preferences.edit().putBoolean(historyKey, false).commit();
        assertFalse(HomeRecommendations.enabled(app));
        preferences.edit().putBoolean(recommendationsKey, true).commit();
        assertFalse(HomeRecommendations.enabled(app));
    }

    @Test public void optingOutKeepsSearchHistoryAndSurvivesHistoryToggle() {
        add(YOUTUBE, 1, "자전거");
        preferences.edit().putBoolean(recommendationsKey, false).commit();
        assertFalse(HomeRecommendations.enabled(app));
        assertTrue(preferences.getBoolean(historyKey, false));
        preferences.edit().putBoolean(historyKey, false).commit();
        preferences.edit().putBoolean(historyKey, true).commit();
        assertFalse(HomeRecommendations.enabled(app));
        assertEquals(List.of("자전거"), recent(YOUTUBE, 1));
        preferences.edit().putBoolean(recommendationsKey, true).commit();
        assertTrue(HomeRecommendations.enabled(app));
    }

    @Test public void coldStartBuildsIndependentQueriesAcceptedByTheYouTubeExtractor() throws Exception {
        var first = HomeRecommendations.videoQuery("산과 바다");
        var second = HomeRecommendations.videoQuery("서울");
        assertEquals("산과 바다", first.getSearchString());
        assertEquals("서울", second.getSearchString());
        assertEquals(1, first.getContentFilters().size());
        assertEquals(YoutubeSearchQueryHandlerFactory.VIDEOS, first.getContentFilters().get(0).getName());
        assertTrue(first.getContentFilters().get(0) != second.getContentFilters().get(0));
        final Downloader original = NewPipe.getDownloader();
        final Downloader offline = new Downloader() {
            @Override public Response execute(Request request) {
                throw new AssertionError("Unexpected request");
            }
            @Override public CancellableCall executeAsync(Request request, AsyncCallback callback) {
                throw new AssertionError("Unexpected async request");
            }
        };
        try {
            org.robolectric.util.ReflectionHelpers.setStaticField(NewPipe.class, "downloader", offline);
            assertTrue(ServiceList.YouTube.getSearchExtractor(first) instanceof YoutubeSearchExtractor);
        } finally {
            org.robolectric.util.ReflectionHelpers.setStaticField(NewPipe.class, "downloader", original);
        }
        assertTrue(first.getUrl().contains("&sp=") && !first.getUrl().endsWith("&sp="));
    }

    @Test public void returningFromSearchShowsTheManualResultWithoutAnotherRequest() {
        var video = new StreamInfoItem(YOUTUBE, "https://example.org/1", "숲", StreamType.VIDEO_STREAM);
        var audio = new StreamInfoItem(YOUTUBE, "https://example.org/2", "소리", StreamType.AUDIO_STREAM);
        HomeRecommendations.remember(app, YOUTUBE, " 숲 ", List.of(video, audio));
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        HomeRecommendations.loadPages(List.of("숲"), List.of(), false, 0, term -> {
            calls.incrementAndGet();
            return Single.error(new IOException());
        }).test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of(video));
        assertEquals(0, calls.get());
    }

    @Test public void freshPagesSurviveOfflineRefreshUntilHistoryIsCleared() {
        var video = new StreamInfoItem(YOUTUBE, "https://example.org/1", "산", StreamType.VIDEO_STREAM);
        HomeRecommendations.Source offline = term -> Single.error(new IOException());
        HomeRecommendations.loadPages(List.of("산"), List.of(), false, 0,
                term -> Single.just(List.of(video)))
                .test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of(video));
        HomeRecommendations.loadPages(List.of("산"), List.of(), true, 1, offline)
                .test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of(video));
        HomeRecommendations.retain(List.of());
        HomeRecommendations.loadPages(List.of("산"), List.of(), false, 0, offline)
                .test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of());
    }

    @Test public void disabledRecommendationsIgnoreManualResultsAndExistingHistory() {
        var video = new StreamInfoItem(YOUTUBE, "https://example.org/1", "섬", StreamType.VIDEO_STREAM);
        preferences.edit().putBoolean(recommendationsKey, false).commit();
        HomeRecommendations.remember(app, YOUTUBE, "섬", List.of(video));
        HomeRecommendations.observe(app, YOUTUBE).test().assertResult(PersonalizedFeed.History.EMPTY);
        HomeRecommendations.load(app, YOUTUBE,
                new PersonalizedFeed.History(List.of("섬"), List.of()), false, 0)
                .test().assertResult(List.of());
        preferences.edit().putBoolean(recommendationsKey, true).commit();
        HomeRecommendations.loadPages(List.of("섬"), List.of(), false, 0,
                term -> Single.error(new IOException()))
                .test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of());
    }

    private static final String CHANNEL = "UC" + "X".repeat(22);
    private static final String CHANNEL_URL = "https://www.youtube.com/channel/" + CHANNEL;

    private static PersonalizedFeed.History snapshot() {
        return new PersonalizedFeed.History(List.of("서울"),
                List.of(new PersonalizedFeed.View("https://example.org/0", "동네 산책",
                        CHANNEL_URL, 90, 3, 180, 0, 0)));
    }

    @Test public void cachedSearchCanBeCombinedWithActualFeedParserAndNoMediaRequests() {
        var local = new StreamInfoItem(YOUTUBE, "https://example.org/1", "한강", StreamType.VIDEO_STREAM);
        HomeRecommendations.remember(app, YOUTUBE, "서울", List.of(local));
        String url = "https://www.youtube.com/watch?v=Z1234567890";
        String author = "<author><name>City</name><uri>" + CHANNEL_URL + "</uri></author>";
        String xml = "<feed>" + author + "<entry>" + author
                + "<yt:channelId>" + CHANNEL + "</yt:channelId>"
                + "<title>산책</title><link href='" + url + "'/>"
                + "<published>2025-03-03T00:00:00Z</published>"
                + "<media:statistics views='1'/><media:thumbnail url='https://example.org/test'/>"
                + "</entry></feed>";
        var urls = new java.util.concurrent.CopyOnWriteArrayList<String>();
        var original = NewPipe.getDownloader();
        var offline = new Downloader() {
            @Override public Response execute(Request request) {
                urls.add(request.url());
                return new Response(200, "OK", null, xml,
                        xml.getBytes(java.nio.charset.StandardCharsets.UTF_8), request.url());
            }
            @Override public CancellableCall executeAsync(Request request, AsyncCallback callback) {
                throw new AssertionError();
            }
        };
        try {
            org.robolectric.util.ReflectionHelpers.setStaticField(NewPipe.class, "downloader", offline);
            var results = HomeRecommendations.load(app, YOUTUBE, snapshot(), false, 0).blockingGet();
            assertEquals(1, urls.size());
            assertTrue(urls.get(0), urls.get(0).contains("feeds/videos.xml?channel_id=" + CHANNEL));
            assertTrue(results.contains(local));
            assertTrue(results.stream().anyMatch(v -> url.equals(v.getUrl())));
            preferences.edit().putBoolean(app.getString(R.string.enable_watch_history_key), false).commit();
            assertEquals(List.of(local), HomeRecommendations.load(app, YOUTUBE, snapshot(), false, 0)
                    .blockingGet());
            assertEquals(1, urls.size());
            // A subscription is an explicit source even when viewing history is disabled.
            var subscriptions = new PersonalizedFeed.History(List.of(), List.of(), List.of(CHANNEL));
            var subscribed = HomeRecommendations.load(app, YOUTUBE, subscriptions, true, 0).blockingGet();
            assertEquals(1, subscribed.size());
            assertEquals(url, subscribed.get(0).getUrl());
            assertEquals(2, urls.size());
            assertEquals(urls.get(0), urls.get(1));
            preferences.edit().putBoolean(recommendationsKey, false).commit();
            assertTrue(HomeRecommendations.load(app, YOUTUBE, subscriptions, false, 0)
                    .blockingGet().isEmpty());
            assertEquals(2, urls.size());
        } finally {
            org.robolectric.util.ReflectionHelpers.setStaticField(NewPipe.class, "downloader", original);
        }
    }

    @Test public void channelFailureDoesNotDisplaceResultsOrAddSearchHistory() {
        var local = new StreamInfoItem(YOUTUBE, "https://example.org/2", "새 영상", StreamType.VIDEO_STREAM);
        var feed = new PersonalizedFeed(snapshot(), 0);
        HomeRecommendations.personalized(feed, false, 0, key -> "서울".equals(key)
                ? Single.just(List.of(local)) : Single.error(new IOException()))
                .test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of(local));
        HomeRecommendations.personalized(feed, true, 0, key -> Single.error(new IOException()))
                .test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of(local));
        assertTrue(recent(YOUTUBE, 3).isEmpty());
    }

    @Test public void personalizedHomeReadsOlderTopicsAndHonorsClearsAndOptOut() {
        Class<?> singleton = org.schabi.newpipe.NewPipeDatabase.class;
        AppDatabase previous = org.robolectric.util.ReflectionHelpers.getStaticField(singleton, "databaseInstance");
        try {
            org.robolectric.util.ReflectionHelpers.setStaticField(singleton, "databaseInstance", db);
            add(YOUTUBE, 1, "자전거");
            add(YOUTUBE, 2, "산");
            add(YOUTUBE, 3, "강");
            add(YOUTUBE, 4, "도시");
            var sql = db.getOpenHelper().getWritableDatabase();
            sql.execSQL("INSERT INTO streams(uid,service_id,url,title,stream_type,duration,uploader,is_paid)"
                    + " VALUES (1,0,'url','자전거 여행','VIDEO_STREAM',120,'author',0)");
            sql.execSQL("INSERT INTO stream_history VALUES (1,1000,3,240000)");
            var snapshot = HomeRecommendations.observe(app, YOUTUBE).firstOrError().blockingGet();
            assertEquals(240L, snapshot.views().get(0).watched());
            assertEquals(List.of("도시", "자전거", "강"), new PersonalizedFeed(snapshot, 0).requests);
            String watchKey = app.getString(R.string.enable_watch_history_key);
            preferences.edit().putBoolean(watchKey, false).commit();
            assertTrue(HomeRecommendations.observe(app, YOUTUBE).firstOrError().blockingGet().views().isEmpty());
            preferences.edit().putBoolean(watchKey, true).commit();
            db.streamHistoryDAO().deleteAll();
            assertTrue(HomeRecommendations.observe(app, YOUTUBE).firstOrError().blockingGet().views().isEmpty());
            history.deleteAll();
            assertEquals(PersonalizedFeed.History.EMPTY,
                    HomeRecommendations.observe(app, YOUTUBE).firstOrError().blockingGet());
        } finally {
            org.robolectric.util.ReflectionHelpers.setStaticField(singleton, "databaseInstance", previous);
        }
    }
}
