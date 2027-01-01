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

import network.ike.kourier.curator.view.CuratorClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which questions a station is asked, and what becomes of one that does not answer. */
class StationReaderTest {

    private static final String STATUS = "{\"version\":\"1\",\"running\":true,\"lastPassAt\":\"2026-12-31T10:00:00Z\","
            + "\"lastPassFailures\":[\"One failed.\"],\"deadLetters\":2,\"inFleet\":true,"
            + "\"services\":[{\"name\":\"Mail adapter\"},{\"name\":\"Scoring\"}]}";

    private final ExecutorService asking = Executors.newVirtualThreadPerTaskExecutor();
    private final ConcurrentLinkedQueue<List<String>> asked = new ConcurrentLinkedQueue<>();

    @AfterEach
    void end() {
        asking.shutdownNow();
    }

    private StationReader reader(CuratorClient.Runner runner) {
        CuratorClient.Runner noting = (line, input) -> {
            asked.add(line);
            return runner.run(line, input);
        };
        return new StationReader(new CuratorClient(Path.of("/home/of/nobody"), noting), noting);
    }

    private static CuratorClient.Answer said(String out) {
        return new CuratorClient.Answer(0, out, "");
    }

    private static String row(int kourier, String state, int commits) {
        return "{\"kourier\":\"00000000-0000-0000-0000-00000000000" + kourier + "\",\"subject\":\"S\",\"sender\":\"X\",\"state\":\"" + state
                + "\",\"disposition\":null,\"commits\":" + commits + ",\"hopBudget\":40,\"rounds\":1,\"heads\":1,"
                + "\"lastChange\":\"2026-12-31T10:00:0" + kourier + "Z\"}";
    }

    private static CuratorClient.Answer answer(List<String> line, String kouriers) {
        return switch (line.get(3)) {
            case "status" -> said(STATUS);
            case "kouriers" -> said(kouriers);
            case "curator-process" -> said("{\"kourier\":\"" + line.get(4) + "\",\"steps\":[],\"trail\":[{\"at\":"
                    + "\"2026-12-31T09:00:00Z\",\"act\":\"moved\",\"timed\":false,\"listed\":\"waiting\"}]}");
            default -> throw new AssertionError(line);
        };
    }

    private List<String> ways() {
        return asked.stream().filter(line -> line.contains("curator-process")).map(List::getLast)
                .map(kourier -> kourier.substring(kourier.length() - 1)).sorted().toList();
    }

    @Test
    void aStationIsAskedOnlyToTell() throws Exception {
        StationReading reading = reader((line, input) -> answer(line, "[" + row(1, "IN_DIALOG", 2) + "]"))
                .read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(List.of("curator-process", "kouriers", "status"), asked.stream().map(line -> line.get(3)).sorted().toList());
        StationStatus status = reading.status().orElseThrow();
        assertTrue(status.running());
        assertEquals(2, status.refused());
        assertEquals(List.of("One failed."), status.failures());
        assertEquals(java.util.Set.of("mail-adapter", "scoring"), status.roles());
        assertEquals(1, reading.passages().size());
    }

    @Test
    void theWaysOfTheOpenOnesAndOfTheDecidedOnesChangedLastAreRead() throws Exception {
        String rows = "[" + String.join(",", row(1, "SETTLED", 7), row(2, "WAITING_FOR_CURATOR", 3), row(3, "SETTLED", 7),
                row(4, "CLOSED_UNSETTLED", 7), row(5, "SET_ASIDE", 2)) + "]";
        StationReading reading = reader((line, input) -> answer(line, rows)).read(Answers.DESK, null, 2, java.util.Set.of(), asking, soFar -> { });
        assertEquals(List.of("2", "3", "4", "5"), ways());
        assertEquals(5, reading.kouriers().size(), "one that is not read further is still counted");
        assertEquals(1, Overview.of(java.time.Instant.now(), List.of(reading)).beyond());
        assertEquals(StationReading.Gaps.NONE, reading.gaps());
    }

    /** A project may need a kourier that was decided long ago. */
    @Test
    void theWaysOfNeededKouriersAreReadHoweverOldTheyAre() throws Exception {
        String rows = "[" + String.join(",", row(1, "SETTLED", 7), row(2, "SETTLED", 7), row(3, "SETTLED", 7)) + "]";
        StationReading reading = reader((line, input) -> answer(line, rows)).read(Answers.DESK, null, 0, java.util.Set.of("00000000-0000-0000-0000-000000000002"), asking, soFar -> { });
        assertEquals(List.of("2"), ways());
        assertEquals(1, reading.passages().size());
    }

    @Test
    void onlyWhatChangedIsAskedAgain() throws Exception {
        AtomicInteger commits = new AtomicInteger(3);
        StationReader reader = reader((line, input) -> answer(line,
                "[" + row(1, "WAITING_FOR_CURATOR", 3) + "," + row(2, "WAITING_FOR_CURATOR", commits.get()) + "]"));
        StationReading first = reader.read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(List.of("1", "2"), ways());
        asked.clear();
        commits.set(4);
        StationReading second = reader.read(Answers.DESK, first, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(List.of("2"), ways());
        assertEquals(2, second.passages().size());
    }

    @Test
    void whatIsKnownIsToldBeforeTheWaysAreRead() throws Exception {
        List<StationReading> told = new java.util.ArrayList<>();
        reader((line, input) -> answer(line, "[" + row(1, "WAITING_FOR_CURATOR", 3) + "]"))
                .read(Answers.DESK, null, 10, java.util.Set.of(), asking, told::add);
        assertEquals(1, told.getFirst().kouriers().size());
        assertEquals(0, told.getFirst().passages().size());
        assertEquals(1, told.getFirst().gaps().coming().size());
    }

    @Test
    void aStationThatDoesNotAnswerSaysWhy() throws Exception {
        StationReading refused = reader((line, input) -> new CuratorClient.Answer(1, "", "No such station.\n"))
                .read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        assertTrue(refused.failed());
        assertEquals("No such station.", refused.failure());

        StationReading away = reader((line, input) -> new CuratorClient.Answer(255, "", "timed out"))
                .read(Answers.STUDIO, null, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals("studio.local could not be reached over ssh.\ntimed out", away.failure());

        StationReading missing = reader((line, input) -> {
            throw new IOException("Cannot run program");
        }).read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals("Cannot run program", missing.failure());
    }

    private static String waiting(int kouriers) {
        return java.util.stream.IntStream.rangeClosed(1, kouriers).mapToObj(kourier -> row(kourier, "WAITING_FOR_CURATOR", 3))
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    @Test
    void aKourierWhoseWayIsNotGivenIsStillTold() throws Exception {
        StationReading reading = reader((line, input) -> line.get(3).equals("curator-process") && line.getLast().endsWith("1")
                ? new CuratorClient.Answer(1, "", "It could not be read.") : answer(line, waiting(9)))
                .read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        assertFalse(reading.failed());
        assertEquals(8, reading.passages().size(), "the others are asked for all the same");
        assertEquals(1, reading.gaps().notGiven().size());
        assertTrue(Overview.of(java.time.Instant.now(), List.of(reading)).kouriers().stream().allMatch(one -> one.place() == Place.PERSON));
    }

    /** Older station software does not know the question, and answers it with how the command is used. */
    @Test
    void anOlderStationIsNotAskedForEveryWay() throws Exception {
        StationReading reading = reader((line, input) -> line.get(3).equals("curator-process")
                ? new CuratorClient.Answer(2, "", "Usage: kourier") : answer(line, waiting(9)))
                .read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        assertTrue(ways().size() <= StationReader.AT_A_TIME, ways().toString());
        assertFalse(reading.failed(), "it answered what it can");
        assertTrue(reading.gaps().older());
        assertEquals(9, reading.gaps().notGiven().size());
    }

    /** Older software gives a way without its trail. When it is replaced, nothing changes in the list of kouriers. */
    @Test
    void aStationWhoseSoftwareWasReplacedIsAskedForItsWaysAgain() throws Exception {
        java.util.concurrent.atomic.AtomicBoolean older = new java.util.concurrent.atomic.AtomicBoolean(true);
        StationReader reader = reader((line, input) -> older.get() && line.get(3).equals("curator-process")
                ? said("{\"kourier\":\"" + line.get(4) + "\",\"steps\":[]}") : answer(line, waiting(3)));
        StationReading first = reader.read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(3, first.passages().size());
        asked.clear();
        StationReading same = reader.read(Answers.DESK, first, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(1, ways().size(), "one question shows that the software is still the older");
        assertEquals(3, same.passages().size());

        older.set(false);
        asked.clear();
        StationReading replaced = reader.read(Answers.DESK, same, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(List.of("1", "2", "3"), ways());
        assertTrue(replaced.passages().values().stream().noneMatch(way -> way.trail().isEmpty()));
        asked.clear();
        reader.read(Answers.DESK, replaced, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(List.of(), ways());
    }

    /** The process is a part of the station's software. It may come to name a choice it had no step for. */
    @Test
    void aStationWithAnotherProcessIsAskedForTheWaysOfTheOldOneAgain() throws Exception {
        AtomicReference<String> process = new AtomicReference<>("");
        AtomicInteger commits = new AtomicInteger(3);
        String text = JsonMapper.shared().readTree(Answers.json("chose-junk")).path("process").asString();
        StationReader reader = reader((line, input) -> line.get(3).equals("curator-process")
                ? said(answer(line, "").out().replace("\"steps\"", process.get() + "\"steps\""))
                : answer(line, "[" + row(1, "SETTLED", 7) + "," + row(2, "SETTLED", 7) + "," + row(3, "WAITING_FOR_CURATOR", commits.get()) + "]"));
        StationReading first = reader.read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        process.set("\"process\":" + JsonMapper.shared().writeValueAsString(text) + ",");
        asked.clear();
        assertEquals(first.passages(), reader.read(Answers.DESK, first, 10, java.util.Set.of(), asking, soFar -> { }).passages());
        assertEquals(List.of(), ways(), "nothing changed at the station, so it is not noticed yet");

        commits.set(4);
        StationReading replaced = reader.read(Answers.DESK, first, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(List.of("1", "2", "3"), ways());
        assertTrue(replaced.passages().values().stream().allMatch(way -> !way.process().equals(ProcessText.NONE)));
        asked.clear();
        commits.set(5);
        reader.read(Answers.DESK, replaced, 10, java.util.Set.of(), asking, soFar -> { });
        assertEquals(List.of("3"), ways());
    }

    /** A station may go away, or refuse one question, just while the ways with the old process are asked for again. */
    @Test
    void waysThatWereLeftWithTheOldProcessAreAskedForInTheNextReading() throws Exception {
        String now = JsonMapper.shared().readTree(Answers.json("chose-junk")).path("process").asString();
        AtomicReference<String> process = new AtomicReference<>(now.replace("Person decides", "A person decides"));
        AtomicInteger commits = new AtomicInteger(3);
        AtomicReference<String> away = new AtomicReference<>("");
        StationReader reader = reader((line, input) -> {
            if (!line.get(3).equals("curator-process")) {
                return answer(line, "[" + row(1, "SETTLED", 7) + "," + row(2, "SETTLED", 7) + ","
                        + row(3, "WAITING_FOR_CURATOR", commits.get()) + "]");
            }
            if (away.get().contains(line.getLast().substring(line.getLast().length() - 1))) {
                throw new IOException("It is away.");
            }
            return said(answer(line, "").out().replace("\"steps\"",
                    "\"process\":" + JsonMapper.shared().writeValueAsString(process.get()) + ",\"steps\""));
        });
        StationReading first = reader.read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        process.set(now);
        for (String gone : List.of("12", "3")) {                    // in the second round, and before that
            commits.incrementAndGet();
            away.set(gone);
            StationReading broken = reader.read(Answers.DESK, first, 10, java.util.Set.of(), asking, soFar -> { });
            assertTrue(broken.failed());
            away.set("");
            asked.clear();
            StationReading whole = reader.read(Answers.DESK, broken, 10, java.util.Set.of(), asking, soFar -> { });
            assertEquals(List.of("1", "2", "3"), ways(), "one way shows which process it is now");
            assertEquals(1, whole.passages().values().stream().map(Passage::process).distinct().count());
            asked.clear();
            reader.read(Answers.DESK, whole, 10, java.util.Set.of(), asking, soFar -> { });
            assertEquals(List.of(), ways());
        }
    }

    /** Each question to a machine that sleeps takes a minute to fail. */
    @Test
    void aStationThatGoesAwayIsAskedNoMoreAndKeepsWhatItTold() throws Exception {
        StationReading first = reader((line, input) -> answer(line, waiting(1))).read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { });
        asked.clear();
        StationReading gone = reader((line, input) -> {
            if (line.get(3).equals("curator-process")) {
                throw new IOException("The command did not finish within 60 seconds.");
            }
            return answer(line, waiting(9));
        }).read(Answers.DESK, first, 10, java.util.Set.of(), asking, soFar -> { });
        assertTrue(ways().size() <= StationReader.AT_A_TIME, ways().toString());
        assertTrue(gone.failed() && gone.listed());
        assertEquals("The command did not finish within 60 seconds.", gone.failure());
        assertEquals(9, gone.kouriers().size());
        assertEquals(1, gone.passages().size(), "the way that was read before is still known");
    }

    @Test
    void aReadingThatIsEndedEnds() throws Exception {
        StationReader reader = reader((line, input) -> {
            if (line.get(3).equals("curator-process")) {
                Thread.currentThread().interrupt();                 // as the runner does when it is interrupted
                throw new IOException("Interrupted while waiting for the command.");
            }
            return answer(line, "[" + row(1, "WAITING_FOR_CURATOR", 3) + "]");
        });
        assertThrows(InterruptedException.class, () -> reader.read(Answers.DESK, null, 10, java.util.Set.of(), asking, soFar -> { }));
    }
}
