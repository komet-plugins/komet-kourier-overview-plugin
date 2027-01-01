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
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.BookStore;
import network.ike.komet.kourier.overview.project.DualReview;
import network.ike.komet.kourier.overview.project.Project;
import network.ike.komet.kourier.overview.project.ProjectActivity;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is opened, pressed or wrong is seen in a card that is small too, and nothing that was typed is dropped in silence. */
class KourierFormsIT extends CardInAWindow {

    private KourierOverviewCard card(String name, double width, double height, String page) throws Exception {
        Path home = DemoHome.writeWithProjects(Files.createDirectories(root.resolve("forms-" + name)), Instant.now());
        KourierOverviewCard card = card(home, UUID.randomUUID());
        awaitRead(card);
        Headless.onFx(() -> {
            card.fxObject().getScene().getWindow().setWidth(width);
            card.fxObject().getScene().getWindow().setHeight(height);
            return null;
        });
        press(card, page);
        Thread.sleep(100);
        return card;
    }

    private static Book book(String name) throws Exception {
        return new BookStore(root.resolve("forms-" + name)).read();
    }

    private static void choose(KourierOverviewCard card, String list, int row) throws Exception {
        Headless.onFx(() -> {
            ((ListView<?>) view(card).lookup("#" + list)).getSelectionModel().select(row);
            return null;
        });
        Thread.sleep(50);
    }

    /** How much of a node's height is seen, in the part of the page that scrolls and in the window. */
    private static double seen(KourierOverviewCard card, Node node) {
        Bounds place = node.localToScene(node.getLayoutBounds());
        double top = Math.max(place.getMinY(), 0);
        double end = Math.min(place.getMaxY(), card.fxObject().getScene().getHeight());
        for (Node up = node.getParent(); up != null; up = up.getParent()) {
            if (up instanceof ScrollPane scroll) {
                Bounds room = scroll.localToScene(scroll.getLayoutBounds());
                top = Math.max(top, room.getMinY());
                end = Math.min(end, room.getMaxY());
            }
        }
        return Math.max(0, end - top);
    }

    private static boolean whole(KourierOverviewCard card, String id) throws Exception {
        Thread.sleep(100);
        return Headless.onFx(() -> seen(card, view(card).lookup("#" + id)) >= view(card).lookup("#" + id).getLayoutBounds().getHeight() - 1);
    }

    private static boolean tells(KourierOverviewCard card, String words) throws Exception {
        Thread.sleep(100);
        return Headless.onFx(() -> view(card).lookupAll(".label").stream().filter(Label.class::isInstance).map(Label.class::cast)
                .anyMatch(one -> one.isVisible() && one.getText().startsWith(words) && seen(card, one) >= one.getHeight() - 1));
    }

    private static String keyboard(KourierOverviewCard card) throws Exception {
        Thread.sleep(50);
        return Headless.onFx(() -> {
            Node owner = card.fxObject().getScene().getFocusOwner();
            return owner == null ? "" : String.valueOf(owner.getId());
        });
    }

    private static void scroll(KourierOverviewCard card, String inside, double where) throws Exception {
        Headless.onFx(() -> {
            Node up = view(card).lookup("#" + inside);
            while (!(up instanceof ScrollPane)) {
                up = up.getParent();
            }
            ((ScrollPane) up).setVvalue(where);
            return null;
        });
    }

    private static void type(KourierOverviewCard card, String id, String text) throws Exception {
        Headless.onFx(() -> {
            ((TextInputControl) view(card).lookup("#" + id)).setText(text);
            return null;
        });
    }

    @Test
    void whatOpensAndWhatIsWrongIsSeenInALowCard() throws Exception {
        KourierOverviewCard card = card("low", 760, 500, "overviewPagePROJECTS");
        choose(card, "overviewProjects", 1);
        press(card, "overviewAddActivity");
        press(card, "overviewActivityKourier");
        assertEquals("overviewActivityKourierWords", keyboard(card));
        assertTrue(whole(card, "overviewActivityKourierWords"));
        scroll(card, "overviewActivityName", 1);
        press(card, "overviewFormYes");
        assertTrue(tells(card, "The activity needs a name."));
        assertEquals("overviewActivityName", keyboard(card));
        picture(card, "low-wrong");
        press(card, "overviewFormNo");

        // The third part of a dual review stands at the end of its form.
        press(card, "overviewPageREVIEWS");
        press(card, "overviewStateAll");
        picture(card, "low-reviews");
        Headless.onFx(() -> {
            KourierProjectsIT.reviews(card).getSelectionModel().select(0);
            Region row = (Region) view(card).lookup("#overviewReviews .table-row-cell");
            Region head = (Region) view(card).lookup("#overviewReviews .column-header-background");
            double room = KourierProjectsIT.reviews(card).getHeight() - head.getHeight();
            assertTrue(room >= 2 * row.getHeight(), "two rows are seen: " + room + " of " + row.getHeight());
            return null;
        });
        press(card, "overviewChangeReview");
        press(card, "overviewThirdChoose");
        assertEquals("overviewThirdWords", keyboard(card));
        assertTrue(whole(card, "overviewThirdWords"));
        press(card, "overviewFormNo");

        press(card, "overviewPageKOURIERS");
        Headless.onFx(() -> {
            list(card).getSelectionModel().select(0);
            return null;
        });
        press(card, "overviewAddToProject");
        assertEquals("overviewActivityChoice", keyboard(card));
        assertTrue(whole(card, "overviewActivityChoice"));
    }

    @Test
    void theWordsOfAButtonAreSeenWholeInANarrowCard() throws Exception {
        KourierOverviewCard card = card("narrow", 760, 740, "overviewPageKOURIERS");
        Headless.onFx(() -> {
            list(card).getSelectionModel().select(list(card).getItems().stream().filter(one -> one.persons().stream()
                    .anyMatch(person -> person.station().equals("desk"))).findFirst().orElseThrow());
            return null;
        });
        Thread.sleep(100);
        picture(card, "narrow-kourier");
        whole(card, List.of("overviewDecide", "overviewAddToProject"));
        press(card, "overviewPagePROJECTS");
        whole(card, List.of("overviewNewProject", "overviewPeople"));
        press(card, "overviewPageREVIEWS");
        press(card, "overviewStateAll");
        Headless.onFx(() -> {
            KourierProjectsIT.reviews(card).getSelectionModel().select(0);
            return null;
        });
        whole(card, List.of("overviewReviewKourierFirst", "overviewAddReviews"));
    }

    private static void whole(KourierOverviewCard card, List<String> ids) throws Exception {
        Thread.sleep(100);
        Headless.onFx(() -> {
            for (String id : ids) {
                Labeled button = (Labeled) view(card).lookup("#" + id);
                Node words = button.lookup(".text");
                assertEquals(button.getText(), ((javafx.scene.text.Text) words).getText().replace("\n", " ").strip(), id);
                Bounds place = button.localToScene(button.getLayoutBounds());
                for (Node up = button.getParent(); up != null; up = up.getParent()) {
                    Bounds room = up.localToScene(up.getLayoutBounds());
                    assertTrue(place.getMaxX() <= room.getMaxX() + 1, id + " ends at " + place.getMaxX() + ", and " + up + " at " + room.getMaxX());
                }
            }
            return null;
        });
    }

    /** The keyboard stays in the card and on the page that opened, and what was pressed for is seen. */
    @Test
    void aLinkKeepsTheKeyboardInTheCard() throws Exception {
        KourierOverviewCard card = card("links", 760, 500, "overviewPagePROJECTS");
        Hyperlink held = Headless.onFx(() -> view(card).lookupAll("#overviewCalls .hyperlink").stream().map(Hyperlink.class::cast)
                .filter(one -> one.getId().startsWith("overviewHeld-")).findFirst().orElseThrow());
        String name = Headless.onFx(() -> {
            held.requestFocus();
            held.fire();
            return held.getText();
        });
        assertEquals("overviewChangeActivity", keyboard(card));
        picture(card, "low-held");
        assertTrue(tells(card, name.substring(0, name.indexOf(" ("))), name);

        choose(card, "overviewProjects", 1);
        press(card, "overviewActivity-terms");
        Headless.onFx(() -> {
            view(card).lookup("#overviewActivityReviews").requestFocus();
            ((Hyperlink) view(card).lookup("#overviewActivityReviews")).fire();
            return null;
        });
        assertEquals("overviewPageREVIEWS", keyboard(card));
        // A page that is opened with its button leaves the keyboard there.
        Headless.onFx(() -> {
            view(card).lookup("#overviewPageWAITS").requestFocus();
            return null;
        });
        press(card, "overviewPagePROJECTS");
        assertEquals("overviewPageWAITS", keyboard(card));
    }

    /** The day picker puts the day before back where it cannot read what was typed. Then the form must not close as if it were saved. */
    @Test
    void aDayThatIsNoneIsSaidAndNotDropped() throws Exception {
        KourierOverviewCard card = card("days", 1240, 800, "overviewPagePROJECTS");
        LocalDate before = LocalDate.now().plusDays(3);
        Project project = book("days").projects().getFirst();
        choose(card, "overviewProjects", 1);
        for (boolean already : List.of(false, true)) {
            for (String typed : List.of("32/1/2027", "tomorrow", "20.1.2027")) {
                press(card, already ? "overviewChangeActivity" : "overviewAddActivity");
                if (!already) {
                    type(card, "overviewActivityName", "Tell everybody");
                }
                for (boolean enter : List.of(true, false)) {
                    Headless.onFx(() -> {
                        DatePicker due = (DatePicker) view(card).lookup("#overviewActivityDue");
                        due.getEditor().requestFocus();
                        due.getEditor().setText(typed);
                        if (enter) {
                            Event.fireEvent(due.getEditor(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
                        } else {
                            view(card).lookup("#overviewFormYes").requestFocus();       // as a press of the mouse does
                        }
                        return null;
                    });
                    if (!enter) {
                        press(card, "overviewFormYes");
                    }
                    Thread.sleep(50);
                    assertTrue(tells(card, "This is no day. Write it as in: "), typed + " " + already + " " + enter);
                    assertEquals(typed, Headless.onFx(() -> ((DatePicker) view(card).lookup("#overviewActivityDue")).getEditor().getText()));
                }
                press(card, "overviewFormNo");
                assertEquals(already ? 1 : 0, book("days").project(project.id()).orElseThrow().activities().stream()
                        .filter(one -> one.name().equals("Tell everybody")).count());
            }
            if (!already) {                                         // a good day is taken, and is not lost by what follows
                press(card, "overviewAddActivity");
                type(card, "overviewActivityName", "Tell everybody");
                Headless.onFx(() -> {
                    DatePicker due = (DatePicker) view(card).lookup("#overviewActivityDue");
                    due.getEditor().setText(due.getConverter().toString(before));
                    return null;
                });
                press(card, "overviewFormYes");
            }
            assertEquals(Optional.of(before), book("days").project(project.id()).orElseThrow().activities().getLast().due());
        }
    }

    /** No form is open there that could be closed, and the words stand where the button is until the stations are read again. */
    @Test
    void aRefusedDoneSaysWhatToDo() throws Exception {
        KourierOverviewCard card = card("refused", 760, 740, "overviewPagePROJECTS");
        choose(card, "overviewProjects", 1);
        press(card, "overviewActivity-notes");
        new BookStore(root.resolve("forms-refused")).change(book -> {
            Project project = book.projects().getFirst();
            ProjectActivity one = project.activity("terms").orElseThrow();
            return book.with(project.with(new ProjectActivity(one.id(), "Another name", one.due(), one.after(), one.kouriers(), one.reviews(), one.doer(),
                    one.doneAt())));
        });
        press(card, "overviewDone");
        String words = "Nothing was done. This was changed in another card since. The page shows it as it is now. Press once more if that is"
                + " still right.";
        assertTrue(Headless.onFx(() -> words(view(card).lookup("#overviewActivity"))).contains(words));
        press(card, "overviewRefresh");
        Headless.await("another reading", () -> !words(view(card).lookup("#overviewActivity")).contains(words));
        press(card, "overviewDone");
        assertTrue(book("refused").projects().getFirst().activity("notes").orElseThrow().doneAt().isPresent());
    }

    /** With one of three messages in use, the two that are left can be a review and the adjudication. */
    @Test
    void whatIsLeftOfANameIsNotTakenForAPair() throws Exception {
        KourierOverviewCard card = card("left", 1240, 800, "overviewPageREVIEWS");
        DualReview first = book("left").reviews().stream().filter(one -> one.item().equals("Pressure injury") || one.adjudication().size() == 1
                && one.first().size() == 1 && one.second().size() == 1).findFirst().orElseThrow();
        new BookStore(root.resolve("forms-left")).change(book -> new Book(List.of(new Project("p", "Trip", List.of(new ProjectActivity("x", "Book",
                Optional.empty(), Set.of(), List.of(new ProjectActivity.Need(first.first().getFirst(), false)), List.of(), "", Optional.empty())))),
                List.of(new DualReview("other", "Frostbite", List.of(), List.of(), List.of(), Instant.now(), Optional.empty())), book.people()));
        press(card, "overviewRefresh");
        Headless.await("another reading", () -> status(card).startsWith("Read at") && KourierProjectsIT.reviews(card).getItems().size() == 1);
        press(card, "overviewAddReviews");
        type(card, "overviewReviewNames", first.item() + "\nFrostbite");
        List<String> told = Headless.onFx(() -> words(view(card).lookup("#overviewReviewPreview")));
        assertTrue(told.getFirst().matches(".*: \\d messages have this name, and 1 is in use already, in a dual review, an activity or a line above\\."
                + " So none is taken\\. You can choose its kouriers afterwards\\."), told.toString());
        assertTrue(told.getLast().endsWith(" There is a dual review of this name already."), told.toString());
        press(card, "overviewFormYes");
        assertEquals("0 0", book("left").reviews().stream().filter(one -> one.item().equals(first.item()))
                .map(one -> one.first().size() + " " + one.second().size()).collect(Collectors.joining()));
    }
}
