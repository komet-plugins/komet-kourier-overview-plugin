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
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.kourier.curator.view.CuratorException;
import network.ike.kourier.curator.view.Desk;
import network.ike.kourier.curator.view.KourierPane;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntConsumer;

/**
 * One kourier, opened: its message, or its process as a drawing with the step it is at. It takes the place of the list,
 * and a person goes through the list with it. Nothing can be decided here.
 *
 * <p>A message is asked for when it is opened and kept no longer than it is shown. Every method is called on the JavaFX
 * thread.
 */
final class OpenedPane extends BorderPane {

    /** How a button looks that leads beyond the end of the list. It can still have the keyboard, and does nothing. */
    private static final PseudoClass END = PseudoClass.getPseudoClass("end");

    /**
     * Where the open kourier is in the list.
     *
     * @param at     its row, from 0; -1 when the list does not have it
     * @param of     how many rows the list has
     * @param before whether the list has one before it
     * @param after  whether the list has one after it
     */
    record Row(int at, int of, boolean before, boolean after) {
    }

    private final Examiner examiner;
    private final Runnable partChanged;
    private final ExecutorService asking =
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("kourier-overview-open-", 0).factory());
    private final Button back = Form.button("‹ List", "overviewBack");
    private final Button previous = Form.button("Previous", "overviewPrevious");
    private final Button next = Form.button("Next", "overviewNext");
    private final Label place = KouriersPage.text("", "overview-detail");
    private final Label left = Form.words("The list does not show this kourier any more. It stays open.", "overview-detail");
    private final Map<KourierPane.Part, ToggleButton> parts = new EnumMap<>(KourierPane.Part.class);
    private final Label words = Form.words("");
    private final Button again = Form.button("Try again", "overviewOpenAgain");
    private final VBox instead = new VBox(10, words, again);
    private final Label remark = Form.words("", "overview-detail");
    private final KourierPane message;
    private final KourierPane process;
    private KourierPane.Part part = KourierPane.Part.MESSAGE;
    /** The kourier that is open, or null. */
    private Tracked kourier;
    /** Whether its way is being read. */
    private boolean coming;
    /** What is said in the place of its message; empty once the message is there. */
    private String noMessage = "";
    /** Whether its message was asked for and not given. */
    private boolean failed;
    /** Whether it is asked for once more after that, so that the button for it stays and keeps the keyboard. */
    private boolean trying;
    /** Why the person may not see its message; empty when they may. */
    private Optional<String> refusal = Optional.empty();
    /** Its message as its station gave it, or null. */
    private Examiner.Opened given;
    /** What of that is shown, or null. */
    private Desk.Waiting told;
    private Future<?> asked;
    /** What the message's pane asks for, which is the pictures of that message. */
    private final List<Future<?>> pictures = new ArrayList<>();
    /** How often something was asked for, or was no longer wanted, so that only the last answer is shown. */
    private int request;
    /** The kourier whose process was drawn last, and that process. */
    private String drawn = "";
    private String drawing = "";
    private boolean closed;

    /**
     * Makes the pane, with no kourier in it.
     *
     * @param examiner    gives what a kourier carries
     * @param partChanged is run when a person goes from the message to the process, or back
     * @param goesBack    is run when a person goes back to the list
     * @param goes        goes one kourier on in the list for 1, and one back for -1
     */
    OpenedPane(Examiner examiner, Runnable partChanged, Runnable goesBack, IntConsumer goes) {
        this.examiner = examiner;
        this.partChanged = partChanged;
        setId("overviewOpened");
        getStyleClass().add("overview-opened");
        setMinSize(0, 0);
        KourierPane.Host host = new Host();
        message = new KourierPane(examiner.client(), ZoneId.systemDefault(), task -> {
            if (!closed) {
                pictures.add(asking.submit(task));
            }
        }, host);
        // What this one asks for is at hand. A task of it that never ran would keep it from asking again.
        process = new KourierPane(examiner.client(), ZoneId.systemDefault(), task -> {
            if (!closed) {
                asking.execute(task);
            }
        }, host);
        process.part(KourierPane.Part.PROCESS);

        back.setTooltip(new Tooltip("Goes back to the list, as Escape does."));
        back.setAccessibleText("Back to the list");
        back.setOnAction(event -> goesBack.run());
        previous.setOnAction(event -> goes.accept(-1));
        next.setOnAction(event -> goes.accept(1));
        place.setId("overviewOpenedPlace");
        place.setMinWidth(0);                                       // in a narrow card it gives way first
        HBox both = new HBox();
        both.getStyleClass().add("nav-switch");
        both.setMaxHeight(Region.USE_PREF_SIZE);
        for (KourierPane.Part each : KourierPane.Part.values()) {
            ToggleButton button = new ToggleButton(each == KourierPane.Part.MESSAGE ? "Message" : "Process");
            button.setId("overviewOpened" + each.name());
            button.getStyleClass().add("nav-toggle");
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.setSelected(each == part);
            button.setOnAction(event -> part(each));
            parts.put(each, button);
            both.getChildren().add(button);
        }
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox bar = new HBox(6, back, previous, next, place, space, both);
        bar.getStyleClass().add("overview-opened-bar");
        left.setId("overviewOpenedLeft");
        left.getStyleClass().add("overview-opened-remark");
        Form.shown(left, false);
        setTop(new VBox(bar, left));

        words.setId("overviewOpenedWords");
        again.setOnAction(event -> {
            if (failed) {
                ask(true);
            }
        });
        instead.getStyleClass().add("overview-opened-words");
        remark.setId("overviewOpenedRemark");
        remark.getStyleClass().add("overview-opened-remark");
        Form.shown(remark, false);
        setBottom(remark);
        // Before a control of the message takes it: in a text, Escape does nothing else.
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                goesBack.run();
                event.consume();
            }
        });
        show();
    }

    /** What the panes of a message and a process say. Neither offers a decision, so none is made. */
    private final class Host implements KourierPane.Host {

        @Override
        public void says(String said) {
            remark(said);
        }

        @Override
        public void deciding() {
        }

        @Override
        public void decided(String done) {
        }

        @Override
        public void notDecided(String why) {
        }
    }

    /** Puts the keyboard on the button that goes back, when a person has just opened a kourier. */
    void begin() {
        Platform.runLater(back::requestFocus);
    }

    /**
     * Shows a kourier, or what is new about the one that is shown. Its message stays as the person has it.
     *
     * @param now      the kourier
     * @param isComing whether its way is being read
     * @param row      where it is in the list
     */
    void show(Tracked now, boolean isComing, Row row) {
        boolean same = kourier != null && kourier.listing().kourier().equals(now.listing().kourier());
        // While its way is read again the kourier stays as it was. What was shown of it may be told as long as it did not
        // become one of two reviews since.
        Tracked known = same && isComing && kourier.passage().isPresent() && (kourier.quiet() || !now.quiet()) ? kourier : now;
        boolean changed = same && !known.equals(kourier);
        kourier = known;
        coming = isComing;
        examiner.open(known);
        place(row);
        // Whether the person may see it is asked each time, and can change while it is open. What could not be read is asked
        // for again when the card knows something new.
        if (!same || !refusal.equals(examiner.refusal(known)) || failed && changed) {
            ask(same);
        } else if (given != null) {
            Desk.Waiting may = Examiner.told(known, given.message());
            if (may.commits() < told.commits() || may.round() < told.round()) {
                tell();                                             // it became one of two reviews, and the numbers told an answer
            }
        }
        drawProcess();
        show();
    }

    /** Says where the kourier is in the list, and lets the buttons say what is open, because one of them has the keyboard. */
    private void place(Row row) {
        place.setText(row.at() < 0 ? "" : (row.at() + 1) + " of " + row.of());
        Form.shown(left, row.at() < 0 && kourier != null);
        String open = kourier == null ? "" : ". Open now: " + (kourier.listing().subject().isBlank() ? "no subject"
                : kourier.listing().subject()) + (row.at() < 0 ? "" : ", " + place.getText());
        end(previous, "Previous", row.before(), open);
        end(next, "Next", row.after(), open);
    }

    private static void end(Button button, String name, boolean leads, String open) {
        button.pseudoClassStateChanged(END, !leads);
        button.setAccessibleText(name + (leads ? "" : ", there is none") + open);
    }

    /**
     * Shows nothing of the kourier that was open: no station that was read holds it, or it may not be told of any more.
     *
     * @param row where the list would go on from
     */
    void gone(Row row) {
        stop();
        forget();
        noMessage = "This kourier is not among those the card tells of now, so it is not shown.";
        place(row);
        show();
    }

    /** Lets go of the kourier and its message. */
    void empty() {
        stop();
        forget();
        show();
    }

    private void forget() {
        kourier = null;
        examiner.shut();
        coming = false;
        noMessage = "";
        failed = false;
        trying = false;
        refusal = Optional.empty();
        given = null;
        told = null;
        drawn = "";
        drawing = "";
        message.clear();
        process.clear();
        remark("");
    }

    /** Stops what was asked for the kourier. The commands only read, so nothing is left half done. */
    private void stop() {
        request++;
        if (asked != null) {
            asked.cancel(true);
            asked = null;
        }
        pictures.forEach(one -> one.cancel(true));
        pictures.clear();
    }

    /**
     * Asks for the message of the kourier that is open.
     *
     * @param once whether it was asked for before
     */
    private void ask(boolean once) {
        stop();
        trying = once && (failed || trying);
        failed = false;
        given = null;
        told = null;
        remark("");
        message.clear();
        refusal = examiner.refusal(kourier);
        noMessage = refusal.orElse("Reading the message…");
        if (refusal.isPresent()) {
            trying = false;
        } else {
            Tracked wanted = kourier;
            int mine = request;
            asked = asking.submit(() -> {
                try {
                    Examiner.Opened answer = examiner.message(wanted);
                    onFx(mine, () -> {
                        given = answer;
                        tell();
                    });
                } catch (CuratorException e) {
                    onFx(mine, () -> failed(e.getMessage()));
                } catch (RuntimeException e) {
                    // The reason may have words of the message in it, so it is not told.
                    onFx(mine, () -> failed("The message could not be read."));
                }
            });
        }
        show();
    }

    /** Shows the message, with the numbers that may be told of the kourier as the card knows it now. */
    private void tell() {
        told = Examiner.told(kourier, given.message());
        noMessage = "";
        trying = false;
        message.read(given.station(), told);
    }

    private void failed(String why) {
        noMessage = why;
        failed = true;
    }

    /** Does something on the JavaFX thread, unless the person has gone on by then. */
    private void onFx(int mine, Runnable work) {
        try {
            Platform.runLater(() -> {
                if (!closed && mine == request) {
                    work.run();
                    show();
                }
            });
        } catch (IllegalStateException e) {
            // The toolkit is gone: Komet is closing.
        }
    }

    private void remark(String said) {
        remark.setText(said);
        Form.shown(remark, !said.isEmpty());
    }

    /** Whether the process of the kourier that is open can be drawn. */
    boolean drawsProcess() {
        return kourier != null && kourier.passage().filter(way -> !way.process().text().isEmpty()).isPresent();
    }

    /** Draws the process from what the card knows. It needs no station, so it is there before the message. */
    private void drawProcess() {
        if (!drawsProcess()) {
            return;
        }
        String id = kourier.listing().kourier();
        String now = Examiner.process(kourier);
        if (id.equals(drawn)) {
            if (!now.equals(drawing)) {                             // the person may be reading further down
                drawing = now;
                process.readProcess();
            }
        } else {
            drawn = id;
            drawing = now;
            process.read(kourier.telling().getFirst().station(),
                    new Desk.Waiting(id, "", "", Instant.EPOCH, "", false, Optional.empty(), 0, 0, List.of()));
        }
    }

    /** What is shown of a kourier. */
    KourierPane.Part part() {
        return part;
    }

    private void part(KourierPane.Part wanted) {
        part = wanted;
        show();
        partChanged.run();
    }

    private void show() {
        parts.forEach((each, button) -> button.setSelected(each == part));
        String said = noMessage;
        boolean retry = failed || trying;
        Node now = message;
        if (part == KourierPane.Part.PROCESS && kourier != null) {
            now = process;
            retry = false;
            said = drawsProcess() ? "" : coming ? "Its way through the process is being read."
                    : kourier.passage().isEmpty() ? "Its way through the process was not read."
                    : "Its station does not give the process, so it cannot be drawn.";
        }
        // JavaFX gives the keyboard of what is taken away to the first control of the window, which can be another card's.
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        boolean had = within(getCenter(), owner);
        if (!said.isEmpty()) {
            words.setText(said);
            Form.shown(again, retry);
            now = instead;
        }
        if (getCenter() != now) {
            setCenter(now);
        }
        if (had && (!within(now, owner) || owner == again && !again.isVisible())) {
            back.requestFocus();
        }
    }

    private static boolean within(Node all, Node part) {
        Node each = part;
        while (each != null && each != all) {
            each = each.getParent();
        }
        return each != null;
    }

    /** Ends what is asked. */
    void close() {
        closed = true;
        asking.shutdownNow();
    }
}
