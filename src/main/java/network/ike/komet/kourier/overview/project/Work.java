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

import network.ike.komet.kourier.overview.model.Doer;
import network.ike.komet.kourier.overview.model.Stage;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.model.Wait;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One thing a person was asked for on one kourier, and how long that took. All of a person's waits for it are one:
 * a person who asks the services again and then answers has answered once.
 *
 * @param task    what was asked for
 * @param kourier the kourier's UUID
 * @param station the station where the person is, one of theirs when several of them ask; empty when stations of several
 *                persons do, so that it is not known who answers
 * @param took    how long it took until the person answered; empty while it lasts, and when it was broken off
 * @param going   whether the person is waited for now
 * @param sure    whether it is known when the person was asked. When not, the wait is counted from the services' last word,
 *                and the station may have asked later, for example because it was off
 * @param spans   the times in which the person was waited for
 */
public record Work(Task task, String kourier, Optional<String> station, Optional<Duration> took, boolean going, boolean sure,
                   List<Span> spans) {

    /** What a person can be asked for. */
    public enum Task {
        /** To give the first or the second review of a dual review. */
        REVIEW("Review"),
        /** To decide between two reviews that differ. */
        ADJUDICATION("Adjudication"),
        /** To decide on a kourier that belongs to no dual review. */
        DECISION("Decision"),
        /** To carry out what was decided on such a one. */
        CARRY("Carrying it out");

        private final String label;

        Task(String label) {
            this.label = label;
        }

        /**
         * The task's name, as a person reads it.
         *
         * @return the name
         */
        public String label() {
            return label;
        }
    }

    /**
     * A time.
     *
     * @param from its beginning
     * @param to   its end
     */
    public record Span(Instant from, Instant to) {

        /** How long it is; never less than nothing. */
        Duration length() {
            return to.isAfter(from) ? Duration.between(from, to) : Duration.ZERO;
        }
    }

    /** Copies the list and refuses work with a part missing. */
    public Work {
        Objects.requireNonNull(task, "task");
        Objects.requireNonNull(kourier, "kourier");
        Objects.requireNonNull(station, "station");
        Objects.requireNonNull(took, "took");
        spans = List.copyOf(spans);
    }

    /** How long it took, or has taken so far. */
    Duration length() {
        return spans.stream().map(Span::length).reduce(Duration.ZERO, Duration::plus);
    }

    /**
     * A wait of a kourier, as far as is known.
     *
     * @param waited   the wait; where its station was not read it ends when that was last read
     * @param stations the stations of those it was for; none when that is not known
     * @param lasts    whether it was not over when it was last heard of
     */
    record Known(Wait waited, Set<String> stations, boolean lasts) {
    }

    /**
     * A kourier's waits. What it waits for now is not known while a station is away that may tell more. Then the last one
     * is the wait for the person who was asked there, until that station was last read, or there is none.
     *
     * @param kourier what the stations tell
     * @param now     where it is, for one that is in the book
     * @return its waits
     */
    static List<Known> known(Tracked kourier, Optional<KourierNow> now) {
        List<Known> all = new ArrayList<>();
        kourier.waits().forEach(wait -> all.add(new Known(wait, whose(wait, kourier), false)));
        Optional<KourierNow> away = now.filter(one -> one.what() == KourierNow.What.NOT_READ);
        if (away.isEmpty()) {
            kourier.now().ifPresent(wait -> all.add(now.flatMap(one -> carried(wait, one)).orElseGet(() -> new Known(wait,
                    now.filter(one -> one.what() == KourierNow.What.ASKED && !one.stations().isEmpty()).map(KourierNow::stations)
                            .orElseGet(() -> whose(wait, kourier)), true))));
        } else if (!away.get().over() && !away.get().stations().isEmpty() && away.get().since().isPresent() && away.get().readAt().isPresent()) {
            all.add(new Known(new Wait(Stage.DECIDE, away.get().since().get(), away.get().readAt(), Optional.empty(), Wait.Start.KNOWN),
                    away.get().stations(), true));
        }
        return all;
    }

    /**
     * The wait for a decision to be carried out that was seen to be over. That it was carried out is written at its person's own
     * station only, so the copies of the others still wait for that.
     */
    private static Optional<Known> carried(Wait wait, KourierNow now) {
        return wait.stage() != Stage.CARRY || now.what() != KourierNow.What.FINISHED ? Optional.empty() : now.finishedAt().map(at ->
                new Known(new Wait(Stage.CARRY, wait.from(), Optional.of(at), now.answeredAt().map(station -> new Doer(station, "", true)),
                        wait.start()), now.answeredAt().map(Set::of).orElse(Set.of()), false));
    }

    /** The stations of those a wait was for. Of a kourier that stopped, its way tells who had been asked. */
    private static Set<String> whose(Wait wait, Tracked kourier) {
        if (wait.endedBy().isPresent()) {
            return Set.of(wait.endedBy().get().station());
        }
        Set<String> stations = wait.to().isEmpty() ? Set.of() : kourier.waits().stream().filter(one -> one.stage() == wait.stage())
                .flatMap(one -> one.endedBy().stream()).filter(Doer::person).map(Doer::station).collect(Collectors.toSet());
        if (stations.isEmpty()) {
            stations = kourier.persons().stream().map(Doer::station).collect(Collectors.toSet());
        }
        return !stations.isEmpty() ? stations : kourier.passage().stream().flatMap(way -> way.trail().stream())
                .filter(act -> act.act().equals("asked-person")).flatMap(act -> act.by().stream()).map(Doer::station).collect(Collectors.toSet());
    }

    /**
     * Until when each kourier of one part of a dual review counted: until one that was put in its place had arrived.
     * After that nobody waited for its answer.
     *
     * @param part     the kouriers, the one that counts at the end
     * @param kouriers what the stations tell
     * @param told     where those of the book are
     * @param now      the time it is
     * @return the times; the earliest there is where it is not known when the next one arrived
     */
    static Map<String, Instant> until(List<String> part, Map<String, Tracked> kouriers, Map<String, KourierNow> told, Instant now) {
        Map<String, Instant> until = new HashMap<>();
        Instant next = now;
        for (String id : part.reversed()) {
            until.put(id, next);
            Optional<Tracked> one = Optional.ofNullable(kouriers.get(id));
            Optional<KourierNow> where = Optional.ofNullable(told.get(id));
            Instant began = one.stream().flatMap(known -> known(known, where).stream()).map(wait -> wait.waited().from())
                    .min(Comparator.naturalOrder()).or(() -> one.map(known -> known.listing().lastChange()))
                    .or(() -> where.flatMap(KourierNow::since)).or(() -> where.flatMap(KourierNow::decidedAt)).orElse(Instant.MIN);
            next = began.isBefore(next) ? began : next;
        }
        return until;
    }

    /**
     * All that persons were asked for and that something waited for.
     *
     * @param board the kouriers and the dual reviews
     * @return one for each kourier and each person that was asked
     */
    static List<Work> of(Board board) {
        Instant now = board.overview().at();
        Map<String, Tracked> kouriers = board.overview().byId();
        Map<String, KourierNow> told = board.told();
        Map<String, Task> tasks = new HashMap<>();
        Map<String, Instant> notBefore = new HashMap<>();
        Map<String, Instant> until = new HashMap<>();
        Set<String> aside = new HashSet<>();                        // nobody waited for these
        for (ReviewNow review : board.reviews()) {
            DualReview of = review.review();
            List.of(of.first(), of.second(), of.adjudication()).forEach(part -> until.putAll(until(part, kouriers, told, now)));
            of.first().forEach(kourier -> tasks.put(kourier, Task.REVIEW));
            of.second().forEach(kourier -> tasks.put(kourier, Task.REVIEW));
            for (String kourier : of.adjudication()) {
                tasks.put(kourier, Task.ADJUDICATION);
                // Whoever was asked early waited for the two reviews, and nobody waited for them.
                notBefore.put(kourier, review.bothInAt().orElse(now));
            }
            if (review.state() == ReviewNow.State.OUTSIDE) {
                aside.addAll(of.kouriers());
            } else if (!review.points().isEmpty() && !review.differs()) {
                aside.addAll(of.adjudication());
            }
        }
        List<Work> all = new ArrayList<>();
        kouriers.forEach((id, kourier) -> {
            if (!aside.contains(id)) {
                Task task = tasks.getOrDefault(id, Task.DECISION);
                List<Known> waits = known(kourier, Optional.ofNullable(told.get(id)));
                add(all, task, id, waits.stream().filter(one -> one.waited().stage() == Stage.DECIDE).toList(), now,
                        notBefore.getOrDefault(id, Instant.MIN), until.getOrDefault(id, now), board.book().people());
                if (task == Task.DECISION) {
                    add(all, Task.CARRY, id, waits.stream().filter(one -> one.waited().stage() == Stage.CARRY).toList(), now, Instant.MIN, now,
                            board.book().people());
                }
            }
        });
        return List.copyOf(all);
    }

    /**
     * Adds the waits for persons of one kind on one kourier, put together for each person. A person may be asked at two
     * stations of theirs. A wait that was over before anything waited for it is no wait, and neither is one that began when
     * another kourier had taken its place.
     */
    private static void add(List<Work> all, Task task, String kourier, List<Known> waits, Instant now, Instant notBefore, Instant until,
                            People people) {
        Map<Optional<String>, List<Known>> byStation = new LinkedHashMap<>();
        for (Known one : waits) {
            if (until.equals(now) || one.waited().from().isBefore(until)) {
                Optional<String> station = people.one(one.stations()).map(first -> byStation.keySet().stream().flatMap(Optional::stream)
                        .filter(known -> people.person(known).equals(people.person(first))).findFirst().orElse(first));
                byStation.computeIfAbsent(station, key -> new ArrayList<>()).add(one);
            }
        }
        byStation.forEach((station, those) -> {
            Duration length = Duration.ZERO;
            boolean sure = true;
            List<Span> spans = new ArrayList<>();
            for (Known one : those) {
                Wait wait = one.waited();
                Instant from = wait.from().isAfter(notBefore) ? wait.from() : notBefore;
                Instant to = wait.to().orElse(now);
                Span span = new Span(from, to.isAfter(until) ? until : to);
                spans.add(span);
                length = length.plus(span.length());
                sure &= wait.start() == Wait.Start.KNOWN || from.equals(notBefore);
            }
            if (!notBefore.equals(Instant.MIN) && !length.isPositive()) {
                return;
            }
            Known last = those.getLast();
            // What was answered after another kourier had taken its place was broken off by that.
            boolean ended = last.waited().endedBy().isPresent() && !last.waited().to().orElse(now).isAfter(until);
            all.add(new Work(task, kourier, station, ended ? Optional.of(length) : Optional.empty(), last.lasts() && !until.isBefore(now),
                    sure, spans));
        });
    }

    /**
     * How long a task usually takes, by those that are over.
     *
     * @param over   how many are over
     * @param going  how many still last
     * @param middle the median of those that are over; empty when none is
     */
    record Usual(int over, int going, Optional<Duration> middle) {

        static Usual of(List<Work> all, Task task) {
            List<Duration> over = all.stream().filter(one -> one.task() == task && one.took().isPresent()).map(Work::length).sorted().toList();
            int going = (int) all.stream().filter(one -> one.task() == task && one.going()).count();
            int middle = over.size() / 2;
            return new Usual(over.size(), going, over.isEmpty() ? Optional.empty() : Optional.of(over.size() % 2 == 1 ? over.get(middle)
                    : over.get(middle - 1).plus(over.get(middle)).dividedBy(2)));
        }
    }
}
