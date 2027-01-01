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

import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import network.ike.komet.kourier.overview.model.Hindrance;

/** The small marks of the overview. Each stands beside words that say the same, so none is told by colour alone. */
final class Marks {

    private Marks() {
    }

    /** A warning sign. */
    static Region warning() {
        Region mark = new Region();
        mark.getStyleClass().add("overview-warning");
        return mark;
    }

    /** The name of something that keeps a kourier from going on, with a warning sign when it is stuck. */
    static Label of(Hindrance hindrance) {
        Label mark = new Label(hindrance.kind().label());
        mark.getStyleClass().addAll("overview-mark", hindrance.kind().stuck() ? "overview-mark-stuck" : "overview-mark-near");
        if (hindrance.kind().stuck()) {
            mark.setGraphic(warning());
        }
        return mark;
    }

    /** What a person picked that the process does not name. */
    static Label picked(String what) {
        Label mark = new Label("Picked: " + what);
        mark.getStyleClass().addAll("overview-mark", "overview-mark-picked");
        return mark;
    }
}
