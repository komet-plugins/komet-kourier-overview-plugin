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
package network.ike.komet.kourier.overview.project;

import network.ike.komet.kourier.overview.model.Overview;

import java.util.List;
import java.util.Map;

/**
 * Gives the dual reviews there are. Today a person says which kouriers belong together ({@link LinkedReviews}). Once a
 * kourier splits into its reviews and merges them itself, the kouriers tell it, and only this has another
 * implementation: no page and no rule for an activity asks where a dual review is known from.
 */
interface ReviewSource {

    /**
     * The dual reviews.
     *
     * @param overview what the stations tell
     * @param kouriers where each kourier is that is named anywhere
     * @return each dual review, and where it is
     */
    List<ReviewNow> reviews(Overview overview, Map<String, KourierNow> kouriers);
}
