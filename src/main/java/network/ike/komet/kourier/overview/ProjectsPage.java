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
import javafx.beans.binding.Bindings;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Lengths;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.project.ActivityNow;
import network.ike.komet.kourier.overview.project.Board;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.Call;
import network.ike.komet.kourier.overview.project.PersonOrStep;
import network.ike.komet.kourier.overview.project.Project;
import network.ike.komet.kourier.overview.project.ProjectActivity;
import network.ike.komet.kourier.overview.project.ProjectNow;
import network.ike.komet.kourier.overview.project.ReviewNow;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The person's projects: what is to be done next so that they go on, how the activities of one wait for each other and
 * for kouriers, and whether a person or a step holds things up.
 */
final class ProjectsPage extends BorderPane {

    /** Stands in the list for all projects. */
    private static final String ALL = "";

    private final Projects projects;
    private final Goes goes;
    private final ListView<String> list = new ListView<>();
    private final Label none = Form.words("No projects on this Mac. Projects made on another Mac are not shown here.", "overview-detail");
    private final VBox content = new VBox();
    private final ScrollPane scroll = new ScrollPane(content);
    private final Panel panel = new Panel(scroll);
    private Board board = Board.NOTHING;
    private String chosen = ALL;
    private String activity = "";
    private String problem = "";
    private boolean filling;

    /**
     * Makes the page.
     *
     * @param projects the projects
     * @param goes     opens other pages
     */
    ProjectsPage(Projects projects, Goes goes) {
        this.projects = projects;
        this.goes = goes;
        list.setId("overviewProjects");
        list.getStyleClass().add("overview-choose");
        list.setCellFactory(made -> new Row());
        list.getItems().add(ALL);
        list.getSelectionModel().selectedItemProperty().subscribe(id -> {
            if (id != null && !filling) {
                choose(id, "");
            }
        });
        Button make = Form.button("New project…", "overviewNewProject");
        make.setOnAction(event -> panel.open(new ProjectForm(projects, Optional.empty(), id -> choose(id, "")), make));
        Button people = Form.button("Who answers where…", "overviewPeople");
        people.setOnAction(event -> panel.open(new PeopleForm(projects), people));
        make.setMaxWidth(Double.MAX_VALUE);
        people.setMaxWidth(Double.MAX_VALUE);
        VBox foot = new VBox(8, make, people, none);
        foot.getStyleClass().add("overview-form-foot");
        BorderPane left = new BorderPane(list);
        left.setBottom(foot);
        left.setMinWidth(206);                                      // its buttons are seen whole

        content.getStyleClass().add("overview-page");
        content.setId("overviewProject");
        scroll.setId("overviewProjectScroll");
        scroll.getStyleClass().add("overview-way");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFocusTraversable(true);
        SplitPane split = new SplitPane(left, panel);
        split.setDividerPositions(0.2);
        SplitPane.setResizableWithParent(left, false);
        setCenter(split);
        list.getSelectionModel().select(0);
    }

    /** Shows a project, or all of them, and one of its activities. */
    void choose(String project, String activity) {
        if (!project.equals(chosen)) {
            scroll.setVvalue(0);
        }
        chosen = project;
        this.activity = activity;
        problem = "";
        fill();
    }

    /** Shows an activity that was chosen elsewhere, and scrolls to what is told of it. */
    void open(String project, String activity) {
        choose(project, activity);
        Platform.runLater(() -> {
            Node told = content.lookup("#overviewActivity");
            if (told != null) {
                Form.inSight(told);
                // What is told of it can be higher than the room. Then its buttons are out of sight, and the keys scroll to them.
                Node change = told.lookup("#overviewChangeActivity");
                (Form.isInSight(change) ? change : scroll).requestFocus();
            }
        });
    }

    void show(Board now) {
        if (now.overview().at().isAfter(board.overview().at())) {
            problem = "";                                           // it was read anew since
        }
        board = now;
        fill();
    }

    private void fill() {
        List<String> ids = new ArrayList<>(List.of(ALL));
        board.projects().forEach(one -> ids.add(one.project().id()));
        if (!ids.contains(chosen)) {
            chosen = ALL;
        }
        filling = true;
        if (!list.getItems().equals(ids)) {
            list.getItems().setAll(ids);
        }
        list.getSelectionModel().select(chosen);
        list.refresh();
        filling = false;
        none.setText(board.projects().isEmpty() ? "No projects on this Mac. Projects made on another Mac are not shown here."
                : "Kept on this Mac only.");

        List<Node> all = new ArrayList<>();
        Optional<ProjectNow> project = board.project(chosen);
        if (!problem.isEmpty() && project.flatMap(one -> one.activity(activity)).isEmpty()) {
            all.add(Form.words(problem, "overview-problem"));       // another card took the activity away
        }
        if (project.isPresent()) {
            all.addAll(project(project.get()));
        } else if (board.projects().isEmpty()) {
            all.add(head("No projects yet"));
            all.add(Form.words("A project has activities. Each waits for kouriers, for dual reviews, or for somebody who does it by hand. With"
                    + " projects made here, this page tells what is to be done next and whom to ask, so that they go on."));
        }
        List<ProjectNow> some = project.map(List::of).orElse(board.projects());
        if (!some.isEmpty()) {
            java.util.function.Predicate<Book.Place> shown = place -> project.isEmpty() || place.project().id().equals(chosen);
            all.addAll(next(some, project.isEmpty(), quiet(shown, false)));
            all.addAll(personOrStep(place -> project.isEmpty() || place.project().id().equals(chosen), project.isEmpty()));
        }
        Fresh.fill(content, all);
    }

    // ---- The list of projects ----

    private final class Row extends ListCell<String> {

        Row() {
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(String id, boolean empty) {
            super.updateItem(id, empty);
            Optional<ProjectNow> project = empty || id == null ? Optional.empty() : board.project(id);
            if (empty || id == null || !id.equals(ALL) && project.isEmpty()) {
                setGraphic(null);
                return;
            }
            if (project.isEmpty()) {
                setGraphic(KouriersPage.text("All projects", "overview-subject"));
                return;
            }
            ProjectNow now = project.get();
            Label name = KouriersPage.text(now.project().name(), "overview-subject");
            name.setTooltip(new Tooltip(now.project().name()));
            VBox lines = new VBox(3, name, KouriersPage.text(done(now), "overview-detail"));
            if (!now.activities().isEmpty()) {
                lines.getChildren().add(bar((double) now.done() / now.activities().size(), 1, "overview-bar-done"));
            }
            now.nextDue().ifPresent(next -> lines.getChildren().add(next.late() ? late(Say.due(next))
                    : KouriersPage.text("Next " + Say.due(next), "overview-detail")));
            setGraphic(lines);
        }
    }

    private static String done(ProjectNow now) {
        return now.activities().isEmpty() ? "No activities yet" : now.done() + " of " + Say.count(now.activities().size(), "activity", "activities")
                + " done";
    }

    private static Label late(String words) {
        Label mark = new Label(words);
        mark.getStyleClass().addAll("overview-mark", "overview-mark-stuck");
        mark.setGraphic(Marks.warning());
        mark.setMinWidth(Region.USE_PREF_SIZE);
        return mark;
    }

    /**
     * A bar, with a pale one behind it that shows the whole.
     *
     * @param share how much of the whole it is
     * @param whole how much of the room the whole has
     */
    private static Node bar(double share, double whole, String colour) {
        Region bar = new Region();
        bar.getStyleClass().addAll("overview-share", colour);
        Region back = new Region();
        back.getStyleClass().addAll("overview-share", "overview-share-whole");
        javafx.scene.layout.StackPane both = new javafx.scene.layout.StackPane(back, bar);
        both.setAlignment(Pos.CENTER_LEFT);
        both.setMinWidth(0);
        both.setUserData(Math.round(share * 200));                  // a wait grows by the millisecond, and that is no news
        back.maxWidthProperty().bind(both.widthProperty().multiply(whole));
        bar.setMinWidth(0);
        bar.maxWidthProperty().bind(both.widthProperty().multiply(share));
        bar.setVisible(share > 0);
        return both;
    }

    // ---- One project ----

    private List<Node> project(ProjectNow now) {
        Project project = now.project();
        List<Node> all = new ArrayList<>();
        all.add(Form.words(project.name(), "overview-way-title"));
        all.add(Form.words(done(now) + "." + now.nextDue().map(next -> " " + next.activity().name() + " is " + Say.due(next) + ".").orElse("")));
        all.add(new FlowPane(8, 8, opens(project, "Add an activity…", "overviewAddActivity",
                        () -> new ActivityForm(projects, project, Optional.empty(), id -> choose(project.id(), id))),
                opens(project, "Rename…", "overviewRenameProject", () -> new ProjectForm(projects, Optional.of(project), id -> choose(id, activity))),
                opens(project, "Remove…", "overviewRemoveProject", () -> removeProject(project))));
        if (now.activities().isEmpty()) {
            return all;
        }
        List<Flow.Box> boxes = new ArrayList<>();
        now.activities().forEach(one -> boxes.add(new Flow.Box(one.activity().id(), box(one), one.activity().after())));
        ScrollPane wide = new ScrollPane(new Flow(boxes));
        wide.setId("overviewFlow-" + project.id());
        wide.getStyleClass().add("overview-flow-scroll");
        if (content.lookup("#" + wide.getId()) instanceof ScrollPane shown) {
            wide.setHvalue(shown.getHvalue());                      // the box that was pressed stays in sight
        }
        wide.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        wide.setFitToHeight(true);
        wide.setMinHeight(Region.USE_PREF_SIZE);
        all.add(wide);
        now.activity(activity).ifPresentOrElse(one -> all.add(activity(project, one)),
                () -> all.add(Form.words("Press an activity to see what it waits for.", "overview-detail")));
        return all;
    }

    /** A button that opens a form about a project as it is now. A press of one made for an older state would be refused. */
    private Button opens(Project project, String verb, String id, java.util.function.Supplier<Form> form) {
        Button button = Form.button(verb, id);
        button.setUserData(project);
        button.setOnAction(event -> panel.open(form.get(), button));
        return button;
    }

    private Question removeProject(Project project) {
        int reviews = project.activities().stream().mapToInt(one -> one.reviews().size()).sum();
        String what = (project.activities().isEmpty() ? "" : "Its " + Say.count(project.activities().size(), "activity", "activities")
                + (reviews == 0 ? "" : " and " + Say.count(reviews, "dual review")) + (project.activities().size() + reviews == 1 ? " goes" : " go")
                + " too. ") + Projects.stay(reviews > 0);
        return new Question("Remove the project \"" + project.name() + "\"?", what, "Remove it",
                () -> projects.change(book -> book.project(project.id()), Optional.of(project), book -> book.withoutProject(project.id())));
    }

    private Question removeActivity(Project project, ProjectActivity one) {
        long after = project.activities().stream().filter(other -> other.after().contains(one.id())).count();
        String what = (one.reviews().isEmpty() ? "" : one.reviews().size() == 1 ? "Its dual review goes too. " : "Its " + one.reviews().size()
                + " dual reviews go too. ") + (after == 0 ? "" : after == 1 ? "One activity comes after it and will no longer wait for it. "
                : after + " activities come after it and will no longer wait for it. ") + Projects.stay(!one.reviews().isEmpty());
        return new Question("Remove the activity \"" + one.name() + "\"?", what, "Remove it", () -> projects.change(
                book -> book.project(project.id()), Optional.of(project), book -> book.withoutActivity(project.id(), one.id())));
    }

    /** An activity in the picture. */
    private ToggleButton box(ActivityNow now) {
        Label name = Form.words(now.activity().name(), "overview-flow-name");
        Label state = KouriersPage.text(mark(now.state()) + "  " + state(now), "overview-detail");
        VBox lines = new VBox(2, name, state);
        if (now.state() == ActivityNow.State.BLOCKED) {
            state.setText(state(now));
            state.setGraphic(Marks.warning());
        }
        String due = Say.due(now);
        if (!due.isEmpty()) {
            lines.getChildren().add(now.late() ? late(due) : KouriersPage.text(due.substring(0, 1).toUpperCase(java.util.Locale.ROOT)
                    + due.substring(1), "overview-detail"));
        }
        ToggleButton box = new ToggleButton();
        box.setGraphic(lines);
        box.setId("overviewActivity-" + now.activity().id());
        box.getStyleClass().setAll("overview-activity", "overview-activity-" + now.state().name().toLowerCase(java.util.Locale.ROOT));
        box.setAccessibleText(now.activity().name() + ": " + state(now) + (due.isEmpty() ? "" : ", " + due));
        box.setSelected(now.activity().id().equals(activity));
        box.setUserData(box.isSelected());
        box.setOnAction(event -> choose(chosen, box.isSelected() ? now.activity().id() : ""));
        return box;
    }

    private static String mark(ActivityNow.State state) {
        return switch (state) {
            case DONE -> "✓";
            case GOING, BY_HAND, BLOCKED -> "●";
            case WAITS -> "○";
        };
    }

    private static String state(ActivityNow now) {
        return switch (now.state()) {
            case DONE -> "Done";
            case WAITS -> now.parts() == 0 ? "Not begun" : "Waits, " + now.partsOver() + " of " + now.parts() + " over";
            case BY_HAND -> "By hand" + (now.activity().doer().isEmpty() ? "" : ": " + now.activity().doer());
            case BLOCKED -> now.partsBlocked() + " blocked, " + now.partsOver() + " of " + now.parts() + " over";
            case GOING -> now.partsOver() + " of " + now.parts() + " over";
        };
    }

    /** All that is known of the chosen activity. */
    private Node activity(Project project, ActivityNow now) {
        ProjectActivity one = now.activity();
        VBox box = new VBox(6, Form.words(one.name(), "overview-strong"));
        box.setId("overviewActivity");
        box.getStyleClass().add("overview-hindrance");
        String after = one.after().stream().flatMap(id -> project.activity(id).stream()).map(ProjectActivity::name).collect(Collectors.joining(", "));
        box.getChildren().add(Form.words(now.state().label() + "." + (one.due().isEmpty() || now.state() == ActivityNow.State.DONE ? ""
                : " " + capital(Say.due(now)) + ".") + (after.isEmpty() ? "" : " Comes after: " + after + ".")));
        FlowPane buttons = new FlowPane(8, 8);
        if (one.byHand()) {
            box.getChildren().add(Form.words(one.doneAt().map(at -> "Done " + Say.time(at, board.overview().at()) + (one.doer().isEmpty() ? ""
                    : " by " + one.doer()) + ".").orElse(one.doer().isEmpty() ? "It waits for no kourier. Say here when it is done."
                    : one.doer() + " does it. Say here when it is done.")));
            Button done = Form.button(one.doneAt().isPresent() ? "Not done after all" : "It is done", "overviewDone");
            done.setUserData(project);
            done.setOnAction(event -> {
                boolean wanted = one.doneAt().isEmpty();
                String why = projects.change(book -> book.project(project.id()), Optional.of(project), book -> book.with(project.with(
                        one.done(one.doneAt().isPresent() ? Optional.empty() : Optional.of(projects.now())))),
                        "The page shows it as it is now. Press once more if that is still right.");
                // Another card may have said the same since. Then it is as it is wanted here.
                problem = projects.book().project(project.id()).flatMap(kept -> kept.activity(one.id()))
                        .filter(kept -> kept.doneAt().isPresent() == wanted).isPresent() ? "" : why;
                fill();
            });
            buttons.getChildren().add(done);
        }
        if (!now.reviews().isEmpty()) {
            Map<ReviewNow.State, Integer> counts = new EnumMap<>(ReviewNow.State.class);
            now.reviews().forEach(review -> counts.merge(review.state(), 1, Integer::sum));
            Hyperlink show = new Hyperlink(Say.count(now.reviews().size(), "dual review"));
            show.setId("overviewActivityReviews");
            show.setMinWidth(Region.USE_PREF_SIZE);
            show.setOnAction(event -> goes.reviews(Optional.of(one.id())));
            HBox line = new HBox(4, show, Form.words(counts.entrySet().stream().map(each -> each.getKey().label() + ": " + each.getValue())
                    .collect(Collectors.joining(".  ")) + "."));
            line.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(line);
        }
        if (!now.needs().isEmpty()) {
            GridPane needs = new GridPane(12, 4);
            int row = 0;
            for (ActivityNow.NeedNow need : now.needs()) {
                Hyperlink show = new Hyperlink(projects.subject(need.need().kourier()));
                show.setId("overviewNeed-" + need.need().kourier());
                show.setMaxWidth(320);
                show.setTooltip(new Tooltip(show.getText()));
                show.setOnAction(event -> goes.kourier(need.need().kourier()));
                show.setDisable(need.now().tracked().isEmpty());
                Label mark = KouriersPage.text(need.over() ? "✓" : need.blocked() ? "" : "●", "overview-step");
                if (need.blocked()) {
                    mark.setGraphic(Marks.warning());
                }
                Label told = Form.words(need.secret() ? "One of two reviews. " + KouriersPage.HIDDEN : Told.need(need.now(), board)
                        + (need.need().finished() && !need.over() ? ". It has to be carried out" : ""));
                GridPane.setHgrow(told, Priority.ALWAYS);
                needs.addRow(row++, mark, show, told);
            }
            box.getChildren().add(needs);
        }
        if (one.doneAt().isEmpty()) {                               // what somebody said is done waits for nothing more
            buttons.getChildren().add(opens(project, "Add dual reviews…", "overviewActivityAddReviews",
                    () -> new ReviewsForm(projects, Optional.of(new Book.Place(project, one)))));
        }
        buttons.getChildren().addAll(opens(project, "Change…", "overviewChangeActivity", () -> new ActivityForm(projects, project, Optional.of(one), id -> choose(project.id(), id))),
                opens(project, "Remove…", "overviewRemoveActivity", () -> removeActivity(project, one)));
        if (!problem.isEmpty()) {
            box.getChildren().add(Form.words(problem, "overview-problem"));
        }
        box.getChildren().add(buttons);
        return box;
    }

    private static String capital(String words) {
        return words.isEmpty() ? "" : words.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + words.substring(1);
    }

    // ---- What is to be done next ----

    /** How many dual reviews have a part that is not told of. It is the same number whether such a part is in or not. */
    private int quiet(java.util.function.Predicate<Book.Place> some, boolean loose) {
        return (int) board.reviews().stream().filter(one -> !one.concealed().isEmpty())
                .filter(one -> board.book().place(one.review().id()).map(some::test).orElse(loose)).count();
    }

    private List<Node> next(List<ProjectNow> some, boolean many, int quiet) {
        List<Node> all = new ArrayList<>(List.of(head("To do next")));
        Call.Next next = Call.next(board, some);
        if (!board.overview().known()) {
            all.add(Form.words(Say.empty(board.overview(), "")));
        } else if (next.calls().isEmpty()) {
            Optional<ActivityNow> due = some.stream().flatMap(one -> one.nextDue().stream())
                    .min(java.util.Comparator.comparingLong(one -> one.daysLeft().orElse(Long.MAX_VALUE)));
            all.add(Form.words((some.stream().allMatch(one -> one.activities().isEmpty()) ? "There is no activity yet."
                    : some.stream().allMatch(one -> one.done() == one.activities().size()) ? "Every activity is done."
                    : board.overview().stations().stream().anyMatch(StationReading::awaited) ? "Nobody has to be asked, as far as the stations tell that"
                            + " have answered."
                    : quiet > 0 ? "Nobody has to be asked now, as far as is told here." : "Nobody has to be asked now.")
                    + due.map(one -> " " + one.activity().name() + " is " + Say.due(one) + ".").orElse("")));
        } else {
            GridPane grid = new GridPane(0, 0);
            grid.setId("overviewCalls");
            int column = 0;
            for (String name : List.of("Who", "What for", "How many", "Longest", "Usual")) {
                Label head = KouriersPage.text(name, "overview-column");
                if (column < 2) {
                    head.getStyleClass().add("overview-column-words");
                } else {
                    head.setMinWidth(Region.USE_PREF_SIZE);
                    GridPane.setHalignment(head, HPos.CENTER);
                }
                grid.add(head, column++, 0);
            }
            int row = 1;
            for (Call call : next.calls()) {
                Label who = Form.words(call.who(), "overview-subject", "overview-row");
                Label what = Form.words(call.what(), "overview-row");
                if (call.kind() == Call.Kind.STUCK) {
                    who.setGraphic(Marks.warning());
                }
                who.setMinWidth(100);
                what.setMinWidth(120);                              // also beside a long name
                GridPane.setHgrow(what, Priority.ALWAYS);
                Node count = KouriersPage.text(Integer.toString(call.count()), "overview-figure");
                if (!call.kouriers().isEmpty()) {
                    Hyperlink show = new Hyperlink(Integer.toString(call.count()));
                    show.setId("overviewCall-" + (call.who() + call.what()).hashCode());
                    show.getStyleClass().add("overview-figure");
                    show.setUserData(call.kouriers());
                    show.setAccessibleText("Show the kouriers: " + call.who() + ", " + call.what() + ", " + call.count());
                    show.setOnAction(event -> goes.kouriers(Narrowing.to(call.kouriers(), call.what() + ", " + call.who())));
                    count = show;
                }
                Label longest = figure(call.longest().map(Lengths::of).orElse("–"));
                Label usual = figure(call.usual().isEmpty() ? "–" : call.usual());
                grid.addRow(row, who, what, count, longest, usual);
                for (Node one : List.of(who, what, count, longest, usual)) {
                    GridPane.setValignment(one, VPos.TOP);
                }
                GridPane.setHalignment(count, HPos.CENTER);
                grid.add(holds(call, many), 0, row + 1, 5, 1);
                row += 2;
            }
            all.add(grid);
        }
        if (next.onTheirWay() > 0) {
            all.add(Form.words((next.onTheirWay() == 1 ? "1 more waits" : next.onTheirWay() + " more wait")
                    + " for somebody, not yet long enough for this list.", "overview-detail"));
        }
        if (quiet > 0) {
            all.add(Form.words("Of " + Say.count(quiet, "item") + " you give one review, or may be asked to. Until both are in, this list leaves"
                    + " out what could tell you that the other one is in. All that is asked of you is in " + DecisionWindow.HERE.place()
                    + DecisionWindow.HERE.exception() + ".", "overview-detail"));
        }
        if (!next.calls().isEmpty() || next.onTheirWay() > 0) {
            all.add(Form.words("Usual is the median of the waits that are over, with their number in parentheses. Somebody who is waited for is in"
                    + " this list when they are waited for longer than a day and twice as long as usual, or longer than 3 days where fewer than 3"
                    + " waits are over, or when an activity is due within 3 days. What waits for another activity is left out.", "overview-detail"));
        }
        return all;
    }

    /** The activities a line of the list holds up. */
    private Node holds(Call call, boolean many) {
        FlowPane line = new FlowPane(4, 2, KouriersPage.text("Holds up", "overview-detail"));
        line.getStyleClass().add("overview-holds");
        line.setMinWidth(0);                                        // a long name is cut, and moves no column out of the page
        // It is measured before it has a width.
        line.prefWrapLengthProperty().bind(Bindings.createDoubleBinding(() -> scroll.getWidth() > 0 ? scroll.getWidth() - 60 : 520,
                scroll.widthProperty()));
        int shown = Math.min(3, call.holds().size());
        for (Call.Held held : call.holds().subList(0, shown)) {
            line.getChildren().add(link(call, held, many, line));
        }
        if (call.holds().size() > shown) {
            line.getChildren().add(KouriersPage.text("and " + (call.holds().size() - shown) + " more", "overview-detail"));
        }
        // The nearest due day can be that of an activity that comes after these. Then it is said whose day it is.
        call.dueOf().filter(one -> !call.holds().contains(one)).ifPresent(one -> line.getChildren().addAll(
                KouriersPage.text("·  and after that", "overview-detail"), link(call, one, many, line)));
        call.due().ifPresent(day -> {
            long left = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.ofInstant(board.overview().at(),
                    java.time.ZoneId.systemDefault()), day);
            line.getChildren().add(left < 0 ? late(Say.count((int) -left, "day") + " late") : KouriersPage.text(left == 0 ? "·  due today"
                    : left == 1 ? "·  due tomorrow" : "·  due in " + left + " days", "overview-detail"));
        });
        return line;
    }

    private Hyperlink link(Call call, Call.Held held, boolean many, FlowPane line) {
        String name = many ? held.name() : board.project(held.project()).flatMap(one -> one.activity(held.activity()))
                .map(one -> one.activity().name()).orElse(held.name());
        Hyperlink link = new Hyperlink(name);
        link.setId("overviewHeld-" + (call.who() + call.what() + held.activity()).hashCode());
        link.getStyleClass().add("overview-small-link");
        link.maxWidthProperty().bind(line.prefWrapLengthProperty());
        link.setTooltip(new Tooltip(name));
        link.setOnAction(event -> goes.activity(held.project(), held.activity()));
        return link;
    }

    // ---- Person or step ----

    private List<Node> personOrStep(java.util.function.Predicate<Book.Place> some, boolean loose) {
        PersonOrStep told = PersonOrStep.of(board, some, loose);
        List<Node> all = new ArrayList<>(List.of(head("Is it a person or a step?")));
        int quiet = quiet(some, loose);
        if (quiet == 0 || !told.steps().isEmpty() || !told.left().isEmpty()) {
            told.says().forEach(sentence -> all.add(Form.words(sentence)));
        }
        if (quiet > 0) {
            all.add(Form.words("Left out here: " + Say.count(quiet, "item") + " of which you give one review, or may be asked to, until both"
                    + " reviews are in.", "overview-detail"));
        }
        if (told.steps().isEmpty()) {
            return all;
        }
        double most = told.steps().stream().flatMap(step -> step.parts().stream()).mapToDouble(part -> part.stood().toMillis()).max().orElse(1);
        GridPane grid = new GridPane(12, 4);
        grid.setId("overviewSteps");
        int row = 0;
        for (PersonOrStep.Step step : told.steps()) {
            if (step.name() == PersonOrStep.Name.SERVICES) {        // nobody's in particular, so one row tells it all
                grid.addRow(row++, KouriersPage.text(step.name().label(), "overview-group"), new Region(),
                        bar(step.stood().toMillis() / most, 1, "overview-bar-services"),
                        KouriersPage.text(Lengths.of(step.stood()), "overview-group"), KouriersPage.text(items(step.items()), "overview-group"));
                continue;
            }
            grid.addRow(row++, KouriersPage.text(step.name().label(), "overview-group"), new Region(), new Region(),
                    KouriersPage.text(Lengths.of(step.stood()), "overview-group"), KouriersPage.text(items(step.items()), "overview-group"));
            for (PersonOrStep.Part part : step.parts()) {
                Node bar = bar(part.stood().toMillis() / most, 1, part.person() ? "overview-bar-person" : "overview-bar-nobody");
                GridPane.setHgrow(bar, Priority.ALWAYS);
                Label who = Form.words(part.person() ? part.label() : capital(part.label()), "overview-part");
                who.setMinWidth(150);
                grid.addRow(row++, new Region(), who, bar, small(Lengths.of(part.stood())), small(items(part.items())));
            }
        }
        all.add(grid);
        all.add(Form.words("Each day of an item is counted once, at the step where the item was that day. While both of its reviews are out, no one"
                + " person holds it up. The card does not know which items are harder.", "overview-detail"));
        return all;
    }

    private static String items(int count) {
        return Say.count(count, "item");
    }

    private static Label small(String words) {
        Label label = KouriersPage.text(words);
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    private static Label head(String words) {
        return KouriersPage.text(words, "overview-head");
    }

    private static Label figure(String words) {
        Label label = KouriersPage.text(words, "overview-figure");
        label.setMinWidth(Region.USE_PREF_SIZE);
        GridPane.setHalignment(label, HPos.CENTER);
        return label;
    }
}
