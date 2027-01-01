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
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Choice;
import network.ike.komet.kourier.overview.model.Lengths;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Place;
import network.ike.komet.kourier.overview.model.Tracked;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.function.Function;

/** The kouriers, one a row and the longest waiting first, beside the way of the chosen one. */
final class KouriersPage extends BorderPane {

    /** The least width the list has beside a kourier's way: the four columns that tell most fit in it. */
    private static final double LEAST = 480;

    /** What is told of a review whose answer is not told yet. */
    static final String HIDDEN = "Hidden until both reviews are in";

    /** From this width on, the list has all its columns. */
    private static final double WHOLE = 680;

    private final ObservableList<Tracked> rows = FXCollections.observableArrayList();
    private final TableView<Tracked> table = new TableView<>();
    private final Label only = new Label();
    private final HBox narrowed;
    private final WayPane way;
    private final Panel beside;
    private final Consumer<Narrowing> told;
    private Narrowing narrowing = Narrowing.NONE;
    private Overview overview = Overview.NOTHING;
    private String chosen = "";

    /**
     * Makes the page.
     *
     * @param openDecisions opens the window a person decides in
     * @param told          is told what the list is narrowed to, each time that changes
     * @param projects      the projects a kourier can be put into
     */
    KouriersPage(Runnable openDecisions, Consumer<Narrowing> told, Projects projects) {
        this.told = told;
        way = new WayPane(openDecisions, (kourier, pressed) -> open(new NeedForm(projects, kourier), pressed));
        beside = new Panel(way);
        Hyperlink all = new Hyperlink("Show all");
        all.setId("overviewShowAll");
        all.setOnAction(event -> narrow(Narrowing.NONE));
        only.setId("overviewOnly");
        only.getStyleClass().add("overview-only");
        narrowed = new HBox(6, only, all);
        narrowed.setAlignment(Pos.CENTER_LEFT);
        narrowed.getStyleClass().add("overview-narrowed");

        table.setId("overviewKouriers");
        table.getStyleClass().add("overview-list");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<Tracked, Tracked> entries = column("Entries", 66,
                Comparator.comparing(kourier -> kourier.hidden() ? -1 : kourier.listing().written()), KouriersPage::entries);
        TableColumn<Tracked, Tracked> stations = column("Station", 70, Comparator.comparing(Tracked::stations),
                KouriersPage::stations);
        TableColumn<Tracked, Tracked> where = column("Where", 192, Comparator.comparing(Tracked::place), KouriersPage::where);
        where.setMinWidth(168);                                     // "Decided, not carried out" fits
        TableColumn<Tracked, Tracked> name = column("Kourier", 212, Comparator.comparing(Tracked::listing,
                Comparator.comparing(one -> one.subject().toLowerCase(java.util.Locale.ROOT))), KouriersPage::name);
        name.setMinWidth(120);
        TableColumn<Tracked, Tracked> waited = column("Waited", 98, Comparator.comparing(this::length),
                kourier -> whole(text(kourier.waited(overview.at()).map(Lengths::of).orElse(""))));
        waited.setMinWidth(98);                                     // "under 1 min" fits
        table.getColumns().setAll(List.of(name, where, waited, entries, stations,
                column("Notes", 180, Comparator.comparing(kourier -> kourier.hindrances().size()), KouriersPage::marks)));
        table.widthProperty().subscribe(width -> {
            boolean whole = width.doubleValue() >= WHOLE;
            entries.setVisible(whole);
            stations.setVisible(whole);
        });
        table.setItems(rows);
        table.getSelectionModel().selectedItemProperty().subscribe(kourier -> {
            if (kourier != null) {
                chosen = kourier.listing().kourier();
                way.show(kourier, overview);
            }
        });

        BorderPane list = new BorderPane(table);
        list.setTop(narrowed);
        list.setMinWidth(LEAST);
        SplitPane split = new SplitPane(list, beside);
        split.setDividerPositions(0.66);
        setCenter(split);
        narrow(Narrowing.NONE);
    }

    private void open(Form form, Node pressed) {
        beside.open(form, pressed);
    }

    private Duration length(Tracked kourier) {
        return kourier.waited(overview.at()).orElse(Duration.ofSeconds(-1));
    }

    private static TableColumn<Tracked, Tracked> column(String name, double width, Comparator<Tracked> order,
                                                        Function<Tracked, Node> cell) {
        TableColumn<Tracked, Tracked> column = new TableColumn<>(name);
        column.setPrefWidth(width);
        column.setMinWidth(Math.min(width, 72));
        column.setComparator(order);
        column.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        column.setCellFactory(made -> new TableCell<>() {
            @Override
            protected void updateItem(Tracked kourier, boolean empty) {
                super.updateItem(kourier, empty);
                setGraphic(empty || kourier == null ? null : cell.apply(kourier));
            }
        });
        return column;
    }

    static Label text(String words, String... classes) {
        Label label = new Label(words);
        label.getStyleClass().add("overview-text");
        label.getStyleClass().addAll(classes);
        return label;
    }

    /** Gives a label its whole text as a tooltip, for a column that is too narrow for it. */
    static Label whole(Label label) {
        if (!label.getText().isEmpty()) {
            label.setTooltip(new Tooltip(label.getText()));
        }
        return label;
    }

    private static Node name(Tracked kourier) {
        String subject = kourier.listing().subject();
        return new VBox(1, whole(text(subject.isBlank() ? "(No subject)" : subject, "overview-subject")),
                whole(text(kourier.listing().sender(), "overview-detail")));
    }

    private static Node where(Tracked kourier) {
        Place place = kourier.place();
        String first = kourier.now().map(wait -> wait.stage().state()).orElse(place.label());
        List<String> recommended = kourier.passage().map(way -> way.recommended(way.trail().size())).orElse(List.of());
        String second = place == Place.HIDDEN ? HIDDEN : !kourier.listing().decision().isEmpty() ? kourier.listing().decision()
                : place == Place.PERSON && !recommended.isEmpty() ? "Recommended: " + String.join(", ", recommended) : "";
        if (second.isEmpty()) {
            return whole(text(first));
        }
        return new VBox(1, whole(text(first)), whole(text(second, "overview-detail")));
    }

    /** The stations that hold it, on as many lines as the subject and the sender take. */
    private static Node stations(Tracked kourier) {
        List<String> names = kourier.copies().stream().map(copy -> copy.station().station()).distinct().toList();
        if (names.size() == 1) {
            return text(names.getFirst());
        }
        return new VBox(1, text(names.getFirst()), text(names.size() == 2 ? names.get(1) : "and " + (names.size() - 1)
                + " more"));
    }

    private static Node entries(Tracked kourier) {
        if (kourier.hidden()) {
            return text("");                                        // a choice from the list takes more entries than a yes
        }
        OptionalLong left = kourier.listing().left();
        return text(kourier.listing().written() + (left.isPresent() ? " of " + kourier.listing().limit() : ""));
    }

    private static Node marks(Tracked kourier) {
        VBox marks = new VBox(3);
        marks.setAlignment(Pos.CENTER_LEFT);
        kourier.hindrances().forEach(hindrance -> marks.getChildren().add(whole(Marks.of(hindrance))));
        kourier.choices().stream().filter(Choice::outsideProcess).reduce((first, last) -> last)
                .ifPresent(choice -> marks.getChildren().add(whole(Marks.picked(String.join(", ", choice.picked())))));
        return marks;
    }

    /** Shows some of the kouriers, or all. */
    void narrow(Narrowing wanted) {
        narrowing = wanted;
        only.setText(wanted.words());
        boolean some = !wanted.words().isEmpty();
        narrowed.setVisible(some);
        narrowed.setManaged(some);
        told.accept(wanted);
        fill();
    }

    /** Chooses the kourier of a UUID, when the list shows it. */
    void choose(String kourier) {
        for (int row = 0; row < table.getItems().size(); row++) {
            if (table.getItems().get(row).listing().kourier().equals(kourier)) {
                int chosenRow = row;
                table.getSelectionModel().select(row);
                Platform.runLater(() -> {                           // a page that was not shown yet has no rows to move to
                    table.applyCss();
                    table.layout();
                    table.scrollTo(Math.max(0, chosenRow - 2));
                });
                return;
            }
        }
    }

    void show(Overview now) {
        overview = now;
        fill();
    }

    /**
     * Fills the list, in the order the person chose. The kourier that was chosen stays chosen while the
     * list has it. While it does not, no kourier's way is shown: it would look like that of a row.
     */
    private void fill() {
        List<Tracked> shown = overview.kouriers().stream().filter(kourier -> narrowing.shows(kourier, overview)).toList();
        String keep = chosen;
        rows.setAll(table.getComparator() == null ? shown : shown.stream().sorted(table.getComparator()).toList());
        table.setPlaceholder(new Label(Say.empty(overview, overview.kouriers().isEmpty() ? "No kouriers."
                : "No kourier is there now.")));
        table.getSelectionModel().clearSelection();
        for (int row = 0; row < rows.size(); row++) {
            if (rows.get(row).listing().kourier().equals(keep)) {
                table.getSelectionModel().select(row);
                return;
            }
        }
        way.clear();
    }
}
