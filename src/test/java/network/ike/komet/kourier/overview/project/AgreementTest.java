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
package network.ike.komet.kourier.overview.project;

import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static network.ike.komet.kourier.overview.project.Fleet.ago;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** How often two reviews came to the same decision, and which dual reviews that leaves out. */
class AgreementTest {

    private static DualReview review(String id, double linked, String... kouriers) {
        return new DualReview(id, id, List.of(kouriers[0]), List.of(kouriers[1]), kouriers.length > 2 ? List.of(kouriers[2]) : List.of(),
                ago(linked), Optional.empty());
    }

    private static Agreement of(Fleet fleet, People people, DualReview... reviews) {
        return Agreement.of(Board.of(fleet.overview(), new Book(List.of(), List.of(reviews), people), Seen.NOTHING, ZoneOffset.UTC).reviews());
    }

    private static Fleet fleet() {
        Fleet fleet = new Fleet("desk", "lab", "clinic");
        fleet.asked("a1", "lab", 9).decided(5, "Archive mail");     // the same, and as recommended
        fleet.asked("a2", "clinic", 9).decided(4, "Archive mail");
        fleet.asked("b1", "lab", 9).decided(5, "Mark as junk");     // the same, and not as recommended
        fleet.asked("b2", "clinic", 9).decided(4, "Mark as junk");
        fleet.asked("c1", "lab", 9).decided(5, "Archive mail");     // different, and adjudicated
        fleet.asked("c2", "clinic", 9).decided(4, "Mark as junk");
        fleet.asked("c3", "desk", 3).decided(2, "Mark as junk");
        fleet.asked("d1", "lab", 9).decided(5, "Archive mail");     // cannot be compared
        fleet.asked("d2", "clinic", 9).decided(4, "Defer mail");
        fleet.asked("e1", "lab", 9).decided(5, "Archive mail");     // still out
        fleet.asked("e2", "clinic", 9);
        return fleet;
    }

    @Test
    void whatIsCountedAndWhatNot() {
        Agreement told = of(fleet(), People.NONE, review("a", 10, "a1", "a2"), review("b", 10, "b1", "b2"), review("c", 10, "c1", "c2", "c3"),
                review("d", 10, "d1", "d2"), review("e", 10, "e1", "e2"));
        assertEquals(new Agreement(2, 1, 1, 1, 0, 1), told);
        assertEquals("Compared: 3. The same: 2, 1 of them as the services had recommended. Different: 1, all of them adjudicated."
                + " Not counted: 1 that cannot be compared.", told.says());
    }

    /** Of two that were put together after a review was in nobody knows whether the second person had seen the first answer. */
    @Test
    void whatMayNotBeIndependentIsNotCounted() {
        assertEquals(new Agreement(0, 0, 0, 0, 1, 0), of(fleet(), People.NONE, review("a", 4.5, "a1", "a2")));
        People one = new People(Map.of("lab", "Anna", "clinic", "anna"), Optional.empty());
        Agreement told = of(fleet(), one, review("a", 10, "a1", "a2"));
        assertEquals("No two reviews were compared yet. Not counted: 1 whose two answers may not be independent.", told.says());
    }

    /** The form says of that box: "Then nothing is waited for any more, and nothing is counted." */
    @Test
    void whatEndedOutsideKourierIsNotCounted() {
        DualReview ended = new DualReview("a", "a", List.of("a1"), List.of("a2"), List.of(), ago(10), Optional.of(ago(1)));
        DualReview dependent = new DualReview("b", "b", List.of("b1"), List.of("b2"), List.of(), ago(4.5), Optional.of(ago(1)));
        assertEquals(new Agreement(0, 0, 0, 0, 0, 0), of(fleet(), People.NONE, ended, dependent));
    }

    @Test
    void whileAReviewIsOutNothingIsCounted() {
        assertEquals("No two reviews were compared yet.", of(fleet(), People.NONE, review("e", 10, "e1", "e2")).says());
    }
}
