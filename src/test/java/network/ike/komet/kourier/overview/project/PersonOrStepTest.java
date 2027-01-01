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

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static network.ike.komet.kourier.overview.project.Fleet.ago;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whether a person or a step holds things up. */
class PersonOrStepTest {

    private static PersonOrStep of(Fleet fleet, List<DualReview> reviews, String... needs) {
        List<ProjectActivity.Need> needed = java.util.Arrays.stream(needs).map(one -> new ProjectActivity.Need(one, false)).toList();
        Book book = new Book(List.of(new Project("p", "P", List.of(new ProjectActivity("x", "X", Optional.empty(), Set.of(), needed,
                reviews.stream().map(DualReview::id).toList(), "", Optional.empty())))), reviews, People.NONE);
        return PersonOrStep.of(Board.of(fleet.overview(), book, Seen.NOTHING, ZoneOffset.UTC), place -> true, true);
    }

    private static DualReview review(String id, String first, String second, String... third) {
        return new DualReview(id, id, List.of(first), List.of(second), List.of(third), ago(60), Optional.empty());
    }

    private static PersonOrStep.Step step(PersonOrStep all, PersonOrStep.Name name) {
        return all.steps().stream().filter(one -> one.name() == name).findFirst().orElseThrow();
    }

    /** Two reviews of one item run side by side for five days, and then the adjudication takes six. */
    @Test
    void aDayOfAnItemIsCountedOnce() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 13).decided(10, "Archive mail").done(10);
        fleet.asked("a2", "clinic", 13).decided(8, "Reply needed").done(8);
        fleet.asked("a3", "desk", 7).decided(1, "Reply needed").done(1);
        PersonOrStep told = of(fleet, List.of(review("a", "a1", "a2", "a3")));
        assertEquals(Duration.ofDays(5), step(told, PersonOrStep.Name.REVIEW).stood());
        assertEquals(List.of(new PersonOrStep.Part("both reviews out", false, Duration.ofDays(3), 1),
                new PersonOrStep.Part("clinic", true, Duration.ofDays(2), 1)), step(told, PersonOrStep.Name.REVIEW).parts());
        PersonOrStep.Step third = step(told, PersonOrStep.Name.ADJUDICATION);
        assertEquals(PersonOrStep.Name.ADJUDICATION, told.most().orElseThrow().name());
        assertEquals(new PersonOrStep.Part("desk", true, Duration.ofDays(6), 1), third.parts().getLast());
        assertTrue(told.says().getFirst().startsWith("Most of the time went to the step \"Adjudication\""));
        assertEquals("Only desk was waited for at this step, so person and step cannot be told apart.", told.says().get(1));
    }

    @Test
    void whereNobodyWasAskedToAdjudicateThatIsSaid() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 13).decided(12, "Archive mail").done(12);
        fleet.asked("a2", "clinic", 13).decided(12, "Reply needed").done(12);
        PersonOrStep told = of(fleet, List.of(review("a", "a1", "a2")));
        assertEquals("nobody asked", step(told, PersonOrStep.Name.ADJUDICATION).parts().getFirst().label());
        assertEquals("For most of it nobody was asked to adjudicate.", told.says().get(1));
    }

    /** The critics' case: one person keeps up, the other answered three quickly and lets nine lie. */
    @Test
    void whoLetsThingsLieIsNamedAndNotWhoKeepsUp() {
        List<String> newer = whoLetsThingsLie(new Fleet("home", "desk", "lab"));
        assertTrue(newer.stream().noneMatch(line -> line.startsWith("Older station software")), newer.toString());
        List<String> older = whoLetsThingsLie(new Fleet("home", "desk", "lab").older());
        assertEquals(newer, older.subList(0, newer.size()));
        assertEquals(List.of("Older station software does not tell when it asked, so those waits are counted from when the services had"
                + " recommended. If desk was off then, its person was asked later."), older.subList(newer.size(), older.size()));
    }

    private static List<String> whoLetsThingsLie(Fleet fleet) {
        List<String> needs = new ArrayList<>();
        double[] quick = {0.2, 0.3, 0.4};
        for (int i = 0; i < quick.length; i++) {
            fleet.asked("q" + i, "desk", 20).decided(20 - quick[i], "Archive mail");
            needs.add("q" + i);
        }
        for (int i = 0; i < 9; i++) {
            fleet.asked("o" + i, "desk", 6 + i);
            needs.add("o" + i);
        }
        double[] steady = {1, 1, 1.5, 2, 2};
        for (int i = 0; i < steady.length; i++) {
            fleet.asked("l" + i, "lab", 20).decided(20 - steady[i], "Archive mail");
            needs.add("l" + i);
        }
        PersonOrStep told = of(fleet, List.of(), needs.toArray(String[]::new));
        PersonOrStep.Step decision = step(told, PersonOrStep.Name.DECISION);
        assertTrue(decision.named());
        assertTrue(decision.verdict().getFirst().startsWith("It waits longer for desk: by more than a day and more than half as long again in 45 of "), decision.verdict().toString());
        return decision.verdict();
    }

    @Test
    void manyAtATimeIsToldBesideTheName() {
        Fleet fleet = new Fleet("home", "desk", "lab");
        List<String> needs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {                              // ten at once, half a day of work each
            fleet.asked("d" + i, "desk", 30).decided(30 - 0.5 * (i + 1) - 1, "Archive mail");
            fleet.asked("l" + i, "lab", 30 - i).decided(30 - i - 0.5, "Archive mail");
            needs.addAll(List.of("d" + i, "l" + i));
        }
        PersonOrStep.Step decision = step(of(fleet, List.of(), needs.toArray(String[]::new)), PersonOrStep.Name.DECISION);
        assertTrue(decision.verdict().get(1).startsWith("More wait for desk at a time, "), decision.verdict().toString());
    }

    @Test
    void withFewWaitsNobodyIsNamed() {
        Fleet fleet = new Fleet("home", "desk", "lab");
        fleet.asked("a", "desk", 30);
        fleet.asked("b", "desk", 29);
        fleet.asked("c", "lab", 30).decided(29.9, "Archive mail");
        PersonOrStep.Step decision = step(of(fleet, List.of(), "a", "b", "c"), PersonOrStep.Name.DECISION);
        assertEquals(List.of("There are too few to compare persons: 2 at desk, 1 at lab. 5 on each side are needed."), decision.verdict());
        assertFalse(decision.named());
    }

    private static PersonOrStep of(Fleet fleet, People people, List<DualReview> reviews, List<ProjectActivity.Need> needs) {
        Book book = new Book(List.of(new Project("p", "P", List.of(new ProjectActivity("x", "X", Optional.empty(), Set.of(), needs,
                reviews.stream().map(DualReview::id).toList(), "", Optional.empty())))), reviews, people);
        return PersonOrStep.of(Board.of(fleet.overview(), book, Seen.NOTHING, ZoneOffset.UTC), place -> true, true);
    }

    private static List<String> verdict(Fleet fleet, List<String> needs) {
        return step(of(fleet, List.of(), needs.toArray(String[]::new)), PersonOrStep.Name.DECISION).verdict();
    }

    /** Persons are compared by what held something up, and by nothing else that is with them. */
    @Test
    void whatNobodyWaitedForNamesNobody() {
        Fleet fleet = new Fleet("home", "desk", "lab", "north", "south");
        List<DualReview> reviews = new ArrayList<>();
        List<ProjectActivity.Need> needs = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            fleet.asked("d" + i, "desk", 20).decided(19, "Archive mail").done(17);
            fleet.asked("l" + i, "lab", 20).decided(19, "Mark as junk").done(17);
            fleet.asked("n" + i, "north", 18).decided(15, "Archive mail");
            reviews.add(review("r" + i, "d" + i, "l" + i, "n" + i));
            // It ended outside Kourier, and lab never answered.
            fleet.asked("od" + i, "desk", 20).decided(19, "Archive mail");
            fleet.asked("ol" + i, "lab", 20);
            reviews.add(new DualReview("o" + i, "o" + i, List.of("od" + i), List.of("ol" + i), List.of(), ago(60), Optional.of(ago(1))));
            // The two agreed, so nobody waits for what south was asked early.
            fleet.asked("sd" + i, "desk", 20).decided(19, "Archive mail");
            fleet.asked("sl" + i, "lab", 20).decided(19, "Archive mail");
            fleet.asked("ss" + i, "south", 20);
            reviews.add(review("s" + i, "sd" + i, "sl" + i, "ss" + i));
            // Only of lab's the activity needs that they are carried out.
            fleet.asked("cl" + i, "lab", 20).decided(19, "Archive mail").done(17);
            fleet.asked("cn" + i, "north", 20).decided(19, "Archive mail").done(17);
            fleet.asked("cd" + i, "desk", 20).decided(19, "Archive mail");
            needs.addAll(List.of(new ProjectActivity.Need("cl" + i, true), new ProjectActivity.Need("cn" + i, true),
                    new ProjectActivity.Need("cd" + i, false)));
        }
        PersonOrStep told = of(fleet, People.NONE, reviews, needs);
        assertEquals(List.of("No person stands out in 144 comparisons, so look at the step itself."), step(told, PersonOrStep.Name.REVIEW).verdict());
        assertEquals("Only north was waited for at this step, so person and step cannot be told apart.",
                step(told, PersonOrStep.Name.ADJUDICATION).verdict().getFirst());
        assertEquals(List.of("No person stands out in 36 comparisons, so look at the step itself."), step(told, PersonOrStep.Name.CARRY).verdict());
    }

    /** Both Macs of one person ask. Her waits are hers, and not nobody's. */
    @Test
    void twoStationsOfOnePersonAreOnePerson() {
        Fleet fleet = new Fleet("home", "desk", "laptop", "lab");
        List<ProjectActivity.Need> needs = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            fleet.asked("q" + i, i % 2 == 0 ? "desk" : "laptop", 40).decided(39.8, "Archive mail");
            fleet.asked("l" + i, "lab", 40).decided(38, "Archive mail");
            needs.addAll(List.of(new ProjectActivity.Need("q" + i, false), new ProjectActivity.Need("l" + i, false)));
        }
        for (int i = 0; i < 20; i++) {
            fleet.asked("o" + i, "desk", 30).also("laptop");
            needs.add(new ProjectActivity.Need("o" + i, false));
        }
        People people = new People(java.util.Map.of("desk", "Anna", "laptop", "anna", "lab", "Ben"), Optional.empty());
        PersonOrStep.Step decision = step(of(fleet, people, List.of(), needs), PersonOrStep.Name.DECISION);
        assertTrue(decision.verdict().getFirst().startsWith("It waits longer for Anna: "), decision.verdict().toString());
        assertEquals(List.of("Anna", "Ben"), decision.parts().stream().map(PersonOrStep.Part::label).toList());
        // Without the names it is not known whom those wait for.
        assertEquals(List.of("For 20 of 32 waits it is not known which person was waited for, so persons cannot be compared."),
                step(of(fleet, People.NONE, List.of(), needs), PersonOrStep.Name.DECISION).verdict());
    }

    @Test
    void whomToCompareIsNotKnownWhereSeveralAreAsked() {
        Fleet fleet = new Fleet("home", "desk", "lab");
        List<String> needs = new ArrayList<>(List.of("one"));
        fleet.asked("one", "desk", 20).decided(19, "Archive mail");
        for (int i = 0; i < 6; i++) {
            fleet.asked("o" + i, "desk", 30).also("lab");
            needs.add("o" + i);
        }
        assertEquals(List.of("For 6 of 7 waits it is not known which person was waited for, so persons cannot be compared."), verdict(fleet, needs));
    }

    /** One lets six lie for two months, and another has answered many a little slowly. */
    @Test
    void whoIsNamedIsTheSlowestAndNotTheBusiest() {
        Fleet fleet = new Fleet("home", "a", "b", "c");
        List<String> needs = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            fleet.asked("a" + i, "a", 60 - i).decided(60 - i - 2.5, "Archive mail");
            fleet.asked("c" + i, "c", 60 - i).decided(60 - i - 1, "Archive mail");
            needs.addAll(List.of("a" + i, "c" + i));
        }
        for (int i = 0; i < 6; i++) {
            fleet.asked("b" + i, "b", 60 - i);
            needs.add("b" + i);
        }
        assertEquals("It waits longer for b: by more than a day and more than half as long again in 300 of 300 comparisons with others.", verdict(fleet, needs).getFirst());
    }

    /** North was asked together with the reviewers and answered before both were in, so nobody waited for north. */
    @Test
    void whoAnsweredBeforeItWasNeededWasNotWaitedFor() {
        Fleet fleet = new Fleet("home", "desk", "lab", "north", "south");
        List<DualReview> reviews = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            for (String third : List.of("north", "south")) {
                String id = third + i;
                fleet.asked(id + 1, "desk", 20).decided(19, "Archive mail");
                fleet.asked(id + 2, "lab", 20).decided(15, "Mark as junk");
                fleet.asked(id + 3, third, third.equals("north") ? 20 : 15).decided(third.equals("north") ? 15.1 : 13, "Archive mail");
                reviews.add(review(id, id + 1, id + 2, id + 3));
            }
        }
        PersonOrStep told = of(fleet, reviews);
        assertEquals(List.of("Only south was waited for at this step, so person and step cannot be told apart."),
                step(told, PersonOrStep.Name.ADJUDICATION).verdict());
    }

    /** What was asked for again was out all the time, and whoever let the first message lie had it. */
    @Test
    void theTimeOfAReplacedMessageCounts() {
        Fleet fleet = new Fleet("home", "desk", "lab", "north", "south");
        fleet.asked("a1", "desk", 20).dismissed(6);
        fleet.asked("a3", "north", 6).decided(5, "Archive mail");
        fleet.asked("a2", "lab", 20).decided(5, "Archive mail");
        DualReview again = new DualReview("a", "a", List.of("a1", "a3"), List.of("a2"), List.of(), ago(60), Optional.empty());
        assertEquals(List.of(new PersonOrStep.Part("both reviews out", false, Duration.ofDays(15), 1)),
                step(of(fleet, List.of(again)), PersonOrStep.Name.REVIEW).parts());

        fleet.asked("b1", "desk", 40).decided(30, "Archive mail");
        fleet.asked("b2", "lab", 40).decided(30, "Mark as junk");
        fleet.asked("b3", "north", 30).dismissed(5);
        fleet.asked("b4", "south", 5);                              // the services had it for 14 minutes before that
        DualReview third = new DualReview("b", "b", List.of("b1"), List.of("b2"), List.of("b3", "b4"), ago(60), Optional.empty());
        PersonOrStep told = of(fleet, List.of(third));
        assertEquals(List.of(new PersonOrStep.Part("north", true, Duration.ofDays(25).minusMinutes(14), 1), new PersonOrStep.Part("south", true, Duration.ofDays(5), 1)),
                step(told, PersonOrStep.Name.ADJUDICATION).parts());
        assertTrue(told.says().stream().noneMatch(line -> line.contains("nobody was asked")), told.says().toString());

        // The first message still lies there unanswered, and does not count beside the one that took its place.
        fleet.asked("c3", "north", 30);
        fleet.asked("c4", "south", 20).decided(18, "Archive mail");
        DualReview beside = new DualReview("b", "b", List.of("b1"), List.of("b2"), List.of("c3", "c4"), ago(60), Optional.empty());
        assertEquals(List.of(new PersonOrStep.Part("north", true, Duration.ofDays(10).minusMinutes(14), 1), new PersonOrStep.Part("south", true, Duration.ofDays(2), 1)),
                step(of(fleet, List.of(beside)), PersonOrStep.Name.ADJUDICATION).parts());
    }

    /** Desk's message was replaced after a day, and nobody waited for desk since. That it lies there still does not make desk slow. */
    @Test
    void whoWasReplacedIsNotWaitedForAnyLonger() {
        Fleet fleet = new Fleet("home", "desk", "lab", "north", "south");
        List<DualReview> reviews = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            fleet.asked("d" + i, "desk", 30);
            fleet.asked("l" + i, "lab", 29).decided(28, "Archive mail");
            fleet.asked("o" + i, "lab", 30).decided(28, "Mark as junk");
            // North answers what south was asked in the place of, and that is no time in which nobody was asked.
            fleet.asked("n" + i, "north", 28).decided(10, "Archive mail");
            fleet.asked("s" + i, "south", 27).decided(26, "Archive mail");
            reviews.add(new DualReview("r" + i, "r" + i, List.of("d" + i, "l" + i), List.of("o" + i), List.of("n" + i, "s" + i), ago(60), Optional.empty()));
        }
        PersonOrStep told = of(fleet, reviews);
        PersonOrStep.Step step = step(told, PersonOrStep.Name.REVIEW);
        assertEquals(List.of("Too many of their waits have not ended with an answer, so persons cannot be compared."), step.verdict());
        assertEquals(List.of(new PersonOrStep.Part("both reviews out", false, Duration.ofDays(2 * 6), 6)), step.parts());
        assertEquals(List.of("south", "north"), step(told, PersonOrStep.Name.ADJUDICATION).parts().stream().map(PersonOrStep.Part::label).toList());
    }

    /** After an adjudicator dismissed it, nobody is asked until another one is. */
    @Test
    void afterADismissalNobodyIsAsked() {
        Fleet fleet = new Fleet("home", "desk", "lab", "north");
        fleet.asked("a1", "desk", 20).decided(19, "Archive mail");
        fleet.asked("a2", "lab", 20).decided(19, "Mark as junk");
        fleet.asked("a3", "north", 18).dismissed(16);
        PersonOrStep told = of(fleet, List.of(review("a", "a1", "a2", "a3")));
        assertEquals(List.of(new PersonOrStep.Part("nobody asked", false, Duration.ofDays(17).minusMinutes(14), 1),
                new PersonOrStep.Part("north", true, Duration.ofDays(2), 1)), step(told, PersonOrStep.Name.ADJUDICATION).parts());
    }

    /** Both reviews are in and cannot be compared, for one person dismissed it. Since then somebody would have to ask once more. */
    @Test
    void untilAnotherReviewIsAskedForNobodyIsAsked() {
        Fleet fleet = new Fleet("home", "desk", "lab", "north");
        fleet.asked("a1", "desk", 20).dismissed(18);
        fleet.asked("a2", "lab", 20).decided(15, "Mark as junk");
        PersonOrStep told = of(fleet, List.of(review("a", "a1", "a2")));
        assertEquals(List.of(new PersonOrStep.Part("nobody asked", false, Duration.ofDays(15), 1),
                new PersonOrStep.Part("lab", true, Duration.ofDays(3), 1), new PersonOrStep.Part("both reviews out", false, Duration.ofDays(2), 1)),
                step(told, PersonOrStep.Name.REVIEW).parts().stream().sorted(java.util.Comparator.comparing(PersonOrStep.Part::stood).reversed()).toList());
        assertEquals("For most of it nobody was asked for another review.", told.says().get(1));
        Board board = Board.of(fleet.overview(), new Book(List.of(new Project("p", "P", List.of(new ProjectActivity("x", "X", Optional.empty(), Set.of(),
                List.of(), List.of("a"), "", Optional.empty())))), List.of(review("a", "a1", "a2")), People.NONE), Seen.NOTHING, ZoneOffset.UTC);
        Call call = Call.next(board, board.projects()).calls().getFirst();
        assertEquals("Ask for another review: two cannot be compared", call.what());
        assertEquals(Optional.of(Duration.ofDays(15)), call.longest());
        // North is asked in the place of desk. Until then nobody was.
        fleet.asked("a4", "north", 10).decided(9, "Mark as junk");
        told = of(fleet, List.of(new DualReview("a", "a", List.of("a1", "a4"), List.of("a2"), List.of(), ago(60), Optional.empty())));
        assertTrue(step(told, PersonOrStep.Name.REVIEW).parts().contains(new PersonOrStep.Part("nobody asked", false, Duration.ofDays(5).minusMinutes(14), 1)),
                told.toString());
    }

    @Test
    void anItemWithoutTwoMessagesIsSaidToBeLeftOut() {
        Fleet fleet = new Fleet("desk", "lab");
        fleet.asked("a1", "lab", 9);
        DualReview half = new DualReview("a", "a", List.of("a1"), List.of(), List.of(), ago(60), Optional.empty());
        assertEquals(List.of("1 item is left out here, because it does not have a message for each review."), of(fleet, List.of(half)).says());
        assertEquals("2 items are left out here, because they do not have a message for each review.",
                of(fleet, List.of(half, review("b", "a1", "a1"))).says().getLast());
    }

    /** Twenty items have one message only, and it waits for lab. They are said to be left out, so nobody is named by them. */
    @Test
    void whatIsLeftOutNamesNobody() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        List<DualReview> reviews = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            fleet.asked("h" + i, "lab", 30);
            reviews.add(new DualReview("h" + i, "h" + i, List.of("h" + i), List.of(), List.of(), ago(60), Optional.empty()));
        }
        for (int i = 0; i < 5; i++) {
            fleet.asked("a" + i, "lab", 30).decided(28, "Archive mail");
            fleet.asked("b" + i, "clinic", 30).decided(28, "Archive mail");
            reviews.add(review("i" + i, "a" + i, "b" + i));
        }
        PersonOrStep told = of(fleet, reviews);
        assertFalse(step(told, PersonOrStep.Name.REVIEW).named(), told.toString());
        assertEquals("20 items are left out here, because they do not have a message for each review.", told.says().getLast());
        // The clinic is waited for in one of those that are left out, so it is not lab alone.
        fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a", "lab", 9).decided(3, "Archive mail");
        fleet.asked("b", "lab", 9).decided(5, "Archive mail");
        fleet.asked("c", "clinic", 9);
        told = of(fleet, List.of(review("i", "a", "b"), new DualReview("c", "c", List.of("c"), List.of(), List.of(), ago(60), Optional.empty())));
        assertEquals(List.of("In what is counted here, only lab was waited for at this step, so person and step cannot be told apart."),
                step(told, PersonOrStep.Name.REVIEW).verdict());
    }

    /**
     * Lab and ward are asked. Ward's Mac goes off, so the clinic is asked instead. How long ward was still waited for is not
     * known, and that time is not put down to lab.
     */
    @Test
    void whoWasReplacedBecauseTheirStationIsAwayIsLeftOut() {
        Fleet fleet = new Fleet("home", "lab", "ward", "clinic");
        List<DualReview> reviews = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            fleet.asked("a" + i, "lab", 30).decided(10, "Archive mail");
            fleet.asked("w" + i, "ward", 30);
            fleet.asked("c" + i, "clinic", 9).decided(8, "Archive mail");
            reviews.add(new DualReview("i" + i, "i" + i, List.of("a" + i), List.of("w" + i, "c" + i), List.of(), ago(60), Optional.empty()));
        }
        Book book = new Book(List.of(), reviews, People.NONE);
        Board all = Board.of(fleet.overview(), book, Seen.NOTHING, ZoneOffset.UTC);
        PersonOrStep before = PersonOrStep.of(all, place -> true, true);
        assertTrue(step(before, PersonOrStep.Name.REVIEW).parts().stream().noneMatch(part -> part.label().equals("lab")), before.toString());
        for (Seen seen : List.of(Seen.NOTHING, all.seen(Seen.NOTHING))) {
            PersonOrStep told = PersonOrStep.of(Board.of(fleet.away("ward").overview(), book, seen, ZoneOffset.UTC), place -> true, true);
            assertEquals(List.of(), told.steps());
            assertEquals(List.of("6 items are left out here, or counted only until ward was last read, because it was not read now."), told.says());
        }
    }

    /** Lab asked the services again, and answered later. Its Mac is off now, and the first wait does not stand for the second. */
    @Test
    void theWaitThatIsKnownIsNotTheOneThatCounts() {
        Fleet fleet = new Fleet("clinic", "lab");                   // the clinic's copy tells of the first wait only
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            fleet.asked("l" + i, "lab", 30).alsoNow("clinic").again(29, "lab").decided(9, "Archive mail");
            fleet.asked("c" + i, "clinic", 30).decided(25, "Archive mail");
            ids.addAll(List.of("l" + i, "c" + i));
        }
        PersonOrStep all = decisions(fleet, ids, false, Seen.NOTHING);
        assertEquals("lab", step(all, PersonOrStep.Name.DECISION).parts().getFirst().label(), all.toString());
        PersonOrStep told = decisions(fleet.away("lab"), ids, false, Seen.NOTHING);
        assertFalse(step(told, PersonOrStep.Name.DECISION).named(), told.toString());
        assertEquals(List.of("How long 6 of the waits lasted is not known now, so persons cannot be compared."),
                step(told, PersonOrStep.Name.DECISION).verdict());
        assertEquals("6 items are left out here, or counted only until lab was last read, because it was not read now.", told.says().getLast());
    }

    private static PersonOrStep decisions(Fleet fleet, List<String> ids, boolean finished, Seen seen) {
        Book book = needs(ids, finished);
        return PersonOrStep.of(Board.of(fleet.overview(), book, seen, ZoneOffset.UTC), place -> true, true);
    }

    private static Book needs(List<String> ids, boolean finished) {
        return new Book(List.of(new Project("p", "P", List.of(new ProjectActivity("x", "X", Optional.empty(), Set.of(),
                ids.stream().map(one -> new ProjectActivity.Need(one, finished)).toList(), List.of(), "", Optional.empty())))), List.of(), People.NONE);
    }

    /**
     * Lab and the clinic are alike. Lab's Mac is off, and lab alone tells when it asked its person. Of lab only what still
     * lasts is left then, which makes lab seem slow, or lab seems to be asked nothing.
     */
    @Test
    void whoseStationIsAwayIsNotCompared() {
        Fleet fleet = new Fleet("home", "lab", "clinic");
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            fleet.asked("l" + i, "lab", 40 - i).decided(39 - i, "Archive mail");
            fleet.asked("c" + i, "clinic", 40 - i).decided(39 - i, "Archive mail");
            ids.addAll(List.of("l" + i, "c" + i));
        }
        for (int open : new int[] {0, 6}) {
            for (int i = 0; i < open; i++) {
                fleet.asked("o" + i, "lab", 4);
                ids.add("o" + i);
            }
            Seen seen = Board.of(fleet.back("lab").overview(), needs(ids, false), Seen.NOTHING, ZoneOffset.UTC).seen(Seen.NOTHING);
            PersonOrStep told = decisions(fleet.away("lab"), ids, false, seen);
            PersonOrStep.Step step = step(told, PersonOrStep.Name.DECISION);
            assertFalse(step.named());
            assertEquals(List.of("How long 12 of the waits lasted is not known now, so persons cannot be compared."), step.verdict());
            assertEquals((12 + open) + " items are left out here, or counted only until lab was last read, because it was not read now.", told.says().getLast());
            assertEquals(List.of(PersonOrStep.Name.DECISION), told.steps().stream().map(PersonOrStep.Step::name).toList(), "not put down to the services");
        }
    }

    /** Both reviews are in. That one's station is away changes nothing of how long they took, where that is known. */
    @Test
    void whatIsInStaysCountedWhenAStationIsAway() {
        Fleet fleet = new Fleet("home", "lab", "clinic");
        fleet.asked("a1", "lab", 20).also("home").decided(18, "Archive mail");
        fleet.asked("a2", "clinic", 20).decided(15, "Archive mail");
        List<DualReview> reviews = List.of(review("a", "a1", "a2"));
        Book book = new Book(List.of(), reviews, People.NONE);
        Board all = Board.of(fleet.overview(), book, Seen.NOTHING, ZoneOffset.UTC);
        PersonOrStep before = PersonOrStep.of(all, place -> true, true);
        PersonOrStep after = PersonOrStep.of(Board.of(fleet.away("lab").overview(), book, all.seen(Seen.NOTHING), ZoneOffset.UTC), place -> true, true);
        assertEquals(Duration.ofDays(5), step(before, PersonOrStep.Name.REVIEW).stood());
        assertEquals(before.steps().stream().map(PersonOrStep.Step::parts).toList(), after.steps().stream().map(PersonOrStep.Step::parts).toList());
        // Of the other one it is not known, and so it is left out, and not put down to the services.
        after = PersonOrStep.of(Board.of(fleet.back("lab").away("clinic").overview(), book, all.seen(Seen.NOTHING), ZoneOffset.UTC), place -> true, true);
        assertEquals(List.of("1 item is left out here, or counted only until clinic was last read, because it was not read now."), after.says());
    }

    /** Lab and the clinic are both asked. While lab is away, it is not the clinic alone that is waited for. */
    @Test
    void whoIsAskedAtTwoStationsIsNotTheOneThatIsRead() {
        Fleet fleet = new Fleet("home", "lab", "clinic");
        fleet.asked("k", "lab", 9).also("clinic");
        Seen seen = Board.of(fleet.overview(), needs(List.of("k"), false), Seen.NOTHING, ZoneOffset.UTC).seen(Seen.NOTHING);
        for (String away : List.of("lab", "clinic")) {
            PersonOrStep told = decisions(fleet.away(away), List.of("k"), false, seen);
            assertEquals(List.of(new PersonOrStep.Part("one of several persons", false, Duration.ofDays(9), 1)), told.steps().getFirst().parts(), away);
            fleet.back(away);
        }
    }

    /** Lab carried it out, and its Mac is off now. The other stations never hear that, and it is not waited for. */
    @Test
    void whatWasCarriedOutIsNotWaitedForWhenItsStationIsAway() {
        Fleet fleet = new Fleet("home", "lab");
        fleet.asked("k", "lab", 9).also("home").decided(8, "Archive mail").done(6);
        Seen seen = Board.of(fleet.overview(), needs(List.of("k"), true), Seen.NOTHING, ZoneOffset.UTC).seen(Seen.NOTHING);
        PersonOrStep told = decisions(fleet.away("lab"), List.of("k"), true, seen);
        assertEquals(List.of(new PersonOrStep.Part("lab", true, Duration.ofDays(2), 1)), step(told, PersonOrStep.Name.CARRY).parts());
    }

    /** Desk's Mac is off. What is with desk is not said to be with the services, nor with desk since. */
    @Test
    void whatAStationThatIsAwayMayHaveIsNotToldOf() {
        Fleet fleet = new Fleet("home", "desk", "lab");
        fleet.asked("a", "desk", 9).alone();
        fleet.asked("b", "desk", 9);
        fleet.asked("c", "lab", 2);
        List<ProjectActivity.Need> needs = List.of(new ProjectActivity.Need("a", false), new ProjectActivity.Need("b", false), new ProjectActivity.Need("c", false));
        Book book = new Book(List.of(new Project("p", "P", List.of(new ProjectActivity("x", "X", Optional.empty(), Set.of(), needs, List.of(), "",
                Optional.empty())))), List.of(), People.NONE);
        Board away = Board.of(fleet.away("desk").overview(), book, Seen.NOTHING, ZoneOffset.UTC);
        PersonOrStep told = PersonOrStep.of(away, place -> true, true);
        assertEquals(List.of(PersonOrStep.Name.DECISION), told.steps().stream().map(PersonOrStep.Step::name).toList());
        assertEquals(List.of(new PersonOrStep.Part("lab", true, Duration.ofDays(2), 1)), told.steps().getFirst().parts());
        assertEquals("2 items are left out here, or counted only until desk was last read, because it was not read now.", told.says().getLast());
        // What was seen earlier counts, until then.
        Seen seen = Board.of(fleet.back("desk").overview(), book, Seen.NOTHING, ZoneOffset.UTC).seen(Seen.NOTHING);
        told = PersonOrStep.of(Board.of(fleet.away("desk").overview(), book, seen, ZoneOffset.UTC), place -> true, true);
        assertEquals(List.of(PersonOrStep.Name.DECISION), told.steps().stream().map(PersonOrStep.Step::name).toList());
        assertEquals(new PersonOrStep.Part("desk", true, Duration.ofDays(9), 1), told.steps().getFirst().parts().getFirst());
    }

    /** A message that can take no answer any more had been asked of somebody all the same. */
    @Test
    void whoWasAskedIsKnownOfWhatStopped() {
        Fleet fleet = new Fleet("home", "desk", "lab");
        List<String> needs = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            fleet.asked("d" + i, "desk", 20).limited();
            fleet.asked("l" + i, "lab", 20).decided(19, "Archive mail");
            needs.addAll(List.of("d" + i, "l" + i));
        }
        assertTrue(verdict(fleet, needs).stream().noneMatch(line -> line.contains("not known which person")), verdict(fleet, needs).toString());
    }

    /** Desk's waits are longer than lab's. But those of which it is not known whose they are may be lab's, and then desk's are not. */
    @Test
    void nobodyIsNamedWhereWhatIsNotKnownCouldTurnItRound() {
        Fleet fleet = new Fleet("home", "desk", "lab");
        List<String> needs = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            fleet.asked("d" + i, "desk", 40).decided(37, "Archive mail");
            fleet.asked("l" + i, "lab", 40).decided(39, "Archive mail");
            needs.addAll(List.of("d" + i, "l" + i));
        }
        assertTrue(verdict(fleet, needs).getFirst().startsWith("It waits longer for desk: "));
        for (int i = 0; i < 7; i++) {
            fleet.asked("o" + i, "desk", 30).also("lab");
            needs.add("o" + i);
        }
        assertEquals(List.of("For 7 of 31 waits it is not known which person was waited for, so persons cannot be compared."), verdict(fleet, needs));
    }

    @Test
    void whoWasAskedTooSeldomIsNamedAsThat() {
        Fleet fleet = new Fleet("home", "desk", "lab", "clinic");
        List<String> needs = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            fleet.asked("d" + i, "desk", 40).decided(39, "Archive mail");
            fleet.asked("l" + i, "lab", 40).decided(39, "Archive mail");
            needs.addAll(List.of("d" + i, "l" + i));
        }
        for (int i = 0; i < 4; i++) {
            fleet.asked("c" + i, "clinic", 40);
            needs.add("c" + i);
        }
        List<String> told = verdict(fleet, needs);
        assertTrue(told.getFirst().startsWith("No person stands out in ") && told.getFirst().endsWith(" comparisons."), told.toString());
        assertEquals("To tell about a person 5 waits are needed, and clinic has 4.", told.get(1));
    }

    /** Desk is longer in two of three comparisons, which names nobody. But nearly all of the time is desk's. */
    @Test
    void theStepIsNotBlamedWhereOnePersonHasTheTime() {
        Fleet fleet = new Fleet("home", "desk", "lab");
        List<String> needs = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            fleet.asked("l" + i, "lab", 60).decided(59, "Archive mail");
            fleet.asked("o" + i, "desk", 60);
            needs.addAll(List.of("l" + i, "o" + i));
        }
        for (int i = 0; i < 6; i++) {
            fleet.asked("q" + i, "desk", 60).decided(59.5, "Archive mail");
            needs.add("q" + i);
        }
        assertEquals(List.of("No person stands out in 216 comparisons."), verdict(fleet, needs));
    }

    /** The longest of several steps need not have most of the time. */
    @Test
    void mostIsMoreThanHalf() {
        Fleet fleet = new Fleet("home", "desk", "lab");
        fleet.asked("a", "desk", 14).decided(9, "Archive mail").done(5);
        fleet.arrived("b", "lab", 3);
        PersonOrStep told = of(fleet, People.NONE, List.of(), List.of(new ProjectActivity.Need("a", true), new ProjectActivity.Need("b", false)));
        assertEquals("No step took most of the time. The longest was the step \"Decision\": 5 d of 12 d.", told.says().getFirst());
    }

    /** With persons who are all alike somebody is named only now and then, and a slow one is found most of the time. */
    @Test
    void theRuleSeldomAccusesAndMostlyFinds() {
        Random chance = new Random(20261231);
        int accused = 0;
        int few = 0;
        int found = 0;
        for (int run = 0; run < 200; run++) {
            accused += named(chance, 8, 1.5, 1.5) == null ? 0 : 1;
            few += named(chance, 5, 10, 10) == null ? 0 : 1;
            found += "desk".equals(named(chance, 8, 8, 1)) ? 1 : 0;
        }
        assertTrue(accused <= 24, "named somebody " + accused + " times of 200, though all were alike");
        assertTrue(few <= 24, "named somebody " + few + " times of 200, though all were alike and took ten days for each of five");
        assertTrue(found >= 160, "found the slow one " + found + " times of 200");
    }

    private static String named(Random chance, int each, double desk, double lab) {
        Fleet fleet = new Fleet("home", "desk", "lab");
        List<String> needs = new ArrayList<>();
        for (String station : List.of("desk", "lab")) {
            for (int i = 0; i < each; i++) {
                String id = station + i;
                double asked = Math.max(desk, lab) < 9 ? 14 - i : 90 * chance.nextDouble();
                double length = (station.equals("desk") ? desk : lab) * Math.exp(chance.nextGaussian() * 0.8);
                Fleet.Kourier kourier = fleet.asked(id, station, asked);
                if (length < asked) {
                    kourier.decided(asked - length, "Archive mail");
                }
                needs.add(id);
            }
        }
        PersonOrStep.Step decision = step(of(fleet, List.of(), needs.toArray(String[]::new)), PersonOrStep.Name.DECISION);
        return decision.named() ? decision.verdict().getFirst().contains(" for desk") ? "desk" : "lab" : null;
    }
}
