package org.schabi.newpipe.fragments.list.kiosk;

import org.schabi.newpipe.database.stream.StreamStatisticsEntry;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** On-device ranking. Only explicit search terms and canonical channel IDs can be requested. */
final class PersonalizedFeed {
    static final String CHANNEL = "@channel:";
    private static final Pattern CHANNEL_ID = Pattern.compile("UC[A-Za-z0-9_-]{22}");
    private static final Pattern CHANNEL_URL = Pattern.compile(
            "https://(?:www\\.|m\\.)?youtube\\.com/channel/(UC[A-Za-z0-9_-]{22})/?");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]{2,}");
    private static final Pattern NUMBER = Pattern.compile("[0-9]+");
    private static final String COMMON = " official video music full playlist youtube live hd "
            + "officially mv shorts audio lyrics the and for with 영상 모음 노래 음악 공식 가사 ";

    record View(String url, String title, String channel, long seconds, long plays,
                long watched, long position, long ageDays) {
        static View from(final StreamStatisticsEntry entry, final LocalDate today) {
            final var stream = entry.getStreamEntity();
            return new View(stream.getUrl(), stream.getTitle(), stream.getUploaderUrl(),
                    stream.getDuration(), entry.getWatchCount(), (entry.getWatchedMillis() + 999) / 1000,
                    entry.getProgressMillis() / 1000,
                    ChronoUnit.DAYS.between(entry.getLatestAccessDate().toLocalDate(), today));
        }

        // A seek or an old resume point is weaker evidence than measured playback.
        double weight() {
            if (plays <= 0) return 0;
            final double repeat = Math.min(3, Math.log(Math.min(plays, 32)));
            final double elapsed = Math.min(1, Math.max(0, watched) / 300.0);
            final double completion = seconds <= 0 ? 0
                    : Math.min(1, Math.max(0, watched) / (double) seconds);
            final double legacy = watched > 0 || seconds <= 0 ? 0
                    : 0.45 * Math.min(1, Math.max(0, position) / (double) seconds);
            if (watched < 10 && completion < 0.6 && repeat == 0 && legacy < 0.12) return 0;
            return (repeat + 1.5 * elapsed + completion + legacy)
                    / (1 + Math.max(0, ageDays) / 30.0);
        }
    }

    record History(List<String> terms, List<View> views, List<String> subscriptions) {
        static final History EMPTY = new History(Collections.emptyList(), Collections.emptyList());

        History(final List<String> terms, final List<View> views) {
            this(terms, views, Collections.emptyList());
        }

        History {
            final Set<String> ids = new LinkedHashSet<>();
            for (final String id : subscriptions) {
                if (id != null && CHANNEL_ID.matcher(id).matches()) ids.add(id);
            }
            subscriptions = new ArrayList<>(ids);
        }

        boolean isEmpty() {
            return terms.isEmpty() && subscriptions.isEmpty();
        }
    }

    private final Map<String, Double> words = new HashMap<>();
    private final Map<String, Double> channels = new LinkedHashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final Set<String> interests = new HashSet<>();
    private final Set<String> subscriptionRequests = new HashSet<>();
    final List<String> requests = new ArrayList<>();
    final String latest;

    PersonalizedFeed(final History history, final int rotation) {
        this(history, rotation, rotation);
    }

    PersonalizedFeed(final History history, final int rotation, final int channelRotation) {
        latest = history.terms().isEmpty() ? "" : history.terms().get(0);
        if (history.isEmpty()) return;
        for (final View view : history.views()) {
            seen.add(HomeRecommendations.key(view.url()));
            final double weight = view.weight();
            if (weight <= 0) continue;
            for (final String word : tokens(view.title())) words.merge(word, weight, Double::sum);
            final String channel = channelId(view.channel());
            if (!channel.isEmpty()) channels.merge(channel, weight, Double::sum);
        }

        // Preserve the newest search even if an older topic has much more watch history.
        final List<String> ranked = new ArrayList<>(history.terms());
        final Map<String, Double> scores = new HashMap<>();
        for (final String term : ranked) {
            final double score = match(term);
            scores.put(term, score);
            if (score > 0) interests.add(term);
        }
        ranked.sort(Comparator.comparingDouble((String term) -> scores.get(term)).reversed());
        if (!latest.isEmpty()) requests.add(latest);
        // Submit the first upload request early, alongside the latest search. Share the
        // existing four-request budget even when an account follows hundreds of channels.
        final List<String> ids = history.subscriptions();
        final int slots = Math.min(ids.size(), ranked.size() < 2 ? 2 : 1);
        for (int i = 0; i < slots; i++) {
            final String request = CHANNEL + ids.get((channelRotation % ids.size() + i) % ids.size());
            subscriptionRequests.add(request);
            requests.add(request);
        }

        if (latest.isEmpty()) return;
        // Rotate between the two strongest watched channels, avoiding duplicate requests.
        final List<String> favorites = new ArrayList<>();
        for (final String id : channels.keySet()) {
            if (channels.get(id) >= 1.25 && !isSubscription(CHANNEL + id)) favorites.add(id);
        }
        favorites.sort(Comparator.comparingDouble((String id) -> channels.get(id)).reversed());
        final int limit = favorites.isEmpty() && !ids.isEmpty() ? 4 : 3;
        for (final String term : ranked) {
            if (requests.size() >= limit) break;
            if (!latest.equals(term)) requests.add(term);
        }
        if (!favorites.isEmpty()) {
            requests.add(CHANNEL + favorites.get(rotation % Math.min(2, favorites.size())));
        }
    }

    boolean hasSignals() {
        return !subscriptionRequests.isEmpty() || !words.isEmpty() || !channels.isEmpty();
    }

    boolean isSubscription(final String request) {
        return subscriptionRequests.contains(request);
    }

    private static String channelId(final String url) {
        if (url == null) return "";
        final var match = CHANNEL_URL.matcher(url);
        return match.matches() ? match.group(1) : "";
    }

    private static Set<String> tokens(final String value) {
        final Set<String> result = new HashSet<>();
        if (value == null) return result;
        final var matcher = WORD.matcher(Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT));
        while (matcher.find() && result.size() < 20) {
            final String word = matcher.group();
            if (!COMMON.contains(" " + word + " ") && !NUMBER.matcher(word).matches()) result.add(word);
        }
        return result;
    }

    private double match(final String title) {
        final Set<String> tokens = tokens(title);
        double score = 0;
        for (final String word : tokens) score += Math.log1p(words.getOrDefault(word, 0.0));
        return score / Math.sqrt(Math.max(1, tokens.size()));
    }

    private enum Group { TOPIC, RECENT, CHANNEL, DISCOVERY }

    // Ten, five, three and two slots per twenty results. Empty groups yield to the others.
    private static final Group[] SLOTS = {
        Group.TOPIC, Group.RECENT, Group.TOPIC, Group.CHANNEL, Group.TOPIC,
        Group.RECENT, Group.TOPIC, Group.DISCOVERY, Group.TOPIC, Group.RECENT,
        Group.CHANNEL, Group.TOPIC, Group.RECENT, Group.TOPIC, Group.DISCOVERY,
        Group.TOPIC, Group.CHANNEL, Group.TOPIC, Group.RECENT, Group.TOPIC
    };

    private record Candidate(StreamInfoItem item, String id, String author, Group group,
                             double score) { }

    List<StreamInfoItem> rank(final Map<String, List<StreamInfoItem>> pages, final int rotation) {
        final List<Candidate> pool = new ArrayList<>();
        final Set<String> used = new HashSet<>(seen);
        for (final String request : requests) {
            final List<StreamInfoItem> page = pages.get(request);
            if (page == null || page.isEmpty()) continue;
            final boolean uploads = request.startsWith(CHANNEL);
            for (int index = 0; index < page.size(); index++) {
                final StreamInfoItem item = page.get(uploads ? index : (index + rotation) % page.size());
                final String id = HomeRecommendations.key(item.getUrl());
                if (used.contains(id)) continue;
                final String channel = channelId(item.getUploaderUrl());
                final String author = channel.isEmpty() ? item.getUploaderName() : channel;
                final double affinity = match(item.getName());
                final double familiar = Math.log1p(channels.getOrDefault(channel, 0.0));
                final Group group;
                if (uploads) group = Group.CHANNEL;
                else if (request.equals(latest)) group = Group.RECENT;
                else if (interests.contains(request) || affinity > 0 || familiar > 0) group = Group.TOPIC;
                else group = Group.DISCOVERY;
                final double score = 3.0 / (index + 2) + (uploads ? 0 : affinity + familiar);
                pool.add(new Candidate(item, id, author, group, score));
            }
        }

        final Map<String, Integer> count = new HashMap<>();
        final List<StreamInfoItem> result = new ArrayList<>();
        String last = null;
        for (int i = 0; i < 24; i++) {
            Candidate best = null;
            final Group slot = SLOTS[i % SLOTS.length];
            int bestPriority = -1;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (final Candidate entry : pool) {
                if (used.contains(entry.id())) continue;
                final String author = entry.author();
                final boolean known = author != null && !author.isEmpty();
                // When all searches match known interests, explore a new author within them.
                final boolean newAuthor = known && !channels.containsKey(author)
                        && !count.containsKey(author) && entry.group() != Group.CHANNEL;
                int priority = entry.group() == slot ? 2 : 0;
                if (slot == Group.DISCOVERY && newAuthor) priority++;
                if (!known || !author.equals(last)) priority += 4;
                final double score = entry.score() - (known ? 1.25 * count.getOrDefault(author, 0) : 0);
                if (priority > bestPriority || (priority == bestPriority && score > bestScore)) {
                    best = entry;
                    bestPriority = priority;
                    bestScore = score;
                }
            }
            if (best == null) break;
            used.add(best.id());
            result.add(best.item());
            last = best.author();
            if (last != null) count.merge(last, 1, Integer::sum);
        }
        return result;
    }
}
