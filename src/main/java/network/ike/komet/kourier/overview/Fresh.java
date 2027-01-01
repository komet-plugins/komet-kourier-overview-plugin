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

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Pane;

import java.util.List;

/**
 * Puts what was just worked out in the place of what is shown. A reading of the stations often changes nothing: then
 * the old nodes stay, and with them a press that has begun. Otherwise the keyboard goes to the new node that has the
 * name of the one it was on.
 */
final class Fresh {

    private Fresh() {
    }

    /**
     * Fills a pane.
     *
     * @param pane the pane
     * @param now  what is to be in it
     */
    static void fill(Pane pane, List<? extends Node> now) {
        if (told(pane.getChildren()).equals(told(now))) {
            return;
        }
        Node focused = pane.getScene() == null ? null : pane.getScene().getFocusOwner();
        String name = null;
        for (Node up = focused; up != null; up = up.getParent()) {
            if (up == pane) {
                name = focused.getId();
            }
        }
        pane.getChildren().setAll(now);
        if (name != null) {
            pane.applyCss();
            Node there = pane.lookup("#" + name);
            if (there != null) {
                there.requestFocus();
            }
        }
    }

    /** All that a person sees of some nodes, and what a press of them is about. */
    private static String told(List<? extends Node> nodes) {
        StringBuilder all = new StringBuilder();
        nodes.forEach(node -> tell(node, all));
        return all.toString();
    }

    private static void tell(Node node, StringBuilder all) {
        all.append('<').append(node.getClass().getSimpleName()).append(' ').append(node.getId()).append(' ').append(node.getStyleClass())
                .append(' ').append(node.isVisible()).append(' ').append(node.getUserData());
        if (node instanceof Labeled labeled) {
            all.append(' ').append(labeled.getText());
            // A graphic is among the children only once the label has its skin.
            if (labeled.getGraphic() != null) {
                tell(labeled.getGraphic(), all);
            }
        } else if (node instanceof ScrollPane pane && pane.getContent() != null) {
            tell(pane.getContent(), all);                           // its other children come with its skin
        } else if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> tell(child, all));
        }
        all.append('>');
    }
}
