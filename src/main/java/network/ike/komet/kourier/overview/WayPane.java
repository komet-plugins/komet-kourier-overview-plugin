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
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Choice;
import network.ike.komet.kourier.overview.model.Hindrance;
import network.ike.komet.kourier.overview.model.Lengths;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.Place;
import network.ike.komet.kourier.overview.model.Stage;
import network.ike.komet.kourier.overview.model.Tracked;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * One kourier's way: where it is in its process, what keeps it, who it waited for, what a person
 * chose, and everything that was done to it.
 */
final class WayPane extends ScrollPane {

    private final VBox head = new VBox(6);
    private final Button open = Form.button("Open", "overviewOpen");
    private final Button decide = new Button("Decide in " + DecisionWindow.HERE.title());
    private final Button need = new Button("Add to a project…");
    private final FlowPane buttons = new FlowPane(8, 8, open, decide, need);
    private final VBox rest = new VBox(6);
    private VBox filling = head;
    private String shown = "";
    private Tracked kourier;
    private Overview overview;
    /** Whether the steps are drawn beside this pane, so that they are not told here too. */
    private boolean stepsBeside;

    /**
     * Makes the pane, with no kourier in it.
     *
     * @param openKourier   opens the kourier, to see what it carries
     * @param openDecisions opens the window a person decides in
     * @param addToProject lets a person say which activity needs a kourier; it is given the button too that was pressed
     */
    WayPane(Runnable openKourier, Runnable openDecisions, BiConsumer<Tracked, Node> addToProject) {
        setId("overviewWay");
        getStyleClass().add("overview-way");
        // The buttons stay while what is around it is made anew, so that they keep the keyboard and a press.
        open.setTooltip(new Tooltip("Shows its message, and its process as a drawing."));
        open.setOnAction(event -> openKourier.run());
        decide.setId("overviewDecide");
        decide.getStyleClass().add("discard-all-button");
        decide.setTooltip(new Tooltip(DecisionWindow.HERE.hint()));
        decide.setOnAction(event -> openDecisions.run());
        need.setId("overviewAddToProject");
        need.getStyleClass().add("discard-all-button");
        need.setOnAction(event -> addToProject.accept(kourier, need));
        VBox content = new VBox(head, buttons, rest);
        content.getStyleClass().add("overview-way-content");
        setContent(content);
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        setFocusTraversable(true);                                  // a long way is scrolled with the keyboard too
        setMinWidth(240);
        clear();
    }

    /** Shows no kourier. */
    void clear() {
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        if (owner != null && buttons.getChildren().contains(owner)) {
            requestFocus();                                         // the button goes, and the keyboard would leave the card with it
        }
        empty("");
        kourier = null;
        canDecide(false);
        buttons.setVisible(false);
        buttons.setManaged(false);
        add(line("Choose a kourier to see its way through the process.", "overview-detail"));
    }

    /** Takes out what is shown. Another kourier's way is shown from its beginning. */
    private void empty(String kourier) {
        head.getChildren().clear();
        rest.getChildren().clear();
        filling = head;
        if (!kourier.equals(shown)) {
            shown = kourier;
            setVvalue(0);
        }
    }

    /**
     * Says what of the kourier is open beside this pane.
     *
     * @param opened whether it is open
     * @param steps  whether its process is drawn there
     */
    void beside(boolean opened, boolean steps) {
        Form.shown(open, !opened);
        if (stepsBeside != steps) {
            stepsBeside = steps;
            if (kourier != null) {
                show(kourier, overview);
            }
        }
    }

    private void canDecide(boolean can) {
        decide.setVisible(can);
        decide.setManaged(can);
    }

    void show(Tracked kourier, Overview overview) {
        this.overview = overview;
        Instant now = overview.at();
        empty(kourier.listing().kourier());
        add(line(kourier.listing().subject().isBlank() ? "(No subject)" : kourier.listing().subject(), "overview-way-title"));
        add(line(kourier.listing().sender(), "overview-detail"));
        for (Hindrance hindrance : kourier.hindrances()) {
            VBox box = new VBox(3, Marks.of(hindrance), line(hindrance.why()));
            box.getStyleClass().add("overview-hindrance");
            add(box);
        }
        this.kourier = kourier;
        buttons.setVisible(true);
        buttons.setManaged(true);
        canDecide(kourier.place() == Place.PERSON);
        filling = rest;
        if (kourier.hidden()) {
            add(line("This is one of two reviews of one item. What was answered is hidden here until both are in."));
        }
        if (kourier.place() == Place.NOT_FOLLOWED) {
            String word = kourier.passage().map(Passage::word).orElse("");
            add(line("Kourier does not follow a " + (word.isEmpty() ? "" : word + " ") + "message any further, and it"
                    + " cannot be marked done."));
        }
        if (kourier.passage().isEmpty()) {
            add(line(overview.coming(kourier) ? "Its way through the process is being read." : "Its way through the process was not read.",
                    "overview-detail"));
            return;
        }
        Passage passage = kourier.passage().get();
        if (!stepsBeside) {
            steps(passage, now);
        } else if (passage.steps().stream().anyMatch(step -> step.how().equals(Passage.RECORDING))) {
            add(line("The answer is being recorded."));             // the drawing has no word for it
        }
        if (!passage.note().isEmpty()) {
            add(line(passage.note(), "overview-detail"));
        }
        waited(kourier, now);
        choices(kourier, now);
        trail(passage, now);
    }

    private void steps(Passage passage, Instant now) {
        head("The process");
        GridPane grid = grid();
        int row = 0;
        for (Passage.Step step : passage.steps()) {
            Label mark = new Label(switch (step.state()) {
                case DONE -> "✓";
                case HERE -> "●";
                case AHEAD -> "○";
                case PASSED_BY -> "–";
                case OTHER -> "?";
            });
            mark.getStyleClass().addAll("overview-step", "overview-step-" + step.state().name().toLowerCase(java.util.Locale.ROOT));
            Label name = line(passage.process().name(step.id()));
            if (step.state() == Passage.State.HERE) {
                name.getStyleClass().add("overview-strong");
            } else if (step.state() != Passage.State.DONE) {
                name.getStyleClass().add("overview-detail");
            }
            String said = switch (step.state()) {
                case HERE, AHEAD -> step.how().equals(Passage.RECORDING) ? "being recorded"
                        : step.state() == Passage.State.HERE ? "now" : "";
                case PASSED_BY -> "passed by";
                default -> step.at().map(at -> Say.time(at, now)).orElse("");
            };
            grid.addRow(row++, mark, name, when(said));
        }
        add(grid);
    }

    /** How long the kourier waited for persons and for the services, as one bar with its two lengths. */
    private void waited(Tracked kourier, Instant now) {
        if (kourier.passage().map(Passage::trail).orElse(List.of()).isEmpty()) {
            return;                                                 // the waits that are over are not known
        }
        Duration persons = kourier.altogether(Stage.For.PERSON, now);
        Duration services = kourier.altogether(Stage.For.SERVICES, now);
        double all = persons.toMillis() + services.toMillis();
        if (all > 0) {
            head("Waited so far");
            bar(persons, services, all);
        }
        kourier.now().filter(wait -> wait.stage() == Stage.STOPPED).ifPresent(wait -> add(line("Stopped for "
                + Lengths.of(wait.length(now)) + ", which is nobody's delay.", "overview-detail")));
        kourier.untilFirstAnswer().ifPresent(wait -> add(line("Until the services first answered: "
                + Lengths.of(wait.length(now)) + ", counted from when the message was received.", "overview-detail")));
    }

    private void bar(Duration persons, Duration services, double all) {
        Region person = new Region();
        person.getStyleClass().add("overview-bar-person");
        Region service = new Region();
        service.getStyleClass().add("overview-bar-services");
        HBox bar = new HBox(2, person, service);
        bar.getStyleClass().add("overview-waited");
        bar.setMinWidth(0);
        for (Region part : new Region[] {person, service}) {
            double share = (part == person ? persons : services).toMillis() / all;
            part.setMinWidth(0);
            part.prefWidthProperty().bind(bar.widthProperty().subtract(2).multiply(share));
            part.setVisible(share > 0);
            part.setManaged(share > 0);
        }
        HBox names = new HBox(14);
        if (persons.isPositive()) {
            names.getChildren().add(named("overview-bar-person", "For persons " + Lengths.of(persons)));
        }
        if (services.isPositive()) {
            names.getChildren().add(named("overview-bar-services", "For the services " + Lengths.of(services)));
        }
        add(bar);
        add(names);
    }

    private static Label named(String colour, String words) {
        Region key = new Region();
        key.getStyleClass().addAll("overview-key", colour);
        Label label = line(words);
        label.setGraphic(key);
        return label;
    }

    private void choices(Tracked kourier, Instant now) {
        if (kourier.choices().isEmpty()) {
            return;
        }
        head("What the person chose");
        for (Choice choice : kourier.choices()) {
            StringBuilder said = new StringBuilder(Say.time(choice.at(), now)).append("  ").append(choice.answer().label());
            if (!choice.picked().isEmpty() && (choice.answer() == Choice.Answer.CHOSE || choice.answer() == Choice.Answer.ACCEPTED)) {
                said.append(": ").append(String.join(", ", choice.picked()));
            }
            said.append('.');
            if (choice.answer() == Choice.Answer.CHOSE && !choice.recommended().isEmpty()) {
                String others = String.join(", ", choice.recommended().stream()
                        .filter(one -> !choice.picked().contains(one)).toList());
                said.append(choice.against() ? " The services had recommended " + others + "."
                        : " The services had recommended it too." + (others.isEmpty() ? "" : " They also recommended " + others + "."));
            }
            if (choice.outsideProcess()) {
                said.append(" The process has no step for this choice.");
            }
            add(line(said.toString()));
        }
    }

    private void trail(Passage passage, Instant now) {
        if (passage.trail().isEmpty()) {
            add(line("The Kourier software of its station is older and does not tell what was done to it, one by one.",
                    "overview-detail"));
            return;
        }
        head("What was done to it");
        GridPane grid = grid();
        int row = 0;
        boolean about = false;
        for (Passage.Act act : passage.trail()) {
            grid.addRow(row++, when((act.timed() ? "" : "~ ") + Say.time(act.at(), now)), line(Say.act(act)));
            about |= !act.timed();
        }
        add(grid);
        if (about) {
            add(line("~ The station does not give the time of this. It was at that time or later.", "overview-detail"));
        }
    }

    private static GridPane grid() {
        GridPane grid = new GridPane(8, 4);
        grid.setAlignment(Pos.TOP_LEFT);
        return grid;
    }

    private void head(String words) {
        add(line(words, "overview-head"));
    }

    private void add(Node node) {
        filling.getChildren().add(node);
    }

    private static Label when(String words) {
        Label label = line(words, "overview-detail");
        label.setWrapText(false);
        label.setMinWidth(Region.USE_PREF_SIZE);
        GridPane.setValignment(label, javafx.geometry.VPos.TOP);
        return label;
    }

    private static Label line(String words, String... classes) {
        Label label = KouriersPage.text(words, classes);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }
}
