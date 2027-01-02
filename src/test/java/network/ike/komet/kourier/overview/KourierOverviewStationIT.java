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

import dev.ikm.komet.layout_engine.host.MakeCardWindowEvent;
import dev.ikm.tinkar.events.EvtBusFactory;
import dev.ikm.tinkar.events.Subscriber;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Place;
import network.ike.komet.kourier.overview.model.StationReader;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.kourier.curator.view.CuratorClient;
import network.ike.kourier.curator.view.Desk;
import network.ike.kourier.plugin.KourierPluginContext;
import network.ike.kourier.plugin.StationAddress;
import network.ike.kourier.station.app.TestAgent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Kourier Overview card and the stations it reads: a real one with invented messages, one that
 * does not answer, and none.
 */
class KourierOverviewStationIT extends CardInAWindow {

    /** Opens nothing: these views are of stations whose kouriers have no message. */
    private static final Examiner NOBODY = new Examiner(Path.of("/home/of/nobody"), (line, input) -> {
        throw new IOException("There is nothing to open.");
    });

    /** The whole way from a person's pick from the list to what the card tells of it, through a real station. */
    @Test
    void aPickFromTheListIsToldAsAChangeToTheProcess() throws Exception {
        ScratchStation station = ScratchStation.create(Files.createDirectories(root.resolve("real")), TestAgent.APPROVAL,
                TestAgent.INFORMATION);
        Desk.Waiting picked = station.waiting().waiting().stream()
                .filter(waiting -> waiting.subject().equals(TestAgent.INFORMATION.subject())).findFirst().orElseThrow();
        station.choose(picked.kourier(), "mark-as-junk");
        station.pass(4);
        boolean older = station.confirm(picked.kourier());
        station.pass(4);

        KourierOverviewCard card = card(station.home(), UUID.randomUUID());
        awaitRead(card);
        Headless.onFx(() -> {
            List<Tracked> kouriers = list(card).getItems();
            assertEquals(2, kouriers.size());
            Tracked decided = kouriers.stream().filter(one -> one.listing().kourier().equals(picked.kourier())).findFirst().orElseThrow();
            assertEquals(Place.CARRY, decided.place());
            assertEquals(older, decided.passage().orElseThrow().trail().isEmpty(), "the software that settles tells the trail too");
            assertEquals(!older, decided.changedByPerson(), "older software does not tell that it was the person's own pick");
            assertEquals(1, kouriers.stream().filter(one -> one.place() == Place.PERSON).count());
            return null;
        });
        press(card, "overviewPageCHOICES");
        Headless.onFx(() -> {
            assertEquals(older, notes(card).stream().anyMatch(line -> line.contains(
                    " has older Kourier software, which does not tell what was done to a kourier.")), notes(card).toString());
            String summary = ((Label) view(card).lookup("#overviewChoicesSummary")).getText();
            assertTrue(summary.startsWith(older ? "No person has answered yet, as far as the stations tell."
                    : "Persons answered once. Once they picked"), summary);
            assertEquals(!older, words(view(card).lookup("#overviewAnswers")).contains("Mark as junk"));
            return null;
        });

        // It can be opened, and nothing can be said about it from here.
        press(card, "overviewPageKOURIERS");
        KourierOpenedIT.select(card, picked.subject());
        press(card, "overviewOpen");
        KourierOpenedIT.awaitLine(card, "written by the kourier station to try itself out");
        picture(card, "opened-real-message");
        press(card, "overviewOpenedPROCESS");
        KourierOpenedIT.awaitLine(card, "the kourier is here");
        assertTrue(Headless.onFx(() -> KourierOpenedIT.read(card)).stream().noneMatch(line -> line.startsWith("Mark as")),
                "a station that settles takes a person's word, but not from here");
        picture(card, "opened-real-process");
        press(card, "overviewBack");

        // A decision made elsewhere shows when the card reads again.
        Desk.Waiting other = station.waiting().waiting().getFirst();
        station.choose(other.kourier(), "keep-in-inbox");
        station.pass(4);
        assertEquals(older, station.confirm(other.kourier()));
        station.pass(4);
        press(card, "overviewRefresh");
        press(card, "overviewPageKOURIERS");
        Headless.await("the second decision", () -> list(card).getItems().stream().allMatch(one -> one.place() == Place.CARRY));
    }

    @Test
    void aFolderWithNoStationSaysSo() throws Exception {
        KourierOverviewCard card = card(Files.createDirectories(root.resolve("no-station")), UUID.randomUUID());
        awaitRead(card);
        assertTrue(Headless.onFx(() -> words(view(card))).contains(
                "No station is on this Mac, and none of a fleet is known. Add stations in the Kourier Dashboard."));
        picture(card, "no-station");
    }

    @Test
    void aStationThatDoesNotAnswerIsToldOfAndTheOthersAreShown() throws Exception {
        Path home = DemoHome.write(Files.createDirectories(root.resolve("one-fails")), Instant.now());
        Files.delete(home.resolve(".ike/kourier/answers/studio/status"));
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        assertTrue(Headless.onFx(() -> words(view(card))).stream().anyMatch(line -> line.contains("studio")
                && line.contains(" could not be read. Kouriers that only it holds are missing below")));
        assertEquals(DemoHome.OPEN + DemoHome.FINISHED - 1, (int) Headless.onFx(() -> list(card).getItems().size()));
        picture(card, "one-fails");
    }

    /** The numbers and the lines under them account for every kourier in the list. */
    @Test
    void aDecidedKourierWhoseWayIsNotGivenIsToldToBeInNoNumber() throws Exception {
        Path home = DemoHome.write(Files.createDirectories(root.resolve("no-way")), Instant.now());
        KourierOverviewCard whole = card(home, UUID.randomUUID());
        awaitRead(whole);
        assertTrue(Headless.onFx(() -> notes(whole)).stream().noneMatch(line -> line.contains("way")));
        String junk = Headless.onFx(() -> list(whole).getItems().stream().filter(one -> one.listing().subject().startsWith("50% off"))
                .findFirst().orElseThrow().listing().kourier());
        close(whole);
        Files.delete(home.resolve(".ike/kourier/answers/desk/curator-process-" + junk));

        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        Headless.onFx(() -> {
            assertEquals(list(card).getItems().size() - 1, tileNumbers(card).values().stream().mapToInt(Integer::intValue).sum());
            assertTrue(notes(card).contains("1 decided kourier is in the list but in none of the numbers, because its way was not given."),
                    notes(card).toString());
            assertTrue(notes(card).stream().anyMatch(line -> line.endsWith(
                    " did not give the way of 1 kourier. Waits that are over and choices can be missing below.")), notes(card).toString());
            return null;
        });
        picture(card, "no-way");
    }

    /** The number that is there only sometimes comes back with the list that is narrowed to it. */
    @Test
    void theListIsNeverNarrowedToAPlaceWithNoNumber() throws Exception {
        Path home = DemoHome.write(Files.createDirectories(root.resolve("not-followed")), Instant.now());
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewTileNOT_FOLLOWED");
        press(card, "overviewPageWAITS");
        for (String station : List.of("desk", "studio")) {
            Files.writeString(home.resolve(".ike/kourier/answers/" + station + "/kouriers"), "[]");
        }
        press(card, "overviewRefresh");
        Headless.await("the empty stations", () -> card.view().orElseThrow().overview().kouriers().isEmpty());
        Headless.onFx(() -> {
            assertFalse(view(card).lookup("#overviewTileNOT_FOLLOWED").isVisible());
            return null;
        });
        press(card, "overviewPageKOURIERS");
        Headless.onFx(() -> {
            assertTrue(view(card).lookup("#overviewTileNOT_FOLLOWED").isVisible());
            assertEquals(List.of("NOT_FOLLOWED"), lit(card));
            return null;
        });
        press(card, "overviewShowAll");
        assertFalse(Headless.onFx(() -> view(card).lookup("#overviewTileNOT_FOLLOWED").isVisible()));
    }

    @Test
    void aCardThatIsClosedEndsItsReadings() throws Exception {
        Headless.await("the threads of earlier tests to end", () -> threads().isEmpty());
        KourierOverviewCard card = card(demo, UUID.randomUUID());
        Headless.await("a reading to go on", () -> !threads().isEmpty());
        close(card);                                                // in the middle of its first reading
        Headless.await("its threads to end", () -> threads().isEmpty());
        assertTrue(Headless.onFx(() -> card.view().isEmpty()));
    }

    /** Readings of two invented stations, whose answers are made here. */
    private static OverviewReading readings(CuratorClient.Runner runner, Supplier<Instant> clock) {
        return readings(runner, clock, () -> { });
    }

    /** Such readings, with something that is done each time the stations are listed. */
    private static OverviewReading readings(CuratorClient.Runner runner, Supplier<Instant> clock, Runnable listing) {
        KourierPluginContext context = new KourierPluginContext() {
            @Override
            public List<StationAddress> stations() {
                listing.run();
                return List.of(new StationAddress("localhost", "desk", true), new StationAddress("localhost", "studio", true));
            }

            @Override
            public Path home() {
                return Path.of("/home/of/nobody");
            }
        };
        return new OverviewReading(() -> context,
                home -> new StationReader(new CuratorClient(home.home(), runner), runner), clock);
    }

    /** One waiting kourier at each station, which is named after its station. */
    private static CuratorClient.Answer answer(List<String> line) {
        String kourier = UUID.nameUUIDFromBytes(line.get(2).getBytes(StandardCharsets.UTF_8)).toString();
        return new CuratorClient.Answer(0, switch (line.get(3)) {
            case "status" -> "{\"version\":\"1\",\"running\":true,\"services\":[]}";
            case "kouriers" -> "[{\"kourier\":\"" + kourier + "\",\"subject\":\"S\",\"sender\":\"X\",\"state\":\"WAITING_FOR_CURATOR\","
                    + "\"commits\":3,\"hopBudget\":40,\"rounds\":1,\"heads\":1,\"lastChange\":\"2026-12-31T10:00:00Z\"}]";
            default -> "{\"kourier\":\"" + kourier + "\",\"steps\":[],\"trail\":[{\"at\":\"2026-12-31T10:00:00Z\","
                    + "\"act\":\"moved\",\"timed\":false,\"listed\":\"waiting\"}]}";
        }, "");
    }

    /** The threads that ask are virtual, and no list of threads has them: they are seen by what becomes of a command. */
    @Test
    void closingStopsTheCommandsThatRun() throws Exception {
        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch stopped = new CountDownLatch(2);
        OverviewReading reading = readings((line, input) -> {
            started.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (InterruptedException e) {
                stopped.countDown();
                Thread.currentThread().interrupt();
            }
            throw new IOException("Interrupted while waiting for the command.");
        }, Instant::now);
        Headless.onFx(() -> {
            reading.start();
            return null;
        });
        assertTrue(started.await(30, TimeUnit.SECONDS));
        Headless.onFx(() -> {
            reading.close();
            return null;
        });
        assertTrue(stopped.await(30, TimeUnit.SECONDS));
    }

    /** Until every station has answered, nothing is told as stuck for want of one that may still answer. */
    @Test
    void aStationThatHasNotAnsweredYetIsNamed() throws Exception {
        CountDownLatch slow = new CountDownLatch(1);
        OverviewReading reading = readings((line, input) -> {
            if (line.get(2).equals("studio")) {
                try {
                    slow.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted while waiting for the command.");
                }
                return answer(line);
            }
            CuratorClient.Answer said = answer(line);
            return new CuratorClient.Answer(0, said.out().replace("WAITING_FOR_CURATOR", "IN_DIALOG")
                    .replace("2026-12-31T10:00:00Z", Instant.now().toString()).replace("\"moved\"", "\"arrived\"")
                    .replace(",\"listed\":\"waiting\"", ""), "");
        }, Instant::now);
        OverviewView view = Headless.onFx(() -> {
            OverviewView made = new OverviewView(reading, new Projects(() -> root.resolve("no-projects"), Instant::now), NOBODY, () -> { });
            reading.start();
            return made;
        });
        try {
            Headless.await("the desk", () -> !reading.overview().get().kouriers().isEmpty());
            Headless.onFx(() -> {
                assertEquals(List.of(Place.SERVICES), reading.overview().get().kouriers().stream().map(Tracked::place).toList());
                assertTrue(words(view).contains("Not answered yet: studio (this Mac). The numbers are not complete."), words(view).toString());
                return null;
            });
            slow.countDown();
            Headless.await("the studio", () -> !reading.busy().get());
            Headless.onFx(() -> {
                assertTrue(words(view).stream().noneMatch(line -> line.startsWith("Not answered yet")));
                assertEquals(1, reading.overview().get().places().get(Place.STUCK), "now it is known that none recommends");
                return null;
            });
        } finally {
            slow.countDown();
            Headless.onFx(() -> {
                view.close();
                return null;
            });
        }
    }

    /** While the card reads again, the line that accounts for what was not read stays, and the keyboard on it. */
    @Test
    void theLineAboutOlderKouriersStaysWhileTheCardReads() throws Exception {
        int held = 2 * OverviewReading.DECIDED + 50;
        String rows = IntStream.range(0, held).mapToObj(one -> "{\"kourier\":\"" + new UUID(0, one)
                + "\",\"subject\":\"S\",\"sender\":\"X\",\"state\":\"SETTLED\",\"commits\":7,\"hopBudget\":40,\"rounds\":1,\"heads\":1,"
                + "\"lastChange\":\"" + Instant.parse("2026-12-31T10:00:00Z").minusSeconds(one) + "\"}")
                .collect(Collectors.joining(",", "[", "]"));
        AtomicReference<CountDownLatch> gate = new AtomicReference<>(new CountDownLatch(0));
        OverviewReading reading = readings((line, input) -> {
            try {
                gate.get().await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for the command.");
            }
            if (line.get(2).equals("studio") || line.get(3).equals("status")) {
                return line.get(3).equals("kouriers") ? new CuratorClient.Answer(0, "[]", "") : answer(line);
            }
            return new CuratorClient.Answer(0, line.get(3).equals("kouriers") ? rows : "{\"kourier\":\"" + line.getLast()
                    + "\",\"steps\":[],\"trail\":[{\"at\":\"2026-12-31T10:00:00Z\",\"act\":\"moved\",\"timed\":false,"
                    + "\"listed\":\"decided\"}]}", "");
        }, Instant::now);
        OverviewView view = Headless.onFx(() -> {
            OverviewView made = new OverviewView(reading, new Projects(() -> root.resolve("no-projects"), Instant::now), NOBODY, () -> { });
            Stage stage = new Stage();
            stage.setScene(new Scene(made, 1200, 700));
            stage.show();
            reading.start();
            return made;
        });
        try {
            Headless.await("the first reading", () -> !reading.busy().get() && reading.overview().get().beyond() == 250);
            Headless.onFx(() -> {
                assertTrue(words(view).contains("Read more of them"));
                gate.set(new CountDownLatch(1));
                view.lookup("#overviewReadMore").requestFocus();
                reading.read();
                return null;
            });
            Headless.onFx(() -> {
                assertTrue(reading.busy().get());
                assertTrue(words(view).contains("The ways of 250 older decided kouriers were not read. Their waits and choices are"
                        + " missing below, and they are in the list but in none of the numbers."), words(view).toString());
                assertEquals("overviewReadMore", view.getScene().getFocusOwner().getId());
                // Two presses in one reading ask for one more lot.
                ((ButtonBase) view.lookup("#overviewReadMore")).fire();
                ((ButtonBase) view.lookup("#overviewReadMore")).fire();
                return null;
            });
            gate.get().countDown();
            Headless.await("the reading asked for", () -> !reading.busy().get() && reading.overview().get().beyond() != 250);
            assertEquals(50, (int) Headless.onFx(() -> reading.overview().get().beyond()));
        } finally {
            gate.get().countDown();
            Headless.onFx(() -> {
                view.close();
                view.getScene().getWindow().hide();
                return null;
            });
        }
    }

    /** In the first reading too: one station has told which kouriers it holds, and another is slow. */
    @Test
    void theLineAboutOlderKouriersIsThereFromTheFirstAnswerOn() throws Exception {
        int held = OverviewReading.DECIDED + 5;
        CountDownLatch slow = new CountDownLatch(1);
        OverviewReading reading = readings((line, input) -> {
            if (line.get(2).equals("studio")) {
                try {
                    slow.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted while waiting for the command.");
                }
            }
            return line.get(3).equals("kouriers") ? new CuratorClient.Answer(0, line.get(2).equals("studio") ? "[]"
                    : IntStream.range(0, held).mapToObj(one -> "{\"kourier\":\"" + new UUID(0, one) + "\",\"subject\":\"S\",\"sender\":\"X\","
                            + "\"state\":\"" + (one < held - 3 ? "SETTLED" : "CLOSED_UNSETTLED") + "\",\"commits\":7,\"hopBudget\":40,\"rounds\":1,"
                            + "\"heads\":1,\"lastChange\":\"" + Instant.parse("2026-12-31T10:00:00Z").minusSeconds(one) + "\"}")
                    .collect(Collectors.joining(",", "[", "]")), "")
                    : new CuratorClient.Answer(0, answer(line).out().replaceFirst("\"kourier\":\"[^\"]*\"",
                            "\"kourier\":\"" + line.getLast() + "\""), "");
        }, Instant::now);
        OverviewView view = Headless.onFx(() -> {
            OverviewView made = new OverviewView(reading, new Projects(() -> root.resolve("no-projects"), Instant::now), NOBODY, () -> { });
            reading.start();
            return made;
        });
        try {
            Headless.await("the desk", () -> reading.overview().get().beyond() == 5);
            Headless.onFx(() -> {
                assertTrue(reading.busy().get());
                assertTrue(words(view).contains("The ways of 5 older decided kouriers were not read. Their waits and choices are"
                        + " missing below, and 2 of them are in the list but in none of the numbers."), words(view).toString());
                return null;
            });
        } finally {
            slow.countDown();
            Headless.onFx(() -> {
                view.close();
                return null;
            });
        }
    }

    /** The way of a kourier decided long ago is not read, until a person opens it. */
    @Test
    void openingAnOldOneReadsItsWay() throws Exception {
        int held = OverviewReading.DECIDED + 5;
        AtomicInteger readings = new AtomicInteger();
        OverviewReading reading = readings((line, input) -> line.get(3).equals("kouriers")
                ? new CuratorClient.Answer(0, line.get(2).equals("studio") ? "[]" : IntStream.range(0, held).mapToObj(one -> "{\"kourier\":\""
                        + new UUID(0, one) + "\",\"subject\":\"S" + one + "\",\"sender\":\"X\",\"state\":\"SETTLED\",\"commits\":7,\"hopBudget\":40,"
                        + "\"rounds\":1,\"heads\":1,\"lastChange\":\"" + Instant.parse("2026-12-31T10:00:00Z").minusSeconds(one) + "\"}")
                        .collect(Collectors.joining(",", "[", "]")), "")
                : new CuratorClient.Answer(0, answer(line).out().replaceFirst("\"kourier\":\"[^\"]*\"", "\"kourier\":\"" + line.getLast() + "\""), ""),
                Instant::now, readings::incrementAndGet);
        OverviewView view = Headless.onFx(() -> {
            OverviewView made = new OverviewView(reading, new Projects(() -> root.resolve("no-projects"), Instant::now), NOBODY, () -> { });
            Stage stage = new Stage();
            stage.setScene(new Scene(made, 1200, 700));
            stage.show();
            reading.start();
            return made;
        });
        try {
            Headless.await("the first reading", () -> !reading.busy().get() && reading.overview().get().beyond() == 5);
            assertEquals(1, readings.get());
            String old = new UUID(0, held - 2).toString();
            Headless.onFx(() -> {
                @SuppressWarnings("unchecked")
                TableView<Tracked> list = (TableView<Tracked>) view.lookup("#overviewKouriers");
                list.getSelectionModel().select(list.getItems().stream().filter(one -> one.listing().kourier().equals(old)).findFirst().orElseThrow());
                assertTrue(list.getSelectionModel().getSelectedItem().passage().isEmpty());
                ((ButtonBase) view.lookup("#overviewOpen")).fire();
                return null;
            });
            Headless.await("its way", () -> !reading.busy().get() && reading.overview().get().byId().get(old).passage().isPresent());
            assertEquals(4, (int) Headless.onFx(() -> reading.overview().get().beyond()));
            Headless.onFx(() -> {                                   // the one before it has its way, so nothing more is read
                ((ButtonBase) view.lookup("#overviewPrevious")).fire();
                assertFalse(reading.busy().get());
                return null;
            });
            assertEquals(2, readings.get());
        } finally {
            Headless.onFx(() -> {
                view.close();
                view.getScene().getWindow().hide();
                return null;
            });
        }
    }

    /** What a station answered before the Mac went to sleep is from then, also when the reading ends after it woke. */
    @Test
    void aReadingHasTheTimeItBegan() throws Exception {
        Instant began = Instant.parse("2026-12-31T10:05:00Z");
        AtomicReference<Instant> now = new AtomicReference<>(began);
        CountDownLatch asleep = new CountDownLatch(1);
        CountDownLatch way = new CountDownLatch(1);
        OverviewReading reading = readings((line, input) -> {
            if (line.get(3).equals("curator-process")) {
                way.countDown();
                try {
                    asleep.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted while waiting for the command.");
                }
            }
            return new CuratorClient.Answer(0, answer(line).out().replace("\"services\":[]", "\"services\":[{\"name\":\"Scoring\"}]")
                    .replace("WAITING_FOR_CURATOR", "IN_DIALOG").replace("\"moved\"", "\"arrived\"")
                    .replace(",\"listed\":\"waiting\"", ""), "");
        }, now::get);
        try {
            Headless.onFx(() -> {
                reading.start();
                return null;
            });
            assertTrue(way.await(30, TimeUnit.SECONDS));
            now.set(began.plusSeconds(8 * 3600));
            asleep.countDown();
            Headless.await("the reading", () -> !reading.busy().get());
            Headless.onFx(() -> {
                assertEquals(java.util.Optional.of(began), reading.readAt());
                assertEquals(2, reading.overview().get().places().get(Place.SERVICES), "it is not known what was written since");
                reading.readWhenDue();
                assertTrue(reading.busy().get(), "the next reading is due at the next look");
                return null;
            });
        } finally {
            asleep.countDown();
            Headless.onFx(() -> {
                reading.close();
                return null;
            });
        }
    }

    /** It is looked once a minute whether a reading is due, and that look can come a little early. */
    @Test
    void theStationsAreReadEveryFiveMinutes() throws Exception {
        Instant began = Instant.parse("2026-12-31T10:05:00Z");
        AtomicReference<Instant> now = new AtomicReference<>(began);
        OverviewReading reading = readings((line, input) -> answer(line), now::get);
        try {
            Headless.onFx(() -> {
                reading.start();
                return null;
            });
            Headless.await("the first reading", () -> !reading.busy().get());
            Headless.onFx(() -> {
                now.set(began.plusSeconds(241));
                reading.readWhenDue();
                assertFalse(reading.busy().get());
                now.set(began.plusMillis(299_950));
                reading.readWhenDue();
                assertTrue(reading.busy().get());
                return null;
            });
        } finally {
            Headless.onFx(() -> {
                reading.close();
                return null;
            });
        }
    }

    /**
     * A Mac that slept reads again as it wakes, and one station answers before another. They have not worked yet
     * since then. When they still have not minutes later, they do not.
     */
    @Test
    void theTimeAMacSleptIsNoSilenceOfTheServices() throws Exception {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-31T10:05:00Z"));
        CountDownLatch slow = new CountDownLatch(1);
        AtomicBoolean slept = new AtomicBoolean();
        OverviewReading reading = readings((line, input) -> {
            if (slept.get() && line.get(2).equals("studio")) {
                try {
                    slow.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted while waiting for the command.");
                }
            }
            CuratorClient.Answer said = answer(line);
            return new CuratorClient.Answer(0, said.out().replace("\"services\":[]", "\"services\":[{\"name\":\"Scoring\"}],"
                            + "\"lastPassAt\":\"2026-12-31T10:04:55Z\"").replace("WAITING_FOR_CURATOR", "IN_DIALOG").replace("\"moved\"", "\"arrived\"")
                    .replace(",\"listed\":\"waiting\"", ""), "");
        }, now::get);
        try {
            Headless.onFx(() -> {
                reading.start();
                return null;
            });
            Headless.await("the first reading", () -> !reading.busy().get() && reading.overview().get().kouriers().size() == 2);
            Headless.onFx(() -> {
                slept.set(true);
                now.set(now.get().plusSeconds(8 * 3600));
                reading.readWhenDue();
                return null;
            });
            Headless.await("the desk", () -> reading.overview().get().at().equals(now.get()));
            Headless.onFx(() -> {
                assertTrue(reading.busy().get());
                assertEquals(0, reading.overview().get().places().get(Place.STUCK), "the studio may have gone on meanwhile");
                return null;
            });
            slow.countDown();
            Headless.await("the studio", () -> !reading.busy().get());
            assertEquals(0, (int) Headless.onFx(() -> reading.overview().get().places().get(Place.STUCK)), "they are waking too");
            Headless.onFx(() -> {
                now.set(now.get().plusSeconds(20));
                reading.read();
                return null;
            });
            Headless.await("a reading a person asked for", () -> !reading.busy().get());
            assertEquals(0, (int) Headless.onFx(() -> reading.overview().get().places().get(Place.STUCK)));
            Headless.onFx(() -> {
                now.set(now.get().plusSeconds(300));
                reading.readWhenDue();
                return null;
            });
            Headless.await("the next reading", () -> !reading.busy().get());
            assertEquals(2, (int) Headless.onFx(() -> reading.overview().get().places().get(Place.STUCK)), "now it is known");
        } finally {
            slow.countDown();
            Headless.onFx(() -> {
                reading.close();
                return null;
            });
        }
    }

    /** Numbers that were read earlier keep the time they were read at. */
    @Test
    void stationsThatCannotBeListedAreNotToldAsRead() throws Exception {
        AtomicBoolean unreadable = new AtomicBoolean(true);
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-31T12:00:00Z"));
        OverviewReading reading = readings((line, input) -> answer(line), now::get, () -> {
            if (unreadable.get()) {
                throw new java.io.UncheckedIOException(new IOException("The list cannot be read."));
            }
        });
        OverviewView view = Headless.onFx(() -> {
            OverviewView made = new OverviewView(reading, new Projects(() -> root.resolve("no-projects"), Instant::now), NOBODY, () -> { });
            reading.start();
            return made;
        });
        try {
            Headless.await("the first try", () -> !reading.busy().get() && !reading.problem().isEmpty());
            Headless.onFx(() -> {
                assertTrue(reading.readAt().isEmpty());
                assertTrue(words(view).contains("Your stations could not be read. The list cannot be read."), words(view).toString());
                assertEquals("No station was read.", Say.empty(reading.overview().get(), "No kouriers."));
                reading.readWhenDue();
                assertFalse(reading.busy().get(), "it is tried again after the usual time");
                unreadable.set(false);
                reading.read();
                return null;
            });
            Headless.await("the stations", () -> !reading.busy().get() && reading.problem().isEmpty());
            Instant first = now.get();
            unreadable.set(true);
            now.set(first.plus(Duration.ofDays(3)));
            Headless.onFx(() -> {
                assertEquals(java.util.Optional.of(first), reading.readAt());
                reading.readWhenDue();
                return null;
            });
            Headless.await("the last try", () -> !reading.busy().get() && !reading.problem().isEmpty());
            Headless.onFx(() -> {
                assertEquals(java.util.Optional.of(first), reading.readAt());
                assertEquals(2, reading.overview().get().kouriers().size());
                assertTrue(words(view).stream().anyMatch(line -> line.startsWith("Read at Dec 31")), "with its day: " + words(view));
                return null;
            });
        } finally {
            Headless.onFx(() -> {
                view.close();
                return null;
            });
        }
    }

    @Test
    void aStationThatFailsOnceIsNotReadFromTheBeginningAfterThat() throws Exception {
        AtomicBoolean away = new AtomicBoolean();
        List<String> asked = new CopyOnWriteArrayList<>();
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-31T12:00:00Z"));
        OverviewReading reading = readings((line, input) -> {
            asked.add(line.get(2) + " " + line.get(3));
            if (away.get() && line.get(2).equals("studio")) {
                throw new IOException("It is away.");
            }
            return answer(line);
        }, now::get);
        try {
            Headless.onFx(() -> {
                reading.start();
                return null;
            });
            Headless.await("the first reading", () -> !reading.busy().get());
            assertEquals(2, (int) Headless.onFx(() -> reading.overview().get().kouriers().size()));

            // Four minutes later it is not time for another reading. A Mac that slept reads as soon as it wakes.
            asked.clear();
            away.set(true);
            now.set(now.get().plusSeconds(240));
            assertFalse(Headless.onFx(() -> {
                reading.readWhenDue();
                return reading.busy().get();
            }));
            now.set(now.get().plusSeconds(3600));
            Headless.onFx(() -> {
                reading.readWhenDue();
                return null;
            });
            Headless.await("the second reading", () -> !reading.busy().get());
            assertEquals(1, (int) Headless.onFx(() -> reading.overview().get().kouriers().size()));
            assertEquals(List.of("desk", "studio"), Headless.onFx(() -> reading.overview().get().stations().stream()
                    .map(one -> one.station().station()).toList()));

            away.set(false);
            asked.clear();
            Headless.onFx(() -> {
                reading.read();
                return null;
            });
            Headless.await("the third reading", () -> !reading.busy().get());
            assertEquals(2, (int) Headless.onFx(() -> reading.overview().get().kouriers().size()));
            assertFalse(asked.contains("studio curator-process"), "nothing changed there since it was last read: " + asked);
        } finally {
            Headless.onFx(() -> {
                reading.close();
                return null;
            });
        }
    }

    @Test
    void aDecisionIsMadeInAWindowOfTheKourierPlugin() throws Exception {
        UUID journal = UUID.randomUUID();
        List<MakeCardWindowEvent> asked = new CopyOnWriteArrayList<>();
        Subscriber<MakeCardWindowEvent> listening = asked::add;
        EvtBusFactory.getDefaultEvtBus().subscribe(journal, MakeCardWindowEvent.class, listening);
        try {
            KourierOverviewCard card = card(demo, journal);
            awaitRead(card);
            press(card, "overviewTilePERSON");
            Headless.onFx(() -> {
                list(card).getSelectionModel().select(0);
                return null;
            });
            assertEquals("Decide in " + DecisionWindow.HERE.title(),
                    Headless.onFx(() -> ((ButtonBase) view(card).lookup("#overviewDecide")).getText()));
            assertEquals(DecisionWindow.HERE.hint(),
                    Headless.onFx(() -> ((ButtonBase) view(card).lookup("#overviewDecide")).getTooltip().getText()));
            press(card, "overviewDecide");
            Headless.await("the journal to be asked", () -> asked.size() == 1);
            assertEquals(MakeCardWindowEvent.FOCUS_OR_CREATE, asked.getFirst().getEventType());
            assertEquals(DecisionWindow.HERE.provider(), asked.getFirst().getProviderClassName());
            assertEquals("Kourier Overview", asked.getFirst().getSource(), "the bus writes the source to the log");
        } finally {
            EvtBusFactory.getDefaultEvtBus().unsubscribe(journal, MakeCardWindowEvent.class, listening);
        }
    }
}
