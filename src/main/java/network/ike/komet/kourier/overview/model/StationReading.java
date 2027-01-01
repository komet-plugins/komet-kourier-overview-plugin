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

import network.ike.kourier.plugin.StationAddress;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * What one reading of a station gave.
 *
 * @param station  the station
 * @param status   how the station is; empty when it could not be asked
 * @param kouriers the kouriers it holds
 * @param passages the way of each kourier through its process, by kourier, for those that were read
 * @param gaps     which of the other ways are being read, and which the station did not give
 * @param failure  why the station could not be read, or not to the end, in its own words or those of
 *                 the program that asked it; empty when it could
 */
public record StationReading(StationAddress station, Optional<StationStatus> status, List<Listing> kouriers,
                             Map<String, Passage> passages, Gaps gaps, String failure) {

    /**
     * The ways that are missing, beside those of decided kouriers that were not asked for because
     * there are too many.
     *
     * @param coming   the kouriers whose ways are still being asked for
     * @param notGiven the kouriers whose ways the station did not give, so that asking for more of them
     *                 brings nothing
     * @param older    whether that is because the station's software is older and does not tell any way
     */
    public record Gaps(Set<String> coming, Set<String> notGiven, boolean older) {

        /** No way is missing for such a reason. */
        public static final Gaps NONE = new Gaps(Set.of(), Set.of(), false);

        /** Copies the sets. */
        public Gaps {
            coming = Set.copyOf(coming);
            notGiven = Set.copyOf(notGiven);
        }
    }

    /** Copies the lists and refuses a reading with a part missing. */
    public StationReading {
        Objects.requireNonNull(station, "station");
        Objects.requireNonNull(status, "status");
        kouriers = List.copyOf(kouriers);
        passages = Map.copyOf(passages);
        Objects.requireNonNull(gaps, "gaps");
        Objects.requireNonNull(failure, "failure");
    }

    /**
     * A station that could not be read.
     *
     * @param station the station
     * @param failure why
     * @return the reading
     */
    public static StationReading failed(StationAddress station, String failure) {
        return new StationReading(station, Optional.empty(), List.of(), Map.of(), Gaps.NONE, failure);
    }

    /**
     * A station that has not answered yet.
     *
     * @param station the station
     * @return the reading
     */
    public static StationReading awaited(StationAddress station) {
        return new StationReading(station, Optional.empty(), List.of(), Map.of(), Gaps.NONE, "");
    }

    /**
     * Whether the station has not answered yet, and may still.
     *
     * @return true when nothing is known of it, not even why
     */
    public boolean awaited() {
        return !listed() && !failed();
    }

    /**
     * Whether the station could not be read, or not to the end.
     *
     * @return true when there is a reason why not
     */
    public boolean failed() {
        return !failure.isEmpty();
    }

    /**
     * Whether the station told which kouriers it holds.
     *
     * @return false when nothing is known of it, which is not the same as a station that holds none
     */
    public boolean listed() {
        return status.isPresent();
    }
}
