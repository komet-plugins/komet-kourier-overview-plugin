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

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Two kouriers that ask two persons about one item, and one that asks a third person where the two differ. No
 * kourier says that it belongs to another, so a person says it here.
 *
 * <p>Each part is a list, because a review that came to nothing can be asked for again. The last one of a list
 * counts.
 *
 * @param id           its identifier
 * @param item         what is reviewed, as a person typed it
 * @param first        the kouriers of the first review
 * @param second       the kouriers of the second review
 * @param adjudication the kouriers that ask a third person to decide where the two differ
 * @param linkedAt     when the two present reviews were put together
 * @param endedAt      when a person said that it ended outside Kourier; empty when none did
 */
public record DualReview(String id, String item, List<String> first, List<String> second, List<String> adjudication,
                         Instant linkedAt, Optional<Instant> endedAt) {

    /** Copies the lists and refuses a dual review with a part missing. */
    public DualReview {
        Objects.requireNonNull(id, "id");
        if (item.isBlank()) {
            throw new IllegalArgumentException("A dual review has no name for its item.");
        }
        first = List.copyOf(first);
        second = List.copyOf(second);
        adjudication = List.copyOf(adjudication);
        Objects.requireNonNull(linkedAt, "linkedAt");
        Objects.requireNonNull(endedAt, "endedAt");
    }

    /**
     * Every kourier it names, also those that were replaced.
     *
     * @return their UUIDs
     */
    public List<String> kouriers() {
        return Stream.of(first, second, adjudication).flatMap(List::stream).distinct().toList();
    }

    /**
     * The kourier of a part that counts.
     *
     * @param part the first review, the second one, or the adjudication
     * @return its UUID, or empty when nobody was asked
     */
    public static Optional<String> last(List<String> part) {
        return part.isEmpty() ? Optional.empty() : Optional.of(part.getLast());
    }
}
