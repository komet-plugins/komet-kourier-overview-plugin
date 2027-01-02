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

import javafx.event.Event;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.stage.Stage;
import jfx.incubator.scene.control.richtext.RichTextArea;
import jfx.incubator.scene.control.richtext.model.StyledTextModel;
import network.ike.komet.kourier.overview.model.Standing;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.BookStore;
import network.ike.komet.kourier.overview.project.DualReview;
import network.ike.komet.kourier.overview.project.People;
import network.ike.kourier.curator.view.CuratorClient;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A kourier a person opens from the list: its message, its process, and how they go through the list with it. */
class KourierOpenedIT extends CardInAWindow {

    /** The lines of the texts that are shown in the place of the list. */
    static List<String> read(KourierOverviewCard card) {
        List<String> lines = new ArrayList<>();
        Node opened = view(card).lookup("#overviewOpened");
        if (opened != null) {
            collect(opened, lines);
        }
        return lines;
    }

    private static void collect(Node node, List<String> lines) {
        if (node instanceof RichTextArea area && area.getModel() != null) {
            for (int line = 0; line < area.getModel().size(); line++) {
                lines.add(area.getModel().getPlainText(line));
            }
        } else if (node instanceof Labeled labeled && labeled.isVisible() && labeled.getText() != null) {
            lines.add(labeled.getText());
        } else if (node instanceof Parent parent && parent.isVisible()) {
            parent.getChildrenUnmodifiable().forEach(child -> collect(child, lines));
        }
    }

    static void select(KourierOverviewCard card, String subject) throws Exception {
        Headless.onFx(() -> {
            list(card).getSelectionModel().select(list(card).getItems().stream()
                    .filter(one -> one.listing().subject().equals(subject)).findFirst().orElseThrow());
            return null;
        });
    }

    static void awaitLine(KourierOverviewCard card, String line) throws Exception {
        Headless.await("\"" + line + "\"", () -> read(card).stream().anyMatch(one -> one.contains(line)));
    }

    private static void key(Node node, KeyCode code) {
        Event.fireEvent(node, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    /** What could be pressed to change something at a station. */
    private static void nothingWrites(KourierOverviewCard card) throws Exception {
        List<String> lines = Headless.onFx(() -> read(card));
        for (String word : List.of("Accept", "Choose", "Ask again…", "Dismiss the recommendations…", "Load Pictures", "Always Load from This Sender",
                "Mark as Done…", "Mark as Replied…", "What the services recommend")) {
            assertFalse(lines.contains(word), lines.toString());
        }
    }

    @Test
    void aKourierIsOpenedAndTheListIsGoneThroughWithIt() throws Exception {
        KourierOverviewCard card = card(demo, UUID.randomUUID());
        awaitRead(card);
        int all = DemoHome.OPEN + DemoHome.FINISHED;
        String first = "Second review of concept model, chapter 4";
        select(card, first);
        press(card, "overviewOpen");
        awaitLine(card, "I have read chapter 4 once more.");
        List<String> lines = Headless.onFx(() -> read(card));
        assertTrue(lines.contains("From  Rosa Marsh <rosa@example.org>"), lines.toString());
        assertTrue(lines.stream().anyMatch(line -> line.startsWith("Attached, not opened here  chapter-4.pdf")), lines.toString());
        assertNull(Headless.onFx(() -> list(card)), "the list is not there while a kourier is open");
        assertFalse(Headless.onFx(() -> view(card).lookup("#overviewOpen").isVisible()));
        nothingWrites(card);
        picture(card, "opened-message");
        Headless.onFx(() -> {
            assertTrue(view(card).lookup("#overviewOpened").lookupAll(".scroll-bar").stream().filter(ScrollBar.class::isInstance)
                    .noneMatch(one -> one.isVisible() && ((ScrollBar) one).getOrientation() == Orientation.HORIZONTAL), "the text wraps");
            return null;
        });

        // The process is drawn, and its steps are not told a second time beside the drawing.
        assertTrue(Headless.onFx(() -> words(view(card).lookup("#overviewWay")).contains("The process")));
        press(card, "overviewOpenedPROCESS");
        awaitLine(card, "the kourier is here");
        Headless.onFx(() -> {
            assertTrue(read(card).stream().anyMatch(line -> line.startsWith("●") && line.endsWith("the kourier is here")), read(card).toString());
            assertTrue(view(card).lookup("#overviewOpened").lookup(".kourier-process-figure") != null, "the drawing is there");
            assertFalse(words(view(card).lookup("#overviewWay")).contains("The process"));
            assertTrue(words(view(card).lookup("#overviewWay")).contains("What was done to it"));
            return null;
        });
        nothingWrites(card);
        picture(card, "opened-process");

        // What the drawing has no place for is beside it: the station's remark, and that an answer is being recorded.
        press(card, "overviewBack");
        select(card, "Invitation to review a manuscript");
        press(card, "overviewOpen");
        awaitLine(card, "the kourier is here");
        Headless.onFx(() -> {
            List<String> beside = words(view(card).lookup("#overviewWay"));
            assertEquals(1, beside.stream().filter("Kourier does not change the mailbox yet, so the message is still where it was."::equals).count(),
                    beside.toString());
            assertFalse(beside.contains("The answer is being recorded."));
            return null;
        });
        nothingWrites(card);
        press(card, "overviewBack");
        select(card, "Quick question about lunch");
        press(card, "overviewOpen");
        awaitLine(card, "the kourier is here");
        Headless.onFx(() -> {
            assertTrue(words(view(card).lookup("#overviewWay")).contains("The answer is being recorded."));
            assertTrue(read(card).stream().noneMatch(line -> line.contains("your answer")), "it is not the answer of the person who reads this");
            return null;
        });
        press(card, "overviewBack");
        select(card, first);
        press(card, "overviewOpen");

        // The next one is shown in the same way, and what is shown stays the process.
        String place = Headless.onFx(() -> ((Labeled) view(card).lookup("#overviewOpenedPlace")).getText());
        assertTrue(place.endsWith(" of " + all), place);
        press(card, "overviewNext");
        Headless.await("the next one", () -> !((Labeled) view(card).lookup("#overviewOpenedPlace")).getText().equals(place));
        press(card, "overviewOpenedMESSAGE");
        awaitLine(card, "From  ");
        press(card, "overviewPrevious");
        awaitLine(card, "I have read chapter 4 once more.");

        // Escape goes back to the list, where the same kourier is chosen and the keyboard is.
        Headless.onFx(() -> {
            key(view(card).lookup("#overviewNext"), KeyCode.ESCAPE);
            return null;
        });
        Headless.await("the list with the keyboard", () -> list(card) != null && list(card).isFocused());
        assertEquals(first, Headless.onFx(() -> list(card).getSelectionModel().getSelectedItem().listing().subject()));
        assertTrue(Headless.onFx(() -> view(card).lookup("#overviewOpen").isVisible()));

        // Return opens it too, and a double click.
        Headless.onFx(() -> {
            key(list(card), KeyCode.ENTER);
            return null;
        });
        awaitLine(card, "I have read chapter 4 once more.");
        press(card, "overviewBack");
        select(card, DemoMail.PICTURES);
        Headless.onFx(() -> {
            Node row = list(card).lookupAll(".table-row-cell").stream()
                    .filter(each -> each instanceof TableRow<?> cell && cell.getItem() instanceof Tracked one
                            && one.listing().subject().equals(DemoMail.PICTURES)).findFirst().orElseThrow();
            Event.fireEvent(row, new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, 2, false, false, false, false, true,
                    false, false, false, false, true, new PickResult(row, 5, 5)));
            return null;
        });
        awaitLine(card, "these are the notes of Tuesday.");
        Headless.await("the picture the message carries", () -> !view(card).lookup("#overviewOpened").lookupAll(".image-view").isEmpty());
        nothingWrites(card);
        picture(card, "opened-pictures");

        // A card can be as small as this.
        press(card, "overviewBack");
        select(card, first);
        press(card, "overviewOpen");
        awaitLine(card, "I have read chapter 4 once more.");
        Headless.onFx(() -> {
            card.fxObject().getScene().getWindow().setWidth(760);
            card.fxObject().getScene().getWindow().setHeight(500);
            return null;
        });
        picture(card, "opened-small");
        Headless.onFx(() -> {
            assertFalse(view(card).lookup("#overviewTileSTUCK").getParent().isVisible(), "the numbers leave their room to the message");
            Node bar = view(card).lookup(".overview-opened-bar");
            Node last = view(card).lookup("#overviewOpenedPROCESS");
            assertTrue(last.localToScene(last.getLayoutBounds()).getMaxX() <= bar.localToScene(bar.getLayoutBounds()).getMaxX(), "nothing is cut off");
            return null;
        });
        press(card, "overviewOpenedPROCESS");
        picture(card, "opened-small-process");
        press(card, "overviewBack");
        assertTrue(Headless.onFx(() -> view(card).lookup("#overviewTileSTUCK").getParent().isVisible()));
    }

    /** What is open stays so while the stations are read, and when the kourier moves to where the list does not show it. */
    @Test
    void aReadingLeavesWhatIsOpen() throws Exception {
        Path home = DemoHome.write(Files.createDirectories(root.resolve("moves")), Instant.now());
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewTilePERSON");
        String subject = "Quarterly storage report";
        select(card, subject);
        press(card, "overviewOpen");
        awaitLine(card, "It is about: " + subject);
        RichTextArea text = Headless.onFx(() -> (RichTextArea) view(card).lookup("#overviewOpened").lookup(".rich-text-area"));
        StyledTextModel shown = Headless.onFx(text::getModel);

        // While its way is read again, its process stays as it was drawn.
        Path answers = home.resolve(".ike/kourier/answers/desk");
        Path hold = Files.createFile(answers.resolveSibling("hold-curator-process"));
        press(card, "overviewOpenedPROCESS");
        awaitLine(card, "the kourier is here");
        answered(home, subject);
        press(card, "overviewRefresh");
        Headless.await("the list without the way", () -> view(card).overview().coming(view(card).overview().byId().get(kourier(subject))));
        Headless.onFx(() -> {
            assertTrue(read(card).stream().anyMatch(line -> line.contains("the kourier is here")), read(card).toString());
            assertTrue(words(view(card).lookup("#overviewWay")).contains("Its way through the process is being read."));
            return null;
        });
        Files.delete(hold);
        press(card, "overviewOpenedMESSAGE");
        awaitLine(card, "The list does not show this kourier any more. It stays open.");
        Headless.onFx(() -> {
            assertTrue(read(card).stream().anyMatch(line -> line.contains("It is about: " + subject)), read(card).toString());
            assertSame(text, view(card).lookup("#overviewOpened").lookup(".rich-text-area"));
            assertSame(shown, text.getModel(), "the message was not read a second time");
            assertEquals("", ((Labeled) view(card).lookup("#overviewOpenedPlace")).getText());
            assertTrue(words(view(card).lookup("#overviewWay")).contains(subject));
            return null;
        });
        picture(card, "opened-left-the-list");

        // Going back from it chooses the one that is in its row now, so that there is one to open.
        press(card, "overviewBack");
        Headless.onFx(() -> {
            assertNotNull(list(card).getSelectionModel().getSelectedItem());
            assertEquals(words(view(card).lookup("#overviewWay")).getFirst(), list(card).getSelectionModel().getSelectedItem().listing().subject());
            return null;
        });
        press(card, "overviewOpen");
        awaitLine(card, "From  ");
        press(card, "overviewBack");
        press(card, "overviewShowAll");
        select(card, subject);
        press(card, "overviewOpen");
        awaitLine(card, "It is about: " + subject);

        // When no station that was read has it, nothing of it is shown, and the keyboard stays in the card when the button goes
        // that has it. It is there again with its station.
        Headless.onFx(() -> {
            view(card).lookup("#overviewAddToProject").requestFocus();
            assertEquals("overviewAddToProject", view(card).getScene().getFocusOwner().getId());
            return null;
        });
        String kouriers = Files.readString(answers.resolve("kouriers"));
        Files.writeString(answers.resolve("kouriers"), "[]");
        press(card, "overviewRefresh");
        awaitLine(card, "This kourier is not among those the card tells of now");
        assertTrue(Headless.onFx(() -> read(card)).stream().noneMatch(line -> line.contains(subject)));
        assertEquals("overviewWay", Headless.onFx(() -> view(card).getScene().getFocusOwner().getId()));
        Files.writeString(answers.resolve("kouriers"), kouriers);
        press(card, "overviewRefresh");
        awaitLine(card, "It is about: " + subject);

        // A number of another place shows its list, and not what was open.
        press(card, "overviewTileSTUCK");
        assertEquals(2, (int) Headless.onFx(() -> list(card).getItems().size()));
    }

    /** A person answers it in another window, and it is no longer among those that wait for a person. */
    private static void answered(Path home, String subject) throws IOException {
        Path answers = home.resolve(".ike/kourier/answers/desk");
        String state = "(\"subject\":\"" + Pattern.quote(subject) + "\"[^}]*\"state\":\")WAITING_FOR_CURATOR";
        Files.writeString(answers.resolve("kouriers"), Files.readString(answers.resolve("kouriers")).replaceFirst(state, "$1IN_DIALOG"));
        Path process = answers.resolve("curator-process-" + kourier(subject));
        Files.writeString(process, Files.readString(process).replaceFirst("\\]\\}$", ",{\"at\":\"" + Instant.now()
                + "\",\"act\":\"asked-again\",\"timed\":true,\"station\":\"desk\",\"role\":\"curator\",\"person\":true,\"values\":[]}]}"));
    }

    private static String kourier(String subject) {
        return UUID.nameUUIDFromBytes(subject.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** What is chosen and what is open are the same kourier, in the place the card tells. */
    private static void isAt(KourierOverviewCard card, String subject, String place) throws Exception {
        Headless.onFx(() -> {
            assertEquals(subject, list(card) == null ? words(view(card).lookup("#overviewWay")).getFirst()
                    : list(card).getSelectionModel().getSelectedItem().listing().subject());
            assertEquals(subject, words(view(card).lookup("#overviewWay")).getFirst());
            if (!place.isEmpty()) {
                assertEquals(place, ((Labeled) view(card).lookup("#overviewOpenedPlace")).getText());
            }
            return null;
        });
    }

    /** The list goes on from the row the open kourier had, in which the one after it is now. */
    @Test
    void theListGoesOnWhereTheOpenOneWas() throws Exception {
        Path home = DemoHome.write(Files.createDirectories(root.resolve("goes-on")), Instant.now());
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewTilePERSON");
        String gone = "The list does not show this kourier any more. It stays open.";
        select(card, DemoMail.PICTURES);
        press(card, "overviewOpen");
        isAt(card, DemoMail.PICTURES, "5 of 7");
        answered(home, DemoMail.PICTURES);
        press(card, "overviewRefresh");
        awaitLine(card, gone);
        press(card, "overviewBack");
        isAt(card, "Can you look at the draft agenda?", "");

        press(card, "overviewOpen");
        isAt(card, "Can you look at the draft agenda?", "5 of 6");
        answered(home, "Can you look at the draft agenda?");
        press(card, "overviewRefresh");
        awaitLine(card, gone);
        press(card, "overviewNext");
        isAt(card, "Quarterly storage report", "5 of 5");

        answered(home, "Quarterly storage report");
        press(card, "overviewRefresh");
        awaitLine(card, gone);
        press(card, "overviewPrevious");
        isAt(card, "Approve travel to the March working group", "4 of 4");

        // A click with Cmd takes the choice from the row. Its way is still there, and so the button opens it.
        press(card, "overviewBack");
        Headless.onFx(() -> {
            list(card).getSelectionModel().clearSelection();
            return null;
        });
        press(card, "overviewOpen");
        isAt(card, "Approve travel to the March working group", "4 of 4");
        awaitLine(card, "Please approve this trip or send it back.");
    }

    /** Opening a kourier can begin a reading, and what another card stored since then changes the list. */
    @Test
    void theWantedOneIsOpenedWhenTheListChangesJustThen() throws Exception {
        Path home = DemoHome.write(Files.createDirectories(root.resolve("just-then")), Instant.now());
        String wanted = "Quick question about lunch";
        Files.delete(home.resolve(".ike/kourier/answers/desk/curator-process-" + kourier(wanted)));
        new BookStore(home).change(nothing -> new Book(List.of(), List.of(), new People(Map.of(), Optional.of(Set.of("desk")))));
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        int row = Headless.onFx(() -> {
            List<String> subjects = list(card).getItems().stream().map(one -> one.listing().subject()).toList();
            int at = subjects.indexOf(wanted);
            assertTrue(subjects.indexOf("Vendor newsletter, winter issue") < at - 1, subjects.toString());
            list(card).getSelectionModel().select(at - 1);
            return at;
        });
        press(card, "overviewOpen");
        // The newsletter is at the other person's station, and as the other review of an item it is not told of any more.
        new BookStore(home).change(book -> new Book(book.projects(), List.of(new DualReview("r", "Item",
                List.of(kourier("Approve travel to the March working group")), List.of(kourier("Vendor newsletter, winter issue")), List.of(),
                Instant.now(), Optional.empty())), book.people()));
        press(card, "overviewNext");
        Headless.await("the list without the newsletter", () -> view(card).overview().kouriers().stream()
                .noneMatch(one -> one.listing().subject().startsWith("Vendor")) && status(card).startsWith("Read at"));
        isAt(card, wanted, row + " of " + (DemoHome.OPEN + DemoHome.FINISHED - 1));
        awaitLine(card, "It is about: " + wanted);
    }

    /** What is asked for a kourier that is not open any more is not waited for. */
    @Test
    void thePicturesOfAMessageThatIsGoneAreNotWaitedFor() throws Exception {
        Tracked kourier = ExaminerTest.kourier(Standing.WAITING_FOR_CURATOR, 3, "", "", "", ExaminerTest.ASKED, ExaminerTest.DESK);
        for (boolean closes : new boolean[] {false, true}) {
            CountDownLatch asked = new CountDownLatch(1);
            CountDownLatch stopped = new CountDownLatch(1);
            Examiner examiner = new Examiner(Path.of("/home/of/nobody"), (line, input) -> {
                if (!line.contains("curator-pictures")) {
                    return new CuratorClient.Answer(0, DemoMail.message(ExaminerTest.KOURIER, DemoMail.PICTURES, "Sam Ortiz <sam@example.org>",
                            Instant.parse("2026-12-31T12:00:00Z"), 1, 3), "");
                }
                asked.countDown();
                try {
                    new CountDownLatch(1).await();
                } catch (InterruptedException e) {
                    stopped.countDown();
                    Thread.currentThread().interrupt();
                }
                throw new IOException("Interrupted while waiting for the command.");
            });
            OpenedPane pane = Headless.onFx(() -> {
                OpenedPane made = new OpenedPane(examiner, () -> { }, () -> { }, by -> { });
                made.show(kourier, false, new OpenedPane.Row(0, 1, false, false));
                return made;
            });
            assertTrue(asked.await(30, TimeUnit.SECONDS));
            Headless.onFx(() -> {
                if (closes) {
                    pane.close();
                } else {
                    pane.empty();
                }
                return null;
            });
            assertTrue(stopped.await(30, TimeUnit.SECONDS), "when it " + (closes ? "closes" : "goes back"));
            Headless.onFx(() -> {
                pane.close();
                return null;
            });
        }
    }

    @Test
    void whyAMessageCannotBeReadIsToldAndItCanBeTriedAgain() throws Exception {
        Path home = DemoHome.write(Files.createDirectories(root.resolve("no-message")), Instant.now());
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        select(card, "Room change for Friday");
        String kourier = Headless.onFx(() -> list(card).getSelectionModel().getSelectedItem().listing().kourier());
        Path message = home.resolve(".ike/kourier/answers/desk/curator-message-" + kourier);
        String kept = Files.readString(message);
        Files.delete(message);
        press(card, "overviewOpen");
        awaitLine(card, "desk (this Mac): This is an invented station.");
        picture(card, "opened-no-message");
        // Each try leaves the button and the keyboard where they are, and with the message they are not needed any more.
        Headless.onFx(() -> {
            view(card).lookup("#overviewOpenAgain").requestFocus();
            ((ButtonBase) view(card).lookup("#overviewOpenAgain")).fire();
            assertEquals("overviewOpenAgain", view(card).getScene().getFocusOwner().getId());
            assertTrue(view(card).lookup("#overviewOpenAgain").isVisible());
            return null;
        });
        awaitLine(card, "desk (this Mac): This is an invented station.");
        assertEquals("overviewOpenAgain", Headless.onFx(() -> view(card).getScene().getFocusOwner().getId()));
        Files.writeString(message, kept);
        press(card, "overviewOpenAgain");
        awaitLine(card, "It is about: Room change for Friday");
        assertEquals("overviewBack", Headless.onFx(() -> view(card).getScene().getFocusOwner().getId()));
    }

    /** The list can be sorted after a kourier was chosen, and a person can go through it with the keyboard alone. */
    @Test
    void theKeyboardGoesThroughTheListAsItIsSorted() throws Exception {
        KourierOverviewCard card = card(demo, UUID.randomUUID());
        awaitRead(card);
        select(card, "Your subscription renews soon");
        int last = DemoHome.OPEN + DemoHome.FINISHED;
        Headless.onFx(() -> {
            TableColumn<Tracked, ?> name = list(card).getColumns().getFirst();
            list(card).getSortOrder().setAll(List.of(name));
            assertEquals(last - 1, list(card).getSelectionModel().getSelectedIndex(), "the last one by name, and not the last one before");
            return null;
        });
        press(card, "overviewOpen");
        awaitLine(card, "From  ");
        assertEquals(last + " of " + last, Headless.onFx(() -> ((Labeled) view(card).lookup("#overviewOpenedPlace")).getText()));

        // At the end of the list the button keeps the keyboard, does nothing and says so.
        Headless.onFx(() -> {
            Node next = view(card).lookup("#overviewNext");
            next.requestFocus();
            ((ButtonBase) next).fire();
            assertTrue(next.isFocused());
            assertEquals("Next, there is none. Open now: Your subscription renews soon, " + last + " of " + last, next.getAccessibleText());
            view(card).lookup("#overviewPrevious").requestFocus();
            ((ButtonBase) view(card).lookup("#overviewPrevious")).fire();
            assertEquals((last - 1) + " of " + last, ((Labeled) view(card).lookup("#overviewOpenedPlace")).getText());
            assertTrue(next.getAccessibleText().startsWith("Next. Open now: "), next.getAccessibleText());
            return null;
        });

        // Escape goes back from the way beside it too.
        Headless.onFx(() -> {
            key(view(card).lookup("#overviewWay"), KeyCode.ESCAPE);
            return null;
        });
        Headless.await("the list with the keyboard", () -> list(card) != null && list(card).isFocused());
    }

    private static List<String> lines(OpenedPane pane) {
        List<String> lines = new ArrayList<>();
        collect(pane, lines);
        return lines;
    }

    /**
     * A kourier can become one of two reviews while it is open, and a reading tells a kourier before it has its way. The
     * numbers that would tell the answer go at once, and what may be shown stays.
     */
    @Test
    void whatIsOpenFollowsWhatTheCardKnows() throws Exception {
        Tracked answered = ExaminerTest.kourier(Standing.SETTLED, 6, "Archive mail", "chose", "archive", ExaminerTest.and(
                ExaminerTest.act(5, "chose", "curator", true, "Archive mail"), ExaminerTest.act(6, "scored", "scoring", false, "Archive mail"),
                ExaminerTest.act(7, "decided", "kernel", false, "Archive mail"), ExaminerTest.moved(7, "decided")), ExaminerTest.DESK);
        Tracked coming = new Tracked(answered.listing(), answered.copies(), answered.telling(), Optional.empty(), List.of(), Optional.empty(),
                List.of(), List.of(), true, true);
        List<String> ran = Collections.synchronizedList(new ArrayList<>());
        Examiner examiner = new Examiner(Path.of("/home/of/nobody"), (line, input) -> {
            ran.add(line.getLast());
            return new CuratorClient.Answer(0, DemoMail.message(ExaminerTest.KOURIER, "An invented message", "Sam Ortiz <sam@example.org>",
                    Instant.parse("2026-12-31T12:00:00Z"), 2, 6), "");
        });
        OpenedPane.Row row = new OpenedPane.Row(0, 1, false, false);
        OpenedPane pane = Headless.onFx(() -> {
            OpenedPane made = new OpenedPane(examiner, () -> { }, () -> { }, by -> { });
            Stage stage = new Stage();
            stage.setScene(new Scene(made, 700, 500));
            stage.show();
            made.show(answered, false, row);
            return made;
        });
        try {
            Headless.await("the message", () -> lines(pane).contains("Kourier  round 2, 6 commits"));
            Headless.onFx(() -> {
                pane.show(answered.withoutAnswer(), false, row);
                assertTrue(lines(pane).contains("Kourier  round 1, 3 commits"), lines(pane).toString());
                // While its way is read again, it stays as it was.
                pane.show(coming, true, row);
                assertTrue(lines(pane).contains("Kourier  round 1, 3 commits"), lines(pane).toString());
                assertTrue(pane.drawsProcess());
                pane.show(answered.withoutAnswer(), false, row);
                assertEquals(1, ran.size(), "it was asked for once");
                // When its way was not given, it is not known any more what may be told.
                pane.show(coming, false, row);
                assertTrue(lines(pane).contains(Examiner.NOT_READ), lines(pane).toString());
                assertTrue(lines(pane).stream().noneMatch(line -> line.startsWith("Kourier  ")), lines(pane).toString());
                return null;
            });
            Headless.onFx(() -> {
                pane.show(answered.withoutAnswer(), false, row);
                return null;
            });
            Headless.await("it once more", () -> lines(pane).contains("Kourier  round 1, 3 commits"));
            // One that was open before anybody knew that it is a review keeps nothing of it while its way is read.
            Headless.onFx(() -> {
                pane.empty();
                pane.show(answered, false, row);
                return null;
            });
            Headless.await("all of it", () -> lines(pane).contains("Kourier  round 2, 6 commits"));
            Headless.onFx(() -> {
                pane.show(coming, true, row);
                assertTrue(lines(pane).stream().noneMatch(line -> line.startsWith("Kourier  ")), lines(pane).toString());
                return null;
            });
        } finally {
            Headless.onFx(() -> {
                pane.close();
                pane.getScene().getWindow().hide();
                return null;
            });
        }
    }

    /** What nobody knows of a review is not told as a number either, which would be more after an answer. */
    @Test
    void aReviewWhoseWayIsNotKnownShowsNoNumber() throws Exception {
        Path home = DemoHome.writeWithProjects(Files.createDirectories(root.resolve("not-known")), Instant.now());
        String subject = "Please review for the lab: Malignant wound";
        for (String station : List.of("desk", "lab", "clinic")) {
            Files.delete(home.resolve(".ike/kourier/answers").resolve(station).resolve("curator-process-" + kourier(subject)));
        }
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        select(card, subject);
        Headless.onFx(() -> {
            list(card).scrollTo(list(card).getSelectionModel().getSelectedIndex());
            return null;
        });
        Headless.onFx(() -> {
            view(card);
            List<TableRow<?>> shown = list(card).lookupAll(".table-row-cell").stream().<TableRow<?>>map(row -> (TableRow<?>) row)
                    .filter(row -> row.getItem() != null).toList();
            TableRow<?> review = shown.stream().filter(row -> ((Tracked) row.getItem()).listing().subject().equals(subject)).findFirst().orElseThrow();
            assertTrue(words(review).stream().noneMatch(word -> word.endsWith(" of 40")), words(review).toString());
            assertTrue(shown.stream().filter(row -> row != review).anyMatch(row -> words(row).stream().anyMatch(word -> word.endsWith(" of 40"))));
            return null;
        });
        press(card, "overviewOpen");
        awaitLine(card, Examiner.NOT_READ);
        picture(card, "opened-not-known");
    }

    /** What is opened tells an answer no more than the pages do, while the other review is out. */
    @Test
    void anOpenedReviewTellsNoAnswer() throws Exception {
        Instant now = Instant.now();
        List<String> told = new ArrayList<>();
        for (String answer : List.of("Archive mail", "Keep in inbox", "Mark as junk", "Delegate mail")) {
            Path home = DemoHome.writeWithProjects(Files.createDirectories(root.resolve("opened-" + answer.charAt(0) + answer.length())), now, answer);
            assertTrue(Files.exists(home.resolve(".ike").resolve(BookStore.FOLDER).resolve("projects.json")));
            KourierOverviewCard card = card(home, UUID.randomUUID());
            awaitRead(card);
            select(card, "Please review for the clinic: Malignant wound");
            press(card, "overviewOpen");
            awaitLine(card, "It is about: Please review for the clinic: Malignant wound");
            List<String> lines = new ArrayList<>(Headless.onFx(() -> read(card)));
            assertTrue(lines.contains("Kourier  round 1, 3 commits"), "as it was before the answer: " + lines);
            press(card, "overviewOpenedPROCESS");
            awaitLine(card, "✓");
            lines.addAll(Headless.onFx(() -> read(card)));
            lines.addAll(Headless.onFx(() -> words(view(card).lookup("#overviewWay"))));
            told.add(String.join("\n", lines));
            if (told.size() == 1) {
                picture(card, "opened-hidden");
            }
            close(card);
        }
        told.forEach(one -> assertEquals(told.getFirst(), one));
    }
}
