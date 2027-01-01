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

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Lengths;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.project.Agreement;
import network.ike.komet.kourier.overview.project.Board;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.DualReview;
import network.ike.komet.kourier.overview.project.KourierNow;
import network.ike.komet.kourier.overview.project.ReviewNow;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The dual reviews: two persons review each item, neither knowing the other's answer, and a third person decides where
 * the two differ. While a review is out, no page tells what the other person answered.
 */
final class ReviewsPage extends BorderPane {

    private static final String OPEN = "Not over yet";
    private static final String EVERY = "All";

    private final Projects projects;
    private final Goes goes;
    private final ObservableList<ReviewNow> rows = FXCollections.observableArrayList();
    private final TableView<ReviewNow> table = new TableView<>(rows);
    private final Map<String, ToggleButton> counts = new LinkedHashMap<>();
    private final Map<String, Predicate<ReviewNow>> kinds = new LinkedHashMap<>();
    private final Label agreement = Form.words("");
    private final Label only = new Label();
    private final HBox narrowed;
    private final VBox detail = new VBox();
    private final ScrollPane scroll = new ScrollPane(detail);
    private final Panel panel = new Panel(scroll);
    private Board board = Board.NOTHING;
    private String kind = OPEN;
    private Optional<String> activity = Optional.empty();
    private String chosen = "";
    private boolean filling;

    /**
     * Makes the page.
     *
     * @param projects the dual reviews
     * @param goes     opens other pages
     */
    ReviewsPage(Projects projects, Goes goes) {
        this.projects = projects;
        this.goes = goes;
        kinds.put(OPEN, review -> !review.state().over());
        kinds.put(EVERY, review -> true);
        for (ReviewNow.State state : ReviewNow.State.values()) {
            kinds.put(state.label(), review -> review.state() == state);
        }
        FlowPane states = new FlowPane(6, 6);
        states.setId("overviewReviewStates");
        kinds.keySet().forEach(name -> {
            ToggleButton button = new ToggleButton();
            button.setId("overviewState" + name.replace(" ", ""));
            button.getStyleClass().setAll("overview-count");
            button.setOnAction(event -> {
                kind = name;
                fill();
            });
            counts.put(name, button);
            states.getChildren().add(button);
        });
        Button add = Form.button("Add dual reviews…", "overviewAddReviews");
        add.setOnAction(event -> panel.open(new ReviewsForm(projects, activity.flatMap(id -> board.book().projects().stream()
                .flatMap(project -> project.activity(id).map(one -> new Book.Place(project, one)).stream()).findFirst())), add));
        Hyperlink all = new Hyperlink("Show all");
        all.setId("overviewReviewsAll");
        all.setOnAction(event -> narrow(Optional.empty()));
        only.getStyleClass().add("overview-only");
        narrowed = new HBox(6, only, all);
        narrowed.setAlignment(Pos.CENTER_LEFT);
        narrowed.getStyleClass().add("overview-narrowed");
        agreement.setId("overviewAgreement");
        Label about = Form.words("Two persons review each item, and neither knows the other's answer. Where the two differ, a third person"
                + " decides (adjudication).", "overview-detail");
        VBox compared = new VBox(agreement);
        VBox head = new VBox(8, about, states, compared);
        heightProperty().subscribe(high -> {                        // in a low card the rows need the room more
            Form.shown(about, high.doubleValue() >= 330);
            Form.shown(compared, high.doubleValue() >= 330);
        });
        head.getStyleClass().add("overview-reviews-head");

        table.setId("overviewReviews");
        table.getStyleClass().add("overview-list");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<ReviewNow, ReviewNow> first = column("First review", 128, Comparator.comparing(one -> Told.review(one.first(), one, board).first()),
                one -> lines(listed(one.first(), one)));
        TableColumn<ReviewNow, ReviewNow> second = column("Second review", 128, Comparator.comparing(one -> Told.review(one.second(), one, board).first()),
                one -> lines(listed(one.second(), one)));
        table.getColumns().setAll(List.of(column("Item", 170, Comparator.comparing(one -> one.review().item().toLowerCase(java.util.Locale.ROOT)),
                        this::item), first, second,
                column("State", 138, Comparator.comparing(ReviewNow::state), one -> lines(new Told.Lines(one.state().label(), Told.outcome(one)))),
                column("Waits for", 150, Comparator.comparing(this::length), this::waits)));
        table.widthProperty().subscribe(width -> {
            boolean whole = width.doubleValue() >= 600;
            first.setVisible(whole);
            second.setVisible(whole);
        });
        table.getSelectionModel().selectedItemProperty().subscribe(review -> {
            if (review != null && !filling) {
                chosen = review.review().id();
                scroll.setVvalue(0);
                detail();
            }
        });
        FlowPane foot = new FlowPane(8, 8, add);
        foot.getStyleClass().add("overview-form-foot");
        BorderPane left = new BorderPane(table);
        left.setTop(new VBox(head, narrowed));
        left.setBottom(foot);
        left.setMinWidth(430);

        detail.setId("overviewReview");
        detail.getStyleClass().add("overview-way-content");
        scroll.getStyleClass().add("overview-way");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFocusTraversable(true);
        SplitPane split = new SplitPane(left, panel);
        split.setDividerPositions(0.66);
        setCenter(split);
        fill();
    }

    /** Shows the dual reviews one activity waits for, or all. */
    void narrow(Optional<String> wanted) {
        activity = wanted;
        kind = wanted.isPresent() ? EVERY : kind;
        fill();
    }

    void show(Board now) {
        board = now;
        fill();
    }

    private void fill() {
        Optional<Book.Place> place = activity.flatMap(id -> board.book().projects().stream()
                .flatMap(project -> project.activity(id).map(one -> new Book.Place(project, one)).stream()).findFirst());
        if (activity.isPresent() && place.isEmpty()) {
            activity = Optional.empty();                            // it was removed
        }
        only.setText(place.map(one -> "Only: " + one.activity().name() + " (" + one.project().name() + ")").orElse(""));
        Form.shown(narrowed, place.isPresent());
        List<ReviewNow> some = board.reviews().stream().filter(one -> place.isEmpty() || place.get().activity().reviews()
                .contains(one.review().id())).toList();
        counts.forEach((name, button) -> {
            long count = some.stream().filter(kinds.get(name)).count();
            button.setText(name + "  " + count);
            button.setSelected(name.equals(kind));
            Form.shown(button, count > 0 || name.equals(kind) || name.equals(OPEN) || name.equals(EVERY));
        });
        agreement.setText(some.isEmpty() ? "" : Agreement.of(some).says());
        Form.shown(agreement, !some.isEmpty());

        List<ReviewNow> shown = some.stream().filter(kinds.get(kind)).sorted(Comparator.comparing(this::length).reversed()).toList();
        filling = true;
        rows.setAll(table.getComparator() == null ? shown : shown.stream().sorted(table.getComparator()).toList());
        table.setPlaceholder(new Label(board.reviews().isEmpty() ? "No dual reviews on this Mac." : "None is there now."));
        table.getSelectionModel().clearSelection();
        for (int row = 0; row < rows.size(); row++) {
            if (rows.get(row).review().id().equals(chosen)) {
                table.getSelectionModel().select(row);
            }
        }
        filling = false;
        detail();
    }

    private Duration length(ReviewNow review) {
        return Told.longest(Told.waits(review, board)).orElse(Duration.ofSeconds(-1));
    }

    private static TableColumn<ReviewNow, ReviewNow> column(String name, double width, Comparator<ReviewNow> order, Function<ReviewNow, Node> cell) {
        TableColumn<ReviewNow, ReviewNow> column = new TableColumn<>(name);
        column.setPrefWidth(width);
        column.setMinWidth(Math.min(width, 100));
        column.setComparator(order);
        column.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        column.setCellFactory(made -> new TableCell<>() {
            @Override
            protected void updateItem(ReviewNow review, boolean empty) {
                super.updateItem(review, empty);
                setGraphic(empty || review == null ? null : cell.apply(review));
            }
        });
        return column;
    }

    /** One of the two reviews as the table tells it. Until when it is not told is beside the table, where there is room for it. */
    private Told.Lines listed(Optional<KourierNow> part, ReviewNow review) {
        return part.filter(review::conceals).isPresent() ? new Told.Lines(Told.CONCEALED, "") : Told.review(part, review, board);
    }

    private static Node lines(Told.Lines told) {
        VBox lines = new VBox(1, KouriersPage.whole(KouriersPage.text(told.first())));
        if (!told.second().isEmpty()) {
            lines.getChildren().add(KouriersPage.whole(KouriersPage.text(told.second(), "overview-detail")));
        }
        return lines;
    }

    private String place(ReviewNow review) {
        return board.book().place(review.review().id()).map(one -> one.activity().name() + " (" + one.project().name() + ")").orElse("");
    }

    private Node item(ReviewNow review) {
        Label name = KouriersPage.whole(KouriersPage.text(review.review().item(), "overview-subject"));
        String place = board.book().place(review.review().id()).map(one -> one.activity().name()).orElse("");
        VBox lines = new VBox(1, name);
        if (!place.isEmpty()) {
            lines.getChildren().add(KouriersPage.whole(KouriersPage.text(place, "overview-detail")));
        }
        if (!review.cautions().isEmpty()) {
            Label look = new Label("Look at this");
            look.getStyleClass().addAll("overview-mark", "overview-mark-near");
            lines.getChildren().add(look);
        }
        return lines;
    }

    private Node waits(ReviewNow review) {
        List<Told.Waits> waits = Told.waits(review, board);
        if (waits.isEmpty()) {
            return null;
        }
        return lines(new Told.Lines(waits.stream().map(Told.Waits::whom).distinct().collect(Collectors.joining(", ")),
                Told.longest(waits).map(length -> (waits.size() == 1 ? "" : "longest ") + Lengths.of(length)).orElse("")));
    }

    // ---- One dual review ----

    private void detail() {
        Optional<ReviewNow> review = board.review(chosen).filter(one -> rows.stream().anyMatch(row -> row.review().id().equals(chosen)));
        Fresh.fill(detail, review.map(this::told).orElseGet(() -> List.of(Form.words(board.reviews().isEmpty()
                ? "Add dual reviews to see here where each of them is, and whom it waits for." : "Choose a dual review to see where it is.",
                "overview-detail"))));
    }

    private List<Node> told(ReviewNow now) {
        DualReview review = now.review();
        List<Node> all = new ArrayList<>();
        all.add(Form.words(review.item(), "overview-way-title"));
        String place = place(now);
        all.add(Form.words(place.isEmpty() ? "No activity waits for it." : place, "overview-detail"));
        for (String caution : now.cautions()) {
            VBox box = new VBox(Form.words(caution));
            box.getStyleClass().addAll("overview-hindrance", "overview-caution");
            all.add(box);
        }

        GridPane picture = new GridPane(10, 0);
        picture.setId("overviewReviewPicture");
        ColumnConstraints half = new ColumnConstraints();
        half.setPercentWidth(50);
        half.setHalignment(HPos.CENTER);
        picture.getColumnConstraints().addAll(half, half);
        picture.addRow(0, part("First review", Told.review(now.first(), now, board), now.first().filter(one -> !now.conceals(one)), "First"),
                part("Second review", Told.review(now.second(), now, board), now.second().filter(one -> !now.conceals(one)), "Second"));
        picture.addRow(1, line(), line());
        boolean compared = !now.points().isEmpty();
        picture.add(part("Comparison", new Told.Lines(compared ? now.points().getFirst().finding().label() : now.quiet()
                ? "When both are in" : now.state() == ReviewNow.State.IN_REVIEW ? "When both can be read" : "Cannot be made", now.state() == ReviewNow.State.SAME ? Told.outcome(now) : ""), Optional.empty(), ""), 0, 2, 2, 1);
        if (now.state() == ReviewNow.State.TO_ADJUDICATE || now.state() == ReviewNow.State.ADJUDICATED || now.adjudication().isPresent()) {
            Region line = line();
            picture.add(line, 0, 3, 2, 1);
            GridPane.setHalignment(line, HPos.CENTER);
            picture.add(part("Adjudication", Told.adjudication(now, board), now.adjudication(), "Third"), 0, 4, 2, 1);
        }
        all.add(picture);
        if (now.state() == ReviewNow.State.ADJUDICATED && !Told.outcome(now).isEmpty()) {
            all.add(Form.words("What stands: " + Told.outcome(now) + ".", "overview-strong"));
        } else if (now.state() == ReviewNow.State.SAME) {
            all.add(Form.words("The same answer twice does not show that it is right: two persons can make one mistake.", "overview-detail"));
        } else if (now.state() == ReviewNow.State.OUTSIDE) {
            all.add(Form.words("Somebody said " + Say.time(review.endedAt().orElseThrow(), board.overview().at()) + " that it ended outside"
                    + " Kourier.", "overview-detail"));
        }
        if (now.concealed().size() == 2) {
            // Who was asked is not in these words: while a station is away that is known only when its person answers.
            boolean allRead = board.unread().isEmpty();
            all.add(Form.words("Which of the two is yours is not told here, because that could tell you that the other one is in."
                    + (allRead ? "" : " " + (board.overview().stations().stream().anyMatch(StationReading::awaited) ? "Not all stations have answered yet"
                            : String.join(", ", board.unread()) + (board.unread().size() == 1 ? " was" : " were") + " not read")
                            + ", so it is not known who was asked for each of them.")
                    + " Neither is told of until you have answered one" + (allRead ? "" : ", or until that is known")
                    + ". What is asked of you is in " + DecisionWindow.HERE.place() + DecisionWindow.HERE.exception() + ".", "overview-detail"));
        }
        if (now.quiet()) {
            all.add(Form.words("What was answered is hidden in this card on this Mac until both reviews are in. On another Mac, and in "
                    + DecisionWindow.HERE.place() + ", it can be read before that.", "overview-detail"));
        }
        if (now.first().isPresent() && now.second().isPresent()) {
            all.add(Form.words("A station does not tell who sits at it, so two stations do not prove two persons.", "overview-detail"));
        }
        Button change = Form.button("Change…", "overviewChangeReview");
        change.setUserData(review);                                 // two kouriers can be told in the same words
        change.setOnAction(event -> panel.open(new ReviewForm(projects, review), change));
        Button remove = Form.button("Remove…", "overviewRemoveReview");
        remove.setOnAction(event -> panel.open(new Question("Remove the dual review \"" + review.item() + "\"?", (place.isEmpty() ? ""
                : "The activity " + board.book().place(review.id()).map(one -> "\"" + one.activity().name() + "\"").orElse("")
                        + " will no longer wait for it. ") + Projects.stay(true), "Remove it",
                () -> projects.change(book -> book.review(review.id()), Optional.of(review), book -> book.withoutReview(review.id()))), remove));
        all.add(new FlowPane(8, 8, change, remove));
        return all;
    }

    private static Region line() {
        Region line = new Region();
        line.getStyleClass().add("overview-down");
        return line;
    }

    private Node part(String name, Told.Lines told, Optional<KourierNow> kourier, String id) {
        VBox box = new VBox(2, KouriersPage.text(name, "overview-detail"), Form.words(told.first(), "overview-strong"));
        if (!told.second().isEmpty()) {
            box.getChildren().add(Form.words(told.second()));
        }
        kourier.filter(one -> one.tracked().isPresent()).ifPresent(one -> {
            Hyperlink show = new Hyperlink("Show the kourier");
            show.setId("overviewReviewKourier" + id);
            show.getStyleClass().add("overview-small-link");
            show.setWrapText(true);
            show.setMinHeight(Region.USE_PREF_SIZE);
            show.setOnAction(event -> goes.kourier(one.kourier()));
            box.getChildren().add(show);
        });
        box.getStyleClass().add("overview-part-box");
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }
}
