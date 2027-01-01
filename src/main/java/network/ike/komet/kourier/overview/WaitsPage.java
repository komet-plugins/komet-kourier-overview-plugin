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

import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Age;
import network.ike.komet.kourier.overview.model.Lengths;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Stage;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The aging report: how many kouriers wait for each thing and for how long, how long that usually
 * takes, and who takes how long. Waits for persons and for the services are told apart, so that a
 * person who is the bottleneck is not mistaken for a step that is.
 */
final class WaitsPage extends ScrollPane {

    /** How many shades the number of kouriers is told in: one for each of the first few, and the darkest for the most. */
    private static final int SHADES = 5;

    private static final String FIRST = "The services' first answer to a message is not counted here, because the station does"
            + " not tell how much of that wait was theirs.";

    private final Map<Stage, Line> lines = new EnumMap<>(Stage.class);
    private final VBox paces = new VBox();
    private final Consumer<Narrowing> narrow;

    /**
     * Makes the page.
     *
     * @param narrow shows the kouriers of one number
     */
    WaitsPage(Consumer<Narrowing> narrow) {
        this.narrow = narrow;
        setId("overviewWaits");
        getStyleClass().add("overview-way");
        VBox content = new VBox(head("Waiting now, by how long"), aging(),
                detail("Press a number to see those kouriers. A stuck kourier is counted under what it waits for. Usual is"
                        + " the median of the waits that are over, with their number in parentheses."),
                detail("A station does not tell when it had read a message. Of the waits that are over, the first one for \""
                        + Stage.RECOMMEND.label() + "\" counts from when the message was received. Where a station does"
                        + " not tell when it asked a person, that wait counts from the last thing the services wrote."),
                head("Who takes how long"), paces);
        content.getStyleClass().add("overview-page");
        setContent(content);
        setFitToWidth(true);
        setFocusTraversable(true);                                  // the page is scrolled with the keyboard too
        show(Overview.NOTHING);
    }

    /** Makes the table of the aging report. Its cells stay, so that they keep the keyboard and a press. */
    private GridPane aging() {
        GridPane grid = new GridPane(2, 2);
        grid.setId("overviewAging");
        int column = 1;
        for (Age age : Age.values()) {
            grid.add(columnHead(age.label()), column++, 0);
        }
        grid.add(columnHead("All"), column++, 0);
        grid.add(columnHead("Longest now"), column++, 0);
        grid.add(columnHead("Usual"), column, 0);
        int row = 1;
        for (Stage.For whom : Stage.For.values()) {
            grid.add(KouriersPage.text(switch (whom) {
                case PERSON -> "For a person";
                case SERVICES -> "For the services";
                case NOBODY -> "Nobody can take them on";
            }, "overview-group"), 0, row++);
            for (Stage stage : Stage.values()) {
                if (stage.whom() == whom) {
                    Line line = new Line(stage, narrow);
                    lines.put(stage, line);
                    grid.add(rowHead(stage.label()), 0, row);
                    column = 1;
                    for (Cell cell : line.cells.values()) {
                        grid.add(cell, column++, row);
                    }
                    grid.add(line.all, column++, row);
                    grid.add(line.longest, column++, row);
                    grid.add(line.usual, column, row++);
                }
            }
        }
        return grid;
    }

    void show(Overview overview) {
        List<Overview.Aging> all = overview.aging();
        int most = all.stream().flatMap(line -> line.waiting().values().stream()).mapToInt(Integer::intValue).max().orElse(0);
        all.forEach(line -> lines.get(line.stage()).show(line, most));
        paces.getChildren().setAll(paces(overview));
    }

    /** What the report tells of one stage. */
    private static final class Line {

        private final Map<Age, Cell> cells = new EnumMap<>(Age.class);
        private final Label all = figure("");
        private final Label longest = figure("");
        private final Label usual = figure("");

        Line(Stage stage, Consumer<Narrowing> narrow) {
            for (Age age : Age.values()) {
                cells.put(age, new Cell(stage, age, narrow));
            }
        }

        void show(Overview.Aging line, int most) {
            cells.forEach((age, cell) -> cell.show(line.waiting().get(age), most));
            all.setText(Integer.toString(line.count()));
            longest.setText(line.longest().map(Lengths::of).orElse("–"));
            usual.setText(line.usual().map(length -> Lengths.of(length) + "  (" + line.over() + ")").orElse("–"));
        }
    }

    /** One number of the report. It is a button, so it can be reached with the keyboard too. */
    private static final class Cell extends Button {

        private final String name;

        Cell(Stage stage, Age age, Consumer<Narrowing> narrow) {
            name = stage.label() + ", " + age.label();
            setMaxWidth(Double.MAX_VALUE);
            setOnAction(event -> narrow.accept(Narrowing.to(stage, age)));
        }

        void show(int count, int most) {
            boolean some = count > 0;
            setText(some ? Integer.toString(count) : "·");
            getStyleClass().setAll("overview-age", "overview-age-"
                    + (some ? Integer.toString((int) Math.ceil((double) count * SHADES / Math.max(most, SHADES))) : "none"));
            setAccessibleText(name + ": " + count);
            setMouseTransparent(!some);
            setFocusTraversable(some);
        }
    }

    private static Node paces(Overview overview) {
        List<Overview.Pace> paces = overview.paces();
        if (paces.isEmpty()) {
            return detail(overview.aging().stream().anyMatch(line -> line.over() > 0) ? FIRST
                    : Say.empty(overview, "Nobody has ended a wait yet, as far as the stations tell."));
        }
        GridPane grid = new GridPane(2, 2);
        grid.setId("overviewPaces");
        int column = 0;
        for (String name : List.of("Who", "What was waited for", "Times", "Usual", "Longest")) {
            Label head = columnHead(name);
            if (column < 2) {
                head.getStyleClass().add("overview-column-words");
                GridPane.setHalignment(head, HPos.LEFT);
            }
            grid.add(head, column++, 0);
        }
        int row = 1;
        for (Overview.Pace pace : paces) {
            grid.addRow(row++, rowHead(pace.by().label()), rowHead(pace.stage().label()),
                    figure(Integer.toString(pace.ended())), figure(Lengths.of(pace.usual())),
                    figure(Lengths.of(pace.longest())));
        }
        return new VBox(4, grid, detail(FIRST));
    }

    private static Label head(String words) {
        return KouriersPage.text(words, "overview-head");
    }

    private static Label detail(String words) {
        Label label = KouriersPage.text(words, "overview-detail");
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    private static Label columnHead(String words) {
        Label label = KouriersPage.text(words, "overview-column");
        label.setMinWidth(Region.USE_PREF_SIZE);
        GridPane.setHalignment(label, HPos.CENTER);
        return label;
    }

    private static Label rowHead(String words) {
        Label label = KouriersPage.text(words, "overview-row");
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    private static Label figure(String words) {
        Label label = KouriersPage.text(words, "overview-figure");
        label.setMinWidth(Region.USE_PREF_SIZE);
        GridPane.setHalignment(label, HPos.CENTER);
        return label;
    }
}
