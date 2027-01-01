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

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Choice;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Tracked;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * What persons answered. A pick from the list of decisions is told apart from the answers the
 * process has a way for: it is the person's own change to the process, and the process has no word
 * for it.
 */
final class ChoicesPage extends BorderPane {

    /** How long the bar of the answer given most often is. */
    private static final double LONGEST = 320;

    private final Label summary = new Label();
    private final GridPane bars = new GridPane(10, 6);
    private final HBox key = new HBox(16, keyed("overview-answer-outside", "Picked from the list; the process has no step for it"),
            keyed("overview-answer-named", "A way the process has"));
    private final TableView<Overview.Made> table = new TableView<>();
    private final Label none = new Label();
    private Overview overview = Overview.NOTHING;

    /**
     * Makes the page.
     *
     * @param open shows the kourier of an answer
     */
    ChoicesPage(Consumer<Tracked> open) {
        summary.setId("overviewChoicesSummary");
        summary.getStyleClass().add("overview-text");
        summary.setWrapText(true);
        summary.setMinHeight(Region.USE_PREF_SIZE);
        bars.setId("overviewAnswers");
        VBox top = new VBox(KouriersPage.text("What persons answered", "overview-head"), summary, bars, key);
        top.getStyleClass().add("overview-page");
        setTop(top);

        table.setId("overviewChoices");
        table.getStyleClass().add("overview-list");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(none);
        table.setMinHeight(110);                                    // some rows, also in a card that is low
        table.getColumns().setAll(List.of(
                column("When", 110, made -> Say.time(made.choice().at(), overview.at())),
                column("Kourier", 270, made -> made.kourier().listing().subject()),
                column("Answer", 190, made -> made.choice().answer().label()),
                column("Decision", 140, ChoicesPage::decision),
                column("The services recommended", 170, made -> String.join(", ", made.choice().recommended())),
                column("In the process", 110, ChoicesPage::inProcess),
                column("Who", 140, made -> made.choice().by().label())));
        table.setRowFactory(made -> {
            TableRow<Overview.Made> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    open.accept(row.getItem().kourier());
                }
            });
            return row;
        });
        table.setOnKeyPressed(event -> {
            Overview.Made chosen = table.getSelectionModel().getSelectedItem();
            if (event.getCode() == KeyCode.ENTER && chosen != null) {
                open.accept(chosen.kourier());
            }
        });
        setCenter(table);
    }

    /** What the person decided on. Who asks again or dismisses decides on nothing. */
    private static String decision(Overview.Made made) {
        return switch (made.choice().answer()) {
            case ACCEPTED, CHOSE -> String.join(", ", made.choice().picked());
            case ASKED_AGAIN, DISMISSED -> "";
        };
    }

    private static String inProcess(Overview.Made made) {
        return made.choice().outsideProcess() ? "No" : "Yes";
    }

    private static TableColumn<Overview.Made, String> column(String name, double width,
                                                             Function<Overview.Made, String> words) {
        TableColumn<Overview.Made, String> column = new TableColumn<>(name);
        column.setPrefWidth(width);
        column.setSortable(false);                                  // the newest first; the times are words here
        column.setReorderable(false);
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(words.apply(row.getValue())));
        return column;
    }

    private static Label keyed(String colour, String words) {
        Region key = new Region();
        key.getStyleClass().addAll("overview-key", colour);
        Label label = KouriersPage.text(words, "overview-detail");
        label.setGraphic(key);
        return label;
    }

    void show(Overview now) {
        overview = now;
        List<Overview.Made> choices = now.choices();
        table.getItems().setAll(choices);
        long outside = choices.stream().filter(made -> made.choice().outsideProcess()).count();
        long against = choices.stream().filter(made -> made.choice().against()).count();
        none.setText(Say.empty(now, "No person has answered yet, as far as the stations tell."));
        summary.setText(choices.isEmpty() ? none.getText() + hidden(now)
                : "Persons answered " + times(choices.size()).toLowerCase(java.util.Locale.ENGLISH) + ". " + (outside == 0
                        ? "Every answer was one the process has a way for."
                        : times(outside) + " they picked a decision from the list, which the process has no step for.")
                + (against == 0 ? "" : " " + times(against) + " that was not what the services had recommended.")
                + hidden(now));
        List<Overview.Answers> answers = now.answers();
        int most = answers.stream().mapToInt(Overview.Answers::count).max().orElse(1);
        bars.getChildren().clear();
        int row = 0;
        for (Overview.Answers answer : answers) {
            Region bar = new Region();
            bar.getStyleClass().addAll("overview-answer", answer.outside() ? "overview-answer-outside" : "overview-answer-named");
            bar.setPrefWidth(Math.max(4, LONGEST * answer.count() / most));
            bar.setMaxWidth(Region.USE_PREF_SIZE);
            String count = answer.count() + (answer.outside() ? ", no step of the process" : "");
            HBox line = new HBox(6, bar, KouriersPage.text(count));
            line.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            line.setAccessibleText(answer.name() + ": " + count);
            Label name = KouriersPage.text(answer.name());
            name.setMinWidth(Region.USE_PREF_SIZE);
            bars.addRow(row++, name, line);
        }
        for (Node node : List.of(bars, key)) {
            node.setVisible(!answers.isEmpty());
            node.setManaged(!answers.isEmpty());
        }
    }

    private static String hidden(Overview now) {
        int hidden = (int) now.kouriers().stream().filter(Tracked::hidden).count();
        return hidden == 0 ? "" : " Answers on " + Say.count(hidden, "more kourier") + " are not told here, because the other review of the"
                + " same item is still out.";
    }

    private static String times(long count) {
        return count == 1 ? "Once" : count + " times";
    }
}
