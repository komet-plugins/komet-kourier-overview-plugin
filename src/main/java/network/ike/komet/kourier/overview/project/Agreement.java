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

import java.util.ArrayList;
import java.util.List;

/**
 * How often two reviews of one item came to the same decision. Only dual reviews count whose two answers are, as far
 * as is known, independent, and none that a person said ended outside Kourier.
 *
 * @param same        how many are the same
 * @param asServices  in how many of those both persons decided on what the services had recommended
 * @param different   how many are different
 * @param adjudicated how many of those a third person has decided
 * @param dependent   how many were compared and do not count, because something speaks against their independence
 * @param notCompared how many are over and cannot be compared
 */
public record Agreement(int same, int asServices, int different, int adjudicated, int dependent, int notCompared) {

    /**
     * Counts.
     *
     * @param reviews the dual reviews
     * @return the numbers
     */
    public static Agreement of(List<ReviewNow> reviews) {
        List<ReviewNow> compared = reviews.stream().filter(one -> one.state() != ReviewNow.State.OUTSIDE && !one.points().isEmpty()).toList();
        List<ReviewNow> counted = compared.stream().filter(ReviewNow::independent).toList();
        List<ReviewNow> same = counted.stream().filter(one -> one.points().getFirst().finding() != Finding.DIFFERENT).toList();
        List<ReviewNow> different = counted.stream().filter(one -> one.points().getFirst().finding() == Finding.DIFFERENT).toList();
        return new Agreement(same.size(), (int) same.stream().filter(ReviewNow::sameAsServices).count(), different.size(),
                (int) different.stream().filter(one -> one.state() == ReviewNow.State.ADJUDICATED).count(),
                compared.size() - counted.size(),
                (int) reviews.stream().filter(one -> one.state() == ReviewNow.State.NOT_COMPARED).count());
    }

    /**
     * The numbers in sentences. No share is given: two of three says less than it seems to.
     *
     * @return the sentences
     */
    public String says() {
        List<String> out = new ArrayList<>();
        if (dependent > 0) {
            out.add(dependent + " whose two answers may not be independent");
        }
        if (notCompared > 0) {
            out.add(notCompared + " that cannot be compared");
        }
        String left = out.isEmpty() ? "" : " Not counted: " + String.join(", ", out) + ".";
        if (same + different == 0) {
            return "No two reviews were compared yet." + left;
        }
        return "Compared: " + (same + different) + ". The same: " + same + (asServices == 0 ? "" : asServices == same
                ? ", each time as the services had recommended" : ", " + asServices + " of them as the services had recommended")
                + ". Different: " + different + (different == 0 ? "" : ", " + (adjudicated == 0 ? "none" : adjudicated == different ? "all"
                : adjudicated + "") + " of them adjudicated") + "." + left;
    }
}
