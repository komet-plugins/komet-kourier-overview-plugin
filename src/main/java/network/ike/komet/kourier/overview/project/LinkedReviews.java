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
import java.util.Optional;
import java.util.Set;

/**
 * The dual reviews that a person put together from kouriers.
 *
 * @param book what the person said
 * @param seen what was seen of them earlier
 * @param mine the stations of the person who looks at the card
 */
record LinkedReviews(Book book, Seen seen, Set<String> mine) implements ReviewSource {

    @Override
    public List<ReviewNow> reviews(Overview overview, Map<String, KourierNow> kouriers) {
        return book.reviews().stream().map(review -> ReviewNow.of(review, kouriers::get,
                Optional.ofNullable(seen.reviews().get(review.id())), book.people(), mine)).toList();
    }
}
