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

/** What the comparison of two answers found. */
public enum Finding {
    /** The two decisions have the same name. */
    SAME("The same"),
    /** The two decisions mean the same, though their names differ. Nothing finds that yet. */
    EQUIVALENT("Equivalent"),
    /** The two decisions do not have the same name. */
    DIFFERENT("Different");

    private final String label;

    Finding(String label) {
        this.label = label;
    }

    /**
     * The finding's name, as a person reads it.
     *
     * @return the name
     */
    public String label() {
        return label;
    }
}
