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
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.project.Board;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.BookStore;
import network.ike.komet.kourier.overview.project.DualReview;
import network.ike.komet.kourier.overview.project.Fleet;
import network.ike.komet.kourier.overview.project.People;
import network.ike.komet.kourier.overview.project.Project;
import network.ike.komet.kourier.overview.project.ProjectActivity;
import network.ike.komet.kourier.overview.project.ReviewNow;
import network.ike.komet.kourier.overview.project.Seen;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pages of projects and of dual reviews, on invented stations, and the forms in the card. */
class KourierProjectsIT extends CardInAWindow {

    private Path projects(String name) throws Exception {
        return DemoHome.writeWithProjects(Files.createDirectories(root.resolve(name)), Instant.now());
    }

    @SuppressWarnings("unchecked")
    static TableView<ReviewNow> reviews(KourierOverviewCard card) {
        return (TableView<ReviewNow>) view(card).lookup("#overviewReviews");
    }

    /** Chooses a row of the list of projects; the first is that of all. */
    private static void project(KourierOverviewCard card, int row) throws Exception {
        Headless.onFx(() -> {
            ((ListView<?>) view(card).lookup("#overviewProjects")).getSelectionModel().select(row);
            return null;
        });
    }

    private static List<String> said(KourierOverviewCard card, String id) throws Exception {
        return Headless.onFx(() -> words(view(card).lookup("#" + id)));
    }

    private static boolean says(KourierOverviewCard card, String id, String part) throws Exception {
        return said(card, id).stream().anyMatch(line -> line.contains(part));
    }

    private static void type(KourierOverviewCard card, String id, String text) throws Exception {
        Headless.onFx(() -> {
            ((TextInputControl) view(card).lookup("#" + id)).setText(text);
            return null;
        });
    }

    /** Presses a key where the keyboard is, and gives back whether it came out of the card. */
    private static boolean key(KourierOverviewCard card, KeyCode code) throws Exception {
        return Headless.onFx(() -> {
            boolean[] out = {false};
            EventHandler<KeyEvent> around = event -> out[0] = true;
            Node top = card.fxObject().getScene().getRoot();
            top.addEventHandler(KeyEvent.KEY_PRESSED, around);
            Node owner = card.fxObject().getScene().getFocusOwner();
            Event.fireEvent(owner, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
            top.removeEventHandler(KeyEvent.KEY_PRESSED, around);
            return out[0];
        });
    }

    private static String keyboard(KourierOverviewCard card) throws Exception {
        Thread.sleep(50);                                           // a form takes the keyboard when it is laid out
        return Headless.onFx(() -> {
            Node owner = card.fxObject().getScene().getFocusOwner();
            return owner == null ? "" : String.valueOf(owner.getId());
        });
    }

    private static boolean asks(KourierOverviewCard card) throws Exception {
        return Headless.onFx(() -> view(card).lookup("#overviewForm") != null);
    }

    @Test
    void bothPagesCanBeSeen() throws Exception {
        KourierOverviewCard card = card(projects("seen"), UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewPagePROJECTS");
        picture(card, "projects-all");
        assertEquals(List.of("All projects", "Wound terminology, release 4", "1 of 5 activities done"), said(card, "overviewProjects").subList(0, 3));
        List<String> calls = said(card, "overviewCalls");
        int lab = calls.indexOf("The person at lab");
        assertEquals(List.of("The person at lab", "Review", "5", "8 d"), calls.subList(lab, lab + 4));
        assertTrue(says(card, "overviewProject", "It waits longer for lab: by more than a day and more than half as long again in "), said(card, "overviewProject").toString());
        assertTrue(calls.contains("You, at desk"), "desk is the person's own station");
        Headless.onFx(() -> {
            ((ScrollPane) view(card).lookup("#overviewProject").getParent().getParent().getParent()).setVvalue(1);
            return null;
        });
        picture(card, "projects-person-or-step");

        // From a line to the kouriers it is about, and from an activity to its dual reviews.
        Headless.onFx(() -> {
            view(card).lookupAll("#overviewCalls .hyperlink").stream().map(Hyperlink.class::cast).filter(one -> one.getText().equals("5"))
                    .findFirst().orElseThrow().fire();
            assertEquals(OverviewView.Page.KOURIERS, view(card).page());
            assertEquals(5, list(card).getItems().size());
            assertEquals("Only: Review, The person at lab", ((Label) view(card).lookup("#overviewOnly")).getText());
            return null;
        });
        press(card, "overviewPagePROJECTS");
        project(card, 1);
        picture(card, "projects-one");
        press(card, "overviewActivity-terms");
        picture(card, "projects-activity");
        press(card, "overviewChangeActivity");
        picture(card, "projects-form");
        press(card, "overviewFormNo");
        press(card, "overviewActivityReviews");
        assertEquals(12, (int) Headless.onFx(() -> reviews(card).getItems().size()));
        press(card, "overviewReviewsAll");
        assertEquals(16, (int) Headless.onFx(() -> reviews(card).getItems().size()));
        Headless.onFx(() -> {
            reviews(card).getSelectionModel().select(reviews(card).getItems().stream()
                    .filter(one -> one.state() == ReviewNow.State.ADJUDICATED).findFirst().orElseThrow());
            return null;
        });
        picture(card, "reviews-all");
        assertTrue(says(card, "overviewReview", "What stands: Keep in inbox, as the first."));
        press(card, "overviewChangeReview");
        picture(card, "reviews-form");
        press(card, "overviewFormNo");
        press(card, "overviewStateNotoveryet");
        Headless.onFx(() -> {
            reviews(card).getSelectionModel().select(0);
            return null;
        });
        picture(card, "reviews-open");
        press(card, "overviewReviewKourierSecond");
        picture(card, "reviews-hidden");
        assertTrue(says(card, "overviewKouriers", "Please review for the clinic: Skin tear, category 3"), "the row is where it can be seen");
        Headless.onFx(() -> {
            card.fxObject().getScene().getWindow().setWidth(760);
            return null;
        });
        press(card, "overviewPageREVIEWS");
        picture(card, "reviews-narrow");
        Headless.onFx(() -> {
            for (OverviewView.Page page : OverviewView.Page.values()) {
                Region name = (Region) view(card).lookup("#overviewPage" + page.name());
                assertTrue(name.getWidth() >= name.prefWidth(-1), page + " can be read whole");
            }
            Region refresh = (Region) view(card).lookup("#overviewRefresh");
            assertTrue(refresh.localToScene(refresh.getWidth(), 0).getX() <= 760);
            return null;
        });
        press(card, "overviewPagePROJECTS");
        picture(card, "projects-narrow");
        press(card, "overviewPeople");
        picture(card, "people-form");
    }

    /** KEC's ruling: a reviewer sees nothing of the other review before both are in. */
    @Test
    void noPageTellsAnAnswerWhileTheOtherReviewIsOut() throws Exception {
        List<String> pages = new ArrayList<>();
        Instant now = Instant.now();
        for (String answer : List.of("Archive mail", "Keep in inbox", "Mark as junk", "Defer mail")) {
            Path home = DemoHome.writeWithProjects(Files.createDirectories(root.resolve("hidden-" + answer.charAt(0))), now, answer);
            KourierOverviewCard card = card(home, UUID.randomUUID());
            awaitRead(card);
            press(card, "overviewPageREVIEWS");
            press(card, "overviewStateInreview");                   // so few that each of them is seen
            Headless.onFx(() -> {
                TableView<ReviewNow> table = reviews(card);
                table.getSelectionModel().select(table.getItems().stream().filter(one -> one.review().item().equals("Laterality of the lung"))
                        .findFirst().orElseThrow());
                return null;
            });
            List<String> told = new ArrayList<>();
            for (OverviewView.Page page : OverviewView.Page.values()) {
                press(card, "overviewPage" + page.name());
                told.addAll(Headless.onFx(() -> words(view(card))));
            }
            press(card, "overviewPageKOURIERS");
            // The answer that is in, of an item whose other review is out.
            Tracked hidden = Headless.onFx(() -> list(card).getItems().stream()
                    .filter(one -> one.listing().subject().equals("Please review for the clinic: Malignant wound")).findFirst().orElseThrow());
            assertTrue(hidden.hidden());
            assertEquals("", hidden.listing().decision());
            assertEquals(List.of(), hidden.choices());
            Headless.onFx(() -> {
                view(card).show(OverviewView.Page.KOURIERS);
                list(card).getSelectionModel().select(hidden);
                return null;
            });
            List<String> way = said(card, "overviewWay");
            assertTrue(way.stream().anyMatch(line -> line.contains("hidden here until both are in")), way.toString());
            assertTrue(way.stream().anyMatch(line -> line.equals("The person at clinic responded.")), way.toString());
            assertTrue(way.stream().noneMatch(line -> line.contains("Archive mail") || line.contains("picked")), way.toString());
            // The other half of the person's own review is nowhere, and not even that it is in.
            assertTrue(Headless.onFx(() -> list(card).getItems().stream()
                    .noneMatch(one -> one.listing().subject().equals("Please review for the clinic: Laterality of the lung"))));
            assertTrue(told.contains(Told.CONCEALED) && told.contains("until both are in, or you answer it"));
            // A list may hold its rows in another order than it shows them.
            String order = Headless.onFx(() -> list(card).getItems().stream().map(one -> one.listing().subject()).collect(Collectors.joining("\n")));
            pages.add(order + "\n\n" + told.stream().filter(line -> !line.startsWith("Read at ")).sorted().collect(Collectors.joining("\n")));
        }
        pages.forEach(page -> assertEquals(pages.getFirst(), page));
    }

    /** While it is not known which kouriers are in a dual review, those that the file names are not told of. */
    @Test
    void anAnswerStaysHiddenThoughTheFileCannotBeRead() throws Exception {
        Path home = projects("newer");
        Path file = home.resolve(".ike").resolve(BookStore.FOLDER).resolve("projects.json");
        Path seen = file.resolveSibling("seen.json");
        String text = Files.readString(file);
        Files.writeString(file, text.replace("\"form\" : 1", "\"form\" : 9").replace("\"form\": 1", "\"form\": 9"));
        Files.writeString(seen, "{\"form\": 1}");
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        List<String> notes = Headless.onFx(() -> notes(card));
        assertTrue(notes.stream().anyMatch(line -> line.startsWith("Your projects are not shown as they are now")), notes.toString());
        assertTrue(notes.stream().anyMatch(line -> line.contains("are left out of the list and the numbers. They are in that file")), notes.toString());
        assertTrue(Headless.onFx(() -> list(card).getItems().stream().noneMatch(one -> one.listing().subject().endsWith("Malignant wound"))));
        String unknown = "It is not known which kouriers are in a dual review";
        assertTrue(notes.stream().noneMatch(line -> line.startsWith(unknown)), notes.toString());
        assertEquals("{\"form\": 1}", Files.readString(seen), "nothing is written while it is not known what counts");
        // Of a file that was cut short it is not known what the rest named, and whoever reads the list is told.
        Files.writeString(file, text.substring(0, text.indexOf("\"dualReviews\" : [ {")));
        KourierOverviewCard cut = card(home, UUID.randomUUID());
        awaitRead(cut);
        assertTrue(Headless.onFx(() -> notes(cut)).stream().anyMatch(line -> line.startsWith(unknown)));
        // Another card can read it again, or the person has put it right.
        Files.writeString(file, text);
        read(card);
        assertTrue(Headless.onFx(() -> list(card).getItems().stream().anyMatch(one -> one.listing().subject().endsWith("Malignant wound")
                && one.hidden())));
        assertFalse(Files.readString(seen).equals("{\"form\": 1}"));
        Files.writeString(seen, "not it");
        read(card);
        assertTrue(Headless.onFx(() -> notes(card)).stream().anyMatch(line -> line.contains("It was put aside as seen-1.json")));
        assertEquals("not it", Files.readString(seen.resolveSibling("seen-1.json")));
    }

    @Test
    void aProjectIsMadeWithTheKeyboardAndKeptForTheNextCard() throws Exception {
        Path home = DemoHome.write(Files.createDirectories(root.resolve("made")), Instant.now());
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewPagePROJECTS");
        assertTrue(says(card, "overviewProject", "A project has activities."));
        picture(card, "projects-none");
        press(card, "overviewNewProject");
        assertEquals("overviewProjectName", keyboard(card));
        assertFalse(key(card, KeyCode.ENTER), "no key goes on to the journal");
        assertTrue(says(card, "overviewForm", "The project needs a name."));
        type(card, "overviewProjectName", "Trip");
        assertFalse(key(card, KeyCode.ENTER));
        assertFalse(asks(card));
        assertEquals("overviewNewProject", keyboard(card));

        press(card, "overviewAddActivity");
        type(card, "overviewActivityName", "Get it approved");
        Headless.onFx(() -> {
            ((DatePicker) view(card).lookup("#overviewActivityDue")).getEditor().setText("soon");
            return null;
        });
        press(card, "overviewFormYes");
        assertTrue(said(card, "overviewForm").stream().anyMatch(line -> line.startsWith("This is no day. Write it as in: ")));
        Headless.onFx(() -> {
            ((DatePicker) view(card).lookup("#overviewActivityDue")).getEditor().setText("");
            return null;
        });
        assertFalse(said(card, "overviewForm").stream().anyMatch(line -> line.startsWith("This is no day.")), "it was corrected");
        press(card, "overviewActivityKourier");
        type(card, "overviewActivityKourierWords", "travel office");
        assertEquals(1, (int) Headless.onFx(() -> ((ListView<?>) view(card).lookup("#overviewActivityKourierList")).getItems().size()));
        picture(card, "picker");
        key(card, KeyCode.ENTER);
        assertTrue(says(card, "overviewForm", "Approve travel to the March working group"));
        press(card, "overviewFormYes");
        assertFalse(asks(card));
        assertTrue(says(card, "overviewActivity", "Waits for desk, 3 d"));
        assertTrue(says(card, "overviewCalls", "The person at desk"));
        press(card, "overviewChangeActivity");
        assertTrue(says(card, "overviewForm", "Approve travel to the March working group"), "a form for one with a kourier opens");
        type(card, "overviewActivityName", "Get it signed");
        press(card, "overviewFormYes");
        press(card, "overviewChangeActivity");
        type(card, "overviewActivityName", "Get it approved");
        press(card, "overviewFormYes");
        assertFalse(asks(card), "a second change is made to what the first one left");

        // A second card shows it, and what it changes is not undone by the first.
        KourierOverviewCard other = card(home, UUID.randomUUID());
        awaitRead(other);
        press(other, "overviewPagePROJECTS");
        project(other, 1);
        press(card, "overviewAddActivity");
        type(card, "overviewActivityName", "Book it");
        press(other, "overviewAddActivity");
        type(other, "overviewActivityName", "Pack");
        press(other, "overviewFormYes");
        press(card, "overviewFormYes");
        assertTrue(says(card, "overviewForm", "Nothing was done. This was changed in another card since."));
        assertTrue(asks(card), "what was typed stays");
        press(card, "overviewFormNo");
        assertEquals(List.of("Get it approved", "Pack"), new BookStore(home).read().projects().getFirst().activities().stream()
                .map(ProjectActivity::name).toList());
        assertTrue(says(card, "overviewProject", "Pack"), "the other card's activity is shown here now");

        // Return and Escape both keep what a question would take away.
        press(card, "overviewRemoveProject");
        assertTrue(says(card, "overviewForm", "Its 2 activities go too. The kouriers stay as they are."));
        assertEquals("overviewFormNo", keyboard(card));
        assertFalse(key(card, KeyCode.ENTER));
        assertTrue(asks(card));
        assertFalse(key(card, KeyCode.ESCAPE));
        assertFalse(asks(card));
        assertEquals(1, new BookStore(home).read().projects().size());
        assertEquals("overviewRemoveProject", keyboard(card));
        press(card, "overviewRemoveProject");
        press(card, "overviewFormYes");
        assertEquals(List.of(), new BookStore(home).read().projects());
        assertTrue(says(card, "overviewProject", "A project has activities."));
        assertEquals("overviewProjectScroll", keyboard(card), "the button is gone, and the keyboard stays in the page");
    }

    /** What somebody said is done waits for nothing more, unless they say first that it is not done. */
    @Test
    void whatIsDoneByHandTakesNothingMore() throws Exception {
        Path home = projects("done");
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewPagePROJECTS");
        project(card, 1);
        press(card, "overviewActivity-choose");
        assertTrue(says(card, "overviewActivity", "Not done after all"));
        assertTrue(Headless.onFx(() -> view(card).lookup("#overviewActivityAddReviews") == null));
        press(card, "overviewChangeActivity");
        press(card, "overviewActivityKourier");
        type(card, "overviewActivityKourierWords", "travel office");
        key(card, KeyCode.ENTER);
        press(card, "overviewFormYes");
        assertTrue(says(card, "overviewForm", "Somebody said that the activity \"Choose the terms\" is done. Say first that it is not."),
                said(card, "overviewForm").toString());
        press(card, "overviewFormNo");
        // Its reviews go on although it waits for another activity now, so it is not one that has not begun.
        press(card, "overviewDone");
        assertTrue(says(card, "overviewProject", "Waits, 5 of 12 over"), said(card, "overviewProject").toString());

        // Another card says that it is done, and then this one does. It is as both want it, and there is nothing to be told.
        KourierOverviewCard other = card(home, UUID.randomUUID());
        awaitRead(other);
        press(other, "overviewPagePROJECTS");
        project(other, 1);
        press(other, "overviewActivity-choose");
        press(other, "overviewDone");
        press(card, "overviewDone");
        assertTrue(says(card, "overviewActivity", "Not done after all"));
        assertFalse(says(card, "overviewProject", "Nothing was done"), said(card, "overviewProject").toString());
        // Where the other one changed something else, this one has to look at it again.
        press(other, "overviewChangeActivity");
        type(other, "overviewActivityName", "Choose the words");
        press(other, "overviewFormYes");
        press(card, "overviewDone");
        assertTrue(says(card, "overviewProject", "Nothing was done. This was changed in another card since."));
    }

    /** From a line of what is to be done to its activity. The keyboard goes to something that is seen. */
    @Test
    void theKeyboardGoesToWhatIsSeen() throws Exception {
        Path home = projects("keyboard");
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        List<String> some = Headless.onFx(() -> list(card).getItems().stream().map(one -> one.listing().kourier()).toList());
        new BookStore(home).change(book -> {
            Project project = book.projects().getFirst();
            ProjectActivity one = project.activity("questions").orElseThrow();
            List<ProjectActivity.Need> many = some.stream().filter(id -> !book.kouriers().contains(id)).limit(9).map(id -> new ProjectActivity.Need(id, false)).toList();
            return book.with(project.with(new ProjectActivity(one.id(), one.name(), one.due(), one.after(), many, one.reviews(), one.doer(), one.doneAt())));
        });
        read(card);
        for (int high : List.of(1000, 500)) {
            Headless.onFx(() -> {
                card.fxObject().getScene().getWindow().setHeight(high);
                return null;
            });
            press(card, "overviewPagePROJECTS");
            project(card, 0);
            Thread.sleep(100);
            Headless.onFx(() -> {
                view(card).lookupAll("#overviewCalls .hyperlink").stream().map(Hyperlink.class::cast).filter(one -> one.getId().startsWith("overviewHeld-")
                                && one.getText().startsWith("Answer the questions"))
                        .findFirst().orElseThrow().fire();
                return null;
            });
            assertEquals(high == 1000 ? "overviewChangeActivity" : "overviewProjectScroll", keyboard(card));
            assertTrue(Headless.onFx(() -> high != 1000 || Form.isInSight(card.fxObject().getScene().getFocusOwner())));
        }
        // What a message is about can be longer than its link.
        assertEquals(9L, (long) Headless.onFx(() -> view(card).lookupAll("#overviewActivity .hyperlink").stream().map(Hyperlink.class::cast)
                .filter(one -> one.getId().startsWith("overviewNeed-") && one.getText().equals(one.getTooltip().getText())).count()));
    }

    /**
     * Lab may be asked for both reviews, and is told why neither is shown. The words are the same whoever was asked for which,
     * and whether the clinic answered while it was away.
     */
    @Test
    void whoMayGiveEitherReviewIsToldSo() throws Exception {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 5).also("clinic");
        fleet.asked("a2", "clinic", 5).also("lab");
        fleet.asked("b1", "lab", 5);
        fleet.asked("b2", "lab", 5);
        Book book = new Book(List.of(new Project("p", "Pilot", List.of(new ProjectActivity("x", "Terms", Optional.empty(), Set.of(), List.of(),
                List.of("a", "b"), "", Optional.empty())))), List.of(new DualReview("a", "Item a", List.of("a1"), List.of("a2"), List.of(), Fleet.ago(30),
                Optional.empty()), new DualReview("b", "Item b", List.of("b1"), List.of("b2"), List.of(), Fleet.ago(30), Optional.empty())),
                new People(Map.of(), Optional.of(Set.of("lab"))));
        Board read = Board.of(fleet.overview(), book, Seen.NOTHING, ZoneOffset.UTC);
        Board away = Board.of(fleet.away("desk").overview(), book, read.seen(Seen.NOTHING), ZoneOffset.UTC);
        assertEquals("", told(read, "Item b").stream().filter(line -> line.startsWith("Which of the two")).collect(Collectors.joining()));
        assertTrue(told(read, "Item a").containsAll(List.of(Told.CONCEALED, "until both are in, or you answer it", "Which of the two is yours is not told"
                + " here, because that could tell you that the other one is in. Neither is told of until you have answered one. What is asked of you is in "
                + DecisionWindow.HERE.place() + DecisionWindow.HERE.exception() + ".")), told(read, "Item a").toString());
        assertTrue(told(away, "Item b").contains("Which of the two is yours is not told here, because that could tell you that the other one is in."
                + " desk was not read, so it is not known who was asked for each of them. Neither is told of until you have answered one, or until that is"
                + " known. What is asked of you is in " + DecisionWindow.HERE.place() + DecisionWindow.HERE.exception() + "."), told(away, "Item b").toString());
        assertTrue(told(away, "").contains("Of 2 items you give one review, or may be asked to. Until both are in, this list leaves out what could tell you"
                + " that the other one is in. All that is asked of you is in " + DecisionWindow.HERE.place() + DecisionWindow.HERE.exception() + "."), told(away, "").toString());
        // The clinic is asked for the first one while it is away.
        List<List<String>> each = new ArrayList<>();
        for (boolean answers : List.of(false, true)) {
            Fleet other = new Fleet("desk", "lab", "clinic");
            Fleet.Kourier first = other.asked("a1", "lab", 7);
            other.asked("a2", "clinic", 7).also("lab");
            Seen seen = Board.of(other.overview(), book, Seen.NOTHING, ZoneOffset.UTC).seen(Seen.NOTHING);
            if (answers) {
                first.also("clinic").answeredAt("clinic", 3, "Archive mail");
            }
            each.add(told(Board.of(other.away("clinic").overview(), book, seen, ZoneOffset.UTC), "Item a"));
        }
        assertEquals(each.getFirst(), each.getLast());
    }

    /** What the page of the dual reviews tells of an item, or that of the projects of all. */
    private static List<String> told(Board board, String item) throws Exception {
        return Headless.onFx(() -> {
            Projects projects = new Projects(() -> root, Instant::now);
            Goes goes = new Goes() {
                @Override
                public void kouriers(Narrowing some) {
                }

                @Override
                public void kourier(String kourier) {
                }

                @Override
                public void reviews(Optional<String> activity) {
                }

                @Override
                public void activity(String project, String activity) {
                }
            };
            if (item.isEmpty()) {
                ProjectsPage page = new ProjectsPage(projects, goes);
                page.show(board);
                return pages(page, "overviewProject");
            }
            ReviewsPage page = new ReviewsPage(projects, goes);
            page.show(board);
            TableView<?> table = (TableView<?>) pages(page).lookup("#overviewReviews");
            for (int row = 0; row < table.getItems().size(); row++) {
                if (((ReviewNow) table.getItems().get(row)).review().item().equals(item)) {
                    table.getSelectionModel().select(row);
                }
            }
            return pages(page, "overviewReview");
        });
    }

    private static List<String> pages(Region page, String id) {
        return words(pages(page).lookup("#" + id));
    }

    private static Region pages(Region page) {
        if (page.getScene() == null) {
            new Scene(page, 1100, 800);
        }
        page.applyCss();
        page.layout();
        return page;
    }

    /** The picture of a project stays where it was when an activity is pressed, and each project has a place of its own. */
    @Test
    void thePictureOfAProjectStaysWhereItIs() throws Exception {
        KourierOverviewCard card = card(projects("place"), UUID.randomUUID());
        awaitRead(card);
        Headless.onFx(() -> {
            card.fxObject().getScene().getWindow().setWidth(760);
            return null;
        });
        press(card, "overviewPagePROJECTS");
        project(card, 1);
        Thread.sleep(100);
        Headless.onFx(() -> {
            flow(card).setHvalue(1);
            return null;
        });
        press(card, "overviewActivity-publish");
        assertEquals(1, (double) Headless.onFx(() -> flow(card).getHvalue()));
        read(card);
        assertEquals(1, (double) Headless.onFx(() -> flow(card).getHvalue()));
        project(card, 2);
        assertEquals(0, (double) Headless.onFx(() -> flow(card).getHvalue()));

        // In a narrow card each column of the list can be read.
        project(card, 0);
        Thread.sleep(100);
        Headless.onFx(() -> {
            Region calls = (Region) view(card).lookup("#overviewCalls");
            Region page = (Region) view(card).lookup("#overviewProjectScroll");
            double end = page.localToScene(page.getWidth(), 0).getX();
            for (Node one : calls.getChildrenUnmodifiable()) {
                assertTrue(one.localToScene(((Region) one).getWidth(), 0).getX() <= end, one.toString());
                if (one instanceof Label who && who.getStyleClass().contains("overview-subject")) {
                    assertTrue(who.getWidth() >= 100, who.getText());
                }
            }
            return null;
        });
        picture(card, "projects-narrow-list");
    }

    private static ScrollPane flow(KourierOverviewCard card) {
        return (ScrollPane) view(card).lookup(".overview-flow-scroll");
    }

    @Test
    void theTwoMessagesOfAnItemAreFoundByItsName() throws Exception {
        Path home = projects("paired");
        new BookStore(home).change(book -> new Book(List.of(), List.of(), book.people()));
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewPageREVIEWS");
        press(card, "overviewAddReviews");
        type(card, "overviewReviewNames", "Pilonidal sinus\n\nFrostbite\nfoot\nPressure injury\nPilonidal sinus");
        assertEquals(List.of("Pilonidal sinus: two messages, given to lab and clinic.", "Frostbite: one message, given to lab. There is none"
                        + " for the second review yet.", "foot: 5 messages have this name, so none is taken. You can choose its kouriers afterwards.",
                "Pressure injury: 4 messages have this name, so none is taken. You can choose its kouriers afterwards."), said(card, "overviewReviewPreview"));
        picture(card, "reviews-new");
        Headless.onFx(() -> {
            view(card).lookup("#overviewReviewNames").requestFocus();
            return null;
        });
        key(card, KeyCode.TAB);
        assertEquals("overviewActivityChoice", keyboard(card), "Tab goes to the next field");
        assertFalse(Headless.onFx(() -> ((TextInputControl) view(card).lookup("#overviewReviewNames")).getText()).contains("\t"));
        press(card, "overviewFormYes");
        List<DualReview> made = new BookStore(home).read().reviews();
        assertEquals(List.of("Pilonidal sinus", "Frostbite", "foot", "Pressure injury"), made.stream().map(DualReview::item).toList());
        assertEquals(List.of(1, 1, 0, 0), made.stream().map(one -> one.first().size()).toList());
        assertEquals(List.of(1, 0, 0, 0), made.stream().map(one -> one.second().size()).toList());

        // One message for two reviews is refused, and so is one of another item.
        Headless.onFx(() -> {
            reviews(card).getSelectionModel().select(reviews(card).getItems().stream().filter(one -> one.review().item().equals("Frostbite"))
                    .findFirst().orElseThrow());
            return null;
        });
        press(card, "overviewChangeReview");
        press(card, "overviewSecondChoose");
        for (String words : List.of("frostbite", "lab pilonidal")) {
            type(card, "overviewSecondWords", words);
            key(card, KeyCode.ENTER);
            assertTrue(says(card, "overviewForm", words.equals("frostbite") ? "Two reviews need two messages."
                    : "It belongs to the dual review \"Pilonidal sinus\"."), said(card, "overviewForm").toString());
        }
        type(card, "overviewSecondWords", "clinic burn");
        key(card, KeyCode.ENTER);
        press(card, "overviewFormYes");
        assertFalse(asks(card));
        assertEquals(1, new BookStore(home).read().reviews().get(1).second().size());
        assertTrue(says(card, "overviewReview", "Is in"), said(card, "overviewReview").toString());

        // Whoever takes one out is told that its answer is shown then, and is not told so about one that was not in it.
        String shown = "If it was answered, the answer is shown";
        press(card, "overviewChangeReview");
        assertFalse(says(card, "overviewForm", shown));
        press(card, "overviewSecondOut");
        assertTrue(says(card, "overviewForm", shown), said(card, "overviewForm").toString());
        press(card, "overviewSecondChoose");
        type(card, "overviewSecondWords", "clinic burn");
        key(card, KeyCode.ENTER);
        assertFalse(says(card, "overviewForm", shown), "it stays one of the item when another one replaces it");
        press(card, "overviewFormNo");

        // A second change is made to what the first one left. When it no longer ended outside, an answer was shown meanwhile.
        Instant linked = new BookStore(home).read().reviews().get(1).linkedAt();
        press(card, "overviewStateAll");
        press(card, "overviewChangeReview");
        press(card, "overviewOutside");
        press(card, "overviewFormYes");
        assertFalse(asks(card));
        assertEquals(linked, new BookStore(home).read().reviews().get(1).linkedAt());
        assertTrue(says(card, "overviewReview", "that it ended outside Kourier"), said(card, "overviewReview").toString());
        press(card, "overviewChangeReview");
        press(card, "overviewOutside");
        press(card, "overviewFormYes");
        assertTrue(new BookStore(home).read().reviews().get(1).linkedAt().isAfter(linked));

        // The names whose messages are used are told apart from those that no message has.
        press(card, "overviewAddReviews");
        type(card, "overviewReviewNames", "Pilonidal sinus\nNo such item");
        assertEquals(List.of("Pilonidal sinus: all messages that have this name are in use already, in a dual review, an activity or a line above."
                        + " There is a dual review of this name already.",
                "No such item: no message has this name. You can choose its kouriers afterwards."), said(card, "overviewReviewPreview"));
    }

    @Test
    void aFileThatCannotBeReadIsToldAndNotWrittenOver() throws Exception {
        Path home = projects("broken");
        Path file = home.resolve(".ike").resolve(BookStore.FOLDER).resolve("projects.json");
        Files.writeString(file, "{ this is not it");
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        assertTrue(Headless.onFx(() -> notes(card)).stream().anyMatch(line -> line.startsWith("Your projects are not shown as they are now")));
        press(card, "overviewPagePROJECTS");
        press(card, "overviewNewProject");
        type(card, "overviewProjectName", "Trip");
        press(card, "overviewFormYes");
        assertTrue(said(card, "overviewForm").stream().anyMatch(line -> line.startsWith("Nothing was done, because")));
        assertTrue(asks(card));
        assertEquals("{ this is not it", Files.readString(file));
    }

    /** With a dual review goes what hid its answers. */
    @Test
    void whoeverRemovesDualReviewsIsToldThatTheAnswersAreShown() throws Exception {
        Path home = projects("uncovers");
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewPagePROJECTS");
        project(card, 1);
        press(card, "overviewActivity-terms");
        for (String button : List.of("overviewRemoveActivity", "overviewRemoveProject")) {
            press(card, button);
            assertTrue(says(card, "overviewForm", "and what was answered is shown, also where a review is still out."), said(card, "overviewForm").toString());
            press(card, "overviewFormNo");
        }
        press(card, "overviewActivity-terms");
        press(card, "overviewActivity-questions");
        press(card, "overviewRemoveActivity");
        assertFalse(says(card, "overviewForm", "what was answered"), "it waits for no dual review");
    }

    /** A reading that changes nothing leaves the buttons as they are, and none closes a form. */
    @Test
    void aReadingTakesNeitherTheKeyboardNorWhatWasTyped() throws Exception {
        KourierOverviewCard card = card(projects("kept"), UUID.randomUUID());
        awaitRead(card);
        press(card, "overviewPagePROJECTS");
        project(card, 1);
        press(card, "overviewActivity-notes");
        Headless.onFx(() -> {
            view(card).lookup("#overviewDone").requestFocus();
            return null;
        });
        read(card);
        assertEquals("overviewDone", keyboard(card));
        press(card, "overviewDone");
        assertEquals("overviewDone", keyboard(card), "the button is a new one, and has the keyboard");
        assertTrue(says(card, "overviewActivity", "Not done after all"));

        press(card, "overviewAddActivity");
        type(card, "overviewActivityName", "Half of a na");
        read(card);
        assertEquals("overviewActivityName", keyboard(card));
        assertEquals("Half of a na", Headless.onFx(() -> ((TextInputControl) view(card).lookup("#overviewActivityName")).getText()));
    }

    private static void read(KourierOverviewCard card) throws Exception {
        Overview before = Headless.onFx(() -> view(card).overview());
        press(card, "overviewRefresh");
        Headless.await("another reading", () -> view(card).overview() != before && status(card).startsWith("Read at"));
    }
}
