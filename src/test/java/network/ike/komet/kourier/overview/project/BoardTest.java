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
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.Place;
import network.ike.komet.kourier.overview.model.Stage;
import network.ike.komet.kourier.overview.model.Tracked;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static network.ike.komet.kourier.overview.project.Fleet.ago;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What follows from the projects a person made and from where the kouriers are. */
class BoardTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 4);

    private static DualReview review(String id, String first, String second, String... third) {
        return new DualReview(id, "Item " + id, first.isEmpty() ? List.of() : List.of(first), second.isEmpty() ? List.of() : List.of(second),
                List.of(third), ago(30), Optional.empty());
    }

    private static ProjectActivity activity(String id, Set<String> after, List<ProjectActivity.Need> needs, String... reviews) {
        return new ProjectActivity(id, "Activity " + id, Optional.empty(), after, needs, List.of(reviews), "", Optional.empty());
    }

    private static Book book(List<ProjectActivity> activities, DualReview... reviews) {
        return new Book(List.of(new Project("p", "Pilot", activities)), List.of(reviews), People.NONE);
    }

    private static Board board(Fleet fleet, Book book) {
        return Board.of(fleet.overview(), book, Seen.NOTHING, ZoneOffset.UTC);
    }

    private static ReviewNow.State state(Board board, String id) {
        return board.review(id).orElseThrow().state();
    }

    private static final String CHOOSE = "Ask for a review, or choose the message that did";

    private static List<String> lines(Board board) {
        return Call.next(board, board.projects()).calls().stream().map(call -> call.who() + " | " + call.what() + " | " + call.count()).toList();
    }

    @Test
    void aDualReviewGoesFromTwoReviewsToOneAnswer() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).decided(3, "Archive mail");
        fleet.asked("a2", "clinic", 5).decided(1, "Archive mail");
        fleet.asked("b1", "lab", 5).decided(4, "Archive mail");
        fleet.asked("b2", "clinic", 5).decided(2, "Reply needed");
        fleet.asked("c1", "lab", 5).decided(4, "Archive mail");
        fleet.asked("c2", "clinic", 5).decided(3, "Reply needed");
        fleet.asked("c3", "desk", 2).decided(1, "Reply needed");
        fleet.asked("d1", "lab", 5).decided(4, "Archive mail");
        fleet.asked("d2", "clinic", 5);
        Board board = board(fleet, new Book(List.of(), List.of(review("a", "a1", "a2"), review("b", "b1", "b2"), review("c", "c1", "c2", "c3"),
                review("d", "d1", "d2"), review("e", "", "")), People.NONE));
        assertEquals(ReviewNow.State.SAME, state(board, "a"));
        assertEquals(List.of(new Adjudication(Adjudication.DECISION, Finding.SAME, "Archive mail", "taken as it is", Optional.of(ago(1)))),
                board.review("a").orElseThrow().points());
        assertTrue(board.review("a").orElseThrow().sameAsServices());
        assertEquals(ReviewNow.State.TO_ADJUDICATE, state(board, "b"));
        assertEquals("", board.review("b").orElseThrow().points().getFirst().outcome());
        assertEquals(ReviewNow.State.ADJUDICATED, state(board, "c"));
        assertEquals("as the second", board.review("c").orElseThrow().points().getFirst().as());
        assertEquals(ReviewNow.State.IN_REVIEW, state(board, "d"));
        assertEquals(List.of(), board.review("d").orElseThrow().points());
        assertEquals(ReviewNow.State.IN_REVIEW, state(board, "e"));
    }

    /** KEC's ruling: a reviewer sees nothing of the other review before both are in. Others see who is in, and no answer. */
    @Test
    void whileAReviewIsOutNoAnswerIsToldToAnybody() {
        for (String answer : List.of("Archive mail", "Mark as junk", "Defer mail", "dismiss")) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            Fleet.Kourier first = fleet.asked("a1", "lab", 5);
            if (answer.equals("dismiss")) {
                first.dismissed(3);
            } else {
                first.decided(3, answer);
            }
            fleet.asked("a2", "clinic", 5);
            Board board = board(fleet, new Book(List.of(), List.of(review("a", "a1", "a2")), People.NONE));
            assertEquals(0, board.leftOut());
            Tracked shown = board.overview().kouriers().stream().filter(one -> one.listing().kourier().equals("a1")).findFirst().orElseThrow();
            assertEquals(Place.HIDDEN, shown.place(), answer);
            assertEquals("", shown.listing().decision());
            assertEquals(List.of(), shown.choices());
            assertEquals(List.of(), shown.hindrances());
            Passage way = shown.passage().orElseThrow();
            assertEquals("", way.decision());
            assertEquals(List.of("arrived", "recommended", "asked-person", "moved", Passage.RESPONDED), way.trail().stream().map(Passage.Act::act).toList());
            assertEquals(List.of(), way.trail().getLast().values());
            assertEquals(Optional.of(new Doer("lab", "curator", true)), way.trail().getLast().by());
            assertFalse(board.review("a").orElseThrow().first().orElseThrow().tracked().orElseThrow().toString().contains("Mark as junk"));
            assertEquals(List.of(), board.overview().choices());
        }
        // Once both are in, all is told again.
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).decided(3, "Mark as junk");
        fleet.asked("a2", "clinic", 5).decided(2, "Archive mail");
        assertEquals(2, board(fleet, new Book(List.of(), List.of(review("a", "a1", "a2")), People.NONE)).overview().choices().size());
    }

    /** The plan of 2026-12-30: "Before the merge an author sees neither the other's work nor that the other has finished." */
    @Test
    void aReviewerIsNotToldThatTheOtherReviewIsIn() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).decided(3, "Archive mail");
        fleet.asked("a2", "desk", 5);
        Book book = book(List.of(activity("r", Set.of(), List.of(), "a")), review("a", "a1", "a2"));
        Board board = board(fleet, book);
        assertEquals(1, board.leftOut());
        assertEquals(List.of("a2"), board.overview().kouriers().stream().map(one -> one.listing().kourier()).toList());
        assertTrue(board.review("a").orElseThrow().conceals(board.review("a").orElseThrow().first().orElseThrow()));
        assertEquals(List.of("The person at desk | Review | 1"), lines(board));

        // The same when the reviewer has answered and the other has not.
        Fleet other = new Fleet("desk", "lab", "clinic");
        other.asked("a1", "lab", 5);
        other.asked("a2", "desk", 5).decided(1, "Archive mail");
        assertEquals(List.of("a2"), board(other, book).overview().kouriers().stream().map(one -> one.listing().kourier()).toList());
        assertEquals(List.of(), lines(board(other, book)));

        // As long as it is not known who gives the second review, it may be whoever looks.
        Fleet early = new Fleet("desk", "lab", "clinic");
        early.asked("a1", "lab", 5).decided(3, "Archive mail");
        early.arrived("a2", "clinic", 0.01);
        assertEquals(1, board(early, book).leftOut());

        // Who leads and gives no review sees who is in, and may say so where their own station is not on this machine only.
        Book leads = new Book(book.projects(), book.reviews(), new People(Map.of(), Optional.of(Set.of())));
        assertEquals(0, board(fleet, leads).leftOut());
        Book elsewhere = new Book(book.projects(), book.reviews(), new People(Map.of(), Optional.of(Set.of("lab"))));
        assertEquals(List.of("a1"), board(fleet, elsewhere).overview().kouriers().stream().map(one -> one.listing().kourier()).toList());
    }

    @Test
    void twoAnswersOnlyCountAsIndependentWhereNothingSpeaksAgainstIt() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).decided(3, "Archive mail");
        fleet.asked("a2", "clinic", 5).decided(1, "Archive mail");
        fleet.asked("b1", "lab", 5).decided(3, "Archive mail");
        fleet.asked("b2", "lab", 5).decided(1, "Archive mail");
        DualReview late = new DualReview("late", "Late", List.of("a1"), List.of("a2"), List.of(), ago(2), Optional.empty());
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2"), review("b", "b1", "b2"), late, review("one", "a1", "a1")), People.NONE);
        Board board = board(fleet, book);
        assertTrue(board.review("a").orElseThrow().independent());
        assertEquals(List.of(), board.review("a").orElseThrow().cautions());
        assertFalse(board.review("b").orElseThrow().independent());
        assertTrue(board.review("b").orElseThrow().cautions().getFirst().endsWith("not independent: The person at lab."));
        assertFalse(board.review("late").orElseThrow().independent());
        assertEquals(ReviewNow.State.NOT_COMPARED, state(board, "one"));
        // Two stations of one person are one person, once somebody has said so.
        Board named = board(fleet, new Book(List.of(), book.reviews(), new People(Map.of("lab", "Anna", "clinic", " anna "), Optional.empty())));
        assertFalse(named.review("a").orElseThrow().independent());
    }

    /** Two persons who both defer have reviewed nothing. */
    @Test
    void deferredReviewsAreNoAgreement() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).decided(3, "Defer mail");
        fleet.asked("a2", "clinic", 5).decided(1, "Defer mail");
        Book book = book(List.of(activity("r", Set.of(), List.of(), "a")), review("a", "a1", "a2"));
        Board board = board(fleet, book);
        assertEquals(ReviewNow.State.NOT_COMPARED, state(board, "a"));
        assertEquals(ActivityNow.State.BLOCKED, board.projects().getFirst().activities().getFirst().state());
        assertEquals(List.of("You | Ask for another review: two cannot be compared | 1"), lines(board));
        assertFalse(board.review("a").orElseThrow().quiet());
        // Another kourier is put in the place of one of them, and then of the other.
        fleet.asked("a3", "lab", 0.5).decided(0.4, "Archive mail");
        fleet.asked("a4", "clinic", 0.5).decided(0.3, "Archive mail");
        DualReview again = new DualReview("a", "Item", List.of("a1", "a3"), List.of("a2", "a4"), List.of(), ago(0.6), Optional.empty());
        assertEquals(ReviewNow.State.SAME, state(board(fleet, book.with(again)), "a"));
    }

    /** A person who is away has a Mac that is off, and that is no fault of the services. */
    @Test
    void aStationThatIsNotReadIsNotTakenForAStuckKourier() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a", "lab", 5).alone();
        fleet.asked("b", "lab", 4);
        Book book = book(List.of(activity("x", Set.of(), List.of(new ProjectActivity.Need("a", false), new ProjectActivity.Need("b", false)))));
        Board before = board(fleet, book);
        assertEquals(List.of("The person at lab | Decision | 2"), lines(before));
        Seen seen = before.seen(Seen.NOTHING);
        assertEquals(Set.of("lab"), seen.kourier("a").askedAt());

        Overview away = fleet.away("lab").overview();
        Board now = Board.of(away, book, seen, ZoneOffset.UTC);
        assertEquals(ActivityNow.State.GOING, now.projects().getFirst().activities().getFirst().state());
        Call call = Call.next(now, now.projects()).calls().getFirst();
        assertEquals(Call.Kind.STATION, call.kind());
        assertEquals("lab", call.who());
        assertEquals(2, call.count());
        assertEquals(Optional.of(Duration.ofDays(5)), call.longest());
        assertEquals(seen, now.seen(seen), "what was seen stays while the station is away");
        // Nothing was seen of them before, and it is still not said that no station has them.
        assertEquals(KourierNow.What.NOT_READ, Board.of(away, book, Seen.NOTHING, ZoneOffset.UTC).kouriers().get("a").what());
        // With all stations read, a kourier that none has is a mistake in the project.
        Book wrong = book(List.of(activity("x", Set.of(), List.of(new ProjectActivity.Need("nowhere", false)))));
        assertEquals(ActivityNow.State.BLOCKED, board(fleet.back("lab"), wrong).projects().getFirst().activities().getFirst().state());
    }

    /** What was done stays done, though its station is away or gives its way no more. */
    @Test
    void whatWasDoneStaysDone() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a", "lab", 5).alone().decided(4, "Archive mail").done(3);
        fleet.asked("a1", "lab", 5).alone().decided(4, "Archive mail");
        fleet.asked("a2", "clinic", 5).decided(3, "Archive mail");
        Book book = book(List.of(activity("x", Set.of(), List.of(new ProjectActivity.Need("a", true)), "r")), review("r", "a1", "a2"));
        Board before = board(fleet, book);
        assertEquals(ActivityNow.State.DONE, before.projects().getFirst().activities().getFirst().state());
        Seen seen = before.seen(Seen.NOTHING);
        Board now = Board.of(fleet.away("lab").overview(), book, seen, ZoneOffset.UTC);
        assertEquals(ActivityNow.State.DONE, now.projects().getFirst().activities().getFirst().state());
        assertEquals(seen, now.seen(seen));
    }

    @Test
    void anActivityWaitsForThoseBeforeItAndNeedsWhatItSays() {
        Fleet fleet = new Fleet("desk", "lab");
        fleet.asked("a", "lab", 5).decided(4, "Archive mail");
        fleet.asked("b", "lab", 5).decided(4, "Delegate mail");
        ProjectActivity hand = new ProjectActivity("hand", "Write it", Optional.of(TODAY.minusDays(1)), Set.of(), List.of(), List.of(), "Dana", Optional.empty());
        ProjectActivity last = new ProjectActivity("last", "Publish", Optional.of(TODAY.plusDays(2)), Set.of("hand", "decided"), List.of(), List.of(), "", Optional.empty());
        Book book = book(List.of(activity("decided", Set.of(), List.of(new ProjectActivity.Need("a", false))),
                activity("finished", Set.of(), List.of(new ProjectActivity.Need("a", true))),
                activity("delegated", Set.of(), List.of(new ProjectActivity.Need("b", false))), hand, last));
        Board board = board(fleet, book);
        ProjectNow project = board.projects().getFirst();
        assertEquals(List.of(ActivityNow.State.DONE, ActivityNow.State.GOING, ActivityNow.State.BLOCKED, ActivityNow.State.BY_HAND, ActivityNow.State.WAITS),
                project.activities().stream().map(ActivityNow::state).toList());
        assertEquals(1, project.done());
        assertTrue(project.activity("hand").orElseThrow().late());
        assertEquals("hand", project.nextDue().orElseThrow().activity().id());
        assertEquals(Optional.of(TODAY.minusDays(1)), project.activity("hand").orElseThrow().due());
        assertEquals(1, project.activity("hand").orElseThrow().behind());
        // What is late comes first, and what waits for something else is not to be done yet.
        assertEquals(List.of("Dana | Do by hand: Write it | 1", "The person at lab | Carrying it out | 1",
                "You | Change what needs a kourier that was dismissed, deferred or delegated | 1"), lines(board));
        Book done = book.with(book.projects().getFirst().with(hand.done(Optional.of(ago(0)))));
        assertEquals(ActivityNow.State.BY_HAND, board(fleet, done).projects().getFirst().activity("last").orElseThrow().state());
    }

    /** One line for a person and a task, however many activities wait; and none for a wait that is no longer than usual. */
    @Test
    void whoIsAskedForManyThingsIsOneLine() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        for (int i = 0; i < 4; i++) {
            fleet.asked("over" + i, "lab", 20).decided(19, "Archive mail").done(18);
        }
        fleet.asked("a", "lab", 6);
        fleet.asked("b", "lab", 0.9);
        fleet.asked("c", "clinic", 1.9);
        ProjectActivity.Need a = new ProjectActivity.Need("a", false);
        Book book = book(List.of(activity("x", Set.of(), List.of(a, new ProjectActivity.Need("b", false))), activity("y", Set.of(), List.of(a)),
                activity("z", Set.of(), List.of(new ProjectActivity.Need("c", false)))));
        Call.Next next = Call.next(board(fleet, book), board(fleet, book).projects());
        assertEquals(1, next.calls().size());
        Call call = next.calls().getFirst();
        assertEquals("The person at lab", call.who());
        assertEquals(2, call.count(), "one kourier that two activities need is one");
        assertEquals(List.of("Activity x (Pilot)", "Activity y (Pilot)"), call.holds().stream().map(Call.Held::name).toList());
        assertEquals("1 d  (4)", call.usual());
        assertEquals(1, next.onTheirWay());
        // Shortly before its due day everything an activity waits for is worth a line.
        Project project = book.projects().getFirst();
        ProjectActivity z = project.activity("z").orElseThrow();
        Book soon = book.with(project.with(new ProjectActivity("z", z.name(), Optional.of(TODAY.plusDays(2)), Set.of(), z.kouriers(), List.of(), "", Optional.empty())));
        assertEquals("The person at clinic", Call.next(board(fleet, soon), board(fleet, soon).projects()).calls().getFirst().who());
    }

    @Test
    void nobodyAskedAndNobodyToAdjudicateAreForWhoLeads() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).decided(4, "Archive mail");
        fleet.asked("a2", "clinic", 5).decided(3, "Reply needed");
        fleet.asked("b1", "lab", 0.1);
        Book book = book(List.of(activity("x", Set.of(), List.of(), "a", "b")), review("a", "a1", "a2"), review("b", "b1", ""));
        assertEquals(List.of("You | Ask somebody to adjudicate | 1", "You | " + CHOOSE + " | 1"), lines(board(fleet, book)));
        fleet.asked("a3", "lab", 0.5);
        DualReview asked = review("a", "a1", "a2", "a3");
        Board board = board(fleet, book.with(asked));
        assertTrue(board.review("a").orElseThrow().cautions().getFirst().contains("a person who gave one of the two reviews"));
        assertEquals(List.of("You | " + CHOOSE + " | 1"), lines(board), "half a day is no delay");
    }

    /** The list, its order, the number of entries and the ways are the same whatever a person answered, and whether it was carried out. */
    @Test
    void nothingThatIsShownDependsOnAHiddenAnswer() {
        List<String> told = new ArrayList<>();
        for (String answer : List.of("Archive mail", "Archive mail, done", "Mark as junk", "Mark as junk, done", "Defer mail", "Delegate mail", "dismiss")) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            fleet.asked("long", "lab", 9);
            Fleet.Kourier first = fleet.asked("a1", "lab", 5);
            fleet.asked("a2", "clinic", 5);
            fleet.asked("short", "lab", 1);
            if (answer.equals("dismiss")) {
                first.dismissed(3);
            } else {
                first.decided(3, answer.replace(", done", ""));
            }
            if (answer.endsWith("done")) {
                first.done(2);
            }
            Board board = board(fleet, book(List.of(activity("x", Set.of(), List.of(), "a")), review("a", "a1", "a2")));
            told.add(board.overview().kouriers() + "\n" + board.projects() + "\n" + board.reviews() + "\n" + lines(board));
        }
        told.forEach(one -> assertEquals(told.getFirst(), one));
    }

    private static final List<String> ANSWERS = List.of("Archive mail", "Mark as junk", "Defer mail", "dismiss");

    private static void answer(Fleet.Kourier kourier, double days, String answer) {
        if (answer.equals("dismiss")) {
            kourier.dismissed(days);
        } else {
            kourier.decided(days, answer);
        }
    }

    static String all(Board board) {
        return board.overview().kouriers() + "\n" + board.projects() + "\n" + board.reviews() + "\n" + lines(board);
    }

    private static Book labs(DualReview review) {
        return new Book(List.of(new Project("p", "Pilot", List.of(activity("x", Set.of(), List.of(), review.id())))), List.of(review),
                new People(Map.of(), Optional.of(Set.of("lab"))));
    }

    /** Both messages are asked of lab and of the clinic. Lab asks the services again: that is no answer, and shows nothing of it. */
    @Test
    void whoAskedTheServicesAgainHasNotAnswered() {
        List<String> told = new ArrayList<>();
        for (String clinic : List.of("nothing", "Archive mail", "dismiss")) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            Fleet.Kourier first = fleet.asked("a1", "lab", 7).also("clinic");
            fleet.asked("a2", "clinic", 7).also("lab");
            Seen seen = board(fleet, labs(review("a", "a1", "a2"))).seen(Seen.NOTHING);
            first.asksAgain(5);
            if (!clinic.equals("nothing")) {
                answer(first.at("clinic"), 3, clinic);
            }
            Board board = Board.of(fleet.overview(), labs(review("a", "a1", "a2")), seen, ZoneOffset.UTC);
            assertEquals(Set.of("a1", "a2"), board.review("a").orElseThrow().concealed(), clinic);
            told.add(shown(board));
        }
        told.forEach(one -> assertEquals(told.getFirst(), one));
    }

    /** Both messages may be lab's. Lab asks the services again, and they decide without a person. Lab still has not answered. */
    @Test
    void whatTheServicesDecideAfterAskingAgainIsNotAnswered() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        Fleet.Kourier first = fleet.asked("a1", "lab", 7).also("clinic");
        fleet.asked("a2", "clinic", 7).also("lab");
        Book book = labs(review("a", "a1", "a2"));
        Seen seen = board(fleet, book).seen(Seen.NOTHING);
        String told = "";
        for (int reading = 0; reading < 4; reading++) {
            if (reading == 1) {
                first.asksAgain(3).byServices(2, "Archive mail");
            }
            Board board = Board.of(fleet.overview(), book, seen, ZoneOffset.UTC);
            assertEquals(Set.of("a1", "a2"), board.review("a").orElseThrow().concealed(), "reading " + reading);
            assertTrue(told.isEmpty() || told.equals(shown(board)), "reading " + reading);
            told = shown(board);
            seen = board.seen(seen);
        }
    }

    /** Lab asked again on its own review. The clinic is away when it is asked then, and answers. That it was asked comes with the answer. */
    @Test
    void afterAskingAgainAStationThatIsAwayMayHaveAsked() {
        List<String> told = new ArrayList<>();
        for (String clinic : List.of("nothing", "Archive mail", "dismiss")) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            Fleet.Kourier first = fleet.asked("a1", "lab", 7);
            fleet.asked("a2", "clinic", 7);
            Book book = labs(review("a", "a1", "a2"));
            Seen seen = board(fleet, book).seen(Seen.NOTHING);
            first.asksAgain(5);
            if (!clinic.equals("nothing")) {
                answer(first.at("clinic"), 3, clinic);
            }
            Board board = Board.of(fleet.away("clinic").overview(), book, seen, ZoneOffset.UTC);
            assertEquals(Set.of("a1", "a2"), board.review("a").orElseThrow().concealed(), clinic);
            told.add(shown(board));
        }
        told.forEach(one -> assertEquals(told.getFirst(), one));
    }

    /** Lab gave its review, and it stays told of as lab's when the clinic answers the same message later. */
    @Test
    void whatAReviewerAnsweredStaysTheirs() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        Fleet.Kourier first = fleet.asked("a1", "lab", 7).also("clinic");
        fleet.asked("a2", "clinic", 7).also("lab");
        first.decided(5, "Archive mail");
        Book book = labs(review("a", "a1", "a2"));
        Board before = board(fleet, book);
        assertEquals(Set.of("a2"), before.review("a").orElseThrow().concealed());
        first.at("clinic").decided(3, "Mark as junk");
        Board after = Board.of(fleet.overview(), book, before.seen(Seen.NOTHING), ZoneOffset.UTC);
        assertEquals(Set.of("a2"), after.review("a").orElseThrow().concealed());
        assertEquals(Set.of("lab"), after.review("a").orElseThrow().first().orElseThrow().whose());
    }

    /** A station is away whose person was asked. The time it was read is kept, also where another station asks too. */
    @Test
    void whenAStationWasReadLastIsKept() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("k", "lab", 7).also("clinic");
        Book book = book(List.of(activity("x", Set.of(), List.of(new ProjectActivity.Need("k", false)))));
        Seen seen = board(fleet, book).seen(Seen.NOTHING);
        java.time.Instant read = ago(2);
        Seen.OfKourier was = seen.kourier("k");
        Seen older = new Seen(Map.of("k", new Seen.OfKourier(was.decidedAt(), was.finishedAt(), was.askedAt(), was.askedSince(), Optional.of(read),
                was.answeredAt(), was.answers(), was.asked(), was.over())), Map.of());
        Seen now = Board.of(fleet.away("clinic").overview(), book, older, ZoneOffset.UTC).seen(older);
        assertEquals(Set.of("lab", "clinic"), now.kourier("k").askedAt());
        assertEquals(Optional.of(read), now.kourier("k").readAt());
    }

    /** What the pages give a reviewer, who is told of a part that is left out only that it is. */
    static String shown(Board board) {
        return board.overview().kouriers() + "\n" + board.leftOut() + "\n" + lines(board) + "\n" + board.reviews().stream().map(review -> review.state()
                + " " + review.cautions() + " " + review.concealed() + " " + java.util.stream.Stream.of(review.first(), review.second())
                        .flatMap(Optional::stream).filter(part -> !review.conceals(part)).toList()).toList();
    }

    private static Book leads(DualReview... reviews) {
        return new Book(List.of(), List.of(reviews), new People(Map.of(), Optional.of(Set.of())));
    }

    /** The clinic answers and goes away before the desk heard of it, and the desk asks its own person still. */
    @Test
    void whatWasAnsweredStaysSoWhileAnotherStationStillAsks() {
        List<String> told = new ArrayList<>();
        for (String answer : ANSWERS) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            fleet.asked("a1", "lab", 7);
            answer(fleet.asked("a2", "clinic", 7).also("desk").unaware("desk").unaware("lab"), 3, answer);
            Book book = book(List.of(activity("x", Set.of(), List.of(), "a")), review("a", "a1", "a2"))
                    .with(new People(Map.of(), Optional.of(Set.of())));
            Seen seen = board(fleet, book).seen(Seen.NOTHING);
            Board board = Board.of(fleet.away("clinic").overview(), book, seen, ZoneOffset.UTC);
            assertTrue(board.kouriers().get("a2").over(), answer);
            assertEquals(Set.of("clinic"), board.kouriers().get("a2").whose(), answer);
            assertEquals(List.of("The person at lab | Review | 1"), lines(board), answer);
            assertTrue(Board.of(fleet.overview(), book, board.seen(seen), ZoneOffset.UTC).kouriers().get("a2").over(), "the next reading too");
            told.add(all(board));
        }
        told.forEach(one -> assertEquals(told.getFirst(), one));
    }

    /** My message is asked at my station and at another one, so who gives it is open. Mine goes away, and nothing changes. */
    @Test
    void whatWasAskedAtMyStationIsMineWhileItIsAway() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 7).also("clinic");
        Fleet.Kourier other = fleet.asked("a2", "clinic", 7);
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), new People(Map.of(), Optional.of(Set.of("desk", "lab"))));
        Board before = board(fleet, book);
        assertEquals(Set.of("a1", "a2"), before.review("a").orElseThrow().concealed());
        Seen seen = before.seen(Seen.NOTHING);
        fleet.away("lab");
        Board away = Board.of(fleet.overview(), book, seen, ZoneOffset.UTC);
        assertEquals(Set.of("lab", "clinic"), away.kouriers().get("a1").whose());
        assertEquals(Set.of("a1", "a2"), away.review("a").orElseThrow().concealed());
        other.decided(1, "Archive mail");
        assertEquals(shown(away), shown(Board.of(fleet.overview(), book, away.seen(seen), ZoneOffset.UTC)));
        // Once the person there asked the services again, it is the clinic's alone.
        Fleet later = new Fleet("desk", "lab", "clinic");
        later.asked("a1", "lab", 7).again(2, "clinic");
        later.asked("a2", "clinic", 7);
        assertEquals(Set.of("clinic"), Board.of(later.away("lab").overview(), book, seen, ZoneOffset.UTC).kouriers().get("a1").whose());
    }

    /** Each station asks its own person, so both reviewers are asked for both. Who answers first must not be told. */
    @Test
    void whereBothAreAskedOfBothNothingTellsThatOneIsIn() {
        People lab = new People(Map.of(), Optional.of(Set.of("lab")));
        for (boolean later : List.of(false, true)) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            Fleet.Kourier first = fleet.asked("a1", "lab", 7).also("clinic");
            Fleet.Kourier second = fleet.asked("a2", "clinic", 7).also("lab");
            Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), lab);
            Board none = board(fleet, book);
            assertEquals(Set.of("a1", "a2"), none.review("a").orElseThrow().concealed());
            second.decided(2, "Mark as junk");
            Board one = Board.of(fleet.overview(), book, later ? none.seen(Seen.NOTHING) : Seen.NOTHING, ZoneOffset.UTC);
            assertEquals(Set.of("lab", "clinic"), one.kouriers().get("a2").asked());
            assertEquals(shown(none), shown(one));
            first.picked(0.01, "Archive mail");
            assertEquals(Set.of("a2"), board(fleet, book).review("a").orElseThrow().concealed(), "I have given the first one");
        }
    }

    /** The other message is with the services, or at a station that is away. Its answer may be the first that tells whose it is. */
    @Test
    void theOtherReviewIsNotToldOfBeforeAnybodyWasAskedForIt() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 7);
        fleet.arrived("a2", "clinic", 0.01);
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), new People(Map.of(), Optional.of(Set.of("lab"))));
        assertEquals(Set.of("a2"), board(fleet, book).review("a").orElseThrow().concealed());
        assertEquals(Set.of("a2"), board(fleet.away("clinic"), book).review("a").orElseThrow().concealed());
    }

    /** I was not asked yet, and the other message is asked of me too. */
    @Test
    void whatIsAskedOfMeTooIsNotToldOfWhileMineIsOpen() {
        List<String> told = new ArrayList<>();
        for (boolean in : List.of(false, true)) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            fleet.arrived("a1", "lab", 0.01);
            Fleet.Kourier other = fleet.asked("a2", "clinic", 7).also("lab");
            if (in) {
                other.decided(2, "Archive mail");
            }
            Board board = board(fleet, new Book(List.of(), List.of(review("a", "a1", "a2")), new People(Map.of(), Optional.of(Set.of("lab")))));
            assertEquals(Set.of("a2"), board.review("a").orElseThrow().concealed());
            told.add(shown(board));
        }
        assertEquals(told.getFirst(), told.getLast());
    }

    /** I was not asked yet. That the services decided the other one alone must not bring it back. */
    @Test
    void whatTheServicesDecidedAloneIsNotToldOfEither() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.arrived("a1", "lab", 0.01);
        Fleet.Kourier other = fleet.asked("a2", "clinic", 7);
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), new People(Map.of(), Optional.of(Set.of("lab"))));
        assertEquals(Set.of("a2"), board(fleet, book).review("a").orElseThrow().concealed());
        other.byServices(1, "Archive mail");
        assertEquals(Set.of("a2"), board(fleet, book).review("a").orElseThrow().concealed());
    }

    /** A station may give its list and no way. Then it tells of no answer what came of it. */
    @Test
    void withoutItsWayEachAnswerLooksTheSame() {
        List<String> told = new ArrayList<>();
        for (String answer : ANSWERS) {
            Fleet fleet = new Fleet("desk", "lab", "clinic").wayless("desk").wayless("lab").wayless("clinic");
            answer(fleet.asked("a1", "lab", 5), 3, answer);
            fleet.asked("a2", "clinic", 5);
            Book book = leads(review("a", "a1", "a2"));
            Board board = board(fleet, book);
            told.add(all(board) + Board.of(fleet.away("lab").overview(), book, board.seen(Seen.NOTHING), ZoneOffset.UTC).reviews());
        }
        told.forEach(one -> assertEquals(told.getFirst(), one));
    }

    /**
     * Where the stations do not tell what was done to a review, it can have a pick that is not recorded. Nothing tells how many
     * entries it has then, whether it was answered or not: a yes would have settled it.
     */
    @Test
    void theEntriesOfAReviewWhoseWayIsNotKnownAreNotTold() {
        for (boolean wayless : new boolean[] {true, false}) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            for (String station : List.of("desk", "lab", "clinic")) {
                if (wayless) {
                    fleet.wayless(station);
                } else {
                    fleet.trailless(station);
                }
            }
            fleet.asked("a1", "lab", 5).picked(1, "Mark as junk");
            fleet.asked("a2", "clinic", 5);
            fleet.asked("other", "lab", 5);
            List<Tracked> told = board(fleet, leads(review("a", "a1", "a2"))).overview().kouriers();
            assertEquals(3, told.size());
            for (Tracked one : told) {
                boolean review = !one.listing().kourier().equals("other");
                assertEquals(review, one.untraced());
                assertEquals(!review, one.listing().written() > 0);
                assertTrue(one.copies().stream().allMatch(copy -> !review == copy.listing().written() > 0), one.toString());
                assertTrue(one.telling().stream().allMatch(copy -> !review == copy.listing().written() > 0), one.toString());
                assertTrue(!review || one.hindrances().stream().noneMatch(hindrance -> hindrance.why().contains("entr")), one.hindrances().toString());
                assertFalse(one.passage().toString().contains("recording"), one.passage().toString());
            }
        }
    }

    /** No station lets the services decide alone today. Should one do so, it tells as little as a person's answer. */
    @Test
    void whatTheServicesDecideOnAReviewIsHiddenToo() {
        List<String> told = new ArrayList<>();
        for (String answer : List.of("Archive mail", "Mark as junk")) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            fleet.asked("a1", "lab", 5).byServices(1, answer);
            fleet.asked("a2", "clinic", 5);
            Overview shown = board(fleet, leads(review("a", "a1", "a2"))).overview();
            assertTrue(shown.kouriers().stream().filter(one -> one.listing().kourier().equals("a1")).findFirst().orElseThrow().hidden());
            told.add(shown.kouriers().toString());
        }
        assertEquals(told.getFirst(), told.getLast());
        assertFalse(told.getFirst().contains("decided"), told.getFirst());
    }

    /** The station where it was answered is too old to say by whom, and another one tells. */
    @Test
    void whoAnsweredIsKnownFromAnyStation() {
        for (String answer : ANSWERS) {
            Fleet fleet = new Fleet("desk", "lab", "clinic").trailless("lab");
            answer(fleet.asked("a1", "lab", 5), 3, answer);
            fleet.asked("a2", "clinic", 5);
            KourierNow told = board(fleet, leads(review("a", "a1", "a2"))).kouriers().get("a1");
            assertEquals(Set.of("lab"), told.whose(), answer);
            assertEquals(Set.of("lab"), told.asked(), answer);
        }
    }

    /** With the services is whatever was not decided yet: what was picked, and what they were asked again. */
    @Test
    void whatIsBeingRecordedLooksLikeAQuestionToTheServices() {
        List<String> told = new ArrayList<>();
        for (String answer : List.of("Archive mail", "Mark as junk", "again")) {
            Fleet fleet = new Fleet("desk", "lab", "clinic");
            Fleet.Kourier first = fleet.asked("a1", "lab", 5);
            if (answer.equals("again")) {
                first.asksAgain(0.01);
            } else {
                first.picked(0.01, answer);
            }
            fleet.asked("a2", "clinic", 5);
            told.add(all(board(fleet, leads(review("a", "a1", "a2")))));
        }
        told.forEach(one -> assertEquals(told.getFirst(), one));
    }

    /** That something was picked from the list has to be recorded, and a yes has not. */
    @Test
    void anAnswerThatIsNotRecordedYetIsHiddenToo() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).picked(0.01, "Mark as junk");
        fleet.asked("a2", "clinic", 5);
        Board board = board(fleet, new Book(List.of(), List.of(review("a", "a1", "a2")), People.NONE));
        Tracked shown = board.overview().kouriers().stream().filter(one -> one.listing().kourier().equals("a1")).findFirst().orElseThrow();
        assertEquals(Optional.of(Stage.RECOMMEND), shown.now().map(wait -> wait.stage()));
        assertFalse(shown.toString().contains("RECORD") || shown.toString().contains("Mark as junk"), shown.toString());
    }

    /** A message that another one replaced may have an answer, and that is one of the item too. */
    @Test
    void theAnswerOnAReplacedMessageIsHiddenToo() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 9).decided(3, "Mark as junk");
        fleet.asked("a3", "lab", 2);
        fleet.asked("a2", "desk", 5);
        DualReview review = new DualReview("a", "Item", List.of("a1", "a3"), List.of("a2"), List.of(), ago(30), Optional.empty());
        Book leads = new Book(List.of(), List.of(review), new People(Map.of(), Optional.of(Set.of())));
        assertFalse(board(fleet, leads).overview().kouriers().toString().contains("Mark as junk"));
        // Whoever gives the second review is told of neither.
        Board board = board(fleet, new Book(List.of(), List.of(review), People.NONE));
        assertEquals(List.of("a2"), board.overview().kouriers().stream().map(one -> one.listing().kourier()).toList());
        assertEquals(2, board.leftOut());
    }

    /** A person's other station is known by its name, and what is with one is with the other. */
    @Test
    void aStationWithThePersonsNameIsTheirsToo() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5);
        fleet.asked("a2", "clinic", 5).decided(1, "Archive mail");
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), new People(Map.of("desk", "Anna", "lab", " anna "), Optional.empty()));
        Board board = board(fleet, book);
        assertEquals(Set.of("desk", "lab"), board.mine());
        assertEquals(Set.of("a2"), board.review("a").orElseThrow().concealed());
        assertEquals(Set.of("desk"), Board.own(board.overview(), book.people()));
        // Where they said which stations are theirs, the name counts all the same.
        assertEquals(Set.of("desk", "lab"), board(fleet, book.with(new People(book.people().names(), Optional.of(Set.of("lab"))))).mine());
    }

    /** The person's own Mac is off, or its Kourier is, and the other review is still not told of. */
    @Test
    void whatIsMineStaysMineWhileMyStationIsAway() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5);
        fleet.asked("a2", "desk", 5).alone().decided(1, "Archive mail");
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), People.NONE);
        Board before = board(fleet, book);
        assertEquals(Set.of("a1"), before.review("a").orElseThrow().concealed());
        Seen seen = before.seen(Seen.NOTHING);
        assertEquals(Optional.of("desk"), seen.kourier("a2").answeredAt());
        Overview away = fleet.away("desk").overview();
        assertEquals(Set.of("a1"), Board.of(away, book, seen, ZoneOffset.UTC).review("a").orElseThrow().concealed());
        // Where nothing was seen before, either can be theirs.
        assertEquals(Set.of("a1", "a2"), Board.of(away, book, Seen.NOTHING, ZoneOffset.UTC).review("a").orElseThrow().concealed());
        assertEquals(Set.of(), Board.of(away, new Book(List.of(), book.reviews(), new People(Map.of(), Optional.of(Set.of()))), Seen.NOTHING,
                ZoneOffset.UTC).review("a").orElseThrow().concealed(), "who gives no review is told of both");
    }

    /** Asked again, the services can ask another person. The first one knows the item, and must not see that the other one answers. */
    @Test
    void whoAskedTheServicesAgainKnowsTheItem() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "desk", 5).again(3, "lab");
        fleet.asked("a2", "clinic", 5).decided(1, "Archive mail");
        Board board = board(fleet, new Book(List.of(), List.of(review("a", "a1", "a2")), People.NONE));
        assertEquals(Set.of("lab"), board.kouriers().get("a1").whose(), "who is asked now");
        assertEquals(Set.of("a1", "a2"), board.review("a").orElseThrow().concealed());
    }

    /** That a review came to nothing stays so while its station is away, and where a station asks that did not hear of it. */
    @Test
    void whatCameToNothingStaysSoWhileItsStationIsAway() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).alone().dismissed(3);
        fleet.asked("a2", "clinic", 5);
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), new People(Map.of(), Optional.of(Set.of())));
        Seen seen = board(fleet, book).seen(Seen.NOTHING);
        assertTrue(seen.kourier("a1").over());
        assertEquals(seen, seen(fleet.away("lab"), book, seen));
        assertTrue(Board.of(fleet.overview(), book, seen, ZoneOffset.UTC).kouriers().get("a1").over());
        fleet.back("lab").asked("a1", "lab", 1).alone();
        assertTrue(seen(fleet, book, seen).kourier("a1").over());
    }

    private static Seen seen(Fleet fleet, Book book, Seen before) {
        return Board.of(fleet.overview(), book, before, ZoneOffset.UTC).seen(before);
    }

    /** Two reviews that are in are compared when both stations can be read, and nobody is asked for another one until then. */
    @Test
    void twoThatAreInWaitForTheStationThatIsAway() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).alone().decided(3, "Archive mail");
        Fleet.Kourier second = fleet.asked("a2", "clinic", 5);
        Book book = book(List.of(activity("r", Set.of(), List.of(), "a")), review("a", "a1", "a2"));
        Seen seen = board(fleet, book).seen(Seen.NOTHING);
        second.decided(1, "Mark as junk");
        Board now = Board.of(fleet.away("lab").overview(), book, seen, ZoneOffset.UTC);
        assertEquals(ReviewNow.State.IN_REVIEW, state(now, "a"));
        assertFalse(now.review("a").orElseThrow().quiet());
        assertEquals(ActivityNow.State.GOING, now.projects().getFirst().activities().getFirst().state());
        assertEquals(List.of("lab | Was not read, so two reviews that are in cannot be compared yet | 1"), lines(now));
        assertEquals("Mark as junk", now.review("a").orElseThrow().second().orElseThrow().decision(), "nothing is hidden once both are in");
        assertEquals(ReviewNow.State.TO_ADJUDICATE, state(Board.of(fleet.back("lab").overview(), book, seen, ZoneOffset.UTC), "a"));
        // A station that belongs to the fleet no more will never tell.
        Fleet smaller = new Fleet("desk", "clinic");
        smaller.asked("a2", "clinic", 5).decided(1, "Mark as junk");
        assertEquals(ReviewNow.State.NOT_COMPARED, state(Board.of(smaller.overview(), book, seen, ZoneOffset.UTC), "a"));
    }

    /** No station can lift a limit, so whoever runs one can do nothing. */
    @Test
    void whatCanTakeNoAnswerIsForWhoLeads() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a", "lab", 5).limited();
        fleet.asked("b1", "lab", 5).limited();
        fleet.asked("b2", "clinic", 5).decided(4, "Archive mail");
        fleet.asked("c1", "lab", 5).decided(4, "Archive mail");
        fleet.asked("c2", "clinic", 5).decided(4, "Mark as junk");
        fleet.asked("c3", "desk", 3).limited();
        Board board = board(fleet, book(List.of(activity("x", Set.of(), List.of(new ProjectActivity.Need("a", false)), "b", "c")),
                review("b", "b1", "b2"), review("c", "c1", "c2", "c3")));
        assertEquals(Set.of("You | Change what needs a kourier that can take nothing more | 1",
                "You | Ask for another review: a message can take no answer any more | 1", "You | Ask somebody to adjudicate | 1"), Set.copyOf(lines(board)));
    }

    /** What two agreed on is not known any longer once one of them has changed the answer. */
    @Test
    void aChangedAnswerLeavesNothingThatStands() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).decided(3, "Archive mail");
        fleet.asked("a2", "clinic", 5).decided(2, "Archive mail");
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), People.NONE);
        Seen seen = board(fleet, book).seen(Seen.NOTHING);
        fleet.asked("a2", "clinic", 5).decided(1, "Mark as junk");
        ReviewNow now = Board.of(fleet.overview(), book, seen, ZoneOffset.UTC).review("a").orElseThrow();
        assertEquals(ReviewNow.State.SAME, now.state());
        assertEquals("", now.points().getFirst().outcome());
        assertFalse(now.sameAsServices());
        assertEquals(List.of("An answer was changed after both reviews were in. The first comparison stands."), now.cautions());
    }

    /** What they agreed on was compared earlier. What the one that can be read says now need not be that. */
    @Test
    void oneAnswerAloneDoesNotTellWhatTwoAgreedOn() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).alone().decided(3, "Archive mail");
        fleet.asked("a2", "clinic", 5).decided(2, "Archive mail");
        Book book = new Book(List.of(), List.of(review("a", "a1", "a2")), People.NONE);
        Seen seen = board(fleet, book).seen(Seen.NOTHING);
        fleet.away("lab").asked("a2", "clinic", 5).decided(1, "Mark as junk");
        ReviewNow now = Board.of(fleet.overview(), book, seen, ZoneOffset.UTC).review("a").orElseThrow();
        assertEquals(ReviewNow.State.SAME, now.state());
        assertEquals("", now.points().getFirst().outcome());
    }

    /** Somebody has to be asked since the last one who was asked gave no result, and not since both reviews were in. */
    @Test
    void afterADismissalAnotherAdjudicatorIsAskedFor() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 20).decided(19, "Archive mail");
        fleet.asked("a2", "clinic", 20).decided(19, "Mark as junk");
        fleet.asked("a3", "desk", 18).dismissed(3);
        Book book = book(List.of(activity("x", Set.of(), List.of(), "a")), review("a", "a1", "a2", "a3"));
        Board board = board(fleet, book);
        assertEquals(List.of("You | Ask somebody to adjudicate | 1"), lines(board));
        assertEquals(Optional.of(Duration.ofDays(3)), Call.next(board, board.projects()).calls().getFirst().longest());
        assertEquals(Optional.of(Duration.ofDays(3)), board.unasked(board.review("a").orElseThrow()));
    }

    /** What is usual is told of what somebody waited for, as persons are compared by it. */
    @Test
    void whatNobodyWaitedForIsNotUsual() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        List<DualReview> reviews = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            fleet.asked("a" + i, "lab", 30).decided(29, "Archive mail");
            fleet.asked("b" + i, "clinic", 30).decided(29, "Archive mail");
            fleet.asked("c" + i, "desk", 28).decided(8, "Archive mail");     // the two agreed, so nobody needed it
            reviews.add(review("r" + i, "a" + i, "b" + i, "c" + i));
        }
        fleet.asked("a", "lab", 30).decided(29, "Archive mail");
        fleet.asked("b", "clinic", 30).decided(29, "Mark as junk");
        fleet.asked("c", "desk", 5);
        reviews.add(review("r", "a", "b", "c"));
        Book book = book(List.of(activity("x", Set.of(), List.of(), "r")), reviews.toArray(DualReview[]::new));
        Call call = Call.next(board(fleet, book), board(fleet, book).projects()).calls().getFirst();
        assertEquals("The person at desk", call.who());
        assertEquals("None is over yet", call.usual());
    }

    /** Whoever was asked early to adjudicate has kept nobody waiting before both reviews were in. */
    @Test
    void anAdjudicatorIsWaitedForSinceBothReviewsAreIn() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 9).decided(8, "Archive mail");
        fleet.asked("a2", "clinic", 9).decided(2, "Mark as junk");
        fleet.asked("a3", "desk", 9);
        Book book = book(List.of(activity("x", Set.of(), List.of(), "a")), review("a", "a1", "a2", "a3"));
        Board board = board(fleet, book);
        assertEquals(Optional.of(Duration.ofDays(2)), board.length(board.kouriers().get("a3")));
        fleet.asked("b", "lab", 9);
        Book longer = book(List.of(activity("x", Set.of(), List.of(new ProjectActivity.Need("b", false)))));
        Seen seen = board(fleet, longer).seen(Seen.NOTHING);
        assertEquals(Optional.of(Duration.ofDays(9)), Board.of(fleet.away("lab").overview(), longer, seen, ZoneOffset.UTC)
                .length(board(fleet.back("lab"), longer).kouriers().get("b")));
    }

    /** The nearest due day can be that of what comes after. Then it is told whose it is, and the line is where that day puts it. */
    @Test
    void whatIsLateIsNamedAndComesFirst() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a", "lab", 5);
        fleet.asked("b", "clinic", 5);
        ProjectActivity first = new ProjectActivity("first", "First", Optional.of(TODAY.plusDays(9)), Set.of(),
                List.of(new ProjectActivity.Need("a", false)), List.of(), "", Optional.empty());
        ProjectActivity second = new ProjectActivity("second", "Second", Optional.of(TODAY.minusDays(10)), Set.of("first"), List.of(), List.of(), "",
                Optional.empty());
        ProjectActivity other = new ProjectActivity("other", "Other", Optional.of(TODAY.minusDays(1)), Set.of(),
                List.of(new ProjectActivity.Need("b", false)), List.of(), "", Optional.empty());
        List<Call> calls = Call.next(board(fleet, book(List.of(first, second, other))), board(fleet, book(List.of(first, second, other))).projects()).calls();
        assertEquals(List.of("The person at lab", "The person at clinic"), calls.stream().map(Call::who).toList());
        assertTrue(calls.getFirst().late());
        assertEquals(Optional.of(new Call.Held("p", "second", "Second (Pilot)")), calls.getFirst().dueOf());
        assertEquals(List.of("First (Pilot)"), calls.getFirst().holds().stream().map(Call.Held::name).toList());
        assertEquals(calls.getLast().holds(), calls.getLast().dueOf().stream().toList());
        // Only some are shown, so the one whose day it is comes first.
        List<ProjectActivity> many = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            many.add(new ProjectActivity("m" + i, "M" + i, i == 4 ? Optional.of(TODAY) : Optional.empty(), Set.of(),
                    List.of(new ProjectActivity.Need("a", false)), List.of(), "", Optional.empty()));
        }
        assertEquals(List.of("M4 (Pilot)", "M0 (Pilot)", "M1 (Pilot)", "M2 (Pilot)", "M3 (Pilot)"), Call.next(board(fleet, book(many)),
                board(fleet, book(many)).projects()).calls().getFirst().holds().stream().map(Call.Held::name).toList());
    }
}
