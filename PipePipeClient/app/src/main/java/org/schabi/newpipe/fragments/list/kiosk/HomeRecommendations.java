package org.schabi.newpipe.fragments.list.kiosk;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import androidx.preference.PreferenceManager;

import org.schabi.newpipe.NewPipeDatabase;
import org.schabi.newpipe.R;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.feed.FeedInfo;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.local.subscription.GoogleSubscriptions;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Feed metadata only. Combine local search terms with synced channel IDs. */
public final class HomeRecommendations {
    private static final int MAX_TOPICS = 3;
    private static final int MAX_RESULTS = 24;
    private static final long PREVIEW_MS = TimeUnit.MINUTES.toMillis(10);
    private static final Pattern LINK = Pattern.compile(
            "(?i)(?:[a-z][a-z0-9+.-]*://|www\\.|(?:[a-z0-9-]+\\.)+(?:com|org|net|be|kr|ru)/)");
    private static final Pattern VIDEO_ID = Pattern.compile(
            "(?:[?&]v=|youtu\\.be/|/shorts/|/live/|/embed/)([\\w-]{11})(?:[?&#/]|$)");

    private HomeRecommendations() { }

    // Only keep the latest search pages in RAM, never add another history file.
    private static final Map<String, Preview> PREVIEWS = new LinkedHashMap<>();

    private static final class Preview {
        final long time = SystemClock.elapsedRealtime();
        final List<StreamInfoItem> videos;
        Preview(final List<StreamInfoItem> videos) {
            this.videos = videos;
        }
    }

    static boolean enabled(final Context context) {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getBoolean(context.getString(R.string.enable_search_history_key), false)
                && prefs.getBoolean(context.getString(R.string.hy_recommendations_key), true);
    }

    static List<String> topics(final List<String> recent) {
        return topics(recent, MAX_TOPICS);
    }

    private static List<String> topics(final List<String> recent, final int limit) {
        final List<String> terms = new ArrayList<>();
        final Set<String> keys = new HashSet<>();
        for (final String raw : recent) {
            if (raw == null) continue;
            final String term = raw.trim().replaceAll("\\s+", " ");
            if (term.isEmpty() || term.length() > 120 || LINK.matcher(term).find()
                    || term.contains("@") || !keys.add(term.toLowerCase(Locale.ROOT))) continue;
            terms.add(term);
            if (terms.size() == limit) break;
        }
        return terms;
    }

    private static boolean useViews(final Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(context.getString(R.string.enable_watch_history_key), true);
    }

    // Snapshot on return to Home or refresh. Do not reorder a scrolling list on every playback tick.
    static Flowable<PersonalizedFeed.History> observe(final Context context, final int serviceId) {
        if (!enabled(context) || serviceId != ServiceList.YouTube.getServiceId()) {
            return Flowable.just(PersonalizedFeed.History.EMPTY);
        }
        final Flowable<List<String>> subscriptions = Flowable.defer(GoogleSubscriptions::changes)
                .observeOn(Schedulers.io())
                .map(ignored -> GoogleSubscriptions.channelIds(context))
                .distinctUntilChanged()
                .onErrorReturnItem(Collections.emptyList());
        final Flowable<List<String>> searches = Flowable.defer(() ->
                NewPipeDatabase.getInstance(context).searchHistoryDAO().recentTerms(serviceId, 30))
                .observeOn(Schedulers.io());
        return Flowable.combineLatest(searches, subscriptions, (recent, ids) -> {
                    final List<String> terms = topics(recent, 30);
                    if (!enabled(context) || (terms.isEmpty() && ids.isEmpty())) {
                        return PersonalizedFeed.History.EMPTY;
                    }
                    final List<PersonalizedFeed.View> views = new ArrayList<>();
                    if (useViews(context)) {
                        final LocalDate today = LocalDate.now();
                        for (final var entry : NewPipeDatabase.getInstance(context)
                                .streamHistoryDAO().recentStats(serviceId, 200)) {
                            views.add(PersonalizedFeed.View.from(entry, today));
                        }
                    }
                    return new PersonalizedFeed.History(terms, views, ids);
                })
                .distinctUntilChanged()
                .onErrorReturnItem(PersonalizedFeed.History.EMPTY)
                .subscribeOn(Schedulers.io());
    }

    public static void remember(final Context context, final int serviceId, final String query,
                                final List<? extends InfoItem> items) {
        if (serviceId != ServiceList.YouTube.getServiceId() || !enabled(context)) return;
        final List<String> terms = topics(Collections.singletonList(query));
        if (terms.isEmpty()) return;
        final List<StreamInfoItem> videos = videoItems(items);
        if (!videos.isEmpty()) save(terms.get(0), videos);
    }

    private static synchronized void save(final String term, final List<StreamInfoItem> videos) {
        PREVIEWS.remove(term);
        PREVIEWS.put(term, new Preview(videos));
        while (PREVIEWS.size() > MAX_TOPICS + 1) {
            PREVIEWS.remove(PREVIEWS.keySet().iterator().next());
        }
    }

    static synchronized void retain(final List<String> terms) {
        PREVIEWS.keySet().retainAll(terms);
    }

    private static synchronized List<StreamInfoItem> cached(final String term) {
        final Preview preview = PREVIEWS.get(term);
        if (preview == null || SystemClock.elapsedRealtime() - preview.time >= PREVIEW_MS) {
            PREVIEWS.remove(term);
            return Collections.emptyList();
        }
        return preview.videos;
    }

    private static List<StreamInfoItem> videoItems(final List<? extends InfoItem> items) {
        final List<StreamInfoItem> result = new ArrayList<>();
        if (items == null) return result;
        for (final InfoItem item : items) {
            if (!(item instanceof StreamInfoItem video)) continue;
            final StreamType type = video.getStreamType();
            if (type != StreamType.VIDEO_STREAM && type != StreamType.LIVE_STREAM
                    && type != StreamType.POST_LIVE_STREAM) continue;
            if (video.getUrl() == null || video.getUrl().isEmpty()) continue;
            result.add(video);
            if (result.size() == MAX_RESULTS) break;
        }
        return result;
    }

    static String key(final String url) {
        final var match = VIDEO_ID.matcher(url);
        return match.find() ? match.group(1) : url;
    }

    // A recent topic gets two turns per round. Do not put a run of one channel at the top.
    static List<StreamInfoItem> mix(final List<List<StreamInfoItem>> pages,
                                   final List<String> watched, final int rotation) {
        final List<StreamInfoItem> result = new ArrayList<>();
        final List<StreamInfoItem> repeats = new ArrayList<>();
        final Set<String> used = new HashSet<>();
        for (final String url : watched) if (url != null) used.add(key(url));
        final Set<String> channels = new HashSet<>();
        final int[] position = new int[pages.size()];
        for (int round = 0; round < MAX_RESULTS && result.size() < MAX_RESULTS; round++) {
            boolean found = false;
            for (int slot = 0; slot <= pages.size() && !pages.isEmpty(); slot++) {
                final int topic = slot % pages.size();
                final List<StreamInfoItem> videos = pages.get(topic);
                if (position[topic] >= videos.size()) continue;
                found = true;
                final int rank = (position[topic]++ + rotation) % videos.size();
                final StreamInfoItem video = videos.get(rank);
                if (!used.add(key(video.getUrl()))) continue;
                final String channel = video.getUploaderUrl() == null
                        || video.getUploaderUrl().isEmpty() ? video.getUploaderName()
                        : video.getUploaderUrl();
                if (channel != null && !channel.isEmpty() && !channels.add(channel)) {
                    repeats.add(video);
                } else {
                    result.add(video);
                    if (result.size() == MAX_RESULTS) break;
                }
            }
            if (!found) break;
        }
        for (final StreamInfoItem repeat : repeats) {
            if (result.size() == MAX_RESULTS) break;
            result.add(repeat);
        }
        return result;
    }

    interface Source {
        Single<List<StreamInfoItem>> get(String term);
    }

    // Keep successful pages even if another term fails or stalls. Restore topic order after I/O.
    static Single<List<StreamInfoItem>> collect(final List<String> terms, final List<String> watched,
                                               final int rotation, final Source source) {
        return fetch(terms, source, 9).map(found -> {
            final List<List<StreamInfoItem>> ordered = new ArrayList<>();
            for (final String term : terms) {
                final List<StreamInfoItem> page = found.get(term);
                if (page != null && !page.isEmpty()) ordered.add(page);
            }
            return mix(ordered, watched, rotation);
        });
    }

    private static Single<Map<String, List<StreamInfoItem>>> fetch(
            final List<String> terms, final Source source, final int seconds) {
        return Flowable.fromIterable(terms)
                .flatMapSingle(term -> Single.defer(() -> source.get(term))
                        .subscribeOn(Schedulers.io())
                        .timeout(6, TimeUnit.SECONDS)
                        .onErrorReturnItem(Collections.emptyList())
                        .map(items -> new java.util.AbstractMap.SimpleEntry<>(term, items)), false, 2)
                .take(seconds, TimeUnit.SECONDS)
                .toMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    // PipePipe requires an actual content filter. Its factory mutates the selected filters,
    // so keep each request independent of manual searches and of the other concurrent topic.
    static SearchQueryHandler videoQuery(final String term) throws ParsingException {
        final var factory = new YoutubeSearchQueryHandlerFactory();
        for (final var group : factory.getAvailableContentFilter().getFilterGroups()) {
            for (final var filter : group.filterItems) {
                if (YoutubeSearchQueryHandlerFactory.VIDEOS.equals(filter.getName())) {
                    return factory.fromQuery(term, Collections.singletonList(filter),
                            Collections.emptyList());
                }
            }
        }
        throw new ParsingException("Missing YouTube video filter");
    }

    private static Single<List<StreamInfoItem>> request(final Context context, final String key,
                                                        final PersonalizedFeed plan) {
        if (!enabled(context)) return Single.just(Collections.emptyList());
        if (key.startsWith(PersonalizedFeed.CHANNEL)) {
            if (!plan.isSubscription(key) && !useViews(context)) return Single.just(Collections.emptyList());
            final String url = "https://www.youtube.com/channel/"
                    + key.substring(PersonalizedFeed.CHANNEL.length());
            return Single.fromCallable(() -> FeedInfo.getInfo(ServiceList.YouTube, url))
                    .map(info -> videoItems(info.getRelatedItems()));
        }
        return Single.fromCallable(() -> SearchInfo.getInfo(ServiceList.YouTube, videoQuery(key)))
                .map(info -> videoItems(info.getRelatedItems()));
    }

    static Single<List<StreamInfoItem>> load(final Context context, final int serviceId,
                                            final PersonalizedFeed.History snapshot,
                                            final boolean refresh, final int rotation) {
        return Single.defer(() -> {
            if (serviceId != ServiceList.YouTube.getServiceId() || !enabled(context)
                    || snapshot.isEmpty()) return Single.just(Collections.emptyList());
            final boolean watch = useViews(context);
            final PersonalizedFeed.History history = watch ? snapshot
                    : new PersonalizedFeed.History(snapshot.terms(), Collections.emptyList(),
                            snapshot.subscriptions());
            // Change the starting channel on a new visit even without a manual refresh.
            final int offset = (int) (System.currentTimeMillis() / PREVIEW_MS);
            final PersonalizedFeed plan = new PersonalizedFeed(history, rotation, rotation + offset);
            retain(plan.requests);
            final Source source = key -> request(context, key, plan);
            if (!plan.hasSignals()) {
                final List<String> watched = new ArrayList<>();
                for (final var view : history.views()) watched.add(view.url());
                return loadPages(plan.requests, watched, refresh, rotation, source);
            }
            return personalized(plan, refresh, rotation, source)
                    .map(items -> enabled(context) && (history.views().isEmpty() || useViews(context))
                            ? items : Collections.emptyList());
        });
    }

    static Single<List<StreamInfoItem>> personalized(final PersonalizedFeed plan,
                                                     final boolean refresh, final int rotation,
                                                     final Source source) {
        final Map<String, List<StreamInfoItem>> available = new LinkedHashMap<>();
        final List<String> missing = new ArrayList<>();
        for (final String key : plan.requests) {
            final List<StreamInfoItem> page = cached(key);
            if (!page.isEmpty()) available.put(key, page);
            if (refresh || page.isEmpty()) missing.add(key);
        }
        final List<StreamInfoItem> ready = plan.rank(available, rotation);
        if (!refresh && !ready.isEmpty() && missing.isEmpty()) return Single.just(ready);
        if (ready.isEmpty() && missing.isEmpty()) missing.addAll(plan.requests);
        // One slow channel should not hold up a warm home page.
        final int deadline = !refresh && !ready.isEmpty() ? 2 : 9;
        return fetch(missing, source, deadline).map(pages -> {
            for (final var page : pages.entrySet()) {
                if (!page.getValue().isEmpty()) {
                    save(page.getKey(), page.getValue());
                    available.put(page.getKey(), page.getValue());
                }
            }
            final List<StreamInfoItem> result = plan.rank(available, rotation);
            return result.isEmpty() ? ready : result;
        });
    }

    static Single<List<StreamInfoItem>> loadPages(final List<String> terms, final List<String> watched,
                                                  final boolean refresh, final int rotation,
                                                  final Source source) {
        final List<List<StreamInfoItem>> pages = new ArrayList<>();
        for (final String term : terms) {
            final List<StreamInfoItem> page = cached(term);
            if (!page.isEmpty()) pages.add(page);
        }
        final List<StreamInfoItem> ready = mix(pages, watched, rotation);
        if (!refresh && !ready.isEmpty()) return Single.just(ready);
        return collect(terms, watched, rotation, term -> source.get(term)
                .doOnSuccess(page -> {
                    if (!page.isEmpty()) save(term, page);
                }))
                .map(fetched -> fetched.isEmpty() ? ready : fetched);
    }
}
