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

import java.util.Objects;

/**
 * Something that keeps a kourier from going on by itself, or soon will. How long a kourier has
 * waited is not one: a kourier may rightly wait for a person for weeks.
 *
 * @param kind what it is
 * @param why  the same in a sentence, with its figures
 */
public record Hindrance(Kind kind, String why) {

    /** The kinds, the gravest first. */
    public enum Kind {
        /** The kourier used up its limit of entries. */
        LIMIT_REACHED("Limit reached", true),
        /** It is decided, and no station takes the word that the decision was carried out. */
        TAKES_NO_WORD("Cannot be marked done", true),
        /** The services have to go on, and no station that holds the kourier runs. */
        STATION_STOPPED("Station not running", true),
        /** The services have to go on, and no station has the service that would. */
        NO_SERVICE("No service for the step", true),
        /** The services have to go on, the station runs, and nothing was written for a long time. */
        NOTHING_WRITTEN("Nothing written", true),
        /** Stations hold different versions of the kourier, and have for a while. */
        COPIES_DIFFER("Copies differ", false),
        /** The kourier may take only a few entries more. */
        NEAR_LIMIT("Near its limit", false);

        private final String label;
        private final boolean stuck;

        Kind(String label, boolean stuck) {
            this.label = label;
            this.stuck = stuck;
        }

        /**
         * The kind's name, as a person reads it.
         *
         * @return the name
         */
        public String label() {
            return label;
        }

        /**
         * Whether the kourier cannot go on by itself.
         *
         * @return true when it is stuck, false for a warning
         */
        public boolean stuck() {
            return stuck;
        }
    }

    /** Refuses a hindrance with a part missing. */
    public Hindrance {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(why, "why");
    }
}
