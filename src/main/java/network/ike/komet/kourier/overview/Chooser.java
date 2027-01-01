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

import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.Project;
import network.ike.komet.kourier.overview.project.ProjectActivity;

import java.util.Optional;

/** Lets a person choose an activity of any project. */
final class Chooser extends ComboBox<Optional<Book.Place>> {

    /**
     * Makes it.
     *
     * @param book the projects
     * @param now  the activity that is chosen at first
     * @param none the words for that none is; empty when one must be chosen
     */
    Chooser(Book book, Optional<Book.Place> now, String none) {
        setId("overviewActivityChoice");
        getStyleClass().add("overview-until");
        setMaxWidth(Double.MAX_VALUE);
        setPromptText("Choose an activity");
        setConverter(new StringConverter<>() {
            @Override
            public String toString(Optional<Book.Place> place) {
                return place == null ? "" : place.map(one -> one.activity().name() + "  (" + one.project().name() + ")").orElse(none);
            }

            @Override
            public Optional<Book.Place> fromString(String words) {
                return null;                                        // nobody types in it
            }
        });
        if (!none.isEmpty()) {
            getItems().add(Optional.empty());
        }
        for (Project project : book.projects()) {
            for (ProjectActivity activity : project.activities()) {
                getItems().add(Optional.of(new Book.Place(project, activity)));
            }
        }
        if (!none.isEmpty() || now.isPresent()) {
            setValue(now);
        }
    }

    /** The activity that is chosen. */
    Optional<Book.Place> place() {
        return getValue() == null ? Optional.empty() : getValue();
    }
}
