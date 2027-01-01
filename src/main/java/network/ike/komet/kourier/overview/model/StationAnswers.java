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

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Reads what a station's command writes. What a station does not give, because its software is
 * older, is left out; what it gives beyond this is passed over.
 */
final class StationAnswers {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private StationAnswers() {
    }

    /** Reads the answer of {@code status}. */
    static StationStatus status(String json) throws StationUnreadException {
        return read(json, root -> {
            List<String> failures = new ArrayList<>();
            root.path("lastPassFailures").forEach(failure -> failures.add(failure.asString()));
            Set<String> roles = new HashSet<>();
            root.path("services").forEach(service -> roles.add(
                    service.path("name").asString("").toLowerCase(Locale.ROOT).replace(' ', '-')));
            return new StationStatus(root.path("version").asString(""), root.path("running").asBoolean(false),
                    time(root, "lastPassAt"), failures, root.path("deadLetters").asInt(0),
                    root.path("inFleet").asBoolean(false), roles);
        });
    }

    /** Reads the answer of {@code kouriers}. */
    static List<Listing> kouriers(String json) throws StationUnreadException {
        return read(json, root -> {
            List<Listing> kouriers = new ArrayList<>();
            for (JsonNode one : root) {
                kouriers.add(new Listing(one.required("kourier").asString(), one.path("subject").asString(""),
                        one.path("sender").asString(""), Standing.of(one.required("state").asString()),
                        one.path("disposition").isString() ? one.path("disposition").asString() : "",
                        one.path("commits").asInt(0), one.path("hopBudget").asLong(0), one.path("heads").asInt(0),
                        time(one, "lastChange").orElse(Instant.EPOCH)));
            }
            return List.copyOf(kouriers);
        });
    }

    /** Reads the answer of {@code curator-process}. */
    static Passage passage(String json) throws StationUnreadException {
        return read(json, root -> {
            List<Passage.Step> steps = new ArrayList<>();
            for (JsonNode one : root.path("steps")) {
                steps.add(new Passage.Step(one.required("step").asString(),
                        Passage.State.of(one.required("state").asString()), time(one, "at"),
                        one.path("how").asString("")));
            }
            List<Passage.Act> trail = new ArrayList<>();
            for (JsonNode one : root.path("trail")) {
                String station = one.path("station").asString("");
                String role = one.path("role").asString("");
                boolean moved = one.path("listed").isString();
                List<String> values = new ArrayList<>();
                one.path("values").forEach(value -> values.add(value.asString()));
                if (moved && !one.path("name").asString("").isEmpty()) {
                    values.add(one.path("name").asString());
                }
                trail.add(new Passage.Act(Instant.parse(one.required("at").asString()), one.required("act").asString(),
                        one.path("timed").asBoolean(false),
                        moved ? Optional.empty() : Optional.of(new Doer(station, role, one.path("person").asBoolean(false))),
                        values, one.path("listed").asString("")));
            }
            return new Passage(root.required("kourier").asString(), ProcessText.of(root.path("process").asString("")),
                    steps, root.path("note").asString(""), root.path("decision").asString(""),
                    root.path("took").path("word").asString(""),
                    root.path("doneWord").isString() ? Optional.of(root.path("doneWord").asString().strip()) : Optional.empty(),
                    root.path("personCanSayDone").isBoolean() ? Optional.of(root.path("personCanSayDone").asBoolean()) : Optional.empty(),
                    trail);
        });
    }

    private static Optional<Instant> time(JsonNode node, String name) {
        return node.path(name).isString() ? Optional.of(Instant.parse(node.path(name).asString())) : Optional.empty();
    }

    private interface Reading<T> {
        T of(JsonNode root);
    }

    private static <T> T read(String json, Reading<T> reading) throws StationUnreadException {
        try {
            return reading.of(JSON.readTree(json));
        } catch (JacksonException | DateTimeException | IllegalArgumentException e) {
            // The words of the exception may have a part of the answer in them, and so of a message.
            throw new StationUnreadException(StationUnreadException.Kind.THIS_ONE,
                    "The station's answer could not be read. Its Kourier software may be of another"
                            + " version.");
        }
    }
}
