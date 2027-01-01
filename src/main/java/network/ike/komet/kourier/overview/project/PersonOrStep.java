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
package network.ike.komet.kourier.overview.project;

import network.ike.komet.kourier.overview.model.Lengths;
import network.ike.komet.kourier.overview.model.Stage;
import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.model.Wait;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Whether a person or a step holds things up. First where the time went: each day of an item is counted once, at the
 * step where the item stood that day, so two reviews that run side by side are not two delays. Then, for a step,
 * whether one person is waited for longer than the others.
 *
 * <p>Persons are compared by pairs of waits: one of the person's and one of somebody else's. A pair counts only when
 * it is certain which was longer, or that the two were about the same. Longer is what took more than a day longer, which
 * covers nights and most weekends, and more than half as long again, because long waits differ by days without any reason.
 * A wait that still lasts has been at least as long as it has so far, so it counts too. Older station software does not
 * tell when it asked its person: such a wait is counted from the services' last word, and the sentences say so.
 *
 * <p>A person is named only when their waits were longer in three of four pairs that count, and only when there are enough
 * of them. Where it is not known which person some waits were for, it must be so whoever that was. Only waits that hold up
 * something are compared. The numbers were chosen by trying the rule on made-up waits.
 * With two, three or five persons who are all alike and have five waits each it names somebody in fewer than one of ten
 * cases, whether they usually take three days or ten. One of two who takes four times as long as the other is found in seven of ten.
 *
 * <p>While a station is away that may tell more of an item, nothing is known of it since then. A person's own station alone
 * tells when it asked them. While it is away, it is not known how long the answers took that were given there, and what is
 * left of that person's waits are the ones that still last. So persons are not compared then.
 *
 * @param steps  where the time went, in the order of the work; only steps where some went
 * @param untold how many items are left out, or counted only until a station was last read, because it was not read now
 * @param away   the stations that is because of
 * @param coming whether one of those has not failed, but has not answered yet
 * @param unpaired how many items are left out because they do not have a message for each of the two reviews
 */
public record PersonOrStep(List<Step> steps, int untold, Set<String> away, boolean coming, int unpaired) {

    /** How many waits a person must have, and the others together, before they are compared. */
    static final int ENOUGH = 5;
    /** What a part of the time is called in which nobody was asked to adjudicate, or for another review. */
    private static final String NOBODY = "nobody asked";
    /** By how much a wait must be longer to count as longer. It must be more than half as long again, too. */
    private static final Duration MARGIN = Duration.ofDays(1);

    /** The steps an item goes through. */
    public enum Name {
        /** The services recommend, or record. */
        SERVICES("The services", null),
        /** Two persons give a review each. */
        REVIEW("Review", Work.Task.REVIEW),
        /** A third person decides between two reviews that differ. */
        ADJUDICATION("Adjudication", Work.Task.ADJUDICATION),
        /** A person decides on a kourier that is in no dual review. */
        DECISION("Decision", Work.Task.DECISION),
        /** A person carries out what was decided. */
        CARRY("Carrying it out", Work.Task.CARRY);

        private final String label;
        private final Work.Task task;

        Name(String label, Work.Task task) {
            this.label = label;
            this.task = task;
        }

        /**
         * The step's name, as a person reads it.
         *
         * @return the name
         */
        public String label() {
            return label;
        }
    }

    /**
     * A part of the time at a step.
     *
     * @param label  for whom items stood there, such as "only desk"
     * @param person whether they waited for one person alone
     * @param stood  how long items stood there, added up
     * @param items  how many items did
     */
    public record Part(String label, boolean person, Duration stood, int items) {
    }

    /**
     * One step.
     *
     * @param name    the step
     * @param stood   how long items stood at it, added up
     * @param items   how many items did
     * @param parts   that time by whom they stood there for: first what is nobody's alone, then the longest
     * @param verdict what the comparison of the persons gives, in sentences
     * @param named   whether that names a person
     */
    public record Step(Name name, Duration stood, int items, List<Part> parts, List<String> verdict, boolean named) {

        /** Copies the lists. */
        public Step {
            parts = List.copyOf(parts);
            verdict = List.copyOf(verdict);
        }
    }

    /** Copies the lists. */
    public PersonOrStep {
        steps = List.copyOf(steps);
        away = Set.copyOf(away);
    }

    /**
     * The step where most of the time went.
     *
     * @return the step, or empty when nothing stood anywhere yet
     */
    public Optional<Step> most() {
        return steps.stream().max(Comparator.comparing(Step::stood));
    }

    /**
     * What to look at, in sentences: the step where most time went, and then the person or the step.
     *
     * @return the sentences
     */
    public List<String> says() {
        Optional<Step> most = most();
        List<String> left = left();
        if (most.isEmpty()) {
            return left.isEmpty() ? List.of("Nothing has waited long enough to tell yet.") : left;
        }
        Duration all = steps.stream().map(Step::stood).reduce(Duration.ZERO, Duration::plus);
        List<String> said = new ArrayList<>();
        said.add(steps.size() == 1 ? "All of the time went to " + of(most.get()) + ": " + Lengths.of(all) + "."
                : (most.get().stood().multipliedBy(2).compareTo(all) > 0 ? "Most of the time went to "
                        : "No step took most of the time. The longest was ") + of(most.get()) + ": " + Lengths.of(most.get().stood()) + " of "
                        + Lengths.of(all) + ".");
        said.addAll(most.get().verdict());
        said.addAll(left);
        return said;
    }

    /**
     * What is left out, and why.
     *
     * @return the sentences; none when nothing is
     */
    public List<String> left() {
        List<String> left = new ArrayList<>();
        if (untold > 0) {
            String names = away.stream().sorted().collect(Collectors.joining(", "));
            left.add(untold + (untold == 1 ? " item is" : " items are") + " left out here, or counted only until " + (coming
                    ? "an earlier reading, because not all stations have answered yet." : away.size() == 1 ? names + " was last read, because it was"
                    + " not read now." : names + " were last read, because they were not read now."));
        }
        if (unpaired > 0) {
            left.add(unpaired == 1 ? "1 item is left out here, because it does not have a message for each review."
                    : unpaired + " items are left out here, because they do not have a message for each review.");
        }
        return left;
    }

    private static String of(Step step) {
        return step.name() == Name.SERVICES ? "the services" : "the step \"" + step.name().label() + "\"";
    }

    /** Where an item stood, for whom, and from when. */
    private record At(Name step, String label, boolean person) {
    }

    /**
     * Works it out.
     *
     * @param board all that was worked out
     * @param shows whether an activity counts
     * @param loose whether dual reviews that no activity needs count too
     * @return the answer
     */
    public static PersonOrStep of(Board board, Predicate<Book.Place> shows, boolean loose) {
        List<ReviewNow> reviews = board.reviews().stream().filter(review -> board.book().place(review.review().id())
                .map(shows::test).orElse(loose)).filter(review -> review.concealed().isEmpty()).toList();
        Map<String, Boolean> single = new LinkedHashMap<>();        // whether the decision has to be carried out too
        board.projects().forEach(project -> project.activities().stream()
                .filter(activity -> shows.test(new Book.Place(project.project(), activity.activity())))
                .forEach(activity -> activity.needs().stream().filter(need -> !need.secret())
                        .forEach(need -> single.merge(need.need().kourier(), need.need().finished(), Boolean::logicalOr))));
        Map<String, Tracked> kouriers = board.overview().byId();
        Map<String, KourierNow> told = board.told();

        Map<Name, Map<At, Duration>> stood = new EnumMap<>(Name.class);
        Map<Name, Map<At, Integer>> items = new EnumMap<>(Name.class);
        Map<Name, Integer> all = new EnumMap<>(Name.class);
        List<Map<At, Duration>> each = new ArrayList<>();
        reviews.forEach(review -> each.add(review(review, kouriers, told, board)));
        single.forEach((kourier, finished) -> Optional.ofNullable(kouriers.get(kourier))
                .ifPresent(one -> each.add(single(one, told.get(kourier), finished, board))));
        for (Map<At, Duration> one : each) {
            Set<Name> steps = new HashSet<>();
            one.forEach((at, length) -> {
                if (length.isPositive()) {
                    stood.computeIfAbsent(at.step(), step -> new LinkedHashMap<>()).merge(at, length, Duration::plus);
                    items.computeIfAbsent(at.step(), step -> new LinkedHashMap<>()).merge(at, 1, Integer::sum);
                    if (steps.add(at.step())) {
                        all.merge(at.step(), 1, Integer::sum);
                    }
                }
            });
        }

        int untold = 0;
        Set<String> away = new HashSet<>();
        for (Set<String> stations : Stream.concat(reviews.stream().map(review -> missing(review, kouriers, told)), single.entrySet().stream()
                .map(one -> missing(told.get(one.getKey()), kouriers, !one.getValue()))).toList()) {
            untold += stations.isEmpty() ? 0 : 1;
            away.addAll(stations);
        }
        boolean coming = board.overview().stations().stream().anyMatch(one -> one.awaited() && away.contains(one.station().station()));

        List<ReviewNow> going = reviews.stream().filter(review -> review.state() != ReviewNow.State.OUTSIDE).toList();
        // What is said to be left out names nobody either.
        List<ReviewNow> timed = going.stream().filter(one -> !one.isUnpaired() && Stream.of(one.review().first(), one.review().second())
                .allMatch(part -> unheard(part, told).isEmpty())).toList();
        Map<Work.Task, Set<String>> counted = new EnumMap<>(Work.Task.class);
        counted.put(Work.Task.DECISION, single.keySet());
        counted.put(Work.Task.CARRY, single.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).collect(Collectors.toSet()));
        counted.put(Work.Task.REVIEW, timed.stream().flatMap(one -> Stream.of(one.review().first(), one.review().second())).flatMap(List::stream)
                .collect(Collectors.toSet()));
        counted.put(Work.Task.ADJUDICATION, timed.stream().filter(ReviewNow::differs).map(one -> one.review().adjudication())
                .filter(part -> unheard(part, told).isEmpty()).flatMap(List::stream).collect(Collectors.toSet()));
        List<Work> work = Work.of(board).stream().filter(one -> counted.get(one.task()).contains(one.kourier())).toList();
        int unpaired = (int) going.stream().filter(ReviewNow::isUnpaired).count();
        List<Step> steps = new ArrayList<>();
        for (Name name : Name.values()) {
            if (stood.containsKey(name)) {
                List<Part> parts = stood.get(name).entrySet().stream().map(one -> new Part(one.getKey().label(), one.getKey().person(),
                        one.getValue(), items.get(name).get(one.getKey()))).sorted(Comparator.comparing(Part::person)
                        .thenComparing(Part::stood, Comparator.reverseOrder())).toList();
                Duration sum = parts.stream().map(Part::stood).reduce(Duration.ZERO, Duration::plus);
                int lacking = (int) counted.getOrDefault(name.task, Set.of()).stream().map(told::get).filter(Objects::nonNull)
                        .filter(now -> name == Name.CARRY ? now.what() == KourierNow.What.NOT_READ && now.decidedAt().isPresent() : lacks(now))
                        .count();
                Verdict verdict = verdict(name, parts, sum, work, board.book().people(), timed, lacking,
                        untold + unpaired > 0);
                steps.add(new Step(name, sum, all.get(name), parts, verdict.said(), verdict.named()));
            }
        }
        return new PersonOrStep(steps, untold, away, coming, unpaired);
    }

    /** The stations without which it cannot be told what a dual review waits for, or has waited for. */
    private static Set<String> missing(ReviewNow review, Map<String, Tracked> kouriers, Map<String, KourierNow> told) {
        Set<String> missing = new HashSet<>();
        if (review.state() != ReviewNow.State.OUTSIDE && !review.isUnpaired()) {
            review.first().ifPresent(one -> missing.addAll(missing(one, kouriers, true)));
            review.second().ifPresent(one -> missing.addAll(missing(one, kouriers, true)));
            review.adjudication().filter(one -> review.differs()).ifPresent(one -> missing.addAll(missing(one, kouriers, true)));
            // One that was replaced counts for the time before that.
            Stream.of(review.review().first(), review.review().second(), review.differs() ? review.review().adjudication() : List.<String>of())
                    .flatMap(part -> lacking(part, told)).forEach(one -> missing.addAll(one.missing()));
        }
        return missing;
    }

    /**
     * Whether a person was waited for, and no station that was read tells how long: that person's own station is away, and
     * it alone has the question to them. Who asked the services again before has a wait that is known, and it is not that one.
     */
    private static boolean lacks(KourierNow now) {
        if (now == null || now.unread().isEmpty()) {
            return false;
        }
        return !now.over() ? now.tracked().isEmpty() && !now.asked().isEmpty() : now.answeredAt().filter(now.unread()::contains)
                .filter(own -> now.tracked().filter(one -> isTold(one, own)).isEmpty()).isPresent();
    }

    /** Whether a copy tells how long the last answer was waited for that the person at a station gave. */
    private static boolean isTold(Tracked copy, String own) {
        Optional<Instant> last = copy.passage().stream().flatMap(way -> way.trail().stream()).filter(act -> !act.act().equals("marked-done"))
                .filter(act -> act.by().filter(by -> by.person() && by.station().equals(own)).isPresent()).map(Passage.Act::at)
                .max(Comparator.naturalOrder());
        return copy.waits().stream().filter(wait -> wait.stage() == Stage.DECIDE && wait.endedBy().filter(by -> by.station().equals(own)).isPresent())
                .flatMap(wait -> wait.to().stream()).anyMatch(to -> last.filter(to::isBefore).isEmpty());
    }

    /**
     * The messages of one part that were replaced while the station was away that had asked for them. Whether its person
     * answered before that is not known.
     */
    private static List<KourierNow> unheard(List<String> part, Map<String, KourierNow> told) {
        return part.stream().limit(Math.max(0, part.size() - 1)).map(told::get).filter(Objects::nonNull)
                .filter(one -> one.what() == KourierNow.What.NOT_READ && !one.over()).toList();
    }

    /** The messages of one part of which it is not known how long somebody was waited for. */
    private static Stream<KourierNow> lacking(List<String> part, Map<String, KourierNow> told) {
        return Stream.concat(part.stream().map(told::get).filter(PersonOrStep::lacks), unheard(part, told).stream());
    }

    /** The same for one kourier. Whether a decision was carried out counts only where something waits for that. */
    private static Set<String> missing(KourierNow now, Map<String, Tracked> kouriers, boolean decided) {
        if (lacks(now)) {
            return now.missing();
        }
        boolean here = kouriers.containsKey(now.kourier());
        return now.unread().isEmpty() || here && (now.what() != KourierNow.What.NOT_READ || decided && now.decidedAt().isPresent()) ? Set.of()
                : now.missing();
    }

    /** How long an item stood where, for one kourier that is in no dual review. */
    private static Map<At, Duration> single(Tracked kourier, KourierNow now, boolean finished, Board board) {
        Map<At, Duration> stood = new LinkedHashMap<>();
        if (lacks(now)) {
            return stood;                                           // the person's time would seem to be the services'
        }
        for (Work.Known one : Work.known(kourier, Optional.ofNullable(now)).stream().filter(PersonOrStep::measured).toList()) {
            Wait wait = one.waited();
            Name step = switch (wait.stage()) {
                case RECOMMEND, RECORD -> Name.SERVICES;
                case DECIDE -> Name.DECISION;
                case CARRY -> finished ? Name.CARRY : null;
                case STOPPED -> null;
            };
            if (step != null) {
                stood.merge(at(step, one.stations(), board), wait.length(board.overview().at()), Duration::plus);
            }
        }
        return stood;
    }

    /** Whether it is known when a wait began. Of the first one that is over it is not: a station does not tell when it had read the message. */
    private static boolean measured(Work.Known one) {
        return one.lasts() || one.waited().start() != Wait.Start.RECEIVED;
    }

    private static At at(Name step, Set<String> stations, Board board) {
        return step == Name.SERVICES ? new At(step, "the services", false)
                : stations.isEmpty() ? new At(step, "not known for whom", false)
                : board.book().people().one(stations).map(one -> new At(step, board.book().people().place(one), true))
                        .orElseGet(() -> new At(step, "one of several persons", false));
    }

    /** How long a dual review stood where. */
    private static Map<At, Duration> review(ReviewNow review, Map<String, Tracked> kouriers, Map<String, KourierNow> told, Board board) {
        Map<At, Duration> stood = new LinkedHashMap<>();
        if (review.state() == ReviewNow.State.OUTSIDE || review.isUnpaired() || Stream.of(review.review().first(), review.review().second())
                .flatMap(part -> lacking(part, told)).findAny().isPresent()) {
            return stood;
        }
        Instant read = board.overview().at();
        for (KourierNow part : List.of(review.first().get(), review.second().get())) {
            // Of one that is over it is not known only whether it was carried out, and nothing here waits for that.
            boolean away = part.what() == KourierNow.What.NOT_READ && !part.over();
            if (!kouriers.containsKey(part.kourier()) || away && part.readAt().isEmpty()) {
                return stood;
            }
            read = away ? earlier(read, part.readAt().get()) : read;
        }
        Instant now = read;                                         // what each of them waited for is known until then
        List<List<Asked>> two = List.of(asked(review.review().first(), false, kouriers, told, board),
                asked(review.review().second(), false, kouriers, told, board));
        List<Asked> nobody = Stream.of(review.review().first(), review.review().second())
                .flatMap(part -> unasked(part, kouriers, told, board).stream()).toList();
        Instant bothIn = review.bothInAt().orElse(now);
        // The time is cut where any wait begins or ends, and each piece is put down once.
        TreeSet<Instant> cuts = new TreeSet<>(List.of(bothIn));
        Stream.concat(two.stream().flatMap(List::stream), nobody.stream()).forEach(one -> {
            cuts.add(one.from());
            cuts.add(one.to());
        });
        Instant before = null;
        for (Instant cut : cuts) {
            if (before != null && before.isBefore(bothIn)) {
                Instant middle = before.plus(Duration.between(before, cut).dividedBy(2));
                Optional<At> at = reviewing(two, middle, board).or(() -> nobody.stream().anyMatch(one -> one.at(middle))
                        ? Optional.of(new At(Name.REVIEW, NOBODY, false)) : Optional.empty());
                Duration length = Duration.between(before, cut);
                at.ifPresent(where -> stood.merge(where, length, Duration::plus));
            }
            before = cut;
        }
        if (review.bothInAt().isEmpty() || !review.differs() || lacking(review.review().adjudication(), told).findAny().isPresent()) {
            return stood;
        }
        Instant end = review.points().getFirst().at().orElse(board.overview().at());
        Instant asked = bothIn;
        for (Asked each : asked(review.review().adjudication(), true, kouriers, told, board)) {
            Instant from = later(each.from(), asked);
            Instant to = earlier(each.to(), end);
            if (from.isAfter(asked)) {
                stood.merge(new At(Name.ADJUDICATION, NOBODY, false), Duration.between(asked, from), Duration::plus);
            }
            if (to.isAfter(from)) {
                stood.merge(at(each.stage() == Stage.DECIDE ? Name.ADJUDICATION : Name.SERVICES, each.stations(), board),
                        Duration.between(from, to), Duration::plus);
            }
            asked = later(asked, to);
        }
        Optional<Instant> unasked = review.unasked().map(since -> later(since, bothIn));
        if (unasked.isPresent() && end.isAfter(later(asked, unasked.get()))) {
            stood.merge(new At(Name.ADJUDICATION, NOBODY, false), Duration.between(later(asked, unasked.get()), end), Duration::plus);
        }
        return stood;
    }

    /** A time in which an answer was waited for, and the stations of those who could give it. */
    private record Asked(Stage stage, Set<String> stations, Instant from, Instant to) {

        boolean at(Instant time) {
            return !from.isAfter(time) && to.isAfter(time);
        }
    }

    /** When a message of one part of a dual review had come to nothing, and the next one was not there yet. */
    private static List<Asked> unasked(List<String> part, Map<String, Tracked> kouriers, Map<String, KourierNow> told, Board board) {
        Map<String, Instant> until = Work.until(part, kouriers, told, board.overview().at());
        return part.stream().flatMap(id -> Optional.ofNullable(told.get(id)).flatMap(KourierNow::gaveUpAt)
                .filter(at -> at.isBefore(until.get(id))).map(at -> new Asked(Stage.STOPPED, Set.of(), at, until.get(id))).stream()).toList();
    }

    /**
     * What one part of a dual review waited for until its answer came, in the order of time. A kourier that was replaced
     * counts until the next one arrived.
     *
     * @param awaited whether something waited for the first of them when it arrived. Otherwise it is not known how long the
     *                services had it, because a station may begin with old messages
     */
    private static List<Asked> asked(List<String> part, boolean awaited, Map<String, Tracked> kouriers, Map<String, KourierNow> told, Board board) {
        Instant now = board.overview().at();
        Map<String, Instant> until = Work.until(part, kouriers, told, now);
        List<Asked> asked = new ArrayList<>();
        for (String id : part) {
            if (kouriers.containsKey(id)) {
                boolean all = awaited || !id.equals(part.getFirst());
                Work.known(kouriers.get(id), Optional.ofNullable(told.get(id))).stream().filter(one -> all || measured(one))
                        .filter(one -> one.waited().stage() != Stage.CARRY && one.waited().stage() != Stage.STOPPED)
                        .map(one -> new Asked(one.waited().stage(), one.stations(), one.waited().from(),
                                earlier(one.waited().to().orElse(now), until.get(id))))
                        .filter(one -> one.to().isAfter(one.from())).forEach(asked::add);
            }
        }
        asked.sort(Comparator.comparing(Asked::from));
        return asked;
    }

    /** What two reviews waited for at one time. While both are out, no one person holds the item up. */
    private static Optional<At> reviewing(List<List<Asked>> two, Instant at, Board board) {
        List<Asked> open = new ArrayList<>();
        for (List<Asked> part : two) {
            part.stream().filter(one -> one.at(at)).findFirst().ifPresent(open::add);
        }
        if (open.isEmpty()) {
            return Optional.empty();
        }
        if (open.stream().noneMatch(one -> one.stage() == Stage.DECIDE)) {
            return Optional.of(at(Name.SERVICES, Set.of(), board));
        }
        return Optional.of(open.size() == 1 ? at(Name.REVIEW, open.getFirst().stations(), board) : new At(Name.REVIEW, "both reviews out", false));
    }

    private static Instant later(Instant one, Instant other) {
        return one.isAfter(other) ? one : other;
    }

    private static Instant earlier(Instant one, Instant other) {
        return one.isBefore(other) ? one : other;
    }

    /** What a comparison of the persons at a step gives. */
    private record Verdict(List<String> said, boolean named) {
    }

    /** How the waits for one person compare with those for the others. */
    private record Compared(int longer, int shorter, int same, int pairs) {

        int counted() {
            return longer + shorter + same;
        }

        /** Whether it was longer in a greater part of its comparisons. A person who was asked for more is no slower for that. */
        boolean over(Compared other) {
            return (long) longer * other.counted() > (long) other.longer * counted();
        }

        boolean enough() {
            return counted() * 2 >= pairs;
        }

        /** Whether it was longer, or shorter, in three of four: nothing or more when it was, and the more the clearer. */
        int stands(boolean longer) {
            return (longer ? this.longer : shorter) * 4 - counted() * 3;
        }

        static Compared of(List<Work> one, List<Work> others) {
            int longer = 0;
            int shorter = 0;
            int same = 0;
            for (Work a : one) {
                for (Work b : others) {
                    if (isLonger(a, b)) {
                        longer++;
                    } else if (isLonger(b, a)) {
                        shorter++;
                    } else if (a.took().isPresent() && b.took().isPresent()) {
                        same++;
                    }
                }
            }
            return new Compared(longer, shorter, same, one.size() * others.size());
        }

        /** Whether one was longer than another by more than the margin and by half, however long the one still lasts. */
        private static boolean isLonger(Work one, Work other) {
            return other.took().filter(took -> one.length().minus(took).compareTo(MARGIN) > 0
                    && one.length().multipliedBy(2).compareTo(took.multipliedBy(3)) > 0).isPresent();
        }
    }

    private static Verdict verdict(Name name, List<Part> parts, Duration sum, List<Work> all, People people, List<ReviewNow> reviews, int lacking,
            boolean partly) {
        if (name == Name.SERVICES) {
            return new Verdict(List.of("That is no person's time. The page Waiting times tells which service takes long."), false);
        }
        List<String> said = new ArrayList<>();
        for (Part part : parts) {
            if (part.label().equals(NOBODY) && part.stood().multipliedBy(2).compareTo(sum) > 0) {
                return new Verdict(List.of(name == Name.REVIEW ? "For most of it nobody was asked for another review."
                        : "For most of it nobody was asked to adjudicate."), false);
            }
        }
        if (lacking > 0) {
            return new Verdict(List.of("How long " + lacking + " of the waits lasted is not known now, so persons cannot be compared."), false);
        }
        Map<String, List<Work>> byPerson = new TreeMap<>();
        Map<String, String> places = new TreeMap<>();
        for (Work one : all) {
            if (one.task() == name.task && one.station().isPresent()) {
                String person = people.person(one.station().get());
                byPerson.computeIfAbsent(person, key -> new ArrayList<>()).add(one);
                places.putIfAbsent(person, people.place(one.station().get()));
            }
        }
        if (byPerson.isEmpty()) {
            return new Verdict(List.of("The stations do not tell who was waited for."), false);
        }
        List<Work> unknown = all.stream().filter(one -> one.task() == name.task && one.station().isEmpty()).toList();
        int known = byPerson.values().stream().mapToInt(List::size).sum();
        String whose = "For " + unknown.size() + " of " + (unknown.size() + known) + " waits it is not known which person was waited for, so persons"
                + " cannot be compared.";
        if (byPerson.size() == 1 ? !unknown.isEmpty() : unknown.size() * 3 > known) {
            return new Verdict(List.of(whose), false);
        }
        if (byPerson.size() == 1) {
            return new Verdict(List.of((partly ? "In what is counted here, only " : "Only ") + places.values().iterator().next()
                    + " was waited for at this step, so person and step cannot be told apart."), false);
        }
        String slow = null;
        String quick = null;
        boolean few = true;
        boolean early = true;
        boolean doubtful = false;
        int most = 0;
        for (String person : byPerson.keySet()) {
            List<Work> theirs = byPerson.get(person);
            List<Work> others = others(byPerson, person);
            if (theirs.size() < ENOUGH || others.size() < ENOUGH) {
                continue;
            }
            few = false;
            Compared compared = Compared.of(theirs, others);
            if (!compared.enough()) {
                continue;
            }
            early = false;
            most = Math.max(most, compared.counted());
            if (compared.stands(true) >= 0) {
                if (certain(theirs, others, unknown, true)) {
                    slow = slow == null || compared.over(Compared.of(byPerson.get(slow), others(byPerson, slow))) ? person : slow;
                } else {
                    doubtful = true;
                }
            } else if (byPerson.size() > 2 && compared.stands(false) >= 0) {
                if (certain(theirs, others, unknown, false)) {
                    quick = person;
                } else {
                    doubtful = true;
                }
            }
        }
        String counts = byPerson.entrySet().stream().map(one -> one.getValue().size() + " at " + places.get(one.getKey()))
                .collect(Collectors.joining(", "));
        if (few) {
            said.add("There are too few to compare persons: " + counts + ". " + ENOUGH + " on each side are needed.");
        } else if (slow != null) {
            slow(said, slow, byPerson, places, name, people, reviews);
        } else if (doubtful) {
            said.add(whose);
        } else if (quick != null) {
            Compared compared = Compared.of(byPerson.get(quick), others(byPerson, quick));
            said.add("No person is waited for longer than all others, but " + places.get(quick) + " is waited for less: in "
                    + compared.shorter() + " of " + compared.counted() + " comparisons the wait for somebody else was longer by more than a day and"
                    + " by more than half.");
        } else if (early) {
            said.add("Too many of their waits have not ended with an answer, so persons cannot be compared.");
        } else {
            // Where nearly all of the time is one person's, or somebody was asked too seldom to tell, the step itself is not the place to look.
            boolean one = parts.stream().anyMatch(part -> part.person() && part.stood().multipliedBy(4).compareTo(sum.multipliedBy(3)) > 0);
            String seldom = byPerson.entrySet().stream().filter(each -> each.getValue().size() < ENOUGH)
                    .map(each -> places.get(each.getKey()) + " has " + each.getValue().size()).collect(Collectors.joining(", "));
            said.add("No person stands out in " + most + " comparisons" + (one || !seldom.isEmpty() ? "." : ", so look at the step itself."));
            if (!seldom.isEmpty()) {
                said.add("To tell about a person " + ENOUGH + " waits are needed, and " + seldom + ".");
            }
        }
        return new Verdict(said, slow != null);
    }

    /** Whether somebody stands out also when each wait that may be theirs or another's is taken for what speaks most against it. */
    private static boolean certain(List<Work> theirs, List<Work> others, List<Work> unknown, boolean longer) {
        int stands = Compared.of(theirs, others).stands(longer);
        for (Work one : unknown) {
            stands += Math.min(Compared.of(List.of(one), others).stands(longer), Compared.of(theirs, List.of(one)).stands(longer));
        }
        return stands >= 0;
    }

    private static List<Work> others(Map<String, List<Work>> byPerson, String person) {
        return byPerson.entrySet().stream().filter(one -> !one.getKey().equals(person)).flatMap(one -> one.getValue().stream()).toList();
    }

    private static void slow(List<String> said, String person, Map<String, List<Work>> byPerson, Map<String, String> places, Name name,
                             People people, List<ReviewNow> reviews) {
        List<Work> theirs = byPerson.get(person);
        List<Work> others = others(byPerson, person);
        Compared compared = Compared.of(theirs, others);
        String place = places.get(person);
        said.add("It waits longer for " + place + ": by more than a day and more than half as long again in " + compared.longer() + " of "
                + compared.counted() + " comparisons with others.");
        double at = atATime(theirs);
        double usual = byPerson.entrySet().stream().filter(one -> !one.getKey().equals(person)).mapToDouble(one -> atATime(one.getValue()))
                .max().orElse(0);
        if (at >= 2 * usual && at >= 2) {
            said.add(String.format(java.util.Locale.ENGLISH, "More wait for %s at a time, %.1f beside %.1f, so it can be the number and not the"
                    + " pace.", place, at, usual));
        }
        if (name == Name.REVIEW) {
            int shared = 0;
            int longer = 0;
            for (ReviewNow review : reviews) {
                List<Work> two = theirs.stream().filter(one -> review.review().kouriers().contains(one.kourier())).toList();
                List<Work> other = others.stream().filter(one -> review.review().kouriers().contains(one.kourier())).toList();
                if (two.size() == 1 && other.size() == 1) {
                    boolean one = two.getFirst().took().isPresent();
                    boolean two2 = other.getFirst().took().isPresent();
                    if (one || two2) {
                        boolean more = two.getFirst().length().compareTo(other.getFirst().length()) > 0;
                        if (one && two2 || more == two2) {
                            shared++;
                            longer += more ? 1 : 0;
                        }
                    }
                }
            }
            if (shared > 0) {
                said.add("Of the " + shared + " items " + place + " shared with somebody, " + place + " took longer on " + longer + ".");
            }
        }
        if (theirs.stream().anyMatch(one -> !one.sure())) {
            said.add("Older station software does not tell when it asked, so those waits are counted from when the services had"
                    + " recommended. If " + place + " was off then, its person was asked later.");
        }
    }

    /** How many waited for a person at a time, on the days on which any did. */
    private static double atATime(List<Work> work) {
        List<Work.Span> spans = work.stream().flatMap(one -> one.spans().stream()).filter(span -> span.length().isPositive())
                .sorted(Comparator.comparing(Work.Span::from)).toList();
        Duration sum = spans.stream().map(Work.Span::length).reduce(Duration.ZERO, Duration::plus);
        Duration any = Duration.ZERO;
        Instant end = Instant.MIN;
        for (Work.Span span : spans) {
            Instant from = later(span.from(), end);
            if (span.to().isAfter(from)) {
                any = any.plus(Duration.between(from, span.to()));
                end = span.to();
            }
        }
        return any.isPositive() ? (double) sum.toMillis() / any.toMillis() : 0;
    }
}
