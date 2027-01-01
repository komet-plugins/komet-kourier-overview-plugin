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

/** Lengths of time as a person reads them. */
public final class Lengths {

    private Lengths() {
    }

    /**
     * A length in its largest unit, with the next one while that still says much.
     *
     * @param length the length
     * @return such as "under 1 min", "12 min", "3 h 20 min", "21 h", "2 d 4 h" or "41 d"
     */
    public static String of(Duration length) {
        long minutes = length.toMinutes();
        if (minutes < 1) {
            return "under 1 min";
        }
        if (minutes < 60) {
            return minutes + " min";
        }
        long hours = length.toHours();
        if (hours < 24) {
            return hours + " h" + (hours >= 10 || minutes % 60 == 0 ? "" : " " + minutes % 60 + " min");
        }
        long days = length.toDays();
        return days + " d" + (days >= 7 || hours % 24 == 0 ? "" : " " + hours % 24 + " h");
    }
}
