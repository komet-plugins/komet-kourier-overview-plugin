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

import java.util.Locale;
import java.util.Objects;

/**
 * Who did something to a kourier: a service of a station, or the person who answers there. A
 * station gives no person's name, so a person is told by the station they answer at.
 *
 * @param station the station's name; empty when the kourier's station does not know the service
 * @param role    what the service does there, such as {@code scoring}; empty likewise
 * @param person  whether the person did it themselves
 */
public record Doer(String station, String role, boolean person) {

    /** Somebody the station could not name. */
    public static final Doer UNKNOWN = new Doer("", "", false);

    /** Refuses a doer with a part missing. */
    public Doer {
        Objects.requireNonNull(station, "station");
        Objects.requireNonNull(role, "role");
    }

    /**
     * The words a person reads.
     *
     * @return such as "The person at desk" or "Scoring at desk"
     */
    public String label() {
        String who = person ? "The person" : role.isEmpty() ? "An unknown service"
                : service(role);
        return station.isEmpty() ? who : who + " at " + station;
    }

    /**
     * What a service is called.
     *
     * @param role what it does, such as {@code mail-adapter}
     * @return the name, such as "Mail adapter"
     */
    public static String service(String role) {
        return role.isEmpty() ? role
                : role.substring(0, 1).toUpperCase(Locale.ENGLISH) + role.substring(1).replace('-', ' ');
    }
}
