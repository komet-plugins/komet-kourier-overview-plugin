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

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Tracked;

import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Lets a person choose a kourier by what its message is: subject, sender, when it arrived, and at which station
 * somebody was asked. What was decided is not told, so that nobody chooses by that.
 */
final class Picker extends VBox {

    private final Projects projects;
    private final Function<Tracked, String> refuses;
    private final Consumer<Tracked> chosen;
    private final ObservableList<Tracked> found = FXCollections.observableArrayList();
    private final ListView<Tracked> list = new ListView<>(found);
    private final TextField search;
    private final Label refused = Form.words("", "overview-problem");

    /**
     * Makes it.
     *
     * @param id       the beginning of the names of its parts
     * @param projects the kouriers, and the projects they are in
     * @param refuses  gives why a kourier cannot be chosen; empty when it can
     * @param chosen   is told what was chosen
     */
    Picker(String id, Projects projects, Function<Tracked, String> refuses, Consumer<Tracked> chosen) {
        super(4);
        this.projects = projects;
        this.refuses = refuses;
        this.chosen = chosen;
        getStyleClass().add("overview-picker");
        search = Form.line("", "Words of the subject or the sender", id + "Words");
        list.setId(id + "List");
        list.getStyleClass().add("overview-choose");
        list.setPrefHeight(190);
        list.setPlaceholder(new Label("No message has these words."));
        list.setCellFactory(made -> new Row());
        list.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                choose();
                event.consume();
            }
        });
        search.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                if (found.size() == 1) {
                    list.getSelectionModel().select(0);
                    choose();
                } else {
                    list.requestFocus();
                }
                event.consume();
            } else if (event.getCode() == KeyCode.DOWN) {
                list.getSelectionModel().select(0);
                list.requestFocus();
                event.consume();
            }
        });
        search.textProperty().subscribe(this::find);
        Form.shown(refused, false);
        getChildren().addAll(search, list, refused);
    }

    /** Puts the keyboard into the line to search with. */
    void begin() {
        find(search.getText());
        Form.inSight(this);
        search.requestFocus();
    }

    private void find(String words) {
        List<String> all = Arrays.stream(words.toLowerCase(Locale.ROOT).split("\\s+")).filter(word -> !word.isEmpty()).toList();
        found.setAll(projects.all().stream().filter(one -> {
            String text = (one.listing().subject() + " " + one.listing().sender()).toLowerCase(Locale.ROOT);
            return all.stream().allMatch(text::contains);
        }).sorted(Comparator.comparing((Tracked one) -> Projects.arrived(one).orElse(Instant.MIN)).reversed()).toList());
        Form.shown(refused, false);
    }

    private void choose() {
        Tracked wanted = list.getSelectionModel().getSelectedItem();
        if (wanted == null) {
            return;
        }
        String why = refuses.apply(wanted);
        refused.setText(why);
        Form.shown(refused, !why.isEmpty());
        if (why.isEmpty()) {
            chosen.accept(wanted);
        }
    }

    /** What tells one message from another that has the same subject. */
    static String about(Tracked kourier, Projects projects) {
        String persons = projects.reviewOf(kourier.listing().kourier()).isPresent() ? "" : Projects.persons(kourier);
        return kourier.listing().sender() + Projects.arrived(kourier).map(at -> "  ·  arrived " + Say.time(at, projects.now())).orElse("")
                + (persons.isEmpty() ? "" : "  ·  given to " + persons);
    }

    private final class Row extends ListCell<Tracked> {

        Row() {
            setPrefWidth(0);                                        // as wide as the list, so that long subjects wrap
            setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && !isEmpty()) {
                    choose();
                }
            });
        }

        @Override
        protected void updateItem(Tracked kourier, boolean empty) {
            super.updateItem(kourier, empty);
            if (empty || kourier == null) {
                setGraphic(null);
                return;
            }
            String subject = projects.subject(kourier.listing().kourier());
            // All of it is told: who chooses the wrong one of two messages puts two answers together that do not belong so.
            setGraphic(new VBox(1, Form.words(subject, "overview-subject"), Form.words(about(kourier, projects), "overview-detail")));
        }
    }
}
