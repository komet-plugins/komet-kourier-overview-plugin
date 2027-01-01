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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * What the card found out about the kouriers and the dual reviews of the {@link Book} when it last could. A
 * station may be away later, or give a kourier's way no more, and what was done stays done. It has times,
 * names of stations and whether two answers were the same, and never an answer.
 *
 * @param kouriers what was seen of each kourier, by its UUID
 * @param reviews  what was seen of each dual review, by its identifier
 */
public record Seen(Map<String, OfKourier> kouriers, Map<String, OfReview> reviews) {

    /** Nothing was seen yet. */
    public static final Seen NOTHING = new Seen(Map.of(), Map.of());

    /**
     * What was seen of a kourier.
     *
     * @param decidedAt  when it was decided; empty while it was not
     * @param finishedAt when the decision was carried out; empty while it was not
     * @param askedAt    the stations where it waited for a person when they were last read
     * @param askedSince since when it waited there
     * @param readAt     when those stations were read
     * @param answeredAt the station where a person answered last; empty while none did
     * @param answers    every station where a person gave an answer so far
     * @param asked      every station where a person was asked so far
     * @param over       whether its person had answered, with a result or without
     */
    public record OfKourier(Optional<Instant> decidedAt, Optional<Instant> finishedAt, Set<String> askedAt,
                            Optional<Instant> askedSince, Optional<Instant> readAt, Optional<String> answeredAt, Set<String> answers, Set<String> asked,
                            boolean over) {

        /** Nothing was seen of it yet. */
        public static final OfKourier NOTHING =
                new OfKourier(Optional.empty(), Optional.empty(), Set.of(), Optional.empty(), Optional.empty(), Optional.empty(), Set.of(),
                        Set.of(), false);

        /** Copies the stations. */
        public OfKourier {
            Objects.requireNonNull(decidedAt, "decidedAt");
            Objects.requireNonNull(finishedAt, "finishedAt");
            askedAt = Set.copyOf(askedAt);
            Objects.requireNonNull(askedSince, "askedSince");
            Objects.requireNonNull(readAt, "readAt");
            Objects.requireNonNull(answeredAt, "answeredAt");
            answers = Set.copyOf(answers);
            asked = Set.copyOf(asked);
        }
    }

    /**
     * What was seen of a dual review.
     *
     * @param first         the kourier of the first review it was seen of
     * @param second        the kourier of the second review it was seen of
     * @param bothInAt      when the second of the two came in
     * @param finding       what the comparison of the two found
     */
    public record OfReview(String first, String second, Instant bothInAt, Finding finding) {
    }

    /** Copies the maps. */
    public Seen {
        kouriers = Map.copyOf(kouriers);
        reviews = Map.copyOf(reviews);
    }

    /**
     * What was seen of one kourier.
     *
     * @param kourier its UUID
     * @return what was seen, nothing when it was not seen yet
     */
    public OfKourier kourier(String kourier) {
        return kouriers.getOrDefault(kourier, OfKourier.NOTHING);
    }
}
