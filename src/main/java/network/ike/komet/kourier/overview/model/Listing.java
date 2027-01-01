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
import java.util.Objects;
import java.util.OptionalLong;

/**
 * One kourier as a station lists it.
 *
 * @param kourier    the kourier's UUID
 * @param subject    the message's subject line
 * @param sender     the message's sender
 * @param standing   the kourier's state at that station
 * @param decision   what the dialog settled on; empty when it did not settle
 * @param entries    how many entries the kourier has, its launch included
 * @param limit      how many entries it may take after its launch; 0 when the station does not say
 * @param heads      how many entries nothing has followed yet
 * @param lastChange when the station last wrote the kourier's file, which is a clock's time
 */
public record Listing(String kourier, String subject, String sender, Standing standing, String decision,
                      int entries, long limit, int heads, Instant lastChange) {

    /** Refuses a listing with a part missing. */
    public Listing {
        Objects.requireNonNull(kourier, "kourier");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(sender, "sender");
        Objects.requireNonNull(standing, "standing");
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(lastChange, "lastChange");
    }

    /**
     * How many entries were written since the launch, which is what the limit counts.
     *
     * @return the number
     */
    public int written() {
        return Math.max(0, entries - 1);
    }

    /**
     * How many entries the kourier may still take.
     *
     * @return the number, or empty when the station gives no limit
     */
    public OptionalLong left() {
        return limit <= 0 ? OptionalLong.empty() : OptionalLong.of(Math.max(0, limit - written()));
    }
}
