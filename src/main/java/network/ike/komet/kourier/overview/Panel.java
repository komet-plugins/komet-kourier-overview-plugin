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
import javafx.scene.Node;
import javafx.scene.layout.BorderPane;

/**
 * The right half of a page. It shows the page's content, or one form in its place. A form is a part of the card and
 * not a window: Komet's other cards go on while it is open, and no reading of the stations touches it.
 */
final class Panel extends BorderPane {

    private final Node content;
    private Form form;
    private Node pressed;

    /**
     * Makes the panel.
     *
     * @param content what it shows while no form is open
     */
    Panel(Node content) {
        this.content = content;
        setCenter(content);
        setMinWidth(260);
    }

    /**
     * Opens a form. While one is open it stays, because what was typed in it is nowhere else.
     *
     * @param wanted the form
     * @param button what the person pressed for it, which has the keyboard again afterwards
     */
    void open(Form wanted, Node button) {
        if (form == null) {
            form = wanted;
            pressed = button;
            form.whenClosed(this::close);
            setCenter(form);
        }
        form.begin();
    }

    /** Whether a form is open. */
    boolean busy() {
        return form != null;
    }

    private void close() {
        form = null;
        setCenter(content);
        Node back = pressed;
        pressed = null;
        // The page may have been made anew by what the form did, so the button is looked up by its name. Another card in
        // the same window has buttons of these names too. What the form took away has no button any more.
        Platform.runLater(() -> {
            Node there = back.getScene() != null || back.getId() == null ? back : content.lookup("#" + back.getId());
            if (form == null) {
                (there == null || !shown(there) ? content : there).requestFocus();
            }
        });
    }

    /** Whether a control is shown, which one in a part that is hidden is not. */
    private static boolean shown(Node control) {
        Node each = control;
        while (each != null && each.isVisible()) {
            each = each.getParent();
        }
        return each == null;
    }
}
