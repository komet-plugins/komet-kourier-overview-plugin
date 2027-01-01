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

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.application.Platform;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import network.ike.komet.kourier.overview.project.Project;
import network.ike.komet.kourier.overview.project.ProjectActivity;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Adds an activity to a project, or changes one. */
final class ActivityForm extends Form {

    /** What an activity can wait for of a kourier. */
    static final String DECIDED = "until it is decided";
    static final String CARRIED_OUT = "until it is carried out";

    private final Projects projects;
    private final Project project;
    private final Optional<ProjectActivity> before;
    private final Consumer<String> made;
    private final String id;
    private final TextField name;
    private final Field nameField;
    private final DatePicker due = new DatePicker();
    private final Field dueField;
    private final Map<String, CheckBox> after = new LinkedHashMap<>();
    private final VBox needs = new VBox(6);
    private final Map<String, ChoiceBox<String>> needed = new LinkedHashMap<>();
    private final TextField doer;
    private final Field doerField;
    private final Button more = button("Add a kourier…", "overviewActivityKourier");
    private Optional<LocalDate> day = Optional.empty();
    private String unread = "";                                     // what was typed as the due day and is none

    /**
     * Makes the form.
     *
     * @param projects the projects
     * @param project  the project
     * @param before   the activity; empty for a new one
     * @param made     is told the activity's identifier when it was saved
     */
    ActivityForm(Projects projects, Project project, Optional<ProjectActivity> before, Consumer<String> made) {
        super(before.isEmpty() ? "A new activity of \"" + project.name() + "\"" : "Change the activity", before.isEmpty() ? "Add it" : "Save",
                "Cancel", false);
        this.projects = projects;
        this.project = project;
        this.before = before;
        this.made = made;
        id = before.map(ProjectActivity::id).orElseGet(() -> UUID.randomUUID().toString());

        name = line(before.map(ProjectActivity::name).orElse(""), "Such as: Review the terms", "overviewActivityName");
        nameField = new Field("Name", name);
        due.setId("overviewActivityDue");
        due.getStyleClass().add("overview-date");
        before.flatMap(ProjectActivity::due).ifPresent(due::setValue);
        String example = due.getConverter().toString(LocalDate.ofInstant(projects.now(), ZoneId.systemDefault()).plusDays(7));
        due.setPromptText("Such as " + example);
        dueField = new Field("Due day (can be left empty)", due);
        due.setConverter(new Days(due.getConverter()));

        VBox others = new VBox(4);
        int behind = 0;
        for (ProjectActivity other : project.activities()) {
            if (project.wouldWaitForItself(id, Set.of(other.id()))) {
                behind += other.id().equals(id) ? 0 : 1;
                continue;
            }
            CheckBox box = new CheckBox(other.name());
            box.getStyleClass().add("overview-check");
            box.setSelected(before.filter(one -> one.after().contains(other.id())).isPresent());
            after.put(other.id(), box);
            others.getChildren().add(box);
        }
        if (behind > 0) {
            others.getChildren().add(words(behind == 1 ? "One activity comes after this one, so it is not in this list."
                    : behind + " activities come after this one, so they are not in this list.", "overview-detail"));
        }

        Picker picker = new Picker("overviewActivityKourier", projects, kourier -> refuse(kourier.listing().kourier()), kourier -> {
            need(kourier.listing().kourier(), false);
            more.fire();
        });
        shown(picker, false);
        more.setOnAction(event -> {
            shown(picker, !picker.isVisible());
            if (picker.isVisible()) {
                picker.begin();
            } else {
                more.requestFocus();
            }
        });
        doer = line(before.map(ProjectActivity::doer).orElse(""), "A name (can be left empty)", "overviewActivityDoer");
        doerField = new Field("Who does it by hand", doer);
        before.ifPresent(one -> one.kouriers().forEach(need -> need(need.kourier(), need.finished())));
        Field kouriers = new Field("Kouriers it waits for", needs, more, picker);
        int reviews = before.map(one -> one.reviews().size()).orElse(0);
        add(nameField, dueField);
        if (!others.getChildren().isEmpty()) {
            add(new Field("Comes after", others));
        }
        add(kouriers, words(reviews > 0 ? "It waits for " + Say.count(reviews, "dual review") + " too. Those are changed on the page Dual"
                + " review." : "Dual reviews are added on the page Dual review. An activity that waits for no kourier and no dual review is"
                + " done by hand, and you say when it is.", "overview-detail"), doerField);
        first(name);
        byHand();
    }

    /**
     * Reads the due day. The picker puts the day before back where it cannot read what was typed, when Return is pressed or
     * another field is. Nobody would see then that the day was not taken, so the words are put back in their turn.
     */
    private final class Days extends StringConverter<LocalDate> {

        private final StringConverter<LocalDate> usual;

        Days(StringConverter<LocalDate> usual) {
            this.usual = usual;
        }

        @Override
        public String toString(LocalDate one) {
            return usual.toString(one);
        }

        @Override
        public LocalDate fromString(String typed) {
            try {
                return usual.fromString(typed);
            } catch (DateTimeException e) {
                unread = typed;
                Platform.runLater(() -> {
                    if (!unread.isEmpty()) {
                        due.getEditor().setText(unread);
                        unread = "";
                        dueField.says(noDay());
                    }
                });
                throw e;
            }
        }
    }

    private String noDay() {
        return "This is no day. Write it as in: " + due.getPromptText().substring("Such as ".length());
    }

    private void byHand() {
        shown(doerField, needed.isEmpty() && before.filter(one -> !one.reviews().isEmpty()).isEmpty());
    }

    private String refuse(String kourier) {
        return needed.containsKey(kourier) ? "It is in the list already." : projects.book().taken(kourier, "");
    }

    private void need(String kourier, boolean finished) {
        ChoiceBox<String> until = new ChoiceBox<>();
        until.getItems().addAll(DECIDED, CARRIED_OUT);
        until.setValue(finished ? CARRIED_OUT : DECIDED);
        until.getStyleClass().add("overview-until");
        Button out = button("Take out", "overviewNeedOut" + needed.size());
        VBox what = new VBox(1, words(projects.subject(kourier)));
        projects.kourier(kourier).ifPresent(one -> what.getChildren().add(words(Picker.about(one, projects), "overview-detail")));
        what.setMinWidth(0);
        HBox.setHgrow(what, Priority.ALWAYS);
        HBox line = new HBox(8, until, out);
        line.setAlignment(Pos.CENTER_LEFT);
        VBox all = new VBox(3, what, line);
        all.getStyleClass().add("overview-hindrance");
        out.setOnAction(event -> {
            needed.remove(kourier);
            needs.getChildren().remove(all);
            more.requestFocus();
            byHand();
        });
        needed.put(kourier, until);
        needs.getChildren().add(all);
        byHand();
    }

    @Override
    String check() {
        String typed = name.getText().strip();
        nameField.wrong(typed.isEmpty() ? "The activity needs a name." : project.activities().stream()
                .anyMatch(other -> other.name().equalsIgnoreCase(typed) && !other.id().equals(id)) ? "Another activity has this name." : "");
        String date = (unread.isEmpty() ? due.getEditor().getText() : unread).strip();
        try {
            day = date.isEmpty() ? Optional.empty() : Optional.ofNullable(due.getConverter().fromString(date));
            dueField.wrong("");
        } catch (DateTimeException e) {
            dueField.wrong(noDay());
        }
        return needed.isEmpty() ? "" : before.filter(one -> one.doneAt().isPresent()).map(one -> projects.book().closed(project.id(), id)).orElse("");
    }

    @Override
    String done() {
        Set<String> comesAfter = new LinkedHashSet<>();
        after.forEach((other, box) -> {
            if (box.isSelected()) {
                comesAfter.add(other);
            }
        });
        List<ProjectActivity.Need> waitsFor = new ArrayList<>();
        needed.forEach((kourier, until) -> waitsFor.add(new ProjectActivity.Need(kourier, until.getValue().equals(CARRIED_OUT))));
        ProjectActivity now = new ProjectActivity(id, name.getText().strip(), day, comesAfter, waitsFor,
                before.map(ProjectActivity::reviews).orElse(List.of()), doer.getText().strip(), before.flatMap(ProjectActivity::doneAt));
        String why = projects.change(book -> book.project(project.id()), Optional.of(project), book -> {
            needed.keySet().forEach(kourier -> Projects.refuse(book.taken(kourier, "")));
            return book.with(project.with(now));
        });
        if (why.isEmpty()) {
            made.accept(id);
        }
        return why;
    }
}
