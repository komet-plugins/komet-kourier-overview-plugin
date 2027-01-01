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

/** A station could not be asked, or did not answer in a form this program can read. */
public final class StationUnreadException extends Exception {

    private static final long serialVersionUID = 1L;

    /** What the failure means for the next question to the same station. */
    public enum Kind {
        /** The station answered this one question with a refusal, or in a form that cannot be read. */
        THIS_ONE,
        /** The station was not reached or did not answer, and the next question would end the same way. */
        AWAY,
        /** The station's software is older and does not know the question. */
        OLDER
    }

    /** What the failure means for the next question. */
    private final Kind kind;

    /**
     * Makes the exception.
     *
     * @param kind    what it means for the next question
     * @param message why, in words a person can read
     */
    public StationUnreadException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    /**
     * What the failure means for the next question to the same station.
     *
     * @return the kind of failure
     */
    public Kind kind() {
        return kind;
    }
}
