package org.schabi.newpipe.fragments.list.kiosk;

import org.junit.Test;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.core.Single;

import static org.junit.Assert.*;

public class HomeRecommendationsTest {
    private static StreamInfoItem video(final String id, final String channel) {
        StreamInfoItem item = new StreamInfoItem(0, "https://example.org/watch?v=" + id,
                id, StreamType.VIDEO_STREAM);
        item.setUploaderName(channel);
        return item;
    }

    @Test public void onlyThreeRecentDistinctTopicsWithoutLinksOrAccountNames() {
        assertEquals(List.of("여행 일기", "Jazz", "우주"),
                HomeRecommendations.topics(Arrays.asList(null, "", " HTTPS://example.net/path ",
                        "  여행   일기 ", "Jazz", "jazz", "@user", "youtu.be/id",
                        "name@example.net", "우주", "네 번째")));
    }

    @Test public void mostRecentGetsExtraTurnWithoutHidingTheOtherTopics() {
        var a = video("a", "one");
        var b = video("b", "two");
        var c = video("c", "three");
        var d = video("d", "four");
        var e = video("e", "five");
        assertEquals(List.of(a, c, e, b, d), HomeRecommendations.mix(
                List.of(List.of(a, b), List.of(c, d), List.of(e)), List.of(), 0));
    }

    @Test public void duplicateUrlsAndWatchedVideosDoNotReturnAcrossTopics() {
        var a = video("11111111111", "a");
        var b = video("22222222222", "b");
        var other = video("33333333333", "c");
        var copy = video("22222222222&feature=extra", "b");
        assertEquals(List.of(b, other), HomeRecommendations.mix(
                List.of(List.of(a, other), List.of(b, copy)),
                List.of("https://example.org/shorts/11111111111"), 0));
    }

    @Test public void moreChannelsComeFirstAndRefreshingRotatesCandidates() {
        var a = video("a", "one");
        var b = video("b", "one");
        var c = video("c", "two");
        var group = List.of(List.of(a,b,c));
        assertEquals(List.of(a,c,b), HomeRecommendations.mix(group, List.of(), 0));
        assertEquals(List.of(b,c,a), HomeRecommendations.mix(group, List.of(), 1));
        assertTrue(HomeRecommendations.mix(List.of(), List.of(), 0).isEmpty());
        assertTrue(HomeRecommendations.mix(List.of(List.of(a)), List.of(a.getUrl()), 0).isEmpty());
    }

    @Test public void itemLimitEvenWhenManySearchesReturnTheSameVideos() {
        List<StreamInfoItem> many = new java.util.ArrayList<>();
        for (int i = 0; i < 40; i++) many.add(video("id-" + i, "channel-" + (i % 4)));
        var mixed = HomeRecommendations.mix(List.of(many, many, many), List.of(), 0);
        assertEquals(24, mixed.size());
        assertEquals(24, new HashSet<>(mixed).size());
    }

    @Test public void oneBrokenTopicDoesNotHideSuccessfulPagesOrChangeTheirOrder() {
        var a = video("slow", "one");
        var b = video("fast", "two");
        HomeRecommendations.collect(List.of("slow", "bad", "fast"), Collections.emptyList(),
                0, term -> switch(term) {
                    case "bad" -> Single.error(new IOException());
                    case "slow" -> Single.just(List.of(a)).delay(50, TimeUnit.MILLISECONDS);
                    default -> Single.just(List.of(b));
                }).test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of(a, b));
    }

    @Test public void allFailuresReturnEmptyForDefaultFeedFallback() {
        HomeRecommendations.collect(List.of("one", "two"), Collections.emptyList(), 0,
                term -> Single.error(new IOException()))
                .test().awaitDone(3, TimeUnit.SECONDS).assertResult(List.of());
    }

    @Test public void failedOrStalledQueriesAreBounded() {
        var video = video("good", "one");
        HomeRecommendations.collect(List.of("stall", "good"), Collections.emptyList(), 0,
                term -> term.equals("stall") ? Single.never() : Single.just(List.of(video)))
                .test().awaitDone(10, TimeUnit.SECONDS).assertResult(List.of(video));
    }
}
