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

import network.ike.kourier.plugin.StationAddress;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** What stations answer, for the tests: recorded answers of a real one, and lines made up here. */
final class Answers {

    static final StationAddress DESK = new StationAddress("localhost", "desk", true);
    static final StationAddress STUDIO = new StationAddress("studio.local", "studio", false);
    static final StationAddress LAPTOP = new StationAddress("laptop.local", "laptop", false);

    static final Doer PERSON = new Doer("desk", "curator", true);
    static final Doer SCORING = new Doer("desk", "scoring", false);
    static final Doer KERNEL = new Doer("desk", "kernel", false);

    private Answers() {
    }

    /** An answer of {@code curator-process} a real station gave on an invented message. */
    static Passage recorded(String name) throws IOException, StationUnreadException {
        return StationAnswers.passage(json(name));
    }

    static String json(String name) throws IOException {
        try (InputStream in = Answers.class.getResourceAsStream(name + ".json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static Passage.Act act(Instant at, String word, Doer by, String... values) {
        return new Passage.Act(at, word, !by.role().equals("kernel"), Optional.of(by), List.of(values), "");
    }

    static Passage.Act moved(Instant at, String list) {
        return new Passage.Act(at, "moved", false, Optional.empty(), List.of(), list);
    }

    static Passage.Act decided(Instant at, String decision) {
        return new Passage.Act(at, "moved", false, Optional.empty(), List.of(decision), "decided");
    }

    static Passage passage(String kourier, Passage.Act... trail) {
        return new Passage(kourier, ProcessText.NONE, List.of(), "", "", "", Optional.empty(), Optional.empty(), List.of(trail));
    }

    /** A decided kourier's way, with the station's word for the decision once it is carried out. */
    static Passage decided(String kourier, String decision, String word, String doneWord, Passage.Act... trail) {
        return new Passage(kourier, ProcessText.NONE, List.of(
                new Passage.Step(Passage.CARRY, Passage.State.HERE, Optional.empty(), "")), "", decision, word,
                Optional.of(doneWord), Optional.empty(), List.of(trail));
    }

    /** The same way, with the station's word for whether it takes a person's word that the decision was carried out. */
    static Passage takesDone(boolean takes, Passage way) {
        return new Passage(way.kourier(), way.process(), way.steps(), way.note(), way.decision(), way.word(), way.doneWord(),
                Optional.of(takes), way.trail());
    }

    static Listing listing(String kourier, Standing standing, int entries, long limit, Instant lastChange) {
        return new Listing(kourier, "An invented message", "Dana Example <dana@example.org>", standing, "", entries, limit,
                1, lastChange);
    }

    static StationStatus status(boolean running, String... roles) {
        return new StationStatus("1", running, Optional.empty(), List.of(), 0, false, Set.of(roles));
    }

    static StationReading reading(StationAddress station, StationStatus status, List<Listing> kouriers, Passage... ways) {
        return new StationReading(station, Optional.of(status), kouriers, Arrays.stream(ways)
                .collect(Collectors.toMap(Passage::kourier, way -> way, (one, other) -> one, java.util.HashMap::new)), StationReading.Gaps.NONE, "");
    }

}
