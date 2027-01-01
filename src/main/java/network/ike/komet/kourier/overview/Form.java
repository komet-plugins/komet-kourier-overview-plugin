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
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Something a person types, or is asked, in the card itself. Return saves what was typed, and never says yes to a
 * question that takes something away. Escape closes the form and changes nothing. What is wrong stands under the
 * field it is wrong in, which is scrolled into sight, and the form stays open until it could be saved.
 */
abstract class Form extends BorderPane {

    /** What is left free above and below what was scrolled into sight. */
    private static final double MARGIN = 8;

    private final VBox body = new VBox();
    private final Label problem = words("", "overview-problem");
    private final Button yes;
    private final Button no;
    private final boolean takesAway;
    private Runnable closed = () -> { };
    private Node first;
    private boolean right;

    /**
     * Makes a form with nothing in it.
     *
     * @param title     what it is for
     * @param verb      what its button does
     * @param keep      what its other button says
     * @param takesAway whether it takes something away, so that Return must not say yes
     */
    Form(String title, String verb, String keep, boolean takesAway) {
        this.takesAway = takesAway;
        setId("overviewForm");
        getStyleClass().add("overview-form");
        body.getStyleClass().add("overview-form-body");
        body.getChildren().add(words(title, "overview-way-title"));
        ScrollPane scroll = new ScrollPane(body);
        scroll.getStyleClass().add("overview-way");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        setCenter(scroll);

        yes = button(verb, "overviewFormYes");
        yes.getStyleClass().setAll("button", takesAway ? "discard-all-button" : "publish-all-button");
        yes.setOnAction(event -> save());
        no = button(keep, "overviewFormNo");
        no.setOnAction(event -> closed.run());
        HBox buttons = new HBox(8, yes, no);
        buttons.setAlignment(Pos.CENTER_LEFT);
        shown(problem, false);
        VBox foot = new VBox(6, problem, buttons);
        foot.getStyleClass().add("overview-form-foot");
        setBottom(foot);
        // Whatever key is typed here is meant for the form, and not for the journal around it.
        addEventHandler(KeyEvent.ANY, this::key);
    }

    private void key(KeyEvent event) {
        if (event.getEventType() == KeyEvent.KEY_PRESSED) {
            if (event.getCode() == KeyCode.ESCAPE) {
                closed.run();
            } else if (event.getCode() == KeyCode.ENTER && !takesAway && !(event.getTarget() instanceof Button)
                    && !(event.getTarget() instanceof TextArea)) {
                save();
            } else if (event.getCode() == KeyCode.TAB) {
                return;                                             // it moves the keyboard to the next field
            }
        }
        event.consume();
    }

    /** What is to be done when the form has closed. */
    final void whenClosed(Runnable done) {
        closed = done;
    }

    /** Puts the keyboard into the first field, or on the button that changes nothing. */
    final void begin() {
        Node wanted = first == null ? no : first;
        Platform.runLater(() -> {
            applyCss();                                             // until then a field is not in the window yet
            layout();
            inSight(wanted);
            wanted.requestFocus();
        });
    }

    /**
     * Scrolls so that something is seen, and all of it where there is room. What stands above and below it in a card that is
     * not high would hide that anything happened.
     *
     * @param part what is to be seen, in a {@link ScrollPane}
     */
    static void inSight(Node part) {
        ScrollPane scroll = around(part);
        if (scroll == null || part.getScene() == null) {
            return;
        }
        part.getScene().getRoot().applyCss();                       // what was just shown has no place yet
        part.getScene().getRoot().layout();
        Node all = scroll.getContent();
        Bounds place = all.sceneToLocal(part.localToScene(part.getBoundsInLocal()));
        double room = scroll.getViewportBounds().getHeight();
        double more = all.getBoundsInLocal().getHeight() - room;
        if (more <= 0) {
            return;
        }
        double top = scroll.getVvalue() * more;
        double wanted = Math.max(top, place.getMaxY() + MARGIN - room);
        wanted = Math.min(wanted, place.getMinY() - MARGIN);        // what is higher than the room is seen from its beginning
        scroll.setVvalue(Math.clamp(wanted / more, 0, 1));
    }

    private static ScrollPane around(Node part) {
        Node up = part;
        while (up != null && !(up instanceof ScrollPane)) {
            up = up.getParent();
        }
        return (ScrollPane) up;
    }

    /**
     * Whether all of something is seen.
     *
     * @param part what is to be seen, in a {@link ScrollPane}
     */
    static boolean isInSight(Node part) {
        ScrollPane scroll = around(part);
        if (scroll == null) {
            return true;
        }
        Bounds place = scroll.getContent().sceneToLocal(part.localToScene(part.getBoundsInLocal()));
        double room = scroll.getViewportBounds().getHeight();
        double top = scroll.getVvalue() * Math.max(0, scroll.getContent().getBoundsInLocal().getHeight() - room);
        return place.getMinY() >= top - 1 && place.getMaxY() <= top + room + 1;
    }

    /** Says which field the keyboard is in at first. */
    final void first(Node field) {
        first = field;
    }

    /** Adds something. */
    final void add(Node... nodes) {
        body.getChildren().addAll(nodes);
    }

    private void save() {
        right = true;
        problem(check());
        if (right) {
            problem(done());
            if (right) {
                closed.run();
            }
        }
    }

    private void problem(String why) {
        problem.setText(why);
        shown(problem, !why.isEmpty());
        right &= why.isEmpty();
    }

    /** Looks whether all is as it must be; {@link Field#wrong} says what is not. A mistake of the whole is given back. */
    String check() {
        return "";
    }

    /** Does what the form is for, and gives back why it could not be done; empty when it was. */
    abstract String done();

    /** A field with its name above it and what is wrong with it below. */
    final class Field extends VBox {

        private final Label mistake = words("", "overview-problem");
        private final Node control;

        Field(String name, Node... controls) {
            super(3);
            control = controls[0];
            Label label = words(name, "overview-field");
            label.setLabelFor(controls[0]);
            getChildren().add(label);
            getChildren().addAll(controls);
            getChildren().add(mistake);
            shown(mistake, false);
            for (Node control : controls) {                         // what is corrected is not called wrong any longer
                TextInputControl typed = control instanceof DatePicker day ? day.getEditor() : control instanceof TextInputControl text ? text : null;
                if (typed != null) {
                    typed.textProperty().addListener((all, before, now) -> shown(mistake, false));
                }
            }
        }

        /** Says what is wrong with it, or nothing when it is right. The first one that is wrong gets the keyboard. */
        void wrong(String why) {
            says(why);
            if (right && !why.isEmpty()) {
                inSight(this);
                control.requestFocus();
            }
            right &= why.isEmpty();
        }

        /** Says what is wrong with it while somebody is still typing. */
        void says(String why) {
            mistake.setText(why);
            shown(mistake, !why.isEmpty());
        }
    }

    /** A line to type in. */
    static TextField line(String text, String prompt, String id) {
        TextField field = new TextField(text);
        field.setPromptText(prompt);
        field.setId(id);
        field.getStyleClass().add("note-text-field");
        return field;
    }

    static Button button(String verb, String id) {
        Button button = new Button(verb);
        button.setId(id);
        button.getStyleClass().add("discard-all-button");
        button.setMinWidth(Region.USE_PREF_SIZE);
        return button;
    }

    static Label words(String words, String... classes) {
        Label label = KouriersPage.text(words, classes);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    static void shown(Node node, boolean is) {
        node.setVisible(is);
        node.setManaged(is);
    }
}
