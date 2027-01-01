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

import network.ike.komet.kourier.overview.model.Age;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Place;
import network.ike.komet.kourier.overview.model.Stage;
import network.ike.komet.kourier.overview.model.Tracked;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Which kouriers the list shows: all, those in one place, those that wait for one thing and have
 * for one class of time, or some that were picked out.
 *
 * @param place the place; empty for any
 * @param stage what is waited for; empty for anything
 * @param age   how long it has been waited for; empty for any time
 * @param some  the kouriers that were picked out; empty for any
 */
record Narrowing(Optional<Place> place, Optional<Stage> stage, Optional<Age> age, Optional<Some> some) {

    /**
     * Kouriers that were picked out.
     *
     * @param kouriers their UUIDs
     * @param words    what they are
     */
    record Some(Set<String> kouriers, String words) {
    }

    /** All kouriers. */
    static final Narrowing NONE = new Narrowing(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());

    Narrowing {
        Objects.requireNonNull(place, "place");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(age, "age");
        Objects.requireNonNull(some, "some");
    }

    /** The kouriers in one place. */
    static Narrowing to(Place place) {
        return new Narrowing(Optional.of(place), Optional.empty(), Optional.empty(), Optional.empty());
    }

    /** The kouriers that wait for one thing, and have for one class of time. */
    static Narrowing to(Stage stage, Age age) {
        return new Narrowing(Optional.empty(), Optional.of(stage), Optional.of(age), Optional.empty());
    }

    /** Some kouriers, with words for what they are. */
    static Narrowing to(Set<String> kouriers, String words) {
        return new Narrowing(Optional.empty(), Optional.empty(), Optional.empty(), Optional.of(new Some(Set.copyOf(kouriers), words)));
    }

    /** Whether the list shows a kourier. */
    boolean shows(Tracked kourier, Overview overview) {
        return some.map(wanted -> wanted.kouriers().contains(kourier.listing().kourier())).orElse(true)
                && place.map(wanted -> kourier.place() == wanted).orElse(true)
                && stage.map(wanted -> kourier.now().filter(wait -> wait.stage() == wanted).isPresent()).orElse(true)
                && age.map(wanted -> kourier.waited(overview.at()).filter(length -> Age.of(length) == wanted).isPresent())
                        .orElse(true);
    }

    /** What is shown, in words; empty for all kouriers. */
    String words() {
        if (some.isPresent()) {
            return "Only: " + some.get().words();
        }
        if (place.isPresent()) {
            return "Only: " + place.get().label();
        }
        return stage.map(wanted -> "Only: " + wanted.state()
                + age.map(length -> ", waited " + length.label().toLowerCase(java.util.Locale.ENGLISH)).orElse("")).orElse("");
    }
}
