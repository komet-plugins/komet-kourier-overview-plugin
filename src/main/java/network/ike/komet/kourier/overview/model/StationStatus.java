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
package network.ike.komet.kourier.overview.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * How a station itself is.
 *
 * @param version   the version of its software
 * @param running   whether it runs now
 * @param lastPass  when it last worked through its kouriers; empty when it does not run
 * @param failures  what went wrong in that pass, in the station's words
 * @param refused   how many deliveries it refused and put aside
 * @param inFleet   whether it works together with other stations
 * @param roles     what its services do, such as {@code scoring} or {@code curator}
 */
public record StationStatus(String version, boolean running, Optional<Instant> lastPass, List<String> failures,
                            int refused, boolean inFleet, Set<String> roles) {

    /** The role of the service that recommends what to do. */
    public static final String SCORING = "scoring";

    /** The role of the service a person answers through. */
    public static final String CURATOR = "curator";

    /** Copies the lists and refuses a status with a part missing. */
    public StationStatus {
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(lastPass, "lastPass");
        failures = List.copyOf(failures);
        roles = Set.copyOf(roles);
    }
}
