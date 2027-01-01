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
package network.ike.komet.kourier.overview;

import java.util.Optional;

/** Where a person can go from a page to another one. */
interface Goes {

    /**
     * Shows some of the kouriers.
     *
     * @param some which
     */
    void kouriers(Narrowing some);

    /**
     * Shows one kourier and its way.
     *
     * @param kourier its UUID
     */
    void kourier(String kourier);

    /**
     * Shows the dual reviews an activity waits for.
     *
     * @param activity the activity's identifier; empty for all
     */
    void reviews(Optional<String> activity);

    /**
     * Shows an activity.
     *
     * @param project  the identifier of its project
     * @param activity its identifier
     */
    void activity(String project, String activity);
}
