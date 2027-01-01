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

import javafx.scene.control.ChoiceBox;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.Project;
import network.ike.komet.kourier.overview.project.ProjectActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Says which activity waits for a kourier. */
final class NeedForm extends Form {

    private final Projects projects;
    private final String kourier;
    private final Chooser activity;
    private final Field field;
    private final ChoiceBox<String> until = new ChoiceBox<>();

    /**
     * Makes the form.
     *
     * @param projects the projects
     * @param kourier  the kourier
     */
    NeedForm(Projects projects, Tracked kourier) {
        super("Which activity waits for this kourier?", "Add it", "Cancel", false);
        this.projects = projects;
        this.kourier = kourier.listing().kourier();
        activity = new Chooser(projects.book(), Optional.empty(), "");
        field = new Field("Activity", activity);
        until.setId("overviewNeedUntil");
        until.getStyleClass().add("overview-until");
        until.getItems().addAll(ActivityForm.DECIDED, ActivityForm.CARRIED_OUT);
        until.setValue(ActivityForm.DECIDED);
        add(words(projects.subject(this.kourier), "overview-subject"), words(Picker.about(kourier, projects), "overview-detail"));
        projects.book().projects().forEach(project -> project.activities().stream().filter(this::needs).forEach(one ->
                add(words("\"" + one.name() + "\" of \"" + project.name() + "\" waits for it already."))));
        add(field, new Field("It waits", until));
        if (activity.getItems().isEmpty()) {
            add(words("There is no activity yet. Projects and their activities are made on the page Projects."));
        }
        first(activity);
    }

    private boolean needs(ProjectActivity one) {
        return one.kouriers().stream().anyMatch(need -> need.kourier().equals(kourier));
    }

    @Override
    String check() {
        Optional<Book.Place> place = activity.place();
        field.wrong(place.isEmpty() ? activity.getItems().isEmpty() ? "There is no activity yet." : "Choose an activity."
                : needs(place.get().activity()) ? "This activity waits for it already."
                : place.get().activity().doneAt().isPresent() ? "Somebody said that this activity is done." : "");
        return projects.book().taken(kourier, "");
    }

    @Override
    String done() {
        Project project = activity.place().orElseThrow().project();
        ProjectActivity one = activity.place().orElseThrow().activity();
        List<ProjectActivity.Need> needs = new ArrayList<>(one.kouriers());
        needs.add(new ProjectActivity.Need(kourier, until.getValue().equals(ActivityForm.CARRIED_OUT)));
        return projects.change(book -> book.project(project.id()), Optional.of(project), book -> {
            Projects.refuse(book.taken(kourier, ""));
            return book.with(project.with(new ProjectActivity(one.id(), one.name(), one.due(), one.after(), needs, one.reviews(), one.doer(),
                    one.doneAt())));
        });
    }
}
