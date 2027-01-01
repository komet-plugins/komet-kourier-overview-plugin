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
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A part of a project that is done when the kouriers and the dual reviews it needs are. One that needs none
 * is done by hand.
 *
 * @param id       its identifier
 * @param name     its name, as a person typed it
 * @param due      the day it has to be done by; empty when it has none
 * @param after    the activities that have to be done before it
 * @param kouriers the kouriers it needs
 * @param reviews  the identifiers of the dual reviews it needs
 * @param doer     who does it by hand, as a person typed it; empty when nobody was named
 * @param doneAt   when a person said that it was done by hand; empty for one that needs kouriers
 */
public record ProjectActivity(String id, String name, Optional<LocalDate> due, Set<String> after, List<Need> kouriers,
                              List<String> reviews, String doer, Optional<Instant> doneAt) {

    /**
     * A kourier an activity needs.
     *
     * @param kourier  its UUID
     * @param finished whether the decision has to be carried out too
     */
    public record Need(String kourier, boolean finished) {

        /** Refuses a need of nothing. */
        public Need {
            Objects.requireNonNull(kourier, "kourier");
        }
    }

    /** Copies the lists and refuses an activity with a part missing. */
    public ProjectActivity {
        Objects.requireNonNull(id, "id");
        if (name.isBlank()) {
            throw new IllegalArgumentException("An activity has no name.");
        }
        Objects.requireNonNull(due, "due");
        after = java.util.Collections.unmodifiableSet(new LinkedHashSet<>(after));
        kouriers = List.copyOf(kouriers);
        reviews = List.copyOf(reviews);
        Objects.requireNonNull(doer, "doer");
        doneAt = kouriers.isEmpty() && reviews.isEmpty() ? Objects.requireNonNull(doneAt, "doneAt") : Optional.empty();
    }

    /**
     * Whether it is done by hand, because it needs no kourier and no dual review.
     *
     * @return true when a person says that it is done
     */
    public boolean byHand() {
        return kouriers.isEmpty() && reviews.isEmpty();
    }

    /**
     * The same activity with other dual reviews.
     *
     * @param now the identifiers of those
     * @return the activity
     */
    public ProjectActivity withReviews(List<String> now) {
        return new ProjectActivity(id, name, due, after, kouriers, now, doer, doneAt);
    }

    /**
     * The same activity after other ones.
     *
     * @param now the identifiers of those
     * @return the activity
     */
    public ProjectActivity withAfter(Set<String> now) {
        return new ProjectActivity(id, name, due, now, kouriers, reviews, doer, doneAt);
    }

    /**
     * The same activity, done by hand or not.
     *
     * @param when when it was done; empty when it is not done after all
     * @return the activity
     */
    public ProjectActivity done(Optional<Instant> when) {
        return new ProjectActivity(id, name, due, after, kouriers, reviews, doer, when);
    }
}
