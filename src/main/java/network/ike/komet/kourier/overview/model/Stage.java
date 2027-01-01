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
 * What a kourier waits for. A kourier always waits for the services or for a person, and the two are
 * told apart, so that a slow person is not taken for a slow step and a slow step not for a person.
 */
public enum Stage {
    /** The services read the message and recommend what to do with it. */
    RECOMMEND("Services recommend", "Services recommend", For.SERVICES),
    /** A person has to answer. */
    DECIDE("A person decides", "A person decides", For.PERSON),
    /** A person has answered, and the services have yet to write the answer into the kourier. */
    RECORD("The decision is recorded", "Decision not recorded yet", For.SERVICES),
    /** What was decided has yet to be done. No service does it today, so it waits for the person. */
    CARRY("The decision is carried out", "Decided, not carried out", For.PERSON),
    /**
     * Neither a person nor a service can write another entry. Most often the kourier used up its limit. A decided one
     * can also be one that no station lets a person mark as done.
     */
    STOPPED("Stopped", "Stopped", For.NOBODY);

    /** Whose turn it is. */
    public enum For {
        /** A person has to act. */
        PERSON,
        /** The services have to go on. */
        SERVICES,
        /** Nobody can take the kourier on, so nobody is late. */
        NOBODY
    }

    private final String label;
    private final String state;
    private final For whom;

    Stage(String label, String state, For whom) {
        this.label = label;
        this.state = state;
        this.whom = whom;
    }

    /**
     * What is waited for, as a person reads it under words that say so.
     *
     * @return such as "The decision is carried out"
     */
    public String label() {
        return label;
    }

    /**
     * What a kourier is told to be while it waits for this. It never says of something that has yet to
     * happen that it happens.
     *
     * @return such as "Decided, not carried out"
     */
    public String state() {
        return state;
    }

    /**
     * Whom a kourier at this stage waits for.
     *
     * @return a person, the services, or nobody
     */
    public For whom() {
        return whom;
    }
}
