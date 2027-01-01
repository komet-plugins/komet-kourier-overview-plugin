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

import dev.ikm.komet.framework.view.ObservableViewNoOverride;
import dev.ikm.komet.framework.view.ViewProperties;
import dev.ikm.komet.kview.controls.KLWorkspace;
import dev.ikm.komet.layout.context.KlContext;
import dev.ikm.komet.preferences.KometPreferences;
import dev.ikm.komet.preferences.MemoryPreferences;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.coordinate.Coordinates;
import dev.ikm.tinkar.entity.load.LoadEntitiesFromProtobufFile;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import network.ike.komet.kourier.KourierHome;
import network.ike.komet.kourier.overview.model.Tracked;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.prefs.BackingStoreException;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the tests of the card share: a store, a window that exists only in memory, and invented
 * stations whose kouriers are of every age. No person's station and no mailbox is read. The tests
 * are in several classes because the build runs classes at the same time.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class CardInAWindow {

    private static final File PB_STARTER_DATA = new File("target/data/ike-starter-set-reasoned-pb.zip");

    @TempDir
    static Path root;

    private ViewProperties viewProperties;
    KometPreferences windows;
    Path demo;
    private final List<KourierOverviewCard> cards = new ArrayList<>();

    @BeforeAll
    void setup() throws Exception {
        Assumptions.assumeFalse(System.getProperty("os.name").toLowerCase().contains("win"),
                "a kourier station runs on macOS and Linux");
        assertTrue(PB_STARTER_DATA.exists(), "Starter data must be present at " + PB_STARTER_DATA.getAbsolutePath());
        try {
            Headless.select();
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyStarted) {
            // the toolkit outlives a test class
        } catch (RuntimeException | Error noToolkit) {
            Assumptions.abort("no JavaFX toolkit here: " + noToolkit.getMessage());
        }
        Platform.setImplicitExit(false);
        PrimitiveData.selectControllerByName("Load Memory-Only 64-bit Store");
        PrimitiveData.start();
        assertTrue(new LoadEntitiesFromProtobufFile(PB_STARTER_DATA).compute().getTotalCount() > 0);
        viewProperties = Headless.onFx(() -> new ObservableViewNoOverride(Coordinates.View.DefaultView())
                .makeOverridableViewProperties());
        windows = MemoryPreferences.root().node("kourier-overview-card");
        demo = DemoHome.write(Files.createDirectories(root.resolve("demo")), Instant.now());
    }

    @AfterEach
    void closeTheCards() throws Exception {
        for (KourierOverviewCard card : List.copyOf(cards)) {
            close(card);
        }
        System.clearProperty(KourierHome.PROPERTY);
    }

    @AfterAll
    void teardown() throws Exception {
        Headless.hideWindows();
        PrimitiveData.stop();
    }

    void close(KourierOverviewCard card) throws Exception {
        Headless.onFx(() -> {
            card.knowledgeLayoutUnbind();
            card.fxObject().getScene().getWindow().hide();
            return null;
        });
        cards.remove(card);
    }

    /** A new card on a folder, made as the journal's add menu makes it. */
    KourierOverviewCard card(Path home, UUID topic) throws Exception {
        System.setProperty(KourierHome.PROPERTY, home.toString());
        return shown((KourierOverviewCard) new KourierOverviewCard.Factory()
                .createCard(windows.node("window-" + UUID.randomUUID()), topic));
    }

    KourierOverviewCard shown(KourierOverviewCard made) throws Exception {
        Headless.onFx(() -> {
            Map<Object, Object> asked = made.fxObject().getProperties();
            Stage stage = new Stage();
            Scene scene = new Scene((Parent) made.fxObject(), ((Number) asked.get(KLWorkspace.WINDOW_AUTHORED_WIDTH_KEY)).doubleValue(),
                    ((Number) asked.get(KLWorkspace.WINDOW_AUTHORED_HEIGHT_KEY)).doubleValue());
            // Komet's own styles, which a journal's window has.
            scene.getStylesheets().add(KLWorkspace.class.getResource("/dev/ikm/komet/kview/mvvm/view/kview.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            made.setSeedParentContext(KlContext.overView(made, viewProperties.nodeView(), "Test journal"));
            made.realize();
            return null;
        });
        cards.add(made);
        return made;
    }

    static OverviewView view(KourierOverviewCard card) {
        OverviewView view = card.view().orElseThrow();
        view.applyCss();
        view.layout();
        return view;
    }

    static String status(KourierOverviewCard card) {
        return ((Label) view(card).lookup("#overviewStatus")).getText();
    }

    static void awaitRead(KourierOverviewCard card) throws Exception {
        Headless.await("the stations to be read", () -> status(card).startsWith("Read at"));
    }

    @SuppressWarnings("unchecked")
    static TableView<Tracked> list(KourierOverviewCard card) {
        return (TableView<Tracked>) view(card).lookup("#overviewKouriers");
    }

    static void press(KourierOverviewCard card, String id) throws Exception {
        Headless.onFx(() -> {
            ((ButtonBase) view(card).lookup("#" + id)).fire();
            return null;
        });
    }

    /** The words of every label and button under a node. */
    static List<String> words(Node node) {
        List<String> words = new ArrayList<>();
        collectWords(node, words);
        return words;
    }

    static void collectWords(Node node, List<String> words) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Labeled labeled && labeled.getText() != null && !labeled.getText().isEmpty()) {
            words.add(labeled.getText());
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collectWords(child, words));
        }
    }

    static void picture(KourierOverviewCard card, String name) throws Exception {
        Thread.sleep(200);                                          // the tables lay their rows out on the next pulses
        WritableImage image = Headless.onFx(() -> card.fxObject().getScene().snapshot(null));
        BufferedImage picture = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        PixelReader pixels = image.getPixelReader();
        for (int y = 0; y < picture.getHeight(); y++) {
            for (int x = 0; x < picture.getWidth(); x++) {
                picture.setRGB(x, y, pixels.getArgb(x, y));
            }
        }
        Path folder = Files.createDirectories(Path.of("target", "pictures"));
        ImageIO.write(picture, "png", folder.resolve(name + ".png").toFile());
    }

    static List<String> threads() {
        return Thread.getAllStackTraces().keySet().stream().filter(Thread::isAlive).map(Thread::getName)
                .filter(name -> name.startsWith("kourier-overview")).toList();
    }

    /** The places whose tiles are lit. */
    static List<String> lit(KourierOverviewCard card) {
        return view(card).lookupAll(".overview-tile").stream().map(ToggleButton.class::cast).filter(ToggleButton::isSelected)
                .map(tile -> tile.getId().substring("overviewTile".length())).toList();
    }

    /** The words under the numbers. */
    static List<String> notes(KourierOverviewCard card) {
        return view(card).lookupAll(".overview-note").stream().map(note -> ((Labeled) note).getText()).toList();
    }

    static Map<String, Integer> tileNumbers(KourierOverviewCard card) {
        Map<String, Integer> numbers = new java.util.HashMap<>();
        for (String place : List.of("STUCK", "PERSON", "SERVICES", "CARRY", "NOT_FOLLOWED", "FINISHED")) {
            numbers.put(place, Integer.parseInt(((Label) view(card).lookup("#overviewTile" + place)
                    .lookup(".overview-tile-number")).getText()));
        }
        return numbers;
    }

    static void collect(KometPreferences node, List<String> written) throws BackingStoreException {
        for (String key : node.keys()) {
            written.add(key);
            written.add(node.get(key, ""));
        }
        for (KometPreferences child : node.children()) {
            written.add(child.name());
            collect(child, written);
        }
    }
}
