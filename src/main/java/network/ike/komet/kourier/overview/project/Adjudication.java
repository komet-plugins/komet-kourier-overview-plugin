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
import java.util.Objects;
import java.util.Optional;

/**
 * What stands for one point on which two reviews were compared. Each point has one, also where the two agree.
 * Today a kourier has one point, its decision.
 *
 * @param point   what was compared
 * @param finding what the comparison found
 * @param outcome what stands now; empty while nobody has decided between two that differ
 * @param as      whose answer that is, such as "as the first"
 * @param at      when it came to stand
 */
public record Adjudication(String point, Finding finding, String outcome, String as, Optional<Instant> at) {

    /** The one point there is today. */
    public static final String DECISION = "the decision";

    /** Refuses one with a part missing. */
    public Adjudication {
        Objects.requireNonNull(point, "point");
        Objects.requireNonNull(finding, "finding");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(as, "as");
        Objects.requireNonNull(at, "at");
    }
}
