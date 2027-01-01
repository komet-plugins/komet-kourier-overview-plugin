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

import java.util.function.Supplier;

/** Asks before something is taken away. Return and Escape both keep it. */
final class Question extends Form {

    private final Supplier<String> action;

    /**
     * Asks.
     *
     * @param heading the question
     * @param message what goes, and what stays
     * @param verb    what the button does
     * @param action  does it, and gives back why it could not be done
     */
    Question(String heading, String message, String verb, Supplier<String> action) {
        super(heading, verb, "Keep it", true);
        this.action = action;
        add(words(message));
    }

    @Override
    String done() {
        return action.get();
    }
}
