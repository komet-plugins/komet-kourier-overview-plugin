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
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.project.Board;
import network.ike.komet.kourier.overview.project.People;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Says who answers at which station, and which stations are the person's own. */
final class PeopleForm extends Form {

    private final Projects projects;
    private final People before;
    private final Set<String> mine;
    private final Map<String, TextField> names = new LinkedHashMap<>();
    private final Map<String, CheckBox> own = new LinkedHashMap<>();

    /**
     * Makes the form.
     *
     * @param projects the projects
     */
    PeopleForm(Projects projects) {
        super("Who answers where", "Save", "Cancel", false);
        this.projects = projects;
        before = projects.book().people();
        Board board = projects.board().get();
        mine = Board.own(board.overview(), before);
        Set<String> stations = new LinkedHashSet<>(board.overview().stations().stream().map(StationReading::station)
                .map(station -> station.station()).toList());
        stations.addAll(before.names().keySet());
        stations.addAll(mine);
        GridPane grid = new GridPane(10, 6);
        int row = 0;
        for (String station : stations) {
            TextField name = line(before.names().getOrDefault(station, ""), "A name", "overviewPerson" + row);
            CheckBox me = new CheckBox("This is me");
            me.setId("overviewMe" + row);
            me.getStyleClass().add("overview-check");
            me.setSelected(mine.contains(station));
            names.put(station, name);
            own.put(station, me);
            grid.addRow(row++, words(station), name, me);
            GridPane.setValignment(me, javafx.geometry.VPos.CENTER);
        }
        grid.setAlignment(Pos.TOP_LEFT);
        add(words("A station does not tell who sits at it. With a name here, the pages say the name. Two stations with one name count as one"
                + " person, whose two answers are not independent."), grid,
                words("Where you give one of two reviews, this card tells you nothing of the other one before both are in. So that it can, it has to"
                        + " know which stations are yours.", "overview-detail"));
        if (stations.isEmpty()) {
            add(words("No station is known yet."));
        }
        names.values().stream().findFirst().ifPresent(this::first);
    }

    @Override
    String done() {
        Map<String, String> typed = new LinkedHashMap<>(before.names());
        names.forEach((station, field) -> typed.put(station, field.getText()));
        Set<String> chosen = new HashSet<>();
        own.forEach((station, box) -> {
            if (box.isSelected()) {
                chosen.add(station);
            }
        });
        // As long as nobody says otherwise the stations of this Mac are its person's, those too that are made later.
        Optional<Set<String>> now = chosen.equals(mine) ? before.mine() : Optional.of(chosen);
        return projects.change(book -> book.people(), before, book -> book.with(new People(typed, now)));
    }
}
