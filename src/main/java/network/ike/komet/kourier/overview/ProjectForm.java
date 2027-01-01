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

import javafx.scene.control.TextField;
import network.ike.komet.kourier.overview.project.Project;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** Makes a project, or gives one another name. */
final class ProjectForm extends Form {

    private final Projects projects;
    private final Optional<Project> before;
    private final Consumer<String> made;
    private final TextField name;
    private final Field field;

    /**
     * Makes the form.
     *
     * @param projects the projects
     * @param before   the project; empty for a new one
     * @param made     is told the project's identifier when it was saved
     */
    ProjectForm(Projects projects, Optional<Project> before, Consumer<String> made) {
        super(before.isEmpty() ? "A new project" : "Another name for the project", before.isEmpty() ? "Make it" : "Save", "Cancel", false);
        this.projects = projects;
        this.before = before;
        this.made = made;
        name = line(before.map(Project::name).orElse(""), "Such as: Wound terminology, release 4", "overviewProjectName");
        field = new Field("Name", name);
        add(field);
        if (before.isEmpty()) {
            add(words("A project has activities. Each waits for kouriers, for dual reviews, or for somebody who does it by hand. You add"
                    + " them next.", "overview-detail"));
        }
        first(name);
    }

    @Override
    String check() {
        String typed = name.getText().strip();
        field.wrong(typed.isEmpty() ? "The project needs a name." : projects.book().projects().stream()
                .anyMatch(other -> other.name().equalsIgnoreCase(typed) && before.filter(one -> one.id().equals(other.id())).isEmpty())
                ? "Another project has this name." : "");
        return "";
    }

    @Override
    String done() {
        String id = before.map(Project::id).orElseGet(() -> UUID.randomUUID().toString());
        String typed = name.getText().strip();
        String why = projects.change(book -> book.project(id), before,
                book -> book.with(before.map(one -> one.named(typed)).orElseGet(() -> new Project(id, typed, List.of()))));
        if (why.isEmpty()) {
            made.accept(id);
        }
        return why;
    }
}
