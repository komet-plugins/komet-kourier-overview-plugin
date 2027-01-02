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

import network.ike.kourier.plugin.StationAddress;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One kourier as the overview tells of it: every station's copy taken together.
 *
 * @param listing    the kourier as the station lists it whose copy is gone by
 * @param copies     each station that holds it, with what it lists, this machine's first
 * @param telling    the copies whose way tells where it is, the one that is gone by first
 * @param passage    its way through its process; empty when that was not read
 * @param waits      its waits that are over or were broken off
 * @param now        what it waits for now; empty when nothing is left to do, when nobody can take it on
 *                   from where it is, or when that was not read
 * @param choices    what a person answered on it
 * @param hindrances what keeps it from going on, or soon will
 * @param quiet      whether it is one of two reviews of which no answer may be told yet, whether there is one or not
 * @param hidden     whether a person has answered on it and what the answer is may not be told yet; the other
 *                   parts then have nothing of it
 */
public record Tracked(Listing listing, List<Copy> copies, List<Copy> telling, Optional<Passage> passage,
                      List<Wait> waits, Optional<Wait> now, List<Choice> choices, List<Hindrance> hindrances,
                      boolean quiet, boolean hidden) {

    /**
     * How long the services may write nothing before the kourier counts as stuck. They answer within
     * minutes when they run.
     */
    public static final Duration SILENT = Duration.ofHours(1);

    /** How long stations may hold different versions of a kourier before that is a warning. */
    public static final Duration LAG = Duration.ofMinutes(10);

    /** How few entries may be left before that is a warning. */
    public static final int NEAR = 3;

    /**
     * One station's copy.
     *
     * @param station the station
     * @param listing what it lists
     */
    public record Copy(StationAddress station, Listing listing) {
    }

    /** Copies the lists and refuses a kourier with a part missing. */
    public Tracked {
        Objects.requireNonNull(listing, "listing");
        copies = List.copyOf(copies);
        telling = List.copyOf(telling);
        Objects.requireNonNull(passage, "passage");
        waits = List.copyOf(waits);
        Objects.requireNonNull(now, "now");
        choices = List.copyOf(choices);
        hindrances = List.copyOf(hindrances);
    }

    /**
     * Takes one kourier's copies together.
     *
     * @param copies   the copies, this machine's first; at least one
     * @param readings what the stations gave, for their status and the kourier's way
     * @param at       the time of the overview
     * @param read     when the station was read whose reading is the oldest
     * @return the kourier
     */
    static Tracked of(List<Copy> copies, List<StationReading> readings, Instant at, Instant read) {
        List<Copy> telling = telling(copies, readings);
        Listing listing = telling.getFirst().listing();
        Optional<Passage> passage = telling.stream().flatMap(copy -> way(copy, readings).stream()).findFirst();
        List<Passage.Act> trail = passage.map(Passage::trail).orElse(List.of());
        // The way is read after the list, and a person may have acted in between.
        Instant changed = !trail.isEmpty() && trail.getLast().at().isAfter(listing.lastChange())
                ? trail.getLast().at() : listing.lastChange();
        List<Wait> all = Wait.of(trail);
        List<Wait> over = new ArrayList<>(all.stream().filter(wait -> wait.to().isPresent()).toList());
        brokenOff(trail, all).ifPresent(over::add);
        Instant written = telling.stream().map(copy -> copy.listing().lastChange()).min(Comparator.naturalOrder()).orElseThrow();
        Duration quiet = Duration.between(changed, read);
        Optional<Wait> now = now(telling, written, changed, passage, all, quiet)
                .map(wait -> stopped(listing, wait, copies, readings, quiet) ? waiting(Stage.STOPPED, wait.from()) : wait);
        List<Hindrance> hindrances = hindrances(listing, copies, now, changed, readings, at, read);
        return new Tracked(listing, copies, telling, passage, over, now,
                passage.map(Choice::of).orElse(List.of()), hindrances, false, false);
    }

    /**
     * The same kourier with nothing in it of what a person answered. That somebody answered stays, with who
     * and when. A kourier no person has answered on stays as it is, as far as that is known: where its way was not
     * read, or its station does not tell what was done to it, it may have been answered. So each is marked, and such a
     * one is told without the number of its entries.
     *
     * <p>An accepted recommendation tells the answer as well as its name does, and so does a kourier that is
     * not followed any further, or that ended with nothing decided. So all that came after the first
     * answer is left out, and the kourier is in a place of its own. A choice from the list has to be recorded and
     * an accepted recommendation has not, so that wait is not told either.
     *
     * @return the kourier without the answer
     */
    public Tracked withoutAnswer() {
        boolean over = listing.standing().over();
        List<Passage.Act> read = passage.map(Passage::trail).orElse(List.of());
        if (!over && read.isEmpty()) {
            // A yes settles a kourier. So on one that is not decided the entries of an answer tell that it was none.
            return new Tracked(withoutDecision(listing, listing.lastChange()), withoutEntries(copies), withoutEntries(telling),
                    passage.map(one -> one.withoutAnswer(false, false)), waits, now, List.of(),
                    hindrances.stream().filter(hindrance -> hindrance.kind().stuck()).toList(), true, false);
        }
        if (!over && read.stream().noneMatch(Tracked::byPerson)) {
            return new Tracked(listing, copies, telling, passage, waits, now, choices, hindrances, true, false);
        }
        // The other warnings of one that is not decided yet have the number of its entries.
        List<Hindrance> told = hindrances.stream()
                .filter(hindrance -> over ? hindrance.kind() == Hindrance.Kind.COPIES_DIFFER : hindrance.kind().stuck()).toList();
        boolean services = !over && now.filter(wait -> wait.stage() == Stage.RECORD || wait.stage() == Stage.RECOMMEND).isPresent();
        Optional<Passage> way = passage.map(one -> one.withoutAnswer(over, services));
        // When something was written last would tell whether the person marked it done.
        Instant last = way.map(Passage::trail).filter(trail -> !trail.isEmpty()).map(trail -> trail.getLast().at()).orElse(listing.lastChange());
        return new Tracked(withoutDecision(listing, last), withoutDecision(copies, last), withoutDecision(telling, last), way,
                waits.stream().filter(wait -> wait.stage() != Stage.CARRY && wait.stage() != Stage.RECORD).toList(),
                over ? Optional.empty() : now.map(wait -> services ? waiting(Stage.RECOMMEND, answered().orElse(wait.from())) : wait),
                List.of(), told, true, true);
    }

    /**
     * Whether it is one of two reviews of which no answer may be told, and it is not known what was done to it. Nothing of
     * it may be shown then that would tell whether there is an answer.
     *
     * @return true when its way was not read, and when its station does not tell
     */
    public boolean untraced() {
        return quiet && passage.map(Passage::trail).orElse(List.of()).isEmpty();
    }

    /** When a person answered last. */
    private Optional<Instant> answered() {
        return waits.stream().filter(wait -> wait.stage() == Stage.DECIDE).flatMap(wait -> wait.to().stream()).reduce((before, last) -> last);
    }

    private static boolean byPerson(Passage.Act act) {
        return act.by().map(Doer::person).orElse(false);
    }

    private static List<Copy> withoutEntries(List<Copy> copies) {
        return copies.stream().map(copy -> new Copy(copy.station(), withoutDecision(copy.listing(), copy.listing().lastChange()))).toList();
    }

    private static List<Copy> withoutDecision(List<Copy> copies, Instant last) {
        return copies.stream().map(copy -> new Copy(copy.station(), withoutDecision(copy.listing(), last))).toList();
    }

    private static Listing withoutDecision(Listing one, Instant last) {
        // A choice from the list takes more entries than a yes, so their number would tell the answer.
        return new Listing(one.kourier(), one.subject(), one.sender(), one.standing() == Standing.CLOSED_UNSETTLED ? Standing.SETTLED
                : one.standing(), "", 0, one.limit(), 0, last);
    }

    /**
     * The copies whose way tells where the kourier is, the one to go by first.
     *
     * <p>As long as it is not decided, those are the fullest. That a person marked a decided kourier done
     * is written at the person's own station only, and that copy need not be the fullest: each further
     * station with a kernel may add a question to a person of its own, which it keeps to itself. A station
     * that never received the decision may have more entries too. So once any copy is decided, one that is
     * tells: the one that is marked done, or else the one where the person answered last. No other copy
     * may stand in for that one: there would seem to be something left to do.
     */
    private static List<Copy> telling(List<Copy> copies, List<StationReading> readings) {
        // Among copies that are as full, the one written last, and then this machine's.
        List<Copy> fullest = copies.stream().sorted(Comparator.comparingInt((Copy copy) -> copy.listing().entries())
                .thenComparing(copy -> copy.listing().lastChange()).reversed()).toList();
        List<Copy> decided = fullest.stream().filter(copy -> copy.listing().standing().over()).toList();
        if (!decided.isEmpty()) {
            Optional<String> answered = answeredAt(copies, readings);
            Optional<Copy> one = decided.stream().filter(copy -> trail(copy, readings).stream()
                            .anyMatch(act -> act.act().equals("marked-done"))).findFirst()
                    .or(() -> decided.stream().filter(copy -> answered.filter(copy.station().station()::equals).isPresent())
                            .findFirst());
            if (one.isPresent()) {
                return List.of(one.get());
            }
        }
        List<Copy> able = decided.isEmpty() ? fullest : decided;
        int most = able.getFirst().listing().entries();
        return able.stream().filter(copy -> copy.listing().entries() == most).toList();
    }

    /** The name of the station where a person answered last, as far as any copy's way tells. */
    private static Optional<String> answeredAt(List<Copy> copies, List<StationReading> readings) {
        return copies.stream().flatMap(copy -> trail(copy, readings).stream())
                .filter(act -> act.by().filter(Doer::person).isPresent())
                .max(Comparator.comparing(Passage.Act::at)).map(act -> act.by().orElseThrow().station());
    }

    /**
     * Whether nobody can take the kourier on from where it is, so that nobody is late. Nobody can write another
     * entry at the limit. A decided kourier can be marked done at each station where a person answers, and one of
     * them may have entries left. Where a person asked again after the decision, at a station that had not heard of
     * it, no station takes that word any more, whatever the limit is. A decision takes some time to reach that
     * station, and as long as it asks a person, an answer there takes the kourier on.
     */
    private static boolean stopped(Listing listing, Wait wait, List<Copy> copies, List<StationReading> readings, Duration quiet) {
        if (!listing.standing().over()) {
            return used(listing);
        }
        return copies.stream().noneMatch(copy -> mayBeMarked(copy, readings)) && answersRead(copies, readings)
                && (used(listing) || wait.stage() == Stage.CARRY && quiet.compareTo(LAG) > 0
                        && copies.stream().noneMatch(copy -> copy.listing().standing() == Standing.WAITING_FOR_CURATOR));
    }

    /** Whether a station may still take the word that a kourier's decision was carried out. */
    private static boolean mayBeMarked(Copy copy, List<StationReading> readings) {
        return copy.listing().standing().over() && !used(copy.listing())
                && way(copy, readings).flatMap(Passage::takesDone).orElse(true);
    }

    /**
     * Whether every station was read, or at least each where a person answered as far as any copy's way tells.
     * Those are the stations where the decision can be marked done.
     */
    private static boolean answersRead(List<Copy> copies, List<StationReading> readings) {
        if (allRead(readings)) {
            return true;
        }
        Set<String> read = readings.stream().filter(reading -> !reading.failed() && !reading.awaited())
                .map(reading -> reading.station().station()).collect(Collectors.toSet());
        Set<String> answered = copies.stream().flatMap(copy -> trail(copy, readings).stream()).flatMap(act -> act.by().stream())
                .filter(Doer::person).map(Doer::station).collect(Collectors.toSet());
        return !answered.isEmpty() && read.containsAll(answered);
    }

    /** Whether every station was read. One that was not may hold any kourier, and know more of it. */
    private static boolean allRead(List<StationReading> readings) {
        return readings.stream().noneMatch(reading -> reading.failed() || reading.awaited());
    }

    /** What the station of a copy told of the kourier's way. */
    private static Optional<Passage> way(Copy copy, List<StationReading> readings) {
        return readings.stream().filter(reading -> reading.station().equals(copy.station()))
                .map(reading -> reading.passages().get(copy.listing().kourier())).filter(Objects::nonNull).findFirst();
    }

    private static List<Passage.Act> trail(Copy copy, List<StationReading> readings) {
        return way(copy, readings).map(Passage::trail).orElse(List.of());
    }

    /** Whether the kourier used up its limit of entries. */
    private static boolean used(Listing listing) {
        return listing.left().isPresent() && listing.left().getAsLong() == 0;
    }

    /**
     * The person's wait that the services broke off by writing something more. A station takes such a
     * kourier off the person's list until the kernel puts it there again, and its trail has no line for
     * that: it is seen from a line that follows the one that put it there. The question of another
     * station's kernel is no such line.
     */
    private static Optional<Wait> brokenOff(List<Passage.Act> trail, List<Wait> all) {
        if (all.isEmpty() || all.getLast().to().isPresent() || all.getLast().stage() != Stage.DECIDE) {
            return Optional.empty();
        }
        int more = trail.size();
        while (!trail.get(more - 1).act().equals("moved")) {
            more--;
        }
        while (more < trail.size() && trail.get(more).act().equals("asked-person")) {
            more++;
        }
        Wait last = all.getLast();
        return more == trail.size() ? Optional.empty() : Optional.of(new Wait(last.stage(), last.from(),
                Optional.of(trail.get(more).at()), Optional.empty(), last.start()));
    }

    /**
     * What the kourier waits for now, from its trail, or from its state where there is no trail.
     *
     * @param telling the copies whose way tells where it is
     * @param written when the first station wrote the kourier as it is now
     * @param changed when anything was written last, as far as the list and the way tell
     * @param quiet   how long nothing was written after that, as far as that is known
     */
    private static Optional<Wait> now(List<Copy> telling, Instant written, Instant changed, Optional<Passage> passage,
                                      List<Wait> all, Duration quiet) {
        Listing listing = telling.getFirst().listing();
        if (listing.standing() == Standing.SET_ASIDE) {
            return Optional.of(waiting(Stage.STOPPED, listing.lastChange()));
        }
        if (passage.filter(Passage::notFollowed).isPresent()) {
            return Optional.empty();
        }
        if (!all.isEmpty()) {
            Wait last = all.getLast();
            if (last.to().isPresent()) {
                return Optional.empty();
            }
            List<Passage.Act> trail = passage.orElseThrow().trail();
            if (brokenOff(trail, all).isPresent()) {
                return Optional.of(waiting(Stage.RECOMMEND, changed));
            }
            // A station puts what a person picked at another station to the person again, with no line for it in
            // the trail. Where the station of the pick has as many entries, it settles on the pick within seconds
            // and nobody has to answer, unless it was stopped just then.
            if (last.stage().whom() == Stage.For.SERVICES && telling.stream().anyMatch(copy -> asks(copy, trail))
                    && (telling.stream().noneMatch(copy -> settles(copy, trail)) || quiet.compareTo(LAG) > 0)) {
                return Optional.of(waiting(Stage.DECIDE, changed));
            }
            // A kourier's first line has the time its message was received, which may be long before the
            // station read it. For the services the wait is counted from the last thing that was written.
            if (last.stage().whom() == Stage.For.SERVICES) {
                return Optional.of(waiting(last.stage(), changed));
            }
            // The kernel's line has the time of the entry before it. The station that asks may have been off
            // since then, and the person was not. When nothing was written after the question, the question
            // is what the station wrote last, and that has a clock's time.
            boolean asked = last.stage() == Stage.DECIDE && last.start() == Wait.Start.OR_LATER
                    && listing.standing() == Standing.WAITING_FOR_CURATOR && trail.getLast().at().equals(last.from());
            return Optional.of(asked && written.isAfter(last.from()) ? waiting(last.stage(), written) : last);
        }
        return switch (listing.standing()) {
            case WAITING_FOR_CURATOR -> Optional.of(waiting(Stage.DECIDE, listing.lastChange()));
            case IN_DIALOG, OTHER -> Optional.of(waiting(Stage.RECOMMEND, listing.lastChange()));
            case SETTLED -> passage.flatMap(Passage::here).filter(step -> step.id().equals(Passage.CARRY))
                    .map(step -> waiting(Stage.CARRY, passage.get().step(Passage.DECIDE).flatMap(Passage.Step::at)
                            .orElse(listing.lastChange())));
            case CLOSED_UNSETTLED, SET_ASIDE -> Optional.empty();
        };
    }

    /**
     * Whether a station puts a kourier to its person, though the trail says that the services have to go on. The
     * list has its times in whole seconds, and the trail has not.
     */
    private static boolean asks(Copy copy, List<Passage.Act> trail) {
        return copy.listing().standing() == Standing.WAITING_FOR_CURATOR && !settles(copy, trail)
                && !byPerson(trail.getLast())
                && !trail.getLast().at().truncatedTo(ChronoUnit.SECONDS).isAfter(copy.listing().lastChange());
    }

    /**
     * Whether a station settles on what its own person picked, and so asks nobody. It does while that pick is the
     * last thing its person or its curator wrote.
     */
    private static boolean settles(Copy copy, List<Passage.Act> trail) {
        return copy.listing().standing() == Standing.WAITING_FOR_CURATOR && trail.stream()
                .filter(act -> act.by().filter(by -> by.station().equals(copy.station().station())
                        && (by.person() || act.act().equals("accepted-own-choice"))).isPresent())
                .reduce((one, later) -> later).filter(act -> act.act().equals("chose")).isPresent();
    }

    private static Wait waiting(Stage stage, Instant from) {
        return new Wait(stage, from, Optional.empty(), Optional.empty(), Wait.Start.KNOWN);
    }

    private static List<Hindrance> hindrances(Listing listing, List<Copy> copies, Optional<Wait> now, Instant changed,
                                              List<StationReading> readings, Instant at, Instant read) {
        List<Hindrance> found = new ArrayList<>();
        OptionalLong left = listing.left();
        if (!listing.standing().over()) {
            if (listing.standing() == Standing.SET_ASIDE || used(listing)) {
                found.add(new Hindrance(Hindrance.Kind.LIMIT_REACHED, listing.limit() > 0
                        ? "It used up its limit of " + count(listing.limit(), "entry", "entries")
                                + ", so no station adds another."
                        : "It used up its limit of entries, so no station adds another."));
            } else if (now.isPresent() && now.get().stage().whom() == Stage.For.SERVICES) {
                services(copies, now.get().stage(), changed, readings, read).ifPresent(found::add);
            }
            if (listing.standing() != Standing.SET_ASIDE && left.isPresent() && left.getAsLong() > 0
                    && left.getAsLong() <= NEAR) {
                found.add(new Hindrance(Hindrance.Kind.NEAR_LIMIT, "It may take only "
                        + count(left.getAsLong(), "more entry", "more entries") + " of its " + listing.limit() + "."));
            }
        }
        if (listing.standing().over() && now.filter(wait -> wait.stage() == Stage.STOPPED).isPresent()) {
            found.add(used(listing) ? new Hindrance(Hindrance.Kind.LIMIT_REACHED, "It used up its limit of "
                    + count(listing.limit(), "entry", "entries") + ", so it cannot be marked done.")
                    : new Hindrance(Hindrance.Kind.TAKES_NO_WORD, "A person answered it again after it was decided, so no"
                            + " station takes the word that the decision was carried out."));
        }
        if (differ(listing, copies) && Duration.between(listing.lastChange(), at).compareTo(LAG) > 0) {
            List<String> behind = copies.stream().filter(copy -> !copy.listing().standing().over())
                    .map(copy -> copy.station().station()).toList();
            found.add(new Hindrance(Hindrance.Kind.COPIES_DIFFER, listing.standing().over()
                    ? String.join(", ", behind) + (behind.size() == 1 ? " has" : " have") + " not received the decision."
                    : copies.stream().map(copy -> copy.station().station() + " has "
                            + count(copy.listing().written(), "entry", "entries"))
                    .collect(Collectors.joining(", ", "", "."))));
        }
        return found;
    }

    /**
     * Whether stations hold different versions of a kourier that should be the same. The question to a
     * person goes to the person's own station only, and that station alone keeps the person's word that
     * a decision was carried out, so copies that differ only by those are as they should be. A decision is
     * sent to every station once, and one that was away then may never have received it.
     */
    private static boolean differ(Listing told, List<Copy> copies) {
        if (told.standing().over()) {
            return copies.stream().anyMatch(copy -> !copy.listing().standing().over());
        }
        if (copies.stream().map(copy -> copy.listing().entries()).distinct().count() < 2) {
            return false;
        }
        return told.standing() == Standing.IN_DIALOG || told.standing() == Standing.OTHER;
    }

    /** What keeps the services from going on, as far as was known at the time the stations were read. */
    private static Optional<Hindrance> services(List<Copy> copies, Stage stage, Instant changed,
                                                List<StationReading> readings, Instant read) {
        // A station that was not read may hold the kourier and run, may have the service, and may have put
        // the kourier to the person: that question stays at the station that asks.
        if (!allRead(readings)) {
            return Optional.empty();
        }
        List<StationReading> holders = readings.stream().filter(reading -> copies.stream()
                .anyMatch(copy -> copy.station().equals(reading.station()))).toList();
        String names = holders.stream().map(reading -> reading.station().station()).collect(Collectors.joining(", "));
        if (holders.stream().allMatch(reading -> reading.status().isPresent() && !reading.status().get().running())) {
            return Optional.of(new Hindrance(Hindrance.Kind.STATION_STOPPED,
                    "The services have to go on, and " + names + (holders.size() == 1 ? " is" : " are")
                            + " not running."));
        }
        if (stage == Stage.RECOMMEND) {
            Set<String> roles = new HashSet<>();
            readings.forEach(reading -> reading.status().ifPresent(status -> roles.addAll(status.roles())));
            if (!roles.contains(StationStatus.SCORING)) {
                return Optional.of(new Hindrance(Hindrance.Kind.NO_SERVICE,
                        "No station that was read has a scoring service, so nothing recommends what to do."));
            }
        }
        Duration silent = Duration.between(changed, read);
        if (silent.compareTo(SILENT) > 0) {
            return Optional.of(new Hindrance(Hindrance.Kind.NOTHING_WRITTEN,
                    "The services have to go on, and have written nothing for " + Lengths.of(silent) + "."));
        }
        return Optional.empty();
    }

    private static String count(long number, String one, String more) {
        return number + " " + (number == 1 ? one : more);
    }

    /**
     * Where the kourier is.
     *
     * @return the one place it is counted in
     */
    public Place place() {
        if (hidden && listing.standing().over()) {
            return Place.HIDDEN;
        }
        if (hindrances.stream().anyMatch(hindrance -> hindrance.kind().stuck())) {
            return Place.STUCK;
        }
        if (now.isPresent()) {
            return switch (now.get().stage()) {
                case DECIDE -> Place.PERSON;
                case RECOMMEND, RECORD -> Place.SERVICES;
                case CARRY -> Place.CARRY;
                case STOPPED -> Place.STUCK;
            };
        }
        if (passage.filter(Passage::notFollowed).isPresent()) {
            return Place.NOT_FOLLOWED;
        }
        return passage.isPresent() || listing.standing() == Standing.CLOSED_UNSETTLED ? Place.FINISHED : Place.UNREAD;
    }

    /**
     * The persons it waits for now. A question to a person is at the stations that list it for one, and a
     * decision is carried out by the person at the station whose copy is gone by.
     *
     * @return the persons, this machine's first; none when it waits for no person
     */
    public List<Doer> persons() {
        if (place() != Place.PERSON && place() != Place.CARRY) {
            return List.of();
        }
        List<Copy> asking = place() == Place.CARRY ? telling.subList(0, 1) : copies.stream()
                .filter(copy -> copy.listing().standing() == Standing.WAITING_FOR_CURATOR).toList();
        return (asking.isEmpty() ? telling.subList(0, 1) : asking).stream()
                .map(copy -> new Doer(copy.station().station(), StationStatus.CURATOR, true)).distinct().toList();
    }

    /**
     * How long the kourier has waited for what it waits for now.
     *
     * @param at the time it is
     * @return the time, or empty when it waits for nothing
     */
    public Optional<Duration> waited(Instant at) {
        return now.map(wait -> wait.length(at));
    }

    /**
     * The wait from when the message was received until the services first answered. Part of it may be
     * time in which no station had read the message, so it is told by itself.
     *
     * @return the wait, or empty while it lasts and where it is not known
     */
    public Optional<Wait> untilFirstAnswer() {
        return waits.stream().filter(wait -> wait.start() == Wait.Start.RECEIVED).findFirst();
    }

    /**
     * How long the kourier has waited altogether for a person, or for the services.
     *
     * @param whom a person or the services; for the services {@link #untilFirstAnswer} is left out
     * @param at   the time it is
     * @return the time, with that of the wait that still lasts
     */
    public Duration altogether(Stage.For whom, Instant at) {
        Duration sum = Duration.ZERO;
        for (Wait wait : waits) {
            if (wait.stage().whom() == whom && wait.start() != Wait.Start.RECEIVED) {
                sum = sum.plus(wait.length(at));
            }
        }
        return now.isPresent() && now.get().stage().whom() == whom ? sum.plus(now.get().length(at)) : sum;
    }

    /**
     * Whether a person made a change to the process on this kourier: picked something the process
     * does not name.
     *
     * @return true when one did
     */
    public boolean changedByPerson() {
        return choices.stream().anyMatch(Choice::outsideProcess);
    }

    /**
     * The names of the stations that hold it.
     *
     * @return such as "desk, studio"
     */
    public String stations() {
        return copies.stream().map(copy -> copy.station().station()).distinct().collect(Collectors.joining(", "));
    }
}
