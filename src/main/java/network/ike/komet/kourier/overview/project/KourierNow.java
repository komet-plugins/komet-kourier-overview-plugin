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

import network.ike.komet.kourier.overview.model.Choice;
import network.ike.komet.kourier.overview.model.Doer;
import network.ike.komet.kourier.overview.model.Hindrance;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.Place;
import network.ike.komet.kourier.overview.model.Stage;
import network.ike.komet.kourier.overview.model.Standing;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.model.Wait;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Where a kourier is that an activity or a dual review needs. It may be at a station that was not read, so
 * what was {@linkplain Seen seen} of it earlier counts too.
 *
 * @param kourier    its UUID
 * @param tracked    what the overview tells of it; empty when no station that was read has it
 * @param what       what it waits for, or what became of it
 * @param asked      every station where a person was asked so far, as far as was seen. An answer does not change it
 * @param stations   the stations where a person is waited for; where the state is not known, those where a person
 *                   was waited for when they were last read
 * @param answeredAt the station where a person answered last; empty while none did
 * @param answers    every station where a person gave an answer so far. Whoever asked the services again gave none
 * @param since      since when that is so
 * @param decidedAt  when it was decided; empty while it was not, and when it ended without a result
 * @param finishedAt when the decision was carried out; empty while it was not
 * @param over       whether its person has answered, with a result or without
 * @param unread     the stations that were not read
 * @param readAt     when those of {@code stations} were last read, where the state is not known
 */
public record KourierNow(String kourier, Optional<Tracked> tracked, What what, Set<String> asked, Set<String> stations,
                         Optional<String> answeredAt, Set<String> answers, Optional<Instant> since, Optional<Instant> decidedAt,
                         Optional<Instant> finishedAt, boolean over, List<String> unread, Optional<Instant> readAt) {

    /** What the lines of a kourier's way say where a person gave an answer. */
    private static final Set<String> ANSWERS = Set.of("accepted", "chose", "dismissed");

    /** What a kourier waits for, or what became of it. */
    public enum What {
        /** A person has to decide. */
        ASKED,
        /** It is decided, and a person has to carry that out. */
        CARRY,
        /** The services have to go on. */
        SERVICES,
        /** Nothing can happen as things are. */
        STUCK,
        /** It is decided, and that was carried out. */
        FINISHED,
        /** It was dismissed, deferred or delegated, so nothing comes of it here. */
        NO_RESULT,
        /** A station was not read, and what it has may say more. */
        NOT_READ,
        /** Every station was read, and none has it. */
        NOT_FOUND
    }

    /** Copies the lists and refuses one with a part missing. */
    public KourierNow {
        Objects.requireNonNull(kourier, "kourier");
        Objects.requireNonNull(tracked, "tracked");
        Objects.requireNonNull(what, "what");
        asked = Set.copyOf(asked);
        stations = Set.copyOf(stations);
        Objects.requireNonNull(answeredAt, "answeredAt");
        answers = Set.copyOf(answers);
        Objects.requireNonNull(since, "since");
        Objects.requireNonNull(decidedAt, "decidedAt");
        Objects.requireNonNull(finishedAt, "finishedAt");
        unread = List.copyOf(unread);
        Objects.requireNonNull(readAt, "readAt");
    }

    /**
     * Works out where a kourier is.
     *
     * @param kourier  its UUID
     * @param overview what the stations tell
     * @param before   what was seen of it earlier
     * @return where it is
     */
    static KourierNow of(String kourier, Overview overview, Seen.OfKourier before) {
        List<String> unread = overview.stations().stream().filter(station -> !station.listed()).map(KourierNow::name).toList();
        Optional<Tracked> tracked = overview.kouriers().stream().filter(one -> one.listing().kourier().equals(kourier)).findFirst();
        // The copy to go by can be at a station whose software does not tell who answered, where another one does.
        Optional<String> answered = tracked.flatMap(KourierNow::answered).or(() -> lines(kourier, overview)
                .filter(act -> act.by().filter(Doer::person).isPresent()).max(Comparator.comparing(Passage.Act::at))
                .map(act -> act.by().orElseThrow().station())).or(before::answeredAt);
        Optional<Instant> decided = tracked.flatMap(KourierNow::decided).or(before::decidedAt);
        Optional<Instant> finished = tracked.filter(one -> one.place() == Place.FINISHED && one.listing().standing() == Standing.SETTLED)
                .map(one -> one.listing().lastChange()).or(before::finishedAt);
        What what = tracked.map(one -> what(one, unread)).orElse(unread.isEmpty() && !overview.stations().isEmpty() ? What.NOT_FOUND
                : What.NOT_READ);
        if (before.over() && !unread.isEmpty() && tracked.filter(one -> one.listing().standing().over()).isEmpty()) {
            what = What.NOT_READ;                                   // a copy that has not heard of the answer may still ask
        }
        if (finished.isPresent() && what != What.NO_RESULT) {
            what = What.FINISHED;
        }
        boolean over = decided.isPresent() || what == What.NO_RESULT || before.over();
        Set<String> answers = new HashSet<>(before.answers());
        // An older card kept neither this nor who was asked. Who asked again is where it was "answered" too, and did not answer.
        before.answeredAt().filter(one -> before.over() && before.asked().isEmpty()).ifPresent(answers::add);
        lines(kourier, overview).filter(act -> ANSWERS.contains(act.act())).flatMap(act -> act.by().stream()).filter(Doer::person)
                .map(Doer::station).filter(name -> !name.isEmpty()).forEach(answers::add);
        Set<String> ever = new HashSet<>(before.asked());
        ever.addAll(before.askedAt());                              // all that an older card kept of it
        // Each station keeps the question to its own person to itself.
        lines(kourier, overview).filter(act -> act.act().equals("asked-person")).flatMap(act -> act.by().stream()).map(Doer::station)
                .forEach(ever::add);
        answered.ifPresent(ever::add);
        if (what == What.NOT_READ) {
            Set<String> asked = new HashSet<>(before.askedAt());
            asked.retainAll(unread);
            return new KourierNow(kourier, tracked, what, ever, asked, answered, answers, asked.isEmpty() ? Optional.empty() : before.askedSince(),
                    decided, finished, over, unread, asked.isEmpty() ? Optional.empty() : before.readAt());
        }
        Set<String> stations = new HashSet<>();
        if (what == What.ASKED || what == What.CARRY) {
            tracked.orElseThrow().persons().stream().map(Doer::station).forEach(stations::add);
        }
        if (what == What.ASKED && !over) {
            stations.addAll(stillAsked(tracked.get(), before, unread));
            ever.addAll(stations);
        }
        return new KourierNow(kourier, tracked, what, ever, stations, answered, answers, tracked.flatMap(Tracked::now).map(Wait::from), decided,
                finished, over, unread, Optional.empty());
    }

    /** All that any station tells was done to a kourier. */
    private static Stream<Passage.Act> lines(String kourier, Overview overview) {
        return overview.stations().stream().flatMap(station -> Optional.ofNullable(station.passages().get(kourier)).stream())
                .flatMap(way -> way.trail().stream());
    }

    /** The stations that are away and asked a person when they were last read, but for those whose person answered since. */
    private static Set<String> stillAsked(Tracked one, Seen.OfKourier before, List<String> unread) {
        Set<String> asked = new HashSet<>(before.askedAt());
        asked.retainAll(unread);
        one.passage().stream().flatMap(way -> way.trail().stream())
                .filter(act -> before.askedSince().filter(since -> act.at().isBefore(since)).isEmpty())
                .flatMap(act -> act.by().stream()).filter(Doer::person).map(Doer::station).forEach(asked::remove);
        return asked;
    }

    private static String name(StationReading station) {
        return station.station().station();
    }

    private static What what(Tracked one, List<String> unread) {
        return switch (one.place()) {
            case STUCK -> What.STUCK;
            case PERSON -> What.ASKED;
            // The question to a person is at that person's station only.
            case SERVICES -> unread.isEmpty() ? What.SERVICES : What.NOT_READ;
            // So is the word that a decision was carried out.
            case CARRY -> answered(one).filter(unread::contains).isPresent() ? What.NOT_READ : What.CARRY;
            case NOT_FOLLOWED -> What.NO_RESULT;
            // Without its way one that was settled does not tell what came of it. One that was dismissed must not differ
            // from it, or that would tell what a reviewer answered.
            case FINISHED -> one.passage().isEmpty() ? What.NOT_READ
                    : one.listing().standing() == Standing.SETTLED ? What.FINISHED : What.NO_RESULT;
            case UNREAD, HIDDEN -> What.NOT_READ;
        };
    }

    /** When a kourier was decided; empty for one that was not, and for one of which nothing comes. */
    private static Optional<Instant> decided(Tracked one) {
        if (one.listing().standing() != Standing.SETTLED || one.place() == Place.NOT_FOLLOWED || one.place() == Place.UNREAD) {
            return Optional.empty();
        }
        return one.passage().flatMap(way -> way.trail().stream().filter(act -> act.listed().equals("decided")).map(Passage.Act::at)
                .findFirst().or(() -> way.step(Passage.DECIDE).flatMap(Passage.Step::at))).or(() -> Optional.of(one.listing().lastChange()));
    }

    /** The station where a person answered last. */
    private static Optional<String> answered(Tracked one) {
        // A station whose software is too old to say who answered gives no name.
        return one.choices().stream().reduce((before, last) -> last).map(choice -> choice.by().station()).filter(name -> !name.isEmpty());
    }

    /**
     * The stations where this kourier's person is: where one is asked, or else where it was answered. Where a person
     * asked the services again, another one may be asked now.
     *
     * @return the names of the stations; none when that is not known
     */
    public Set<String> whose() {
        return !over && (what == What.ASKED || what == What.NOT_READ && !stations.isEmpty()) ? stations : answeredAt.map(Set::of).orElse(stations);
    }

    /**
     * Whether any person was given it, as far as its way tells.
     *
     * @return true when somebody was asked at some time
     */
    public boolean given() {
        return !whose().isEmpty() || !asked.isEmpty() || tracked.filter(one -> one.waits().stream().anyMatch(wait -> wait.stage() == Stage.DECIDE)
                || one.passage().stream().flatMap(way -> way.trail().stream()).anyMatch(act -> act.act().equals("asked-person"))).isPresent();
    }

    /**
     * The stations that were not read and may tell more of it: the one where its person is, when that is known.
     *
     * @return their names; none when all were read
     */
    public Set<String> missing() {
        return !stations.isEmpty() && what == What.NOT_READ ? stations : answeredAt.filter(unread::contains).map(Set::of)
                .orElseGet(() -> Set.copyOf(unread));
    }

    /**
     * What it is stuck by.
     *
     * @return that; empty when it is not stuck
     */
    public Optional<Hindrance.Kind> stuck() {
        return what != What.STUCK ? Optional.empty() : tracked.stream().flatMap(one -> one.hindrances().stream()).map(Hindrance::kind)
                .filter(Hindrance.Kind::stuck).findFirst();
    }

    /**
     * Whether it is stuck for good. Nobody at any station can lift its limit, so another kourier is needed.
     *
     * @return true when nobody can take it on
     */
    public boolean spent() {
        return stuck().filter(kind -> kind == Hindrance.Kind.LIMIT_REACHED || kind == Hindrance.Kind.TAKES_NO_WORD).isPresent();
    }

    /** When it was known that nothing comes of it: when its person gave no result, or when it stopped; empty where nothing tells. */
    Optional<Instant> gaveUpAt() {
        return spent() ? since : what != What.NO_RESULT ? Optional.empty() : tracked.map(one -> one.waits().stream()
                .filter(wait -> wait.stage() == Stage.DECIDE).flatMap(wait -> wait.to().stream()).reduce((before, last) -> last)
                .orElse(one.listing().lastChange()));
    }

    /** When nothing more was to come of it for whoever waits for an answer: when it was decided, or came to nothing. */
    Optional<Instant> endedAt() {
        return decidedAt.or(this::gaveUpAt);
    }

    /**
     * Whether it was decided and no station that was read tells what.
     *
     * @return true when its answer is there and cannot be read now
     */
    public boolean untold() {
        return decidedAt.isPresent() && decision().isEmpty();
    }

    /** The same kourier with nothing in it of what a person answered, nor whether that has to be carried out or was. */
    KourierNow withoutAnswer() {
        return withoutAnswer(Set.of());
    }

    /**
     * The same for somebody who may have answered it. Then it is told as answered by them, also where another person
     * answered it after them.
     *
     * @param mine their stations
     */
    KourierNow withoutAnswer(Set<String> mine) {
        Optional<String> by = answeredAt.filter(mine::contains).or(() -> answers.stream().filter(mine::contains).sorted().findFirst())
                .or(() -> answeredAt);
        if (over) {
            return new KourierNow(kourier, tracked.map(Tracked::withoutAnswer), What.CARRY, asked, Set.of(), by, Set.of(), Optional.empty(),
                    Optional.empty(), Optional.empty(), true, unread, Optional.empty());
        }
        return new KourierNow(kourier, tracked.map(Tracked::withoutAnswer), what, asked, stations, by, Set.of(), since, decidedAt,
                finishedAt, over, unread, readAt);
    }

    /** Whether the person decided on what the services had recommended. */
    boolean asRecommended() {
        return tracked.flatMap(one -> one.choices().stream().reduce((before, last) -> last))
                .filter(last -> last.answer() == Choice.Answer.ACCEPTED || last.recommended().containsAll(last.picked()) && !last.picked().isEmpty())
                .isPresent();
    }

    /**
     * What was decided.
     *
     * @return the decision; empty when there is none, and when no station that was read tells
     */
    public String decision() {
        return decidedAt.isEmpty() ? "" : tracked.map(one -> one.listing().decision()).orElse("");
    }

    /** What is seen of it now, to be kept for when a station is away. */
    Seen.OfKourier seen(Seen.OfKourier before, Instant readAt) {
        boolean asked = what == What.ASKED;
        boolean kept = what == What.NOT_READ && !stations.isEmpty();
        return new Seen.OfKourier(decidedAt, finishedAt, asked || kept ? stations : Set.of(),
                asked ? since : kept ? before.askedSince() : Optional.empty(),
                // Where one of them is away, that is when that one was read.
                asked ? stations.stream().anyMatch(unread::contains) ? before.readAt().or(() -> Optional.of(readAt)) : Optional.of(readAt)
                        : kept ? before.readAt() : Optional.empty(), answeredAt, answers, this.asked, over);
    }
}
