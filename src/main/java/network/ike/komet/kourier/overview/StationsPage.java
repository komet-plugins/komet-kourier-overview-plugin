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
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.text.Text;
import network.ike.komet.kourier.overview.model.Doer;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.model.StationStatus;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The stations themselves: whether each runs, when it last worked, and what it could not do. */
final class StationsPage extends BorderPane {

    private final TableView<StationReading> table = new TableView<>();
    private final Label none = new Label();
    private Overview overview = Overview.NOTHING;

    StationsPage() {
        table.setId("overviewStations");
        table.getStyleClass().add("overview-list");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(none);
        table.getColumns().setAll(List.of(
                column("Station", 190, reading -> reading.station().label()),
                column("State", 110, reading -> of(reading, status -> status.running() ? "Running" : "Not running")),
                // A station tells this only while it runs.
                column("Last worked", 110, reading -> of(reading, status -> status.lastPass()
                        .map(at -> Say.time(at, overview.at())).orElse(status.running() ? "Not yet" : "Not known"))),
                column("Kouriers", 80, reading -> reading.listed() ? Integer.toString(reading.kouriers().size()) : ""),
                column("Refused deliveries", 130, reading -> of(reading, status -> Integer.toString(status.refused()))),
                column("Services", 200, reading -> of(reading, status -> status.roles().stream().map(Doer::service).sorted()
                        .collect(Collectors.joining(", ")))),
                column("Trouble", 280, StationsPage::trouble)));
        setCenter(table);
    }

    private static String of(StationReading reading, Function<StationStatus, String> words) {
        return reading.status().map(words).orElse(reading.failed() ? "Not read" : "");
    }

    private static String trouble(StationReading reading) {
        return Stream.concat(Stream.of(reading.failure()), reading.status().stream()
                .flatMap(status -> status.failures().stream())).filter(why -> !why.isEmpty()).collect(Collectors.joining("; "));
    }

    private static TableColumn<StationReading, String> column(String name, double width,
                                                              Function<StationReading, String> words) {
        TableColumn<StationReading, String> column = new TableColumn<>(name);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setReorderable(false);
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(words.apply(row.getValue())));
        column.setCellFactory(made -> new TableCell<>() {
            private final Text whole = new Text();                  // a cell's own text would be cut off at one line

            {
                whole.getStyleClass().add("overview-whole");
                whole.wrappingWidthProperty().bind(column.widthProperty().subtract(20));
            }

            @Override
            protected void updateItem(String said, boolean empty) {
                super.updateItem(said, empty);
                whole.setText(said);
                setGraphic(empty || said == null ? null : whole);
            }
        });
        return column;
    }

    void show(Overview now) {
        overview = now;
        none.setText(Say.empty(now, ""));
        table.getItems().setAll(now.stations());
    }
}
