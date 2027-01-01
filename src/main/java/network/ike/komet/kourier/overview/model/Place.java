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

/**
 * Where a kourier is, in the terms of what somebody has to do about it. Each kourier is in one
 * place, so the numbers of the places add up to the number of kouriers.
 */
public enum Place {
    /** Something keeps it from going on by itself. */
    STUCK("Stuck"),
    /** A person has to answer. */
    PERSON("Waiting for a person"),
    /** The services have to go on. */
    SERVICES("With the services"),
    /** It was decided on, and what was decided has yet to be done. */
    CARRY("Decided, not carried out"),
    /** It was decided on, such as deferred or delegated, and Kourier takes no word that it was done. */
    NOT_FOLLOWED("Not followed further"),
    /** Nothing is left to do. */
    FINISHED("Finished"),
    /** It was decided on, and its way through the process, which says whether that was done, is not known. */
    UNREAD("Decided, its way not read"),
    /** A person answered, and what the answer is may not be told until another person has answered too. */
    HIDDEN("Answered");

    private final String label;

    Place(String label) {
        this.label = label;
    }

    /**
     * The place's name, as a person reads it.
     *
     * @return the name
     */
    public String label() {
        return label;
    }
}
