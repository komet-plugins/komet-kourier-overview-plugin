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

import dev.ikm.komet.kview.controls.KLWorkspace;
import dev.ikm.komet.kview.klwindows.EntityKlWindowState;
import dev.ikm.komet.layout_engine.host.AbstractHostCard;
import dev.ikm.komet.preferences.KometPreferences;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.shape.SVGPath;
import network.ike.komet.kourier.KourierHome;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Tracked;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the Kourier Overview card shows of invented stations. Each page is saved as a picture under
 * {@code target/pictures}, to be looked at.
 */
class KourierOverviewCardIT extends CardInAWindow {

    @Test
    void theAddMenuIsGivenAFixedNameAndAnIconThatFitsItsGrid() {
        KourierOverviewCard.Factory factory = new KourierOverviewCard.Factory();
        assertEquals("Kourier Overview", factory.cardName());
        SVGPath icon = new SVGPath();
        icon.setContent(factory.getMenuIconShape());
        Bounds drawn = icon.getLayoutBounds();
        assertTrue(drawn.getWidth() > 8 && drawn.getHeight() > 6, drawn.toString());
        assertTrue(drawn.getMinX() >= 0 && drawn.getMinY() >= 0 && drawn.getMaxX() <= 16 && drawn.getMaxY() <= 16,
                drawn.toString());
    }

    @Test
    void theCardOpensAtASizeAJournalLetsItHave() {
        assertTrue(KourierOverviewCard.OPENING_HEIGHT <= KLWorkspace.MAX_WINDOW_HEIGHT);
        assertTrue(KourierOverviewCard.OPENING_WIDTH > KLWorkspace.DEFAULT_WINDOW_WIDTH);
    }

    @Test
    void theCardTellsWhereTheKouriersAreAndEveryPageCanBeSeen() throws Exception {
        KourierOverviewCard card = card(demo, UUID.randomUUID());
        awaitRead(card);
        Headless.onFx(() -> {
            assertEquals(DemoHome.OPEN + DemoHome.FINISHED, list(card).getItems().size());
            assertEquals(Map.of("STUCK", 2, "PERSON", 7, "SERVICES", 3, "CARRY", 5, "NOT_FOLLOWED", 1, "FINISHED", DemoHome.FINISHED),
                    tileNumbers(card));
            list(card).getSelectionModel().select(list(card).getItems().stream()
                    .filter(one -> one.listing().subject().startsWith("50% off")).findFirst().orElseThrow());
            return null;
        });
        picture(card, "kouriers");
        assertTrue(Headless.onFx(() -> words(view(card).lookup("#overviewWay"))).stream()
                .anyMatch(line -> line.contains("The process has no step for this choice.")));

        // What is chosen is not in this list, so nothing is shown beside it until a row of it is.
        press(card, "overviewTileSTUCK");
        Headless.onFx(() -> {
            assertEquals(2, list(card).getItems().size());
            assertEquals(List.of("Choose a kourier to see its way through the process."), words(view(card).lookup("#overviewWay")));
            assertFalse(view(card).lookup("#overviewDecide").isVisible());
            assertEquals(1, view(card).lookup("#overviewTileSTUCK").lookupAll(".overview-warning").size());
            assertEquals(List.of("STUCK"), lit(card));
            list(card).getSelectionModel().select(0);
            return null;
        });
        picture(card, "stuck");

        // On another page no tile is lit, and a press of one shows its kouriers.
        press(card, "overviewPageWAITS");
        assertEquals(List.of(), Headless.onFx(() -> lit(card)));
        press(card, "overviewTileSTUCK");
        assertEquals(List.of("STUCK"), Headless.onFx(() -> lit(card)));
        assertEquals(OverviewView.Page.KOURIERS, Headless.onFx(() -> card.view().orElseThrow().page()));
        assertEquals(2, (int) Headless.onFx(() -> list(card).getItems().size()));

        press(card, "overviewTileSTUCK");
        assertEquals(DemoHome.OPEN + DemoHome.FINISHED, (int) Headless.onFx(() -> list(card).getItems().size()),
                "a second press shows all again");

        for (String page : List.of("WAITS", "CHOICES", "STATIONS")) {
            press(card, "overviewPage" + page);
            picture(card, page.toLowerCase(java.util.Locale.ROOT));
        }

        // An arrow key says nothing that is not so: what is lit is what is shown.
        press(card, "overviewPageKOURIERS");
        press(card, "overviewTileSTUCK");
        Headless.onFx(() -> {
            for (String id : List.of("overviewPageKOURIERS", "overviewTileSTUCK")) {
                Node button = view(card).lookup("#" + id);
                button.requestFocus();
                Event.fireEvent(button, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT, false, false, false, false));
            }
            assertEquals(List.of("STUCK"), lit(card));
            assertEquals(List.of("Kouriers"), view(card).lookupAll(".nav-toggle").stream().map(ToggleButton.class::cast)
                    .filter(ToggleButton::isSelected).map(ToggleButton::getText).toList());
            return null;
        });
        press(card, "overviewTileSTUCK");
        assertEquals(List.of(), Headless.onFx(() -> lit(card)));

        // A journal's cards can be made narrower.
        press(card, "overviewPageKOURIERS");
        Headless.onFx(() -> {
            card.fxObject().getScene().getWindow().setWidth(760);
            return null;
        });
        picture(card, "narrow");

        // A number of the aging report opens the kouriers it counts.
        press(card, "overviewPageWAITS");
        int counted = Headless.onFx(() -> {
            ButtonBase number = (ButtonBase) view(card).lookup("#overviewAging").lookupAll(".overview-age")
                    .stream().filter(cell -> !cell.isMouseTransparent()).findFirst().orElseThrow();
            number.fire();
            return Integer.parseInt(number.getText());
        });
        assertEquals(counted, (int) Headless.onFx(() -> list(card).getItems().size()));
        assertTrue(Headless.onFx(() -> ((Label) view(card).lookup("#overviewOnly")).getText()).startsWith("Only: "));
    }

    /** The Komet Assistant can list the cards of a journal by their titles, and preferences are kept in the clear. */
    @Test
    void nothingOfAMessageIsInTheTitleOrThePreferences() throws Exception {
        System.setProperty(KourierHome.PROPERTY, demo.toString());
        KometPreferences window = windows.node("window-kept");
        KourierOverviewCard card = shown((KourierOverviewCard) new KourierOverviewCard.Factory().createCard(window, UUID.randomUUID()));
        awaitRead(card);
        List<Tracked> kouriers = Headless.onFx(() -> {
            list(card).getSelectionModel().select(0);
            return List.copyOf(list(card).getItems());
        });
        press(card, "overviewOpen");
        KourierOpenedIT.awaitLine(card, "From  ");
        press(card, "overviewPageWAITS");
        Headless.onFx(() -> {
            card.save();
            return null;
        });
        assertEquals("Kourier Overview", Headless.onFx(card::title));
        List<String> written = new ArrayList<>();
        collect(window, written);
        assertTrue(written.contains("WAITS"), "the page that was open is kept: " + written);
        assertTrue(written.contains("Kourier Overview"), "the Tiles menu has a name for it: " + written);
        for (Tracked kourier : kouriers) {
            for (String word : written) {
                assertFalse(word.contains(kourier.listing().subject()), word);
                assertFalse(word.contains(kourier.listing().sender()), word);
                assertFalse(word.contains(kourier.listing().kourier()), word);
            }
        }

        close(card);
        window.putDouble(EntityKlWindowState.WINDOW_HEIGHT, 612);   // as a journal saves the height a person gave it
        AbstractHostCard restored = Headless.onFx(() -> new KourierOverviewCard.Factory().restoreCard(window));
        KourierOverviewCard again = shown((KourierOverviewCard) restored);
        awaitRead(again);
        assertEquals(OverviewView.Page.WAITS, Headless.onFx(() -> again.view().orElseThrow().page()));
        assertEquals(612.0, again.fxObject().getProperties().get(KLWorkspace.WINDOW_AUTHORED_HEIGHT_KEY));
    }

    /** An overview the card has shown stays as it was when nothing at the stations changed. */
    @Test
    void readingAgainKeepsTheChosenKourier() throws Exception {
        KourierOverviewCard card = card(demo, UUID.randomUUID());
        awaitRead(card);
        String chosen = Headless.onFx(() -> {
            list(card).getSelectionModel().select(5);
            return list(card).getSelectionModel().getSelectedItem().listing().kourier();
        });
        Overview before = Headless.onFx(() -> view(card).overview());
        press(card, "overviewRefresh");
        Headless.await("another reading", () -> view(card).overview() != before && status(card).startsWith("Read at"));
        assertEquals(chosen, Headless.onFx(() -> list(card).getSelectionModel().getSelectedItem().listing().kourier()));
    }
}
