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

/** The state a station gives a kourier in its list of kouriers. */
public enum Standing {
    /** Services are still writing, or a round waits to be closed. */
    IN_DIALOG,
    /** The services are done for now, and a person has to answer. */
    WAITING_FOR_CURATOR,
    /** The dialog settled on a decision. */
    SETTLED,
    /** The dialog was closed with nothing decided. */
    CLOSED_UNSETTLED,
    /** The kourier used up its limit of entries before it was decided on. */
    SET_ASIDE,
    /** A state this program does not know, which newer station software may name. */
    OTHER;

    /**
     * Reads the word a station gives.
     *
     * @param word the station's word, such as {@code IN_DIALOG}
     * @return the state, {@link #OTHER} for a word this program does not know
     */
    public static Standing of(String word) {
        for (Standing standing : values()) {
            if (standing.name().equals(word)) {
                return standing;
            }
        }
        return OTHER;
    }

    /**
     * Whether the dialog on the kourier is over, with or without a decision.
     *
     * @return true when nothing more is asked of the services or of a person's judgement
     */
    public boolean over() {
        return this == SETTLED || this == CLOSED_UNSETTLED;
    }
}
