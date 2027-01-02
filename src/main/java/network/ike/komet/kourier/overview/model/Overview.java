/*
 * Copyright © 2026 Knowledge Graphlet / IKE Network
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package network.ike.komet.kourier.overview.model;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The state of a person's kouriers at one time, worked out from what their stations answered.
 *
 * @param at       the time
 * @param stations what each station gave
 * @param kouriers the kouriers, the longest waiting first and those that wait for nothing last
 */
public record Overview(Instant at, List<StationReading> stations, List<Tracked> kouriers) {

    /** An overview of nothing. */
    public static final Overview NOTHING = new Overview(Instant.EPOCH, List.of(), List.of());

    /**
     * One line of the aging report.
     *
     * @param stage   what is waited for
     * @param waiting how many kouriers wait for it now, by how long they have
     * @param longest the longest of those waits; empty when none waits
     * @param usual   the median length of the waits that are over; empty when none is
     * @param over    how many waits that median is of
     */
    public record Aging(Stage stage, Map<Age, Integer> waiting, Optional<Duration> longest, Optional<Duration> usual,
                        int over) {

        /**
         * How many kouriers wait for this now.
         *
         * @return the number
         */
        public int count() {
            return waiting.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    /**
     * How long somebody took over the waits they ended.
     *
     * @param by      who
     * @param stage   what they were waited for
     * @param ended   how many waits they ended
     * @param usual   the median length of those
     * @param longest the longest of them
     */
    public record Pace(Doer by, Stage stage, int ended, Duration usual, Duration longest) {
    }

    /**
     * How often persons gave one answer.
     *
     * @param name    the answer, such as "Mark as junk"
     * @param outside whether it is one the process does not name
     * @param count   how often
     */
    public record Answers(String name, boolean outside, int count) {
    }

    /**
     * One answer, with the kourier it was given on.
     *
     * @param kourier the kourier
     * @param choice  the answer
     */
    public record Made(Tracked kourier, Choice choice) {
    }

    /** Copies the lists. */
    public Overview {
        Objects.requireNonNull(at, "at");
        stations = List.copyOf(stations);
        kouriers = List.copyOf(kouriers);
    }

    /**
     * Works out the overview.
     *
     * @param at       the time
     * @param stations what each station gave, this machine's first
     * @return the overview
     */
    public static Overview of(Instant at, List<StationReading> stations) {
        return of(at, stations, at);
    }

    /**
     * Works out the overview from what stations gave some time ago. Waits last until now, and what a
     * station has not written is known only up to the time it was read.
     *
     * @param at       the time
     * @param stations what each station gave, this machine's first
     * @param read     when the station was read whose reading is the oldest
     * @return the overview
     */
    public static Overview of(Instant at, List<StationReading> stations, Instant read) {
        Map<String, List<Tracked.Copy>> copies = new LinkedHashMap<>();
        for (StationReading reading : stations) {
            for (Listing listing : reading.kouriers()) {
                copies.computeIfAbsent(listing.kourier(), key -> new ArrayList<>())
                        .add(new Tracked.Copy(reading.station(), listing));
            }
        }
        List<Tracked> kouriers = new ArrayList<>();
        copies.values().forEach(held -> kouriers.add(Tracked.of(held, stations, at, read)));
        return new Overview(at, stations, sorted(kouriers, at));
    }

    private static List<Tracked> sorted(List<Tracked> kouriers, Instant at) {
        return kouriers.stream().sorted(Comparator.comparing((Tracked kourier) -> kourier.waited(at).orElse(Duration.ofSeconds(-1)))
                .reversed().thenComparing(kourier -> kourier.listing().lastChange(), Comparator.reverseOrder())).toList();
    }

    /**
     * The kouriers by their UUIDs.
     *
     * @return the kouriers, in the same order
     */
    public Map<String, Tracked> byId() {
        Map<String, Tracked> byId = new LinkedHashMap<>();
        kouriers.forEach(kourier -> byId.put(kourier.listing().kourier(), kourier));
        return byId;
    }

    /**
     * The same overview with nothing in it of what persons answered on some of the kouriers. The kouriers are
     * sorted anew, because their order would tell an answer: a deferred message waits for nobody.
     *
     * @param secret those kouriers
     * @return the overview without those answers
     */
    public Overview withoutAnswersOn(Set<String> secret) {
        return secret.isEmpty() ? this : new Overview(at, stations, sorted(kouriers.stream()
                .map(kourier -> secret.contains(kourier.listing().kourier()) ? kourier.withoutAnswer() : kourier).toList(), at));
    }

    /**
     * Whether a kourier's way is missing because it is being read just now. A reading tells a kourier that was changed
     * before it has the way.
     *
     * @param kourier the kourier
     * @return false when its way is there, and when nobody is asking for it
     */
    public boolean coming(Tracked kourier) {
        return kourier.passage().isEmpty()
                && holders(kourier).stream().anyMatch(gaps -> gaps.coming().contains(kourier.listing().kourier()));
    }

    /**
     * The same overview without some of the kouriers.
     *
     * @param gone those kouriers
     * @return the overview without them
     */
    public Overview without(Set<String> gone) {
        return gone.isEmpty() ? this : new Overview(at, stations, kouriers.stream()
                .filter(kourier -> !gone.contains(kourier.listing().kourier())).toList());
    }

    /**
     * How many kouriers are in each place.
     *
     * @return the numbers, with 0 for a place that has none
     */
    public Map<Place, Integer> places() {
        Map<Place, Integer> places = new EnumMap<>(Place.class);
        for (Place place : Place.values()) {
            places.put(place, 0);
        }
        kouriers.forEach(kourier -> places.merge(kourier.place(), 1, Integer::sum));
        return places;
    }

    /**
     * The longest wait among the kouriers of one place.
     *
     * @param place the place
     * @return the wait, or empty when none there waits
     */
    public Optional<Duration> longest(Place place) {
        return kouriers.stream().filter(kourier -> kourier.place() == place)
                .flatMap(kourier -> kourier.waited(at).stream()).max(Comparator.naturalOrder());
    }

    /**
     * The aging report: for each thing a kourier can wait for, how many wait and for how long, and
     * how long that usually takes.
     *
     * @return one line for each stage, in the order of the process
     */
    public List<Aging> aging() {
        List<Aging> lines = new ArrayList<>();
        for (Stage stage : Stage.values()) {
            Map<Age, Integer> waiting = new EnumMap<>(Age.class);
            for (Age age : Age.values()) {
                waiting.put(age, 0);
            }
            List<Duration> now = new ArrayList<>();
            List<Duration> over = new ArrayList<>();
            for (Tracked kourier : kouriers) {
                kourier.now().filter(wait -> wait.stage() == stage).ifPresent(wait -> now.add(wait.length(at)));
                // A wait that was broken off is not over: what it was for did not come.
                kourier.waits().stream().filter(wait -> wait.stage() == stage && wait.endedBy().isPresent())
                        .forEach(wait -> over.add(wait.length(at)));
            }
            now.forEach(length -> waiting.merge(Age.of(length), 1, Integer::sum));
            lines.add(new Aging(stage, waiting, now.stream().max(Comparator.naturalOrder()), median(over), over.size()));
        }
        return List.copyOf(lines);
    }

    /**
     * How long each person and each service took over what was waited for from them. The services'
     * first answer to a message is left out: a station does not tell when it had read the message, and a
     * service cannot be measured by the time before that.
     *
     * @return one line for each of them and each stage, persons first, and the slowest of each first
     */
    public List<Pace> paces() {
        record Key(Doer by, Stage stage) {
        }
        Map<Key, List<Duration>> lengths = new LinkedHashMap<>();
        for (Tracked kourier : kouriers) {
            for (Wait wait : kourier.waits()) {
                wait.endedBy().filter(by -> !by.equals(Doer.UNKNOWN) && wait.start() != Wait.Start.RECEIVED).ifPresent(by ->
                        lengths.computeIfAbsent(new Key(by, wait.stage()), key -> new ArrayList<>())
                                .add(wait.length(at)));
            }
        }
        List<Pace> paces = new ArrayList<>();
        lengths.forEach((key, all) -> paces.add(new Pace(key.by(), key.stage(), all.size(), median(all).orElseThrow(),
                all.stream().max(Comparator.naturalOrder()).orElseThrow())));
        paces.sort(Comparator.comparing((Pace pace) -> !pace.by().person())
                .thenComparing(Pace::usual, Comparator.reverseOrder()).thenComparing(pace -> pace.by().label()));
        return List.copyOf(paces);
    }

    /**
     * Every answer a person gave, the newest first.
     *
     * @return the answers
     */
    public List<Made> choices() {
        List<Made> made = new ArrayList<>();
        kouriers.forEach(kourier -> kourier.choices().forEach(choice -> made.add(new Made(kourier, choice))));
        made.sort(Comparator.comparing((Made one) -> one.choice().at()).reversed());
        return List.copyOf(made);
    }

    /**
     * How often each answer was given.
     *
     * @return the numbers, the largest first
     */
    public List<Answers> answers() {
        record Key(String name, boolean outside) {
        }
        Map<Key, Integer> counts = new LinkedHashMap<>();
        choices().forEach(made -> counts.merge(new Key(made.choice().countedAs(), made.choice().outsideProcess()), 1,
                Integer::sum));
        List<Answers> answers = new ArrayList<>();
        counts.forEach((key, count) -> answers.add(new Answers(key.name(), key.outside(), count)));
        answers.sort(Comparator.comparingInt(Answers::count).reversed().thenComparing(Answers::name));
        return List.copyOf(answers);
    }

    /**
     * How many decided kouriers' ways through the process are still being read. Until then their waits and
     * choices are missing, and most of them are in none of the numbers.
     *
     * @return the number
     */
    public int coming() {
        return (int) kouriers.stream().filter(this::isComing).count();
    }

    private boolean isComing(Tracked kourier) {
        return wayMissing(kourier) && coming(kourier);
    }

    /** Whether nothing is known of the way of a decided kourier. One a person dismissed is known to be finished. */
    private static boolean wayMissing(Tracked kourier) {
        return kourier.listing().standing().over() && kourier.passage().isEmpty();
    }

    /**
     * How many decided kouriers' ways were not asked for, because there are too many. Asking for more
     * would bring them; a way that a station was asked for and did not give is not among them.
     *
     * @return the number
     */
    public int beyond() {
        return (int) kouriers.stream().filter(this::isBeyond).count();
    }

    /**
     * How many of the kouriers {@linkplain #beyond() whose ways were not asked for} are in none of the numbers.
     * The others were dismissed, and the station's list alone tells that they are finished.
     *
     * @return the number
     */
    public int beyondUncounted() {
        return (int) kouriers.stream().filter(kourier -> isBeyond(kourier) && kourier.place() == Place.UNREAD).count();
    }

    private boolean isBeyond(Tracked kourier) {
        return wayMissing(kourier) && !isComing(kourier)
                && holders(kourier).stream().anyMatch(gaps -> !gaps.notGiven().contains(kourier.listing().kourier()));
    }

    /**
     * How many decided kouriers are in none of the numbers because their ways were asked for and not given.
     *
     * @return the number
     */
    public int notGiven() {
        return (int) kouriers.stream().filter(kourier -> kourier.place() == Place.UNREAD && !isComing(kourier)
                && !isBeyond(kourier)).count();
    }

    /** What the stations whose way would tell where a kourier is did not tell. */
    private List<StationReading.Gaps> holders(Tracked kourier) {
        return stations.stream().filter(reading -> kourier.telling().stream()
                .anyMatch(copy -> copy.station().equals(reading.station()))).map(StationReading::gaps).toList();
    }

    /**
     * Whether any station has told which kouriers it holds.
     *
     * @return false when nothing is known, which is not the same as no kouriers
     */
    public boolean known() {
        return stations.stream().anyMatch(StationReading::listed);
    }

    /** The middle one of some lengths, or the mean of the middle two. */
    static Optional<Duration> median(List<Duration> lengths) {
        if (lengths.isEmpty()) {
            return Optional.empty();
        }
        List<Duration> sorted = lengths.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return Optional.of(sorted.size() % 2 == 1 ? sorted.get(middle)
                : sorted.get(middle - 1).plus(sorted.get(middle)).dividedBy(2));
    }
}
