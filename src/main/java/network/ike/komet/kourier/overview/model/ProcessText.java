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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What an overview needs of the process a kourier goes through: the name of each step, and the
 * words the process has for the ways out of it.
 *
 * <p>A station gives the process as text, in the form of an IKE Document's {@code [bpmn]} block.
 * Reading the names and words from it, and not keeping them here, means that a process with other
 * steps, or one that comes to name a choice it did not name before, is told of as it is.
 *
 * @param kind  which process it is, as the text names it, such as {@code k:MailTriage}; empty when it does not
 * @param steps the steps, by identifier
 * @param text  the text itself, from which the process can be drawn
 */
public record ProcessText(String kind, Map<String, Step> steps, String text) {

    /** A process of which nothing is known. */
    public static final ProcessText NONE = new ProcessText("", Map.of(), "");

    private static final Pattern KIND = Pattern.compile("process:\\s+(?<kind>[^\\s\\[]+).*");
    private static final Pattern STEP = Pattern.compile("\\s+(?<kind>[a-z][a-z ]*?)\\s+(?<id>[\\w-]+):\\s+(?<name>.+?)\\s*");
    private static final Pattern WAY = Pattern.compile("\\s+then\\s+(?<to>[\\w-]+)(?:\\s+when\\s+\"(?<word>[^\"]*)\"|\\s+otherwise)?\\s*");

    /**
     * One step.
     *
     * @param id   its identifier
     * @param name its name, as a person reads it
     * @param ways the words for the ways out of it that the process names, such as {@code asked again}
     */
    public record Step(String id, String name, List<String> ways) {

        /** Copies the words. */
        public Step {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            ways = List.copyOf(ways);
        }
    }

    /** Copies the steps, in their order. */
    public ProcessText {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(text, "text");
        steps = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(steps));
    }

    /**
     * Reads the text of a process. Lines it does not know are passed over.
     *
     * @param text the text; it may be empty
     * @return the steps it names
     */
    public static ProcessText of(String text) {
        Map<String, Step> steps = new LinkedHashMap<>();
        String at = null;
        String kind = "";
        for (String line : text.lines().toList()) {
            if (line.startsWith("layout:")) {
                break;
            }
            Matcher process = KIND.matcher(line);
            if (process.matches()) {
                kind = process.group("kind");
                continue;
            }
            Matcher way = WAY.matcher(line);
            if (way.matches()) {
                if (at != null && way.group("word") != null) {
                    Step step = steps.get(at);
                    List<String> ways = new ArrayList<>(step.ways());
                    ways.add(way.group("word"));
                    steps.put(at, new Step(step.id(), step.name(), ways));
                }
                continue;
            }
            Matcher step = STEP.matcher(line);
            if (step.matches()) {
                at = step.group("id");
                steps.put(at, new Step(at, step.group("name"), List.of()));
            }
        }
        return new ProcessText(kind, steps, text);
    }

    /**
     * Whether this is another version of the same process, so that a station tells only one of the two.
     *
     * @param other the other text; a text that does not name its process may be of any
     * @return true when they are versions of one process and differ
     */
    public boolean versionOf(ProcessText other) {
        return !equals(other) && (kind.isEmpty() || other.kind.isEmpty() || kind.equals(other.kind));
    }

    /**
     * The name of a step.
     *
     * @param id the step's identifier
     * @return its name, or the identifier when the process does not name the step
     */
    public String name(String id) {
        Step step = steps.get(id);
        return step == null ? id : step.name();
    }

    /**
     * Whether the process has a way of its own out of a step for one of some words.
     *
     * @param id    the step's identifier
     * @param words the words, such as {@code junk} and {@code Mark as junk}
     * @return true when the process names a way with one of them
     */
    public boolean names(String id, List<String> words) {
        Step step = steps.get(id);
        return step != null && step.ways().stream().anyMatch(way -> words.stream().anyMatch(way::equalsIgnoreCase));
    }
}
