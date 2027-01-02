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

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Subscription;
import network.ike.komet.kourier.overview.model.Lengths;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Place;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.model.StationStatus;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.project.Board;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The overview: a number for each place a kourier can be in, over one of six pages. The pages are the kouriers
 * themselves, the person's projects, the dual reviews, how long is waited and for whom, what persons chose, and the
 * stations.
 */
final class OverviewView extends BorderPane {

    /** The pages. */
    enum Page {
        /** The kouriers, one a row, with the way of the chosen one. */
        KOURIERS("Kouriers"),
        /** The person's projects: what to do next, and whether a person or a step holds things up. */
        PROJECTS("Projects"),
        /** Items that two persons review, and a third one where the two differ. */
        REVIEWS("Dual review"),
        /** The aging report, and how long each person and service takes. */
        WAITS("Waiting times"),
        /** What persons answered, beside what the process names. */
        CHOICES("Choices"),
        /** The stations themselves. */
        STATIONS("Stations");

        private final String label;

        Page(String label) {
            this.label = label;
        }

        /** The page of a name, the first page for a name there is none of. */
        static Page of(String name) {
            for (Page page : values()) {
                if (page.name().equals(name)) {
                    return page;
                }
            }
            return KOURIERS;
        }
    }

    /** The places that have a number of their own. What was not read is told of in the notes. */
    private static final List<Place> TILES =
            List.of(Place.STUCK, Place.PERSON, Place.SERVICES, Place.CARRY, Place.NOT_FOLLOWED, Place.FINISHED);

    /** The height below which a card has no room for the numbers and a list. */
    private static final double LOW = 600;

    /** The width a tile needs for its name and its numbers. */
    private static final double TILE = 185;

    private final OverviewReading reading;
    private final Map<Page, ToggleButton> pageButtons = new EnumMap<>(Page.class);
    private final Map<Place, Tile> tiles = new EnumMap<>(Place.class);
    private final GridPane tileGrid = new GridPane(8, 8);
    private final Label status = new Label();
    private final VBox notes = new VBox(4);
    private final Label older = note("", false);
    private final HBox olderLine = new HBox(4, older);
    private final Projects projects;
    private final KouriersPage kouriers;
    private final ProjectsPage projectsPage;
    private final ReviewsPage reviews;
    private final WaitsPage waits;
    private final ChoicesPage choices;
    /** The kouriers that were opened though their way was not read. It is read from then on. */
    private final Set<String> opened = new HashSet<>();
    private final StationsPage stations = new StationsPage();
    private final Subscription following;
    private Page page = Page.KOURIERS;
    private Narrowing narrowing = Narrowing.NONE;

    /**
     * Makes the view.
     *
     * @param reading       gives the overview
     * @param projects      the person's projects and dual reviews
     * @param examiner      gives what a kourier carries
     * @param openDecisions opens the window a person decides in
     */
    OverviewView(OverviewReading reading, Projects projects, Examiner examiner, Runnable openDecisions) {
        this.reading = reading;
        this.projects = projects;
        setId("kourierOverview");
        // The second class is that of Komet's trays, whose colours this view uses (kview.css).
        getStyleClass().addAll("kourier-overview", "unpublished-changes-container");
        getStylesheets().add(OverviewView.class.getResource("overview.css").toExternalForm());

        kouriers = new KouriersPage(new KouriersPage.Around() {
            @Override
            public void decide() {
                openDecisions.run();
            }

            @Override
            public void narrowed(Narrowing to) {
                narrowing = to;
                light();
            }

            @Override
            public void openChanged() {
                room();
            }

            @Override
            public void needsWay(String kourier) {
                if (opened.add(kourier)) {                          // once: a station with older software never gives it
                    // A reading reads the projects first, and the list can change with them. It may not while a row is chosen:
                    // the table would take the kourier that is in the row then.
                    Platform.runLater(OverviewView.this::readWays);
                }
            }
        }, projects, examiner);
        Goes goes = new Goes() {
            @Override
            public void kouriers(Narrowing some) {
                kouriers.narrow(some);
                show(Page.KOURIERS);
            }

            @Override
            public void kourier(String kourier) {
                kouriers.narrow(Narrowing.NONE);
                kouriers.choose(kourier);
                show(Page.KOURIERS);
            }

            @Override
            public void reviews(Optional<String> activity) {
                reviews.narrow(activity);
                show(Page.REVIEWS);
            }

            @Override
            public void activity(String project, String activity) {
                show(Page.PROJECTS);
                projectsPage.open(project, activity);
            }
        };
        projectsPage = new ProjectsPage(projects, goes);
        reviews = new ReviewsPage(projects, goes);
        waits = new WaitsPage(goes::kouriers);
        choices = new ChoicesPage(kourier -> goes.kourier(kourier.listing().kourier()));

        setTop(new VBox(bar(), tiles(), notes));
        notes.getStyleClass().add("overview-notes");
        Hyperlink more = new Hyperlink("Read more of them");
        more.setId("overviewReadMore");
        more.setOnAction(event -> reading.readMore());
        olderLine.getChildren().add(more);
        olderLine.setAlignment(Pos.CENTER_LEFT);
        show(Page.KOURIERS);
        heightProperty().subscribe(this::room);
        // In the opened kourier Escape is taken before this. A form closes itself with it, and the kourier stays open.
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE && page == Page.KOURIERS && kouriers.isOpen()) {
                kouriers.close();
                event.consume();
            }
        });

        // A kourier a project needs for the first time may be an old one, whose way was not read.
        projects.readWaysWith(this::readWays);
        following = Subscription.combine(reading.busy().subscribe(this::readings), reading.overview().subscribe(projects::take),
                projects.board().subscribe(this::show));
    }

    private Region bar() {
        // No ToggleGroup: in one, an arrow key lights another button and does nothing else.
        HBox pages = new HBox();
        pages.getStyleClass().add("nav-switch");
        pages.setMaxHeight(Region.USE_PREF_SIZE);
        for (Page each : Page.values()) {
            ToggleButton button = new ToggleButton(each.label);
            button.setId("overviewPage" + each.name());
            button.getStyleClass().add("nav-toggle");
            button.setMinWidth(Region.USE_PREF_SIZE);
            // A press of the page that is open leaves it open.
            button.setOnAction(event -> show(each));
            pageButtons.put(each, button);
            pages.getChildren().add(button);
        }
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        status.setId("overviewStatus");
        status.getStyleClass().add("subtitle-label");
        Button refresh = new Button("Refresh");
        refresh.setId("overviewRefresh");
        refresh.getStyleClass().add("discard-all-button");
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        refresh.setOnAction(event -> reading.read());
        HBox bar = new HBox(pages, space, status, refresh);
        bar.getStyleClass().add("overview-bar");
        return bar;
    }

    private Region tiles() {
        tileGrid.getStyleClass().add("overview-tiles");
        for (Place place : TILES) {
            Tile tile = new Tile(place);
            // On another page no tile is lit, so there a press always lights one.
            tile.setOnAction(event -> {
                kouriers.narrow(tile.isSelected() ? Narrowing.to(place) : Narrowing.NONE);
                show(Page.KOURIERS);
            });
            tiles.put(place, tile);
            tileGrid.getChildren().add(tile);
        }
        tileGrid.widthProperty().subscribe(this::arrangeTiles);
        return tileGrid;
    }

    /** Puts the tiles that are shown in one row, or in rows of three where their names would not fit in one. */
    private void arrangeTiles() {
        List<Tile> shown = tiles.values().stream().filter(Tile::isManaged).toList();
        if (shown.isEmpty()) {
            return;                                                 // they are still being made
        }
        int columns = tileGrid.getWidth() < shown.size() * TILE ? 3 : shown.size();
        for (int i = 0; i < shown.size(); i++) {
            GridPane.setConstraints(shown.get(i), i % columns, i / columns);
        }
        if (tileGrid.getColumnConstraints().size() != columns) {
            ColumnConstraints even = new ColumnConstraints();
            even.setPercentWidth(100.0 / columns);
            tileGrid.getColumnConstraints().setAll(Collections.nCopies(columns, even));
        }
    }

    /** One number, with what it counts. Pressed, it narrows the list of kouriers to those. */
    private static final class Tile extends ToggleButton {

        private final Label name;
        private final Label number = new Label();
        private final Label longest = new Label();
        private final Region warning = Marks.warning();
        private final Place place;
        private int count;

        Tile(Place place) {
            this.place = place;
            setId("overviewTile" + place.name());
            getStyleClass().setAll("overview-tile");
            name = new Label(place.label());
            name.getStyleClass().add("overview-tile-name");
            number.getStyleClass().add("overview-tile-number");
            longest.getStyleClass().add("overview-tile-longest");
            HBox line = new HBox(8, number, longest);
            line.setAlignment(Pos.BASELINE_LEFT);
            setGraphic(new VBox(2, name, line));
            setMaxWidth(Double.MAX_VALUE);
            setMinWidth(0);
        }

        void show(Overview overview) {
            count = overview.places().get(place);
            number.setText(Integer.toString(count));
            name.setGraphic(place == Place.STUCK && count > 0 ? warning : null);
            light(isSelected());
            Optional<String> longest = overview.longest(place).map(Lengths::of);
            this.longest.setText(longest.map(length -> "longest " + length).orElse(""));
            setAccessibleText(place.label() + ": " + count + longest.map(length -> ", longest " + length).orElse(""));
        }

        void light(boolean lit) {
            setSelected(lit);
            // Few persons defer or delegate, so this number is there only when it counts something, or is lit.
            boolean there = place != Place.NOT_FOLLOWED || count > 0 || lit;
            setVisible(there);
            setManaged(there);
        }
    }

    /** Lights the tile the list of kouriers is narrowed to, while that list is shown. */
    private void light() {
        tiles.forEach((place, tile) -> tile.light(page == Page.KOURIERS
                && narrowing.place().filter(place::equals).isPresent()));
        arrangeTiles();
    }

    /** Shows a page. */
    void show(Page wanted) {
        page = wanted;
        pageButtons.forEach((each, button) -> button.setSelected(each == wanted));
        Node now = switch (wanted) {
            case KOURIERS -> kouriers;
            case PROJECTS -> projectsPage;
            case REVIEWS -> reviews;
            case WAITS -> waits;
            case CHOICES -> choices;
            case STATIONS -> stations;
        };
        // Where a link of the page that goes was pressed, the keyboard would go to the first button of the window, which
        // can be another card's.
        Node owner = getScene() == null || now == getCenter() ? null : getScene().getFocusOwner();
        while (owner != null && owner != getCenter()) {
            owner = owner.getParent();
        }
        boolean loses = owner != null;
        setCenter(now);
        if (loses) {
            pageButtons.get(wanted).requestFocus();
        }
        room();
        light();
    }

    /** In a low card the numbers leave their room to the other pages, and to an opened kourier. They are with the list. */
    private void room() {
        boolean there = page == Page.KOURIERS && !kouriers.isOpen() || getHeight() == 0 || getHeight() >= LOW;
        tileGrid.setVisible(there);
        tileGrid.setManaged(there);
    }

    /** The page that is open. */
    Page page() {
        return page;
    }

    /** What is shown now. */
    Overview overview() {
        return projects.board().get().overview();
    }

    /** Reads the stations, with the ways that were not read and are needed. */
    private void readWays() {
        need();
        reading.read();
    }

    private void need() {
        Set<String> needed = new HashSet<>(projects.book().kouriers());
        needed.addAll(opened);
        reading.need(needed);
    }

    /** Reads the projects anew at the beginning of a reading, and keeps at its end what was seen of their kouriers. */
    private void readings(boolean busy) {
        if (busy) {
            projects.load();
            need();
        } else {
            projects.keep();
        }
        says();
    }

    private void show(Board board) {
        Overview overview = board.overview();
        projectsPage.show(board);
        reviews.show(board);
        tiles.values().forEach(tile -> tile.show(overview));
        arrangeTiles();
        kouriers.show(overview);
        waits.show(overview);
        choices.show(overview);
        stations.show(overview);
        says();
    }

    /** Says when the stations were read, and what keeps a person from seeing all there is. */
    private void says() {
        Overview overview = overview();
        boolean busy = reading.busy().get();
        status.setText(busy ? "Reading…"
                : reading.readAt().map(at -> "Read at " + Say.time(at, overview.at()) + ".").orElse(""));
        List<Region> said = new ArrayList<>();
        if (!reading.problem().isEmpty()) {
            said.add(note("Your stations could not be read. " + reading.problem(), true));
        } else if (!busy && overview.stations().isEmpty()) {
            said.add(note("No station is on this Mac, and none of a fleet is known. Add stations in the Kourier"
                    + " Dashboard.", false));
        }
        for (StationReading station : overview.stations()) {
            String name = station.station().label();
            if (station.failed()) {
                said.add(note(station.listed()
                        ? name + " stopped answering while it was read, so some of what it holds is missing below: "
                                + station.failure()
                        : name + " could not be read. Kouriers that only it holds are missing below. One that waits for a person"
                                + " there can show as with the services, and one marked done there as not carried out. "
                                + station.failure(), true));
                continue;
            }
            if (!station.status().map(StationStatus::running).orElse(true)) {
                said.add(note(name + " is not running. Its services write nothing, and it takes up no decision until it"
                        + " runs again.", true));
            }
            int notGiven = station.gaps().notGiven().size();
            if (station.gaps().older()) {
                said.add(note(name + " has older Kourier software, which does not tell the way of a kourier. Waits that are"
                        + " over and choices can be missing below.", false));
            } else if (station.passages().values().stream().anyMatch(way -> way.trail().isEmpty())) {
                said.add(note(name + " has older Kourier software, which does not tell what was done to a kourier. Waits that are"
                        + " over and choices are missing below, and a deferred or delegated message shows as not carried"
                        + " out.", false));
            } else if (notGiven > 0) {
                said.add(note(name + " did not give the way of " + Say.count(notGiven, "kourier") + ". Waits that are over"
                        + " and choices can be missing below.", false));
            }
        }
        if (!projects.problem().isEmpty()) {
            said.add(note("Your projects are not shown as they are now, because their file could not be read. " + projects.problem(), true));
        }
        if (projects.open()) {
            said.add(note("It is not known which kouriers are in a dual review, so an answer can be shown below whose other review is still"
                    + " out.", true));
        }
        int withheld = projects.withheld();
        if (withheld > 0) {
            said.add(note(Say.count(withheld, "kourier") + (withheld == 1 ? " is" : " are") + " left out of the list and the numbers. "
                    + (withheld == 1 ? "It is" : "They are") + " in that file, and may be in a dual review whose other review is still out.", false));
        }
        if (!projects.aside().isEmpty()) {
            said.add(note("The file with what this card saw earlier could not be read. It was put aside as " + projects.aside() + ", and a new one"
                    + " was begun. What was decided at a station that is away now can be missing.", true));
        }
        int hidden = (int) overview.kouriers().stream().filter(Tracked::hidden).count();
        if (hidden > 0) {
            said.add(note(Say.count(hidden, "answered review") + (hidden == 1 ? " is" : " are") + " in the list but in none of the numbers,"
                    + " because the other review of the same item is still out.", false));
        }
        int leftOut = projects.board().get().leftOut();
        if (leftOut > 0) {
            said.add(note(Say.count(leftOut, "kourier") + (leftOut == 1 ? " is" : " are") + " left out of the list and the numbers. "
                    + (leftOut == 1 ? "It is" : "Each is") + " a review that somebody else gives, or may give, of an item of which you give one,"
                    + " or may be asked to.", false));
        }
        int notGiven = overview.notGiven();
        if (notGiven > 0) {
            said.add(note(Say.count(notGiven, "decided kourier") + (notGiven == 1 ? " is" : " are") + " in the list but in none"
                    + " of the numbers, because " + (notGiven == 1 ? "its" : "their") + " way was not given.", false));
        }
        String awaited = overview.stations().stream().filter(StationReading::awaited)
                .map(station -> station.station().label()).collect(Collectors.joining(", "));
        if (busy && !awaited.isEmpty()) {
            said.add(note("Not answered yet: " + awaited + ". The numbers are not complete.", false));
        }
        int coming = overview.coming();
        if (busy && coming > 0) {
            said.add(note(Say.count(coming, "decided kourier") + (coming == 1 ? " is" : " are")
                    + " still being read, so the numbers are not complete yet.", false));
        }
        int beyond = overview.beyond();
        // While the card reads again the line stays, and so does the keyboard on it.
        if (beyond > 0) {
            int uncounted = overview.beyondUncounted();
            older.setText("The " + (beyond == 1 ? "way of 1 older decided kourier was" : "ways of " + beyond
                    + " older decided kouriers were") + " not read. " + (beyond == 1 ? "Its" : "Their")
                    + " waits and choices are missing below" + (uncounted == 0 ? "."
                    : ", and " + (uncounted < beyond ? uncounted + " of them " + (uncounted == 1 ? "is" : "are")
                            : beyond == 1 ? "it is" : "they are") + " in the list but in none of the numbers."));
            said.add(olderLine);
        }
        notes.getChildren().setAll(said);
        notes.setVisible(!said.isEmpty());
        notes.setManaged(!said.isEmpty());
    }

    private static Label note(String words, boolean warns) {
        Label note = new Label(words);
        note.setWrapText(true);
        note.getStyleClass().add("overview-note");
        if (warns) {
            note.setGraphic(Marks.warning());
        }
        return note;
    }

    /** Ends the readings. The view shows nothing new from then on. */
    void close() {
        following.unsubscribe();
        kouriers.end();
        reading.close();
    }
}
