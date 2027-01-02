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

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static network.ike.komet.kourier.overview.model.Answers.DESK;
import static network.ike.komet.kourier.overview.model.Answers.LAPTOP;
import static network.ike.komet.kourier.overview.model.Answers.STUDIO;
import static network.ike.komet.kourier.overview.model.Answers.act;
import static network.ike.komet.kourier.overview.model.Answers.listing;
import static network.ike.komet.kourier.overview.model.Answers.moved;
import static network.ike.komet.kourier.overview.model.Answers.passage;
import static network.ike.komet.kourier.overview.model.Answers.reading;
import static network.ike.komet.kourier.overview.model.Answers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where kouriers are, what keeps them, and the numbers of the aging report. */
class OverviewTest {

    private static final Instant NOW = Instant.parse("2026-12-31T12:00:00Z");
    private static final StationStatus RUNS = status(true, "scoring", "kernel", "curator");

    private static Instant ago(Duration length) {
        return NOW.minus(length);
    }

    private static Tracked only(StationReading... readings) {
        List<Tracked> kouriers = Overview.of(NOW, List.of(readings)).kouriers();
        assertEquals(1, kouriers.size());
        return kouriers.getFirst();
    }

    private static List<Hindrance.Kind> kinds(Tracked kourier) {
        return kourier.hindrances().stream().map(Hindrance::kind).toList();
    }

    private static Passage waitingSince(String kourier, Instant since) {
        return passage(kourier, act(since.minusSeconds(60), "arrived", new Doer("desk", "mail-adapter", false)),
                act(since, "recommended", Answers.SCORING, "Archive mail"), moved(since, "waiting"));
    }

    @Test
    void aLongWaitForAPersonIsNotStuck() {
        Tracked kourier = only(reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, ago(Duration.ofDays(20)))),
                waitingSince("a", ago(Duration.ofDays(20)))));
        assertEquals(Place.PERSON, kourier.place());
        assertEquals(List.of(), kourier.hindrances());
        assertEquals(Optional.of(Duration.ofDays(20)), kourier.waited(NOW));
    }

    @Test
    void aUsedUpLimitIsStuckWhetherOrNotTheStationHasSetItAside() {
        Tracked aside = only(reading(DESK, RUNS, List.of(listing("a", Standing.SET_ASIDE, 2, 1, ago(Duration.ofHours(2))))));
        assertEquals(Place.STUCK, aside.place());
        assertEquals(List.of(Hindrance.Kind.LIMIT_REACHED), kinds(aside));
        assertEquals("It used up its limit of 1 entry, so no station adds another.", aside.hindrances().getFirst().why());
        assertEquals(Stage.STOPPED, aside.now().orElseThrow().stage());
        assertEquals(Duration.ZERO, aside.altogether(Stage.For.PERSON, NOW), "no person can do anything about it");

        Tracked waiting = only(reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 6, 5, ago(Duration.ofHours(2)))),
                waitingSince("a", ago(Duration.ofHours(2)))));
        assertEquals(Place.STUCK, waiting.place(), "a decision would be one entry more than it may take");
        assertEquals(List.of(Hindrance.Kind.LIMIT_REACHED), kinds(waiting));
        assertEquals(Stage.STOPPED, waiting.now().orElseThrow().stage(), "the person cannot decide any more");

        Tracked early = only(reading(DESK, RUNS, List.of(listing("a", Standing.SET_ASIDE, 4, 5, NOW))));
        assertEquals(List.of(Hindrance.Kind.LIMIT_REACHED), kinds(early), "what is stopped is not also told to be near its limit");
    }

    @Test
    void theLastFewEntriesAreAWarningAndNoReasonToCountItAsStuck() {
        Tracked near = only(reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 38, 40, ago(Duration.ofHours(2)))),
                waitingSince("a", ago(Duration.ofHours(2)))));
        assertEquals(List.of(Hindrance.Kind.NEAR_LIMIT), kinds(near));
        assertEquals("It may take only 3 more entries of its 40.", near.hindrances().getFirst().why());
        assertEquals(Place.PERSON, near.place());
        // With no limit given there is nothing to be near to, and a decided one is not kept by it before its way is known.
        assertEquals(List.of(), kinds(only(reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 38, 0, NOW))))));
        assertEquals(List.of(), kinds(only(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 41, 40, NOW))))));
    }

    /** That a decision was carried out is one more entry, which a station refuses at the limit. */
    @Test
    void aDecidedKourierWithNoEntryLeftCannotBeMarkedDone() {
        Listing full = listing("a", Standing.SETTLED, 41, 40, NOW);
        Tracked left = only(reading(DESK, RUNS, List.of(full), passage("a", moved(ago(Duration.ofDays(2)), "decided"))));
        assertEquals(Place.STUCK, left.place());
        assertEquals("It used up its limit of 40 entries, so it cannot be marked done.", left.hindrances().getFirst().why());
        assertEquals(Stage.STOPPED, left.now().orElseThrow().stage());
        assertEquals(Optional.of(Duration.ofDays(2)), left.waited(NOW));
        assertEquals(Duration.ZERO, left.altogether(Stage.For.PERSON, NOW), "the person is not late who cannot mark it");
        assertEquals(Place.FINISHED, only(reading(DESK, RUNS, List.of(full), passage("a", moved(ago(Duration.ofDays(2)), "decided"),
                act(ago(Duration.ofDays(1)), "marked-done", Answers.PERSON), moved(ago(Duration.ofDays(1)), "finished")))).place());
    }

    @Test
    void whatIsDeferredOrDelegatedWaitsForNobody() {
        Listing settled = listing("a", Standing.SETTLED, 7, 40, ago(Duration.ofDays(30)));
        Overview overview = Overview.of(NOW, List.of(reading(DESK, RUNS, List.of(settled),
                Answers.decided("a", "Defer mail", "deferred", "", moved(ago(Duration.ofDays(30)), "decided")))));
        Tracked deferred = overview.kouriers().getFirst();
        assertEquals(Place.NOT_FOLLOWED, deferred.place());
        assertEquals(Optional.empty(), deferred.now());
        assertEquals(0, overview.aging().stream().mapToInt(Overview.Aging::count).sum());
        assertEquals(1, overview.places().get(Place.NOT_FOLLOWED));

        assertEquals(Place.CARRY, only(reading(DESK, RUNS, List.of(settled),
                Answers.decided("a", "Reply needed", "reply needed", "Replied", moved(ago(Duration.ofDays(30)), "decided")))).place());
    }

    /** The kernel's line has the time of the line before it, however long after that it was written. */
    @Test
    void aPersonIsNotWaitedForBeforeTheStationAsked() {
        Instant recommended = ago(Duration.ofDays(3));
        Instant asked = ago(Duration.ofMinutes(10));
        Tracked kourier = only(reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, asked)),
                waitingSince("a", recommended)));
        assertEquals(Optional.of(Duration.ofMinutes(10)), kourier.waited(NOW));
        assertEquals(Duration.ofMinutes(10), kourier.altogether(Stage.For.PERSON, NOW));

        // Asked once more, the person has waited since the first time, whenever the station wrote last.
        Passage twice = passage("a", act(recommended, "recommended", Answers.SCORING, "Archive mail"), moved(recommended, "waiting"),
                act(ago(Duration.ofHours(1)), "recommended", Answers.SCORING, "Reply needed"), moved(ago(Duration.ofHours(1)), "waiting"));
        assertEquals(Optional.of(Duration.ofDays(3)), only(reading(DESK, RUNS,
                List.of(listing("a", Standing.WAITING_FOR_CURATOR, 5, 40, asked)), twice)).waited(NOW));
    }

    /** A late recommendation takes a kourier off the person's list until the kernel puts it there again. */
    @Test
    void aPersonCannotDecideWhileTheServicesHaveToAskOnceMore() {
        Passage broken = passage("a", act(ago(Duration.ofHours(12)), "recommended", Answers.SCORING, "Archive mail"),
                moved(ago(Duration.ofHours(12)), "waiting"), act(ago(Duration.ofHours(2)), "recommended", Answers.SCORING, "Reply needed"));
        Overview overview = Overview.of(NOW, List.of(reading(DESK, status(false, "scoring", "kernel", "curator"),
                List.of(listing("a", Standing.IN_DIALOG, 4, 40, ago(Duration.ofHours(2)))), broken)));
        Tracked kourier = overview.kouriers().getFirst();
        assertEquals(Place.STUCK, kourier.place());
        assertEquals(Stage.RECOMMEND, kourier.now().orElseThrow().stage());
        assertEquals(Duration.ofHours(10), kourier.altogether(Stage.For.PERSON, NOW), "the time the person was asked counts");
        assertEquals(Duration.ofHours(2), kourier.altogether(Stage.For.SERVICES, NOW));
        assertEquals(0, overview.aging().stream().filter(line -> line.stage() == Stage.DECIDE).findFirst().orElseThrow().over(),
                "nobody has answered");
        assertEquals(List.of(), overview.paces());
    }

    /** Part of the first wait may be time in which no station had read the message. */
    @Test
    void theFirstAnswerIsNotPutDownToTheServiceThatGaveIt() {
        Overview overview = Overview.of(NOW, List.of(reading(DESK, RUNS,
                List.of(listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, ago(Duration.ofHours(1)))),
                passage("a", act(ago(Duration.ofHours(10)), "arrived", new Doer("desk", "mail-adapter", false)),
                        act(ago(Duration.ofHours(1)), "recommended", Answers.SCORING, "Archive mail"), moved(ago(Duration.ofHours(1)), "waiting")))));
        Tracked kourier = overview.kouriers().getFirst();
        assertEquals(List.of(), overview.paces());
        assertEquals(Duration.ZERO, kourier.altogether(Stage.For.SERVICES, NOW));
        assertEquals(Duration.ofHours(9), kourier.untilFirstAnswer().orElseThrow().length(NOW));
    }

    @Test
    void theServicesAreStuckWhenNoStationThatHoldsItRuns() {
        Listing held = listing("a", Standing.IN_DIALOG, 1, 40, ago(Duration.ofMinutes(5)));
        Tracked down = only(reading(DESK, status(false, "scoring", "kernel"), List.of(held)));
        assertEquals(Place.STUCK, down.place());
        assertEquals(List.of(Hindrance.Kind.STATION_STOPPED), kinds(down));
        // One of two that hold it runs, and goes on.
        Tracked goesOn = only(reading(DESK, status(false, "scoring", "kernel"), List.of(held)), reading(STUDIO, RUNS, List.of(held)));
        assertEquals(Place.SERVICES, goesOn.place());
        // A person who has to answer is not kept from it by that, so the kourier is where it was.
        assertEquals(Place.PERSON, only(reading(DESK, status(false, "scoring", "kernel"),
                List.of(listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, NOW)))).place());
    }

    /** What a station that was not read holds, and whether it runs, is not known. */
    @Test
    void aStationThatWasNotReadMayGoOnWithIt() {
        Listing held = listing("a", Standing.IN_DIALOG, 1, 40, ago(Duration.ofMinutes(5)));
        StationReading stopped = reading(DESK, status(false, "kernel"), List.of(held));
        for (StationReading unknown : List.of(StationReading.failed(STUDIO, "no answer"), StationReading.awaited(STUDIO))) {
            Tracked kourier = only(stopped, unknown);
            assertEquals(List.of(), kinds(kourier));
            assertEquals(Place.SERVICES, kourier.place());
        }
        assertEquals(List.of(Hindrance.Kind.STATION_STOPPED), kinds(only(stopped, reading(STUDIO, RUNS, List.of()))));
        assertTrue(StationReading.awaited(STUDIO).awaited());
        assertEquals(false, StationReading.failed(STUDIO, "no answer").awaited() || stopped.awaited());
    }

    /** The list is read before the ways, and a person may ask the services again in between. */
    @Test
    void whatTheWayTellsAfterTheListCounts() {
        Instant asked = ago(Duration.ofDays(3));
        Listing listed = listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, asked);
        for (String answer : List.of("asked-again", "chose")) {
            Tracked kourier = only(reading(DESK, RUNS, List.of(listed), passage("a", act(asked, "recommended", Answers.SCORING, "Archive mail"),
                    moved(asked, "waiting"), act(ago(Duration.ofSeconds(5)), answer, Answers.PERSON, "Archive mail"))));
            assertEquals(Place.SERVICES, kourier.place(), answer);
            assertEquals(List.of(), kinds(kourier));
            assertEquals(Optional.of(Duration.ofSeconds(5)), kourier.waited(NOW));
        }
    }

    @Test
    void theServicesAreStuckWithoutAServiceThatRecommends() {
        Listing held = listing("a", Standing.IN_DIALOG, 1, 40, ago(Duration.ofMinutes(5)));
        assertEquals(List.of(Hindrance.Kind.NO_SERVICE), kinds(only(reading(DESK, status(true, "mail-adapter", "kernel"), List.of(held)))));
        // Another station has it.
        assertEquals(List.of(), kinds(only(reading(DESK, status(true, "mail-adapter", "kernel"), List.of(held)), reading(STUDIO, RUNS, List.of()))));
        // Another station may have it, and could not be read.
        assertEquals(List.of(), kinds(only(reading(DESK, status(true, "mail-adapter", "kernel"), List.of(held)), StationReading.failed(STUDIO, "no answer"))));
    }

    @Test
    void theServicesAreStuckWhenTheyHaveWrittenNothingForAnHour() {
        assertEquals(List.of(), kinds(only(reading(DESK, RUNS, List.of(listing("a", Standing.IN_DIALOG, 2, 40, ago(Duration.ofMinutes(60))))))));
        Tracked silent = only(reading(DESK, RUNS, List.of(listing("a", Standing.IN_DIALOG, 2, 40, ago(Duration.ofMinutes(125))))));
        assertEquals(List.of(Hindrance.Kind.NOTHING_WRITTEN), kinds(silent));
        assertEquals("The services have to go on, and have written nothing for 2 h 5 min.", silent.hindrances().getFirst().why());
    }

    /** A message may be received long before a station reads it, and the services cannot be faulted for that. */
    @Test
    void aWaitForTheServicesIsCountedFromWhatWasWrittenLast() {
        Tracked kourier = only(reading(DESK, RUNS, List.of(listing("a", Standing.IN_DIALOG, 1, 40, ago(Duration.ofMinutes(3)))),
                passage("a", act(ago(Duration.ofDays(30)), "arrived", new Doer("desk", "mail-adapter", false)))));
        assertEquals(Optional.of(Duration.ofMinutes(3)), kourier.waited(NOW));
        assertEquals(Place.SERVICES, kourier.place());
    }

    @Test
    void oneKourierAtTwoStationsIsOneAndTheFullestCopyTells() {
        Tracked kourier = only(reading(DESK, RUNS, List.of(listing("a", Standing.IN_DIALOG, 2, 40, ago(Duration.ofMinutes(30))))),
                reading(STUDIO, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, ago(Duration.ofMinutes(20)))),
                        waitingSince("a", ago(Duration.ofMinutes(20)))));
        assertEquals("desk, studio", kourier.stations());
        assertEquals(Place.PERSON, kourier.place());
    }

    private static Tracked copies(Standing here, int entries, Standing there, int fewer, Duration age) {
        return only(reading(DESK, RUNS, List.of(listing("a", here, entries, 40, ago(age)))),
                reading(STUDIO, RUNS, List.of(listing("a", there, fewer, 40, ago(age)))));
    }

    @Test
    void copiesThatShouldBeTheSameAndAreNotAreToldOf() {
        Tracked behind = copies(Standing.IN_DIALOG, 3, Standing.IN_DIALOG, 2, Duration.ofMinutes(30));
        assertEquals(List.of(Hindrance.Kind.COPIES_DIFFER), kinds(behind));
        assertEquals("desk has 2 entries, studio has 1 entry.", behind.hindrances().getFirst().why(), "as the list counts them");
        assertEquals(List.of(Hindrance.Kind.COPIES_DIFFER), kinds(copies(Standing.SETTLED, 7, Standing.IN_DIALOG, 2, Duration.ofMinutes(30))),
                "what was decided is sent to every station");
        // Copies on their way to each other differ for a moment, which is no trouble.
        assertEquals(List.of(), kinds(copies(Standing.IN_DIALOG, 3, Standing.IN_DIALOG, 2, Duration.ofMinutes(2))));
    }

    /** The question to a person is at the person's station only, and so is the word that something was done. */
    @Test
    void copiesThatDifferAsTheyShouldAreNoTrouble() {
        assertEquals(List.of(), kinds(copies(Standing.WAITING_FOR_CURATOR, 3, Standing.IN_DIALOG, 2, Duration.ofDays(6))));
        assertEquals(List.of(), kinds(copies(Standing.SETTLED, 8, Standing.SETTLED, 7, Duration.ofDays(6))));
    }

    /** A shorter copy's way ends before what a person did last. */
    @Test
    void theWayOfAShorterCopyIsNotTakenForTheKouriers() {
        StationReading studio = reading(STUDIO, RUNS, List.of(listing("a", Standing.SETTLED, 7, 40, ago(Duration.ofDays(60)))),
                passage("a", moved(ago(Duration.ofDays(60)), "decided")));
        Tracked done = only(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 8, 40, ago(Duration.ofDays(59))))), studio);
        assertEquals(Place.UNREAD, done.place(), "it may be marked done, which only its own station tells");

        StationReading shorter = reading(STUDIO, RUNS, List.of(listing("a", Standing.IN_DIALOG, 2, 40, ago(Duration.ofHours(5)))),
                passage("a", act(ago(Duration.ofHours(5)), "arrived", new Doer("desk", "mail-adapter", false))));
        Tracked waiting = only(reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, ago(Duration.ofHours(5))))), shorter);
        assertEquals(Place.PERSON, waiting.place());
    }

    /**
     * Where two stations have a kernel, each asks the person, and the question that comes last stays at its
     * own station. The other copy is the fuller one then, and does not know that the kourier is done.
     */
    @Test
    void theCopyWhereThePersonAnsweredTellsOfADecidedKourier() {
        Instant decided = ago(Duration.ofDays(2));
        Passage.Act accepted = act(decided.minusSeconds(60), "accepted", Answers.PERSON, "Archive mail");
        Passage open = passage("a", accepted, moved(decided, "decided"));
        Passage done = passage("a", accepted, moved(decided, "decided"), act(ago(Duration.ofDays(1)), "marked-done", Answers.PERSON),
                moved(ago(Duration.ofDays(1)), "finished"));
        for (int more : List.of(8, 9)) {
            List<Listing> here = List.of(listing("a", Standing.SETTLED, 8, 40, ago(Duration.ofDays(1))));
            List<Listing> there = List.of(listing("a", Standing.SETTLED, more, 40, decided));
            StationReading studio = reading(STUDIO, RUNS, there, open);
            assertEquals(Place.FINISHED, only(reading(DESK, RUNS, here, done), studio).place());
            assertEquals(Place.FINISHED, only(studio, reading(DESK, RUNS, here, done)).place(), "from the other Mac too");
            assertEquals(Place.CARRY, only(reading(DESK, RUNS, here, open), studio).place());

            // Its way is still on the way here: the other copy's would be told for it.
            Overview coming = Overview.of(NOW, List.of(new StationReading(DESK, Optional.of(RUNS), here, Map.of(),
                    new StationReading.Gaps(java.util.Set.of("a"), java.util.Set.of(), false), ""), studio));
            assertEquals(Place.UNREAD, coming.kouriers().getFirst().place());
            assertEquals(1, coming.coming());
            assertTrue(coming.coming(coming.kouriers().getFirst()));
            assertEquals(0, coming.beyond() + coming.notGiven());

            // The person's own station could not be read at all, which the card says.
            assertEquals(Place.CARRY, only(StationReading.failed(DESK, "no answer"), studio).place());
        }
        // Whether it can be marked done is up to the station where the person would do that.
        Tracked full = only(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 16, 16, decided)), open),
                reading(STUDIO, RUNS, List.of(listing("a", Standing.SETTLED, 17, 16, decided)), open));
        assertEquals(Place.CARRY, full.place());
        assertEquals(List.of(), kinds(full));
    }

    /** Any other station may have used up the limit while the one where the person marks it done has an entry left. */
    @Test
    void theLimitOfAnotherCopyKeepsNobodyFromMarkingItDone() {
        Instant decided = ago(Duration.ofHours(3));
        Passage open = passage("a", act(decided, "chose", new Doer("laptop", "curator", true), "Mark as junk"), moved(decided, "decided"));
        StationReading desk = reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 17, 16, decided)), open);
        StationReading older = reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 17, 16, decided)), new Passage("a",
                ProcessText.NONE, List.of(new Passage.Step("carry", Passage.State.HERE,
                Optional.empty(), "")), "", "", "", Optional.empty(), Optional.empty(), List.of()));
        for (StationReading unknown : List.of(StationReading.failed(LAPTOP, "asleep"), StationReading.awaited(LAPTOP))) {
            assertEquals(Place.CARRY, only(desk, unknown).place());
            assertEquals(Place.CARRY, only(older, unknown).place(), "older software does not say where the person answered");
        }
        assertEquals(Place.CARRY, only(desk, reading(LAPTOP, RUNS, List.of(listing("a", Standing.SETTLED, 16, 16, decided)), open)).place());
        assertEquals(Place.STUCK, only(desk).place(), "every station was read, and none has an entry left");
        assertEquals(Place.STUCK, only(StationReading.failed(DESK, "asleep"), reading(LAPTOP, RUNS,
                List.of(listing("a", Standing.SETTLED, 17, 16, decided)), open)).place(), "it would be marked at the laptop");
    }

    /** A decision is sent once. A station that did not receive it goes on asking, and has more entries then. */
    @Test
    void aDecisionCountsAlsoWhereAnotherStationNeverReceivedIt() {
        Instant decided = ago(Duration.ofHours(3));
        Passage.Act chose = act(decided, "chose", new Doer("laptop", "curator", true), "Mark as junk");
        StationReading laptop = reading(LAPTOP, RUNS, List.of(listing("a", Standing.SETTLED, 12, 16, decided)),
                passage("a", chose, moved(decided, "decided")));
        for (Standing standing : List.of(Standing.WAITING_FOR_CURATOR, Standing.SET_ASIDE, Standing.IN_DIALOG)) {
            StationReading desk = reading(DESK, RUNS, List.of(listing("a", standing, 17, 16, decided)));
            Tracked kourier = only(desk, laptop);
            assertEquals(Place.CARRY, kourier.place(), standing.name());
            assertEquals(List.of(Hindrance.Kind.COPIES_DIFFER), kinds(kourier));
            assertEquals("desk has not received the decision.", kourier.hindrances().getFirst().why());
            StationReading done = reading(LAPTOP, RUNS, List.of(listing("a", Standing.SETTLED, 17, 16, decided)),
                    passage("a", chose, moved(decided, "decided"), act(decided.plusSeconds(60), "marked-done", chose.by().orElseThrow()),
                            moved(decided.plusSeconds(60), "finished")));
            assertEquals(Place.FINISHED, only(desk, done).place());
            assertEquals(List.of(Hindrance.Kind.COPIES_DIFFER), kinds(only(desk, done)), "with as many entries it is still not the same");
        }
        assertEquals("desk, studio have not received the decision.", only(reading(DESK, RUNS,
                List.of(listing("a", Standing.IN_DIALOG, 3, 16, decided))), reading(STUDIO, RUNS,
                List.of(listing("a", Standing.IN_DIALOG, 3, 16, decided))), laptop).hindrances().getFirst().why());
    }

    /** At a station with a kernel of its own the question to the person can come after the decision. */
    @Test
    void whatIsDeferredIsToldByEveryCopy() {
        Instant decided = ago(Duration.ofHours(30));
        Passage late = new Passage("a", ProcessText.NONE, List.of(
                new Passage.Step(Passage.DECIDE, Passage.State.HERE, Optional.empty(), ""),
                new Passage.Step(Passage.CARRY, Passage.State.AHEAD, Optional.empty(), "")), "", "Defer mail", "", Optional.of(""), Optional.empty(),
                List.of(moved(ago(Duration.ofHours(31)), "waiting"), act(decided, "chose", new Doer("laptop", "curator", true), "Defer mail"),
                        moved(decided, "decided"), act(decided, "asked-person", Answers.KERNEL)));
        StationReading desk = reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 9, 40, decided)), late);
        assertEquals(Place.NOT_FOLLOWED, only(desk, StationReading.failed(LAPTOP, "asleep")).place());
        Passage undecided = new Passage("a", late.process(), late.steps(), "", "", "", Optional.of(""), Optional.empty(), late.trail().subList(0, 1));
        assertEquals(false, undecided.notFollowed());
    }

    /** What a station has written since it was read is not known, so nothing is told of that time. */
    @Test
    void silenceIsMeasuredUpToTheTimeTheStationsWereRead() {
        Listing held = listing("a", Standing.IN_DIALOG, 2, 40, ago(Duration.ofHours(8)));
        List<StationReading> stations = List.of(reading(DESK, RUNS, List.of(held)));
        Tracked kourier = Overview.of(NOW, stations, ago(Duration.ofMinutes(475))).kouriers().getFirst();
        assertEquals(Place.SERVICES, kourier.place(), "the card slept for eight hours");
        assertEquals(Optional.of(Duration.ofHours(8)), kourier.waited(NOW), "it has waited all the same");
        assertEquals("The services have to go on, and have written nothing for 2 h.",
                Overview.of(NOW, stations, ago(Duration.ofHours(6))).kouriers().getFirst().hindrances().getFirst().why());
        assertEquals(Place.SERVICES, only(stations.getFirst(), StationReading.awaited(STUDIO)).place(), "the studio may have written");
        assertEquals(Place.STUCK, only(stations.getFirst(), reading(STUDIO, RUNS, List.of())).place());
    }

    /** The question to a person stays at the station that asks, and no other copy has a word of it. */
    @Test
    void whatTheServicesHaveNotWrittenIsNotHeldAgainstThemWhileAStationIsUnread() {
        Instant asked = ago(Duration.ofHours(2));
        StationReading studio = reading(STUDIO, status(true, StationStatus.SCORING), List.of(listing("a", Standing.IN_DIALOG, 2, 40, asked)),
                passage("a", act(asked.minusSeconds(60), "arrived", new Doer("desk", "mail-adapter", false)),
                        act(asked, "recommended", Answers.SCORING, "Archive mail")));
        StationReading desk = reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, asked)), waitingSince("a", asked));
        assertEquals(Place.PERSON, only(desk, studio).place());
        Tracked unread = only(StationReading.failed(DESK, "asleep"), studio);
        assertEquals(Place.SERVICES, unread.place());
        assertEquals(List.of(), kinds(unread));
    }

    /** Two of the person's stations took an answer. The one that answered first may have entries left. */
    @Test
    void whereAnyStationStillTakesTheMarkADecidedKourierIsNotStopped() {
        Instant picked = ago(Duration.ofHours(2));
        Instant again = picked.plusSeconds(18);
        Passage.Act chose = act(picked, "chose", Answers.PERSON, "Keep in inbox");
        Passage first = Answers.takesDone(true, passage("a", chose, moved(picked.plusSeconds(5), "decided")));
        Passage second = Answers.takesDone(false, passage("a", chose, moved(picked.plusSeconds(5), "decided"),
                act(again, "accepted", new Doer("laptop", "curator", true), "Keep in inbox")));
        StationReading laptop = reading(LAPTOP, RUNS, List.of(listing("a", Standing.SETTLED, 17, 16, again)), second);
        assertEquals(Place.CARRY, only(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 12, 16, picked)), first), laptop).place());
        assertEquals(Place.CARRY, only(StationReading.failed(DESK, "asleep"), laptop).place(), "a person answered at the desk too");
        assertEquals(Place.STUCK, only(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 17, 16, picked)), first), laptop).place());
        // A station with no person has entries left as well, and takes no word of one.
        assertEquals(Place.STUCK, only(reading(STUDIO, RUNS, List.of(listing("a", Standing.SETTLED, 12, 16, picked)),
                Answers.takesDone(false, first)), laptop, reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 17, 16, picked)),
                Answers.takesDone(false, first))).place());
    }

    /** A station can put a kourier to the person once more with no line for that in its trail. */
    @Test
    void whatAStationListsAsWaitingForAPersonIsNotWithTheServices() {
        Instant picked = ago(Duration.ofHours(2));
        Instant returned = picked.plusSeconds(20);
        Passage way = passage("a", act(ago(Duration.ofHours(4)), "asked-person", Answers.KERNEL), moved(ago(Duration.ofHours(4)), "waiting"),
                act(ago(Duration.ofHours(3)), "asked-again", new Doer("studio", "curator", true)),
                act(picked, "chose", Answers.PERSON, "Keep in inbox"), act(returned, "returned-choice", Answers.KERNEL, "Keep in inbox"));
        Tracked listed = only(reading(STUDIO, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 9, 40, returned)), way));
        assertEquals(Place.PERSON, listed.place());
        assertEquals(returned, listed.now().orElseThrow().from());
        // Newer software has a clock's time on the kernel's line. The list has whole seconds all the same.
        Instant exact = returned.truncatedTo(java.time.temporal.ChronoUnit.SECONDS).plusMillis(700);
        List<Passage.Act> lines = new java.util.ArrayList<>(way.trail().subList(0, way.trail().size() - 1));
        lines.add(new Passage.Act(exact, "returned-choice", true, Optional.of(Answers.KERNEL), List.of("Keep in inbox"), ""));
        Tracked timed = only(reading(STUDIO, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 9, 40, exact.minusMillis(700))),
                passage("a", lines.toArray(Passage.Act[]::new))));
        assertEquals(Place.PERSON, timed.place());
        assertEquals(exact, timed.now().orElseThrow().from());
        // The desk, where that was picked, settles on it in its next pass and asks nobody.
        assertEquals(Stage.RECORD, only(reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 9, 40, returned)), way))
                .now().orElseThrow().stage());
        assertEquals(Place.STUCK, only(reading(STUDIO, RUNS, List.of(listing("a", Standing.IN_DIALOG, 9, 40, returned)), way)).place());
    }

    /**
     * A person answered at two stations, seconds apart. A station settles by itself only on a pick that is the
     * last thing its own person or curator wrote. What was picked at the other one it puts to its person.
     */
    @Test
    void anAcceptanceAtTheStationItselfDoesNotSettleAnothersPick() {
        Instant picked = ago(Duration.ofHours(2));
        Doer there = new Doer("studio", "curator", true);
        Doer curator = new Doer("studio", "curator", false);
        List<Passage.Act> before = List.of(act(ago(Duration.ofHours(4)), "asked-person", Answers.KERNEL),
                moved(ago(Duration.ofHours(4)), "waiting"), act(picked, "chose", Answers.PERSON, "Mark as junk"));
        Passage.Act returned = act(picked.plusSeconds(20), "returned-choice", Answers.KERNEL, "Mark as junk");
        for (List<Passage.Act> own : List.of(List.of(act(picked.plusSeconds(3), "accepted", there, "Archive mail")),
                List.of(act(picked.plusSeconds(3), "dismissed", there)),
                List.of(act(picked.plusSeconds(3), "chose", there, "Archive mail"),
                        act(picked.plusSeconds(5), "accepted-own-choice", curator, "Archive mail")))) {
            List<Passage.Act> trail = new java.util.ArrayList<>(before);
            trail.addAll(own);
            trail.add(returned);
            assertEquals(Place.PERSON, only(reading(STUDIO, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 9, 40, returned.at()))
                    , passage("a", trail.toArray(Passage.Act[]::new)))).place(), own.toString());
        }
    }

    /** The desk was stopped before it settled on its person's pick, and the studio, which is as full, asks for good. */
    @Test
    void aStoppedStationDoesNotHideAnotherThatAsks() {
        for (Duration since : List.of(Duration.ofMinutes(2), Duration.ofHours(2))) {
            Instant picked = ago(since);
            Passage way = passage("a", act(ago(Duration.ofHours(4)), "asked-person", Answers.KERNEL), moved(ago(Duration.ofHours(4)), "waiting"),
                    act(picked, "chose", Answers.PERSON, "Keep in inbox"), act(picked, "returned-choice", Answers.KERNEL, "Keep in inbox"));
            Tracked asked = only(reading(DESK, Answers.status(false), List.of(listing("a", Standing.WAITING_FOR_CURATOR, 9, 40, picked.plusSeconds(4))), way),
                    reading(STUDIO, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 9, 40, picked.plusSeconds(1))), way));
            assertEquals(since.toHours() > 0 ? Place.PERSON : Place.SERVICES, asked.place());
            assertEquals(since.toHours() > 0 ? List.of("The person at studio") : List.of(),
                    asked.persons().stream().filter(who -> !who.station().equals("desk")).map(Doer::label).toList());
        }
    }

    /** Asked again after the decision, at a station that had not heard of it, a kourier takes no mark at any station. */
    @Test
    void aDecidedKourierThatNoStationLetsAnyoneMarkIsStopped() {
        Instant decided = ago(Duration.ofHours(25));
        Passage way = Answers.takesDone(false, Answers.decided("a", "Archive mail", "archive", "Done",
                act(decided, "accepted", Answers.PERSON, "Archive mail"), Answers.decided(decided, "Archive mail"),
                act(ago(Duration.ofHours(24)), "asked-again", new Doer("studio", "curator", true))));
        Passage behind = Answers.takesDone(false, passage("a", act(ago(Duration.ofHours(24)), "asked-again", new Doer("studio", "curator", true))));
        Listing over = listing("a", Standing.SETTLED, 10, 16, ago(Duration.ofHours(24)));
        Tracked dead = only(reading(DESK, RUNS, List.of(over), way),
                reading(STUDIO, RUNS, List.of(listing("a", Standing.IN_DIALOG, 7, 16, ago(Duration.ofHours(24)))), behind));
        assertEquals(Place.STUCK, dead.place());
        assertTrue(kinds(dead).contains(Hindrance.Kind.TAKES_NO_WORD));
        assertEquals(List.of(), dead.persons());
        // An answer at a station that still asks takes it on, and so may a station that was not read.
        assertEquals(Place.CARRY, only(reading(DESK, RUNS, List.of(over), way),
                reading(STUDIO, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 7, 16, ago(Duration.ofHours(24)))), behind)).place());
        assertEquals(Place.CARRY, only(reading(DESK, RUNS, List.of(over), way), StationReading.failed(STUDIO, "It did not answer.")).place());
    }

    /** A station that had not heard of the decision takes a dismissal, and its kernel closes the kourier. */
    @Test
    void aDismissalAtAnotherStationCarriesNothingOut() {
        Instant decided = ago(Duration.ofHours(3));
        Passage.Act accepted = act(decided, "accepted", Answers.PERSON, "Archive mail");
        Overview dismissed = Overview.of(NOW, List.of(reading(DESK, RUNS, List.of(listing("a", Standing.CLOSED_UNSETTLED, 9, 40, NOW)),
                passage("a", accepted, moved(decided, "decided"), act(NOW, "dismissed", new Doer("studio", "curator", true)),
                        act(NOW, "closed", new Doer("studio", "kernel", false)), moved(NOW, "finished")))));
        assertEquals(List.of(), dismissed.paces().stream().filter(pace -> pace.stage() == Stage.CARRY).toList());
        assertEquals(0, dismissed.aging().stream().filter(line -> line.stage() == Stage.CARRY).findFirst().orElseThrow().over());
        Overview done = Overview.of(NOW, List.of(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 9, 40, NOW)),
                passage("a", accepted, moved(decided, "decided"), act(NOW, "marked-done", Answers.PERSON), moved(NOW, "finished")))));
        assertEquals(List.of(Answers.PERSON), done.paces().stream().filter(pace -> pace.stage() == Stage.CARRY).map(Overview.Pace::by).toList());
    }

    /** The list alone says that a dismissed kourier is finished. Its waits and the answer are missing all the same. */
    @Test
    void olderDismissedKouriersWhoseWaysWereNotReadAreToldOf() {
        List<Listing> over = List.of(listing("a", Standing.CLOSED_UNSETTLED, 7, 40, NOW), listing("b", Standing.CLOSED_UNSETTLED, 7, 40, NOW),
                listing("c", Standing.SETTLED, 7, 40, NOW));
        Overview overview = Overview.of(NOW, List.of(reading(DESK, RUNS, over)));
        assertEquals(3, overview.beyond());
        assertEquals(1, overview.beyondUncounted());
        assertEquals(0, overview.notGiven());
        assertEquals(2, overview.places().get(Place.FINISHED));
        assertEquals(1, Overview.of(NOW, List.of(new StationReading(DESK, Optional.of(RUNS), over, Map.of(),
                new StationReading.Gaps(java.util.Set.of("a"), java.util.Set.of("b", "c"), false), ""))).coming());
    }

    /** A question another station's kernel adds is no word of the services, so the person still can decide. */
    @Test
    void theQuestionOfAnotherKernelTakesNothingOffThePersonsList() {
        Instant asked = ago(Duration.ofHours(5));
        Tracked kourier = only(reading(DESK, RUNS, List.of(listing("a", Standing.WAITING_FOR_CURATOR, 4, 40, asked)),
                passage("a", act(asked, "recommended", Answers.SCORING, "Archive mail"), act(asked, "asked-person", Answers.KERNEL),
                        moved(asked, "waiting"), act(asked.plusSeconds(5), "asked-person", new Doer("studio", "kernel", false)))));
        assertEquals(Place.PERSON, kourier.place());
        assertEquals(List.of(), kourier.waits().stream().filter(wait -> wait.stage() == Stage.DECIDE).toList());
    }

    @Test
    void waysThatAreMissingAreToldApartByWhy() {
        List<Listing> settled = List.of(listing("a", Standing.SETTLED, 7, 40, NOW), listing("b", Standing.SETTLED, 7, 40, NOW),
                listing("c", Standing.SETTLED, 7, 40, NOW));
        Overview overview = Overview.of(NOW, List.of(new StationReading(DESK, Optional.of(RUNS), settled, Map.of(),
                new StationReading.Gaps(java.util.Set.of("a"), java.util.Set.of("b"), false), "")));
        assertEquals(1, overview.coming());
        assertEquals(List.of("a"), overview.kouriers().stream().filter(overview::coming).map(one -> one.listing().kourier()).toList());
        assertEquals(1, overview.beyond(), "only this one would be read by asking for more");
        assertEquals(1, overview.notGiven());
        assertEquals(3, overview.places().get(Place.UNREAD));
        assertTrue(overview.known());
        assertEquals(false, Overview.of(NOW, List.of(StationReading.failed(DESK, "no answer"))).known());
    }

    @Test
    void aDecidedKourierWaitsToBeCarriedOutUntilThatIsRecorded() throws Exception {
        Passage real = Answers.recorded("chose-junk");
        Tracked decided = only(reading(DESK, RUNS, List.of(listing(real.kourier(), Standing.SETTLED, 7, 40, NOW)), real));
        assertEquals(Place.CARRY, decided.place());
        assertTrue(decided.changedByPerson());
        assertEquals(Instant.parse("2026-12-31T17:42:00.080Z"), decided.now().orElseThrow().from());

        assertEquals(Place.FINISHED, only(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 7, 40, NOW)),
                passage("a", moved(ago(Duration.ofDays(2)), "decided"), act(ago(Duration.ofDays(1)), "marked-done", Answers.PERSON),
                        moved(ago(Duration.ofDays(1)), "finished")))).place());
        assertEquals(Place.UNREAD, only(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 7, 40, NOW)))).place());
        assertEquals(Place.FINISHED, only(reading(DESK, RUNS, List.of(listing("a", Standing.CLOSED_UNSETTLED, 7, 40, NOW)))).place());
    }

    @Test
    void anOlderStationsStepsSayWhatADecidedKourierWaitsFor() {
        Passage older = new Passage("a", ProcessText.NONE, List.of(
                new Passage.Step("decide", Passage.State.DONE, Optional.of(ago(Duration.ofDays(3))), "chose"),
                new Passage.Step("carry", Passage.State.HERE, Optional.empty(), "")), "", "Archive mail", "", Optional.empty(), Optional.empty(), List.of());
        Tracked kourier = only(reading(DESK, RUNS, List.of(listing("a", Standing.SETTLED, 7, 40, NOW)), older));
        assertEquals(Place.CARRY, kourier.place());
        assertEquals(Optional.of(Duration.ofDays(3)), kourier.waited(NOW));
    }

    @Test
    void theAgingReportCountsEachWaitOnceAndGivesTheMedianOfThoseThatAreOver() {
        List<Listing> held = List.of(listing("a", Standing.WAITING_FOR_CURATOR, 3, 40, ago(Duration.ofMinutes(59))),
                listing("b", Standing.WAITING_FOR_CURATOR, 3, 40, ago(Duration.ofHours(1))),
                listing("c", Standing.WAITING_FOR_CURATOR, 3, 40, ago(Duration.ofDays(28))), listing("d", Standing.SETTLED, 7, 40, NOW), listing("e", Standing.SETTLED, 7, 40, NOW));
        Overview overview = Overview.of(NOW, List.of(reading(DESK, RUNS, held, waitingSince("a", ago(Duration.ofMinutes(59))),
                waitingSince("b", ago(Duration.ofHours(1))), waitingSince("c", ago(Duration.ofDays(28))),
                passage("d", moved(ago(Duration.ofHours(30)), "waiting"), act(ago(Duration.ofHours(28)), "accepted", Answers.PERSON, "Archive mail"),
                        moved(ago(Duration.ofHours(28)), "decided")),
                passage("e", moved(ago(Duration.ofHours(30)), "waiting"), act(ago(Duration.ofHours(20)), "accepted", Answers.PERSON, "Archive mail"),
                        moved(ago(Duration.ofHours(20)), "decided")))));
        assertEquals(List.of("c", "d", "e", "b", "a"), overview.kouriers().stream().map(kourier -> kourier.listing().kourier()).toList(),
                "the longest waiting first");
        Map<Stage, Overview.Aging> lines = overview.aging().stream().collect(java.util.stream.Collectors.toMap(Overview.Aging::stage, line -> line));
        Overview.Aging decide = lines.get(Stage.DECIDE);
        assertEquals(3, decide.count());
        assertEquals(1, decide.waiting().get(Age.HOUR));
        assertEquals(1, decide.waiting().get(Age.DAY), "an hour is no longer under an hour");
        assertEquals(1, decide.waiting().get(Age.OLDER), "four weeks are no longer under four weeks");
        assertEquals(Optional.of(Duration.ofDays(28)), decide.longest());
        assertEquals(Optional.of(Duration.ofHours(6)), decide.usual(), "between two hours and ten");
        assertEquals(2, decide.over());
        assertEquals(2, lines.get(Stage.CARRY).count());
        assertEquals(overview.kouriers().size(), overview.places().values().stream().mapToInt(Integer::intValue).sum());

        assertEquals(new Overview.Pace(Answers.PERSON, Stage.DECIDE, 2, Duration.ofHours(6), Duration.ofHours(10)), overview.paces().getFirst(),
                "a person before the services");
        assertEquals(List.of(new Overview.Answers("Accepted the recommendation", false, 2)), overview.answers());
    }

    @Test
    void lengthsAreToldInTheirTwoLargestUnits() {
        Map<Duration, String> words = Map.of(Duration.ofSeconds(59), "under 1 min", Duration.ofMinutes(59), "59 min", Duration.ofHours(1), "1 h",
                Duration.ofMinutes(125), "2 h 5 min", Duration.ofMinutes(21 * 60 + 36), "21 h", Duration.ofHours(24), "1 d", Duration.ofHours(52), "2 d 4 h", Duration.ofHours(24 * 41 + 5), "41 d");
        words.forEach((length, said) -> assertEquals(said, Lengths.of(length)));
    }
}
