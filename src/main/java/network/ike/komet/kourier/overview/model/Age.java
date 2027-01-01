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

import java.time.Duration;

/** The classes of an aging report: how long something has waited, in steps a person thinks in. */
public enum Age {
    /** Less than an hour. */
    HOUR("Under 1 h", Duration.ofHours(1)),
    /** Less than a day. */
    DAY("1 to 24 h", Duration.ofDays(1)),
    /** Less than three days. */
    THREE_DAYS("1 to 3 days", Duration.ofDays(3)),
    /** Less than a week. */
    WEEK("3 to 7 days", Duration.ofDays(7)),
    /** Less than four weeks. */
    MONTH("1 to 4 weeks", Duration.ofDays(28)),
    /** Four weeks or more. */
    OLDER("Over 4 weeks", null);

    private final String label;
    private final Duration below;

    Age(String label, Duration below) {
        this.label = label;
        this.below = below;
    }

    /**
     * The class's name, as a person reads it.
     *
     * @return the name
     */
    public String label() {
        return label;
    }

    /**
     * The class a wait is in.
     *
     * @param length how long the wait is
     * @return the class; a wait of exactly an hour is no longer under an hour, and so on
     */
    public static Age of(Duration length) {
        for (Age age : values()) {
            if (age.below == null || length.compareTo(age.below) < 0) {
                return age;
            }
        }
        return OLDER;
    }
}
