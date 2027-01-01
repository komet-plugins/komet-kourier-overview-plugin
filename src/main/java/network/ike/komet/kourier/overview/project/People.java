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

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Who answers at which station, as a person typed it. A station names no person, so without this two
 * stations of one person count as two persons.
 *
 * @param names the name for each station that was given one; two stations with one name are one person's
 * @param mine  the stations where the person answers who looks at this card; empty while nobody said so, and
 *              then those on this machine are taken for theirs
 */
public record People(Map<String, String> names, Optional<Set<String>> mine) {

    /** Nobody was named. */
    public static final People NONE = new People(Map.of(), Optional.empty());

    /** Copies the parts and drops empty names. */
    public People {
        Map<String, String> given = new TreeMap<>();
        names.forEach((station, name) -> {
            if (!name.isBlank()) {
                given.put(station, name.strip());
            }
        });
        names = java.util.Collections.unmodifiableMap(given);
        mine = Objects.requireNonNull(mine, "mine").map(Set::copyOf);
    }

    /**
     * What tells one person from another.
     *
     * @param station a station
     * @return the same words for two stations of one person
     */
    public String person(String station) {
        String name = names.get(station);
        return name == null ? "@" + station : name.toLowerCase(Locale.ROOT);
    }

    /**
     * The shortest name for who answers at a station.
     *
     * @param station the station
     * @return the person's name, or the station's when none was given, with "(you)" when it is the viewer's
     */
    public String place(String station) {
        return name(station).orElse(station) + (isMine(station) ? " (you)" : "");
    }

    /** The name of who answers at a station, in one spelling for all stations of that person. */
    private Optional<String> name(String station) {
        return names.containsKey(station) ? names.entrySet().stream().filter(one -> person(one.getKey()).equals(person(station)))
                .map(Map.Entry::getValue).findFirst() : Optional.empty();
    }

    private boolean isMine(String station) {
        return mine.filter(stations -> alike(stations).contains(station)).isPresent();
    }

    /**
     * The one person some stations are of.
     *
     * @param stations the stations
     * @return one of that person's stations; empty when they are of several persons or there is none
     */
    Optional<String> one(Set<String> stations) {
        return stations.stream().map(this::person).distinct().count() == 1 ? stations.stream().sorted().findFirst() : Optional.empty();
    }

    /**
     * Some stations, and all others that have the name of one of them: two stations with one name are one person's.
     *
     * @param stations the stations
     * @return those of the same persons
     */
    Set<String> alike(Set<String> stations) {
        Set<String> persons = stations.stream().map(this::person).collect(Collectors.toSet());
        Set<String> all = new HashSet<>(stations);
        names.keySet().stream().filter(station -> persons.contains(person(station))).forEach(all::add);
        return all;
    }

    /**
     * Who answers at a station, in words that can begin a sentence.
     *
     * @param station the station
     * @return such as "Anna (desk)", "The person at desk" or "You, at desk"
     */
    public String who(String station) {
        return isMine(station) ? "You, at " + station : name(station).map(name -> name + " (" + station + ")").orElse("The person at " + station);
    }
}
