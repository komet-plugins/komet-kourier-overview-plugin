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

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Tracked;

import java.util.Optional;
import java.util.function.Function;

/** A place in a form for one kourier, which can be chosen, changed and taken out. */
final class Slot extends VBox {

    private final Projects projects;
    private final Label what = Form.words("");
    private final Label about = Form.words("", "overview-detail");
    /** What follows from leaving it empty, where a kourier was in it at first. */
    private final Label emptied = Form.words("", "overview-detail");
    private final Button choose;
    private final Button out;
    private final Picker picker;
    private final String nobody;
    private Optional<String> kourier;

    /**
     * Makes the place.
     *
     * @param id       the beginning of the names of its buttons
     * @param projects the kouriers
     * @param now      the kourier that is in it
     * @param nobody   what it says while none is
     * @param refuses  gives why a kourier cannot be in it
     */
    Slot(String id, Projects projects, Optional<String> now, String nobody, Function<Tracked, String> refuses) {
        super(4);
        this.projects = projects;
        this.nobody = nobody;
        this.kourier = now;
        choose = Form.button("Choose…", id + "Choose");
        out = Form.button("Take out", id + "Out");
        picker = new Picker(id, projects, refuses, chosen -> {
            put(Optional.of(chosen.listing().kourier()));
            choose.requestFocus();
        });
        Form.shown(picker, false);
        choose.setOnAction(event -> {
            boolean open = !picker.isVisible();
            Form.shown(picker, open);
            if (open) {
                picker.begin();
            }
        });
        out.setOnAction(event -> {
            put(Optional.empty());
            choose.requestFocus();
        });
        getChildren().addAll(new VBox(1, what, about, emptied), new HBox(8, choose, out), picker);
        put(now);
    }

    private void put(Optional<String> now) {
        kourier = now;
        what.setText(now.map(projects::subject).orElse(nobody));
        String told = now.flatMap(projects::kourier).map(one -> Picker.about(one, projects)).orElse("");
        about.setText(told);
        Form.shown(about, !told.isEmpty());
        Form.shown(emptied, now.isEmpty() && !emptied.getText().isEmpty());
        choose.setText(now.isEmpty() ? "Choose…" : "Change…");
        Form.shown(out, now.isPresent());
        Form.shown(picker, false);
    }

    /** Says something as long as the kourier that is in it now is taken out and no other one is chosen. */
    void saysWhenEmptied(String words) {
        emptied.setText(kourier.isPresent() ? words : "");
    }

    /** The kourier that is in it. */
    Optional<String> kourier() {
        return kourier;
    }

    Button chooser() {
        return choose;
    }
}
