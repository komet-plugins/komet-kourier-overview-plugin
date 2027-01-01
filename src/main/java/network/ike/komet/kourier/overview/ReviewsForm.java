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

import javafx.scene.TraversalDirection;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.DualReview;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Adds dual reviews, one for each item a person names. The two kouriers of an item are found by its name in their
 * subjects. They are taken only when there is no doubt: a kourier in the wrong place would tell that two persons agree
 * who were asked about different things.
 */
final class ReviewsForm extends Form {

    private final Projects projects;
    private final TextArea names = new TextArea();
    private final Field field;
    private final Chooser activity;
    private final VBox preview = new VBox(3);

    /**
     * Makes the form.
     *
     * @param projects the projects
     * @param needs    the activity that waits for them, when one is known
     */
    ReviewsForm(Projects projects, Optional<Book.Place> needs) {
        super("New dual reviews", "Add them", "Cancel", false);
        this.projects = projects;
        names.setId("overviewReviewNames");
        names.setPrefRowCount(6);
        names.setPromptText("One item a line");
        names.getStyleClass().add("note-text-field");
        field = new Field("Items to be reviewed, one a line", names);
        activity = new Chooser(projects.book(), needs, "No activity");
        preview.setId("overviewReviewPreview");
        add(words("Send each item to two persons in two messages, and name the item in both subjects. The messages are found by that name.",
                "overview-detail"), field, new Field("Activity that waits for them", activity), preview);
        names.textProperty().subscribe(this::preview);
        names.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.TAB && !event.isControlDown()) {     // as in every other field; no name has a tab in it
                names.requestFocusTraversal(event.isShiftDown() ? TraversalDirection.PREVIOUS : TraversalDirection.NEXT);
                event.consume();
            }
        });
        first(names);
    }

    private List<String> items() {
        return List.copyOf(new LinkedHashSet<>(names.getText().lines().map(String::strip).filter(line -> !line.isEmpty()).toList()));
    }

    /**
     * The kouriers that have a name in their subject.
     *
     * @param name the name, which must stand there as a whole: "Item 1" is not in "Item 12"
     * @param all  the kouriers
     * @param used those that are in a project already
     * @return their UUIDs, the one that arrived first at the beginning
     */
    static List<String> found(String name, List<Tracked> all, Set<String> used) {
        Pattern whole = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(name) + "(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE
                | Pattern.UNICODE_CASE);
        return all.stream().filter(one -> !used.contains(one.listing().kourier()) && whole.matcher(one.listing().subject()).find())
                .sorted(Comparator.comparing(one -> Projects.arrived(one).orElse(one.listing().lastChange())))
                .map(one -> one.listing().kourier()).toList();
    }

    /**
     * The messages that have an item's name.
     *
     * @param item the item
     * @param free those that are in no project and were taken for no item above, the one that arrived first at the beginning
     * @param all  how many have the name
     */
    private record Named(String item, List<String> free, int all) {

        /** Whether there is no doubt which are its two reviews. Where one is in use already, the rest can be anything. */
        boolean sure() {
            return !free.isEmpty() && free.size() <= 2 && free.size() == all;
        }
    }

    private List<Named> named() {
        List<Named> named = new ArrayList<>();
        Set<String> used = new HashSet<>(projects.book().kouriers());
        for (String item : items()) {
            Named one = new Named(item, found(item, projects.all(), used), found(item, projects.all(), Set.of()).size());
            named.add(one);
            if (one.sure()) {
                used.addAll(one.free());
            }
        }
        return named;
    }

    private void preview() {
        preview.getChildren().clear();
        for (Named one : named()) {
            List<String> found = one.free();
            int inUse = one.all() - found.size();
            String at = found.stream().flatMap(id -> projects.kourier(id).stream()).map(Projects::persons).filter(who -> !who.isEmpty())
                    .reduce((first, second) -> first + " and " + second).map(who -> ", given to " + who).orElse("");
            String says = switch (found.size()) {
                case 0 -> one.all() == 0 ? "no message has this name. You can choose its kouriers afterwards."
                        : "all messages that have this name are in use already, in a dual review, an activity or a line above.";
                case 1 -> "one message" + at + ". There is none for the second review yet.";
                case 2 -> "two messages" + at + ".";
                default -> found.size() + " messages have this name, so none is taken. You can choose its kouriers afterwards.";
            };
            if (!found.isEmpty() && inUse > 0) {
                says = one.all() + " messages have this name, and " + inUse + (inUse == 1 ? " is" : " are") + " in use already, in a dual review, an"
                        + " activity or a line above. So none is taken. You can choose its kouriers afterwards.";
            }
            boolean again = projects.book().reviews().stream().anyMatch(other -> other.item().equalsIgnoreCase(one.item()));
            preview.getChildren().add(words(one.item() + ": " + says + (again ? " There is a dual review of this name already." : ""), "overview-detail"));
        }
    }

    @Override
    String check() {
        field.wrong(items().isEmpty() ? "Write at least one item." : "");
        return "";
    }

    @Override
    String done() {
        List<DualReview> made = new ArrayList<>();
        for (Named one : named()) {
            List<String> found = one.free();
            boolean sure = one.sure();
            made.add(new DualReview(UUID.randomUUID().toString(), one.item(), sure ? List.of(found.getFirst()) : List.of(),
                    sure && found.size() == 2 ? List.of(found.getLast()) : List.of(), List.of(), projects.now(), Optional.empty()));
        }
        Optional<Book.Place> needs = activity.place();
        return projects.change(book -> "", "", book -> {
            needs.ifPresent(place -> Projects.refuse(book.closed(place.project().id(), place.activity().id())));
            made.forEach(one -> one.kouriers().forEach(kourier -> Projects.refuse(book.taken(kourier, one.id()))));
            Book now = book;
            for (DualReview one : made) {
                now = now.with(one);
                if (needs.isPresent()) {
                    now = now.neededBy(one.id(), needs.get().project().id(), needs.get().activity().id());
                }
            }
            return now;
        });
    }
}
