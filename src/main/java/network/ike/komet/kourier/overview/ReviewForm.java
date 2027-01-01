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

import javafx.scene.control.CheckBox;
import javafx.scene.control.TextField;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.DualReview;
import network.ike.komet.kourier.overview.project.ReviewNow;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** Changes one dual review: its item, the activity that waits for it, and the kouriers that ask its three persons. */
final class ReviewForm extends Form {

    private final Projects projects;
    private final DualReview before;
    /** The activity that waited for it when the form was opened. */
    private final String needed;
    private final TextField item;
    private final Field itemField;
    private final Chooser activity;
    private final Slot first;
    private final Slot second;
    private final Slot third;
    private final CheckBox outside = new CheckBox("It ended outside Kourier");

    /**
     * Makes the form.
     *
     * @param projects the projects
     * @param before   the dual review
     */
    ReviewForm(Projects projects, DualReview before) {
        super("Change the dual review", "Save", "Cancel", false);
        this.projects = projects;
        this.before = before;
        needed = projects.book().place(before.id()).map(place -> place.activity().id()).orElse("");
        item = line(before.item(), "", "overviewReviewItem");
        itemField = new Field("Item", item);
        activity = new Chooser(projects.book(), projects.book().place(before.id()), "No activity");
        first = new Slot("overviewFirst", projects, DualReview.last(before.first()), "No kourier is chosen for the first review",
                kourier -> refuse(kourier, () -> List.of(other("second", "second review", true), other("third", "adjudication", false))));
        second = new Slot("overviewSecond", projects, DualReview.last(before.second()), "No kourier is chosen for the second review",
                kourier -> refuse(kourier, () -> List.of(other("first", "first review", true), other("third", "adjudication", false))));
        third = new Slot("overviewThird", projects, DualReview.last(before.adjudication()), "No kourier is chosen for the adjudication",
                kourier -> refuse(kourier, () -> List.of(other("first", "first review", false), other("second", "second review", false))));
        if (projects.board().get().review(before.id()).filter(ReviewNow::quiet).isPresent()) {
            List.of(first, second).forEach(slot -> slot.saysWhenEmptied("When you save this, the kourier that you took out is in no dual review"
                    + " any more. If it was answered, the answer is shown, although a review is still out."));
        }
        outside.setId("overviewOutside");
        outside.getStyleClass().add("overview-check");
        outside.setSelected(before.endedAt().isPresent());
        add(itemField, new Field("Activity that waits for it", activity), new Field("First review", first), new Field("Second review", second),
                new Field("Adjudication, by a third person, where the two differ", third), outside,
                words("Then nothing is waited for any more, and nothing is counted. What was answered is shown. When you take this back"
                        + " before both reviews are in, they no longer count as independent.", "overview-detail"));
        first(item);
    }

    /** Another place of the form, with what is said to somebody who wants its kourier here too. */
    private record Other(Optional<String> kourier, String why) {
    }

    private Other other(String which, String name, boolean two) {
        Slot slot = switch (which) {
            case "first" -> first;
            case "second" -> second;
            default -> third;
        };
        return new Other(slot.kourier(), "This is the same kourier as the " + name + "." + (two ? " Two reviews need two messages."
                : " A third person needs a message of their own."));
    }

    private String refuse(Tracked wanted, Supplier<List<Other>> others) {
        String kourier = wanted.listing().kourier();
        for (Other other : others.get()) {
            if (other.kourier().filter(kourier::equals).isPresent()) {
                return other.why();
            }
        }
        return projects.book().taken(kourier, before.id());
    }

    @Override
    String check() {
        itemField.wrong(item.getText().isBlank() ? "The item needs a name." : "");
        return "";
    }

    /** The kouriers of one place. The last one counts; those before it were replaced. */
    private static List<String> now(List<String> before, Optional<String> wanted) {
        if (wanted.isEmpty()) {
            return List.of();
        }
        List<String> now = new ArrayList<>(before);
        now.remove(wanted.get());
        now.add(wanted.get());
        return now;
    }

    @Override
    String done() {
        // While it had ended outside Kourier an answer was shown, unless both were in before that.
        boolean shown = !outside.isSelected() && before.endedAt().filter(ended -> projects.board().get().review(before.id())
                .flatMap(ReviewNow::bothInAt).filter(in -> !in.isAfter(ended)).isEmpty()).isPresent();
        boolean replaced = !first.kourier().equals(DualReview.last(before.first())) || !second.kourier().equals(DualReview.last(before.second()));
        Instant at = projects.now();
        DualReview now = new DualReview(before.id(), item.getText().strip(), now(before.first(), first.kourier()), now(before.second(), second.kourier()),
                now(before.adjudication(), third.kourier()), replaced || shown ? at : before.linkedAt(),
                outside.isSelected() ? Optional.of(before.endedAt().orElse(at)) : Optional.empty());
        String project = activity.place().map(place -> place.project().id()).orElse("");
        String wanted = activity.place().map(place -> place.activity().id()).orElse("");
        return projects.change(book -> book.review(before.id()), Optional.of(before), (Book book) -> {
            now.kouriers().stream().filter(kourier -> !before.kouriers().contains(kourier))
                    .forEach(kourier -> Projects.refuse(book.taken(kourier, before.id())));
            if (wanted.equals(needed)) {
                return book.with(now);                              // another card may have moved it since
            }
            if (!wanted.isEmpty()) {
                Projects.refuse(book.closed(project, wanted));
            }
            return book.with(now).neededBy(before.id(), project, wanted);
        });
    }
}
