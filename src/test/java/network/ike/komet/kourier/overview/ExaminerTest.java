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
package network.ike.komet.kourier.overview;

import network.ike.komet.kourier.overview.model.Doer;
import network.ike.komet.kourier.overview.model.Listing;
import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.ProcessText;
import network.ike.komet.kourier.overview.model.Standing;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.kourier.curator.view.CuratorClient;
import network.ike.kourier.curator.view.CuratorException;
import network.ike.kourier.curator.view.Desk;
import network.ike.kourier.plugin.StationAddress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a station is asked for a kourier a person opened, and what may be told of it. */
class ExaminerTest {

    static final String KOURIER = "11111111-2222-3333-4444-555555555555";
    static final StationAddress DESK = new StationAddress("localhost", "desk", true);
    private static final StationAddress STUDIO = new StationAddress("studio.local", "studio", false);
    private static final Instant NOON = Instant.parse("2026-12-31T12:00:00Z");

    private final List<String> ran = new ArrayList<>();

    /** Gives an invented message of a kourier with some entries. */
    private CuratorClient.Answer message(List<String> line, int round, int commits) {
        ran.add(line.getLast());
        return new CuratorClient.Answer(0, DemoMail.message(KOURIER, "An invented message", "Sam Ortiz <sam@example.org>", NOON, round, commits), "");
    }

    static Passage.Act act(int minute, String word, String role, boolean person, String... values) {
        return new Passage.Act(NOON.plusSeconds(60L * minute), word, true, Optional.of(new Doer("desk", role, person)), List.of(values), "");
    }

    static Passage.Act moved(int minute, String list) {
        return new Passage.Act(NOON.plusSeconds(60L * minute), "moved", true, Optional.empty(), List.of(), list);
    }

    private static Passage.Step step(String id, Passage.State state, String how) {
        return new Passage.Step(id, state, Optional.empty(), how);
    }

    static Tracked kourier(Standing standing, int entries, String decision, String how, String word, List<Passage.Act> trail,
                                   StationAddress... stations) {
        Listing listing = new Listing(KOURIER, "An invented message", "Sam", standing, decision, entries, 40, 1, NOON);
        boolean over = standing == Standing.SETTLED;
        Passage way = new Passage(KOURIER, ProcessText.of("process: k:MailTriage\n  task decide: Person decides\n"), List.of(
                step(Passage.DECIDE, over ? Passage.State.DONE : Passage.State.HERE, how),
                step(Passage.CARRY, over ? Passage.State.HERE : Passage.State.AHEAD, "")), over ? "A note." : "", decision, word,
                Optional.of(over ? "Done" : ""), Optional.of(over), trail);
        List<Tracked.Copy> copies = Arrays.stream(stations).map(station -> new Tracked.Copy(station, listing)).toList();
        return new Tracked(listing, copies, copies, Optional.of(way), List.of(), Optional.empty(), List.of(), List.of(), false, false);
    }

    static final List<Passage.Act> ASKED = List.of(act(0, "arrived", "mail-adapter", false), act(3, "recommended", "scoring", false, "Archive mail"),
            act(4, "asked-person", "kernel", false), moved(4, "waiting"));

    static List<Passage.Act> and(Passage.Act... more) {
        return Stream.concat(ASKED.stream(), Stream.of(more)).toList();
    }

    private void refuses(Executable asked) {
        String said = assertThrows(CuratorException.class, asked).getMessage();
        assertTrue(said.endsWith("The Kourier Overview only reads."), said);
        assertEquals(List.of(), ran, "the station is not asked");
    }

    /** One with a kourier open. */
    private static Examiner opened(Tracked kourier, CuratorClient.Runner runner) {
        Examiner examiner = new Examiner(Path.of("/home/of/nobody"), runner);
        examiner.open(kourier);
        return examiner;
    }

    /** The panes of the Kourier plugin can decide, mark as done, load pictures from servers and name safe senders. */
    @Test
    void noWordThatWritesReachesAStation() {
        Examiner examiner = opened(kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", ASKED, DESK, STUDIO), (line, input) -> message(line, 1, 3));
        CuratorClient client = examiner.client();
        for (StationAddress station : List.of(DESK, STUDIO)) {
            refuses(() -> client.decide(station, KOURIER, List.of("accept", KOURIER), ""));
            refuses(() -> client.decide(station, KOURIER, List.of("dismiss"), ""));
            refuses(() -> client.decide(station, KOURIER, List.of("choose", "archive-mail"), ""));
            refuses(() -> client.decide(station, KOURIER, List.of("ask-again", KOURIER), "a reason"));
            refuses(() -> client.pictures(station, KOURIER, true));
            refuses(() -> client.safeSender(station, "sam@example.org"));
            refuses(() -> client.removeSafeSender(station, "sam@example.org"));
            refuses(() -> client.waiting(station));
            // The client of older builds has no method for this one.
            assertThrows(IOException.class, () -> examiner.run(client.commandLine(station, List.of("curator-done", KOURIER)), ""));
            assertEquals(List.of(), ran);
        }
    }

    @Test
    void theWordsThatReadReachTheStation() throws Exception {
        Examiner examiner = opened(kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", ASKED, DESK, STUDIO), (line, input) -> message(line, 1, 3));
        examiner.client().message(DESK, KOURIER);
        examiner.client().pictures(DESK, KOURIER, false);
        examiner.client().message(STUDIO, KOURIER);
        assertEquals(3, ran.size());
        assertTrue(ran.getLast().endsWith("'curator-message' '" + KOURIER + "'"), ran.getLast());
    }

    /** The question whether the person may see it stands before every word, so that no pane can pass it by. */
    @Test
    void nothingIsAskedForAKourierThatIsNotOpenOrMayNotBeSeen() {
        Examiner examiner = new Examiner(Path.of("/home/of/nobody"), (line, input) -> message(line, 1, 3));
        CuratorClient client = examiner.client();
        refuses(() -> client.message(DESK, KOURIER));
        refuses(() -> client.pictures(DESK, KOURIER, false));
        examiner.open(kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", ASKED, DESK));
        refuses(() -> client.message(DESK, "99999999-2222-3333-4444-555555555555"));
        examiner.open(kourier(Standing.SETTLED, 5, "Archive mail", "accepted", "", List.of(), DESK).withoutAnswer());
        refuses(() -> client.message(DESK, KOURIER));
        refuses(() -> client.pictures(DESK, KOURIER, false));
        examiner.shut();
        refuses(() -> client.process(DESK, KOURIER));
    }

    /** The process is that of the card, so the station is not asked, and nobody is told that they can mark it done. */
    @Test
    void theProcessIsGivenFromWhatTheCardKnows() throws Exception {
        Examiner examiner = new Examiner(Path.of("/home/of/nobody"), (line, input) -> message(line, 1, 3));
        Tracked decided = kourier(Standing.SETTLED, 7, "Mark as junk", "chose", "junk", and(act(9, "chose", "curator", true, "Mark as junk")), DESK);
        assertThrows(CuratorException.class, () -> examiner.client().process(DESK, KOURIER), "none is open");
        examiner.open(decided);
        examiner.client().process(DESK, KOURIER);                   // it can be read, by an older build too
        JsonNode process = JsonMapper.builder().build().readTree(Examiner.process(decided));
        assertEquals("junk", process.path("took").path("word").asString());
        for (String beside : List.of("personCanSayDone", "trail", "note")) {
            assertFalse(process.has(beside), beside);
        }
        assertFalse(process.toString().contains("chose") || process.toString().contains("\"how\""), process.toString());
        assertThrows(CuratorException.class, () -> examiner.client().process(DESK, "99999999-2222-3333-4444-555555555555"));
        assertEquals(List.of(), ran);
    }

    /** What one of two reviews answered is told by the number of entries as well as by its name. */
    @Test
    void anAnswerThatIsHiddenIsInNothingThatIsOpened() throws Exception {
        List<Tracked> answers = List.of(
                kourier(Standing.SETTLED, 5, "Archive mail", "accepted", "archive", and(act(9, "accepted", "curator", true, "Archive mail"),
                        act(10, "decided", "kernel", false, "Archive mail"), moved(10, "decided")), DESK),
                kourier(Standing.SETTLED, 8, "Mark as junk", "chose", "junk", and(act(9, "chose", "curator", true, "Mark as junk"),
                        act(10, "returned-choice", "kernel", false, "Mark as junk"), act(11, "accepted-own-choice", "curator", false, "Mark as junk"),
                        act(11, "decided", "kernel", false, "Mark as junk"), moved(11, "decided")), DESK));
        List<String> told = new ArrayList<>();
        for (Tracked answered : answers) {
            Tracked hidden = answered.withoutAnswer();
            assertTrue(hidden.hidden());
            Examiner examiner = opened(hidden, (line, input) -> message(line, 2, answered.listing().entries()));
            assertEquals(Optional.empty(), examiner.refusal(hidden));
            Desk.Waiting given = Examiner.told(hidden, examiner.message(hidden).message());
            assertEquals(1, given.round());
            assertEquals(3, given.commits(), "as it was when the person was asked");
            assertEquals(List.of(), given.suggestions());
            told.add(given + Examiner.process(hidden));
        }
        assertEquals(told.getFirst(), told.getLast());
        assertFalse(told.getFirst().contains("junk") || told.getFirst().contains("\"took\""), told.getFirst());
    }

    /**
     * Where the station does not tell what was done to a review, it may have been answered: older software puts a person's pick
     * before them once more. That it is not opened tells no answer, because it is said of one that nobody answered too.
     */
    @Test
    void aReviewWhoseWayIsNotKnownIsNotOpened() {
        for (boolean read : new boolean[] {true, false}) {
            for (Tracked one : List.of(kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", List.of(), DESK),
                    kourier(Standing.WAITING_FOR_CURATOR, 5, "", "", "", List.of(), DESK),
                    kourier(Standing.SETTLED, 5, "Archive mail", "accepted", "", List.of(), DESK))) {
                Tracked review = (read ? one : new Tracked(one.listing(), one.copies(), one.telling(), Optional.empty(), one.waits(),
                        one.now(), one.choices(), one.hindrances(), false, false)).withoutAnswer();
                String why = read ? Examiner.OLDER : Examiner.NOT_READ;
                Examiner examiner = opened(review, (line, input) -> message(line, 2, 5));
                assertEquals(Optional.of(why), examiner.refusal(review));
                assertEquals(why, assertThrows(CuratorException.class, () -> examiner.message(review)).getMessage());
                assertEquals(List.of(), ran);
                assertEquals(Optional.empty(), examiner.refusal(one), "nothing is hidden of one that is no review");
            }
        }
    }

    /** An answer can come after the card read. The station's numbers have it, and what the card knows has not. */
    @Test
    void onlyWhatTheCardKnowsOfAReviewIsCounted() {
        Tracked review = kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", ASKED, DESK).withoutAnswer();
        assertFalse(review.hidden());
        Desk.Waiting given = waiting(3, 8);
        assertEquals(3, Examiner.told(review, given).commits());
        assertEquals(1, Examiner.told(review, given).round());
        Tracked other = kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", ASKED, DESK);
        assertEquals(8, Examiner.told(other, given).commits(), "nothing is hidden of another one");
        assertEquals(3, Examiner.told(other, given).round());
    }

    private static Desk.Waiting waiting(int round, int commits) {
        return new Desk.Waiting(KOURIER, "S", "Sam", NOON, "", false, Optional.empty(), round, commits, List.of());
    }

    @Test
    void theNextStationIsAskedWhenOneDoesNotGiveTheMessage() throws Exception {
        Tracked both = kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", ASKED, DESK, STUDIO);
        Examiner examiner = opened(both, (line, input) -> line.contains("desk")
                ? new CuratorClient.Answer(1, "", "Station desk has no curator service.") : message(line, 1, 3));
        assertEquals(STUDIO, examiner.message(both).station());

        String why = assertThrows(CuratorException.class, () -> opened(both, (line, input) -> line.contains("desk")
                ? new CuratorClient.Answer(2, "", "Usage: kourier --station <name> ...") : new CuratorClient.Answer(255, "", "timed out"))
                .message(both)).getMessage();
        assertEquals("desk (this Mac) has older Kourier software, which does not give a message.\nstudio.local could not be reached over ssh.\ntimed out",
                why);
        why = assertThrows(CuratorException.class, () -> opened(both, (line, input) -> line.contains("desk")
                ? new CuratorClient.Answer(1, "", "This station holds no kourier " + KOURIER + ".") : new CuratorClient.Answer(0, "{\"text\": \"a word of it", ""))
                .message(both)).getMessage();
        assertFalse(why.contains("a word of it") || why.contains(KOURIER), why);
    }

    /** A person goes on to another kourier while a station is asked: no other station is asked then. */
    @Test
    void whatIsNoLongerWantedIsAskedOfNoOtherStation() {
        Tracked both = kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", ASKED, DESK, STUDIO);
        assertThrows(CuratorException.class, () -> opened(both, (line, input) -> {
            ran.add(line.getLast());
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for the command.");
        }).message(both));
        assertTrue(Thread.interrupted());
        assertEquals(1, ran.size());
    }
}
