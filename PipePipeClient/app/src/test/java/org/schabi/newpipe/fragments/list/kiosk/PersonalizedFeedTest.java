package org.schabi.newpipe.fragments.list.kiosk;

import org.junit.Test;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.fragments.list.kiosk.PersonalizedFeed.History;
import org.schabi.newpipe.fragments.list.kiosk.PersonalizedFeed.View;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class PersonalizedFeedTest {
    private static final String A = "UC" + "A".repeat(22);
    private static final String B = "UC" + "B".repeat(22);
    private static final String CHANNEL = "https://www.youtube.com/channel/";
    private static final String UPLOADS = PersonalizedFeed.CHANNEL + A;
    private static final String WATCH = "https://example.org/watch?v=";

    private static View view(String title, String channel, int plays, int watched, int position, int days) {
        return new View(WATCH + title, title, channel, 300, plays, watched, position, days);
    }

    private static StreamInfoItem video(String id, String author) {
        var item = new StreamInfoItem(0, WATCH + id, id, StreamType.VIDEO_STREAM);
        item.setUploaderName(author);
        return item;
    }

    private static List<StreamInfoItem> page(String group, int size) {
        var items = new ArrayList<StreamInfoItem>();
        for (int i = 0; i < size; i++) {
            String id = group + i;
            var item = video(id, id);
            if ("upload".equals(group)) item.setUploaderUrl(CHANNEL + A);
            items.add(item);
        }
        return items;
    }

    private static PersonalizedFeed profile() {
        return new PersonalizedFeed(new History(List.of("latest", "forest", "other"),
                List.of(view("forest walk", CHANNEL + A, 1, 300, 300, 0))), 0);
    }

    @Test public void oldFavoritesOutrankUnrelatedSearchesWithoutDroppingTheLatest() {
        var history = new History(List.of("today", "weather", "sports", "jazz", "산책"),
                List.of(view("JAZZ piano", null, 1, 200, 200, 0),
                        view("숲길 산책", null, 4, 300, 300, 0)));
        var feed = new PersonalizedFeed(history, 0);
        assertTrue(feed.hasSignals());
        assertEquals(List.of("today", "산책", "jazz"), feed.requests);
    }

    @Test public void shortClicksAndSeeksAreWeakerThanActualPlaybackAndRepeatViews() {
        var skip = view("skip", null, 1, 2, 299, 0);
        var resume = view("resume", null, 1, 0, 299, 0);
        var played = view("played", null, 1, 240, 20, 0);
        var replay = view("replay", null, 3, 240, 20, 0);
        assertEquals(0.0, skip.weight(), 0.0);
        assertTrue(played.weight() > resume.weight());
        assertTrue(replay.weight() > played.weight());
        assertTrue(played.weight() > view("older", null, 1, 240, 20, 90).weight());
        var feed = new PersonalizedFeed(new History(
                List.of("newest", "skip", "resume", "played", "replay"),
                List.of(skip, resume, played, replay)), 0);
        assertEquals(List.of("newest", "replay", "played"), feed.requests);
    }

    @Test public void onlyExplicitSearchesAndValidatedChannelIdsLeaveTheProfile() {
        for (String url : List.of("http://www.youtube.com/channel/" + A, CHANNEL + "UCshort",
                CHANNEL + A + "?token=bad", CHANNEL + A + "/videos",
                "https://www.youtube.com.example.org/channel/" + A,
                "https://www.youtube.com/@handle", "https://example.org/channel/" + A)) {
            var feed = new PersonalizedFeed(new History(List.of("city"),
                    List.of(view("private title", url, 6, 300, 300, 0))), 0);
            assertEquals(url, List.of("city"), feed.requests);
        }
    }

    @Test public void refreshRotatesTheTwoStrongestCanonicalChannels() {
        var history = new History(List.of("newest"),
                List.of(view("first", CHANNEL + A, 5, 300, 300, 0),
                        view("second", "https://m.youtube.com/channel/" + B + "/", 2, 300, 300, 0),
                        view("third", CHANNEL + "UC" + "C".repeat(22), 1, 300, 300, 0)));
        assertEquals(List.of("newest", UPLOADS), new PersonalizedFeed(history, 0).requests);
        assertEquals(List.of("newest", PersonalizedFeed.CHANNEL + B),
                new PersonalizedFeed(history, 1).requests);
        assertEquals(List.of("newest", UPLOADS), new PersonalizedFeed(history, 2).requests);
    }

    @Test public void firstTwentyBalanceInterestsRecentSearchUploadsAndDiscovery() {
        var pages = Map.of("forest", page("topic", 16), "latest", page("recent", 12),
                UPLOADS, page("upload", 8), "other", page("discover", 8));
        var ranked = profile().rank(pages, 0);
        assertEquals(24, ranked.size());
        var first = ranked.subList(0, 20);
        assertEquals(10, first.stream().filter(pages.get("forest")::contains).count());
        assertEquals(5, first.stream().filter(pages.get("latest")::contains).count());
        assertEquals(3, first.stream().filter(pages.get(UPLOADS)::contains).count());
        assertEquals(2, first.stream().filter(pages.get("other")::contains).count());
        assertEquals(24, new HashSet<>(ranked).size());
    }

    @Test public void relatedVideosWithinAnotherSearchCanBeatHigherUnrelatedResults() {
        var unrelated = video("weather", "first");
        var related = video("Forest adventures", "second");
        var uploads = video("hiking", "third");
        uploads.setUploaderUrl(CHANNEL + A);
        var ranked = profile().rank(Map.of("other", List.of(unrelated, related, uploads)), 0);
        assertEquals(3, ranked.size());
        assertEquals(unrelated, ranked.get(2));
    }

    @Test public void alternateAuthorsBeforeReturningToTheSameChannel() {
        var first = video("one", "same");
        var second = video("two", "renamed");
        first.setUploaderUrl(CHANNEL + B);
        second.setUploaderUrl(CHANNEL + B);
        var third = video("three", "different");
        assertEquals(List.of(first, third, second),
                profile().rank(Map.of("latest", List.of(first, second, third)), 0));
    }

    @Test public void seenAndDuplicateVideoIdsAreExcludedEvenAcrossUrlFormats() {
        var seen = new View("https://example.org/shorts/11111111111", "skipped",
                null, 300, 1, 2, 2, 0);
        var feed = new PersonalizedFeed(new History(List.of("today", "older"), List.of(seen)), 0);
        var copy = video("22222222222&feature=other", "two");
        var item = video("22222222222", "one");
        var ranked = feed.rank(Map.of("today", List.of(video("11111111111", "seen"), item),
                "older", List.of(copy)), 0);
        assertEquals(1, ranked.size());
        assertTrue(ranked.get(0).getUrl().contains("22222222222"));
    }

    @Test public void missingSourcesYieldTheirSlotsToAvailablePages() {
        var only = page("available", 7);
        var unrelated = page("unused", 4);
        var feed = profile();
        assertEquals(only, feed.rank(Map.of("other", only, "unrequested", unrelated), 0));
        assertTrue(feed.rank(Map.of("latest", List.of()), 0).isEmpty());
        assertTrue(new PersonalizedFeed(History.EMPTY, 0).requests.isEmpty());
    }

    @Test public void subscriptionsWithoutSearchRotateAndKeepNewestUnwatchedUploadsFirst() {
        String c = "UC" + "C".repeat(22);
        var seen = new View(WATCH + "11111111111", "already watched", CHANNEL + c,
                300, 4, 250, 250, 0);
        var history = new History(List.of(), List.of(seen), List.of(A, B, c));
        assertFalse(history.isEmpty());
        var feed = new PersonalizedFeed(history, 0);
        assertTrue(feed.hasSignals());
        assertEquals(List.of(UPLOADS, PersonalizedFeed.CHANNEL + B), feed.requests);
        assertEquals(List.of(PersonalizedFeed.CHANNEL + c, UPLOADS),
                new PersonalizedFeed(history, 2).requests);
        var newest = video("22222222222", A);
        var older = video("33333333333", A);
        var alternate = video("44444444444", B);
        var ranked = feed.rank(Map.of(
                UPLOADS, List.of(video("11111111111", A), newest, older),
                PersonalizedFeed.CHANNEL + B, List.of(alternate)), 2);
        assertEquals(List.of(alternate, newest, older), ranked);
    }

    @Test public void onlyCanonicalUniqueSubscriptionIdsCanTriggerRequests() {
        var invalid = List.of("", "UCshort", "@" + A, A + "?", CHANNEL + B);
        assertTrue(new History(List.of(), List.of(), invalid).isEmpty());
        var ids = new ArrayList<>(invalid);
        ids.addAll(List.of(A, A));
        var history = new History(List.of("today"),
                List.of(view("today live", CHANNEL + A, 3, 300, 300, 0)), ids);
        assertEquals(List.of("today", UPLOADS), new PersonalizedFeed(history, 1).requests);
    }

    @Test public void largeSubscriptionListsShareExistingBudgetWithSearchAndFavorite() {
        var ids = new ArrayList<String>();
        for (int i = 0; i < 100; i++) ids.add("UC" + "X".repeat(20) + (i < 10 ? "0" : "") + i);
        var history = new History(List.of("latest", "sports", "weather", "city"),
                List.of(view("city", CHANNEL + A, 3, 300, 300, 0)), ids);
        var feed = new PersonalizedFeed(history, 0, 97);
        var key = PersonalizedFeed.CHANNEL + ids.get(97);
        assertEquals(List.of("latest", key, "city", UPLOADS), feed.requests);
        assertTrue(feed.isSubscription(key));
        assertFalse(feed.isSubscription(UPLOADS));
        var upload = video("subscription", "subscribed channel");
        var ranking = feed.rank(Map.of("latest", page("recent", 20), key, List.of(upload)), 0);
        assertTrue(ranking.subList(0, 4).contains(upload));
    }
}
