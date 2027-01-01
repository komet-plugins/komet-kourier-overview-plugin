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

import network.ike.komet.kourier.overview.project.BookStore;
import network.ike.komet.kourier.overview.project.DualReview;
import network.ike.komet.kourier.overview.project.Fleet;
import network.ike.komet.kourier.overview.project.ReviewNow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What two cards on one home folder do to what each other saw. */
class ProjectsTest {

    @TempDir
    Path home;

    private static DualReview review(String id, String first, String second) {
        return new DualReview(id, "Item " + id, List.of(first), List.of(second), List.of(), Fleet.ago(30), Optional.empty());
    }

    private Projects card() {
        Projects card = new Projects(() -> home, () -> Fleet.ago(0));
        card.load();
        return card;
    }

    private static Optional<ReviewNow.State> state(Projects card, String review) {
        return card.board().get().review(review).map(ReviewNow::state);
    }

    /** A reading can begin before another card adds a dual review, and end after that card has read its answers. */
    @Test
    void aCardWithAnOlderBookKeepsWhatAnotherOneSaw() throws Exception {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "clinic", 5).decided(4, "Archive mail");
        fleet.asked("a2", "desk", 5).decided(4, "Archive mail");
        fleet.asked("b1", "lab", 5).decided(3, "Archive mail");
        fleet.asked("b2", "clinic", 5).decided(3, "Archive mail");
        new BookStore(home).change(book -> book.with(review("a", "a1", "a2")));
        Projects slow = card();
        Projects other = card();
        assertEquals("", other.change(book -> book.review("b"), Optional.empty(), book -> book.with(review("b", "b1", "b2"))));
        other.take(fleet.overview());
        assertEquals(Optional.of(ReviewNow.State.SAME), state(other, "b"));
        other.keep();
        // Now the slow one ends its reading, in which no other station answered.
        slow.take(fleet.away("lab").away("clinic").overview());
        slow.keep();
        assertEquals(Set.of("a", "b"), new BookStore(home).seen().reviews().keySet());
        assertEquals(Optional.of(ReviewNow.State.SAME), state(slow, "b"), "and it shows what is there now");
        Projects later = card();
        later.take(fleet.overview());
        assertEquals(Optional.of(ReviewNow.State.SAME), state(later, "b"), "the result stays known while its stations are away");
    }
}
