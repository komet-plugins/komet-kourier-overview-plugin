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

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** The {@link Book} and what was {@link Seen}, as text in a file. */
final class BookText {

    /** The number of the form the book is written in. A card that does not know it leaves the file alone. */
    private static final int FORM = 1;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private BookText() {
    }

    static String of(Book book) {
        ObjectNode root = JSON.createObjectNode();
        root.put("form", FORM);
        ArrayNode projects = root.putArray("projects");
        for (Project project : book.projects()) {
            ObjectNode one = projects.addObject().put("id", project.id()).put("name", project.name());
            ArrayNode activities = one.putArray("activities");
            for (ProjectActivity activity : project.activities()) {
                ObjectNode each = activities.addObject().put("id", activity.id()).put("name", activity.name());
                activity.due().ifPresent(due -> each.put("due", due.toString()));
                words(each, "after", activity.after());
                ArrayNode needs = each.putArray("kouriers");
                activity.kouriers().forEach(need -> needs.addObject().put("kourier", need.kourier())
                        .put("needed", need.finished() ? "finished" : "decided"));
                words(each, "dualReviews", activity.reviews());
                if (!activity.doer().isEmpty()) {
                    each.put("doer", activity.doer());
                }
                activity.doneAt().ifPresent(at -> each.put("doneAt", at.toString()));
            }
        }
        ArrayNode reviews = root.putArray("dualReviews");
        for (DualReview review : book.reviews()) {
            ObjectNode one = reviews.addObject().put("id", review.id()).put("item", review.item());
            words(one, "first", review.first());
            words(one, "second", review.second());
            words(one, "adjudication", review.adjudication());
            one.put("linkedAt", review.linkedAt().toString());
            review.endedAt().ifPresent(at -> one.put("endedAt", at.toString()));
        }
        ObjectNode names = root.putObject("answersAt");
        book.people().names().forEach(names::put);
        book.people().mine().ifPresent(mine -> words(root, "mine", mine.stream().sorted().toList()));
        return root.toPrettyString() + "\n";
    }

    static Book book(String text) throws IOException {
        return read(text, root -> {
            if (root.required("form").asInt() != FORM) {
                throw new IllegalArgumentException("It was written by another version of the Kourier Overview.");
            }
            List<Project> projects = new ArrayList<>();
            for (JsonNode one : root.path("projects")) {
                List<ProjectActivity> activities = new ArrayList<>();
                for (JsonNode each : one.path("activities")) {
                    List<ProjectActivity.Need> needs = new ArrayList<>();
                    each.path("kouriers").forEach(need -> needs.add(new ProjectActivity.Need(
                            need.required("kourier").asString(), need.path("needed").asString("").equals("finished"))));
                    activities.add(new ProjectActivity(each.required("id").asString(), each.required("name").asString(),
                            each.path("due").isString() ? Optional.of(LocalDate.parse(each.path("due").asString())) : Optional.empty(),
                            new LinkedHashSet<>(words(each, "after")), needs, words(each, "dualReviews"),
                            each.path("doer").asString(""), time(each, "doneAt")));
                }
                projects.add(new Project(one.required("id").asString(), one.required("name").asString(), activities));
            }
            List<DualReview> reviews = new ArrayList<>();
            for (JsonNode one : root.path("dualReviews")) {
                reviews.add(new DualReview(one.required("id").asString(), one.required("item").asString(), words(one, "first"),
                        words(one, "second"), words(one, "adjudication"), Instant.parse(one.required("linkedAt").asString()),
                        time(one, "endedAt")));
            }
            Map<String, String> names = new LinkedHashMap<>();
            root.path("answersAt").properties().forEach(name -> names.put(name.getKey(), name.getValue().asString("")));
            return new Book(projects, reviews, new People(names,
                    root.path("mine").isArray() ? Optional.of(Set.copyOf(words(root, "mine"))) : Optional.empty()));
        });
    }

    /** Whether a text is one that was written whole, in this form or in another. */
    static boolean whole(String text) {
        try {
            return JSON.readTree(text).path("form").isNumber();
        } catch (JacksonException e) {
            return false;
        }
    }

    static String of(Seen seen) {
        ObjectNode root = JSON.createObjectNode();
        ObjectNode kouriers = root.putObject("kouriers");
        new java.util.TreeMap<>(seen.kouriers()).forEach((kourier, one) -> {
            ObjectNode each = kouriers.putObject(kourier);
            one.decidedAt().ifPresent(at -> each.put("decidedAt", at.toString()));
            one.finishedAt().ifPresent(at -> each.put("finishedAt", at.toString()));
            if (!one.askedAt().isEmpty()) {
                words(each, "askedAt", one.askedAt().stream().sorted().toList());
            }
            one.askedSince().ifPresent(at -> each.put("askedSince", at.toString()));
            one.readAt().ifPresent(at -> each.put("readAt", at.toString()));
            one.answeredAt().ifPresent(station -> each.put("answeredAt", station));
            if (!one.answers().isEmpty()) {
                words(each, "answers", one.answers().stream().sorted().toList());
            }
            if (!one.asked().isEmpty()) {
                words(each, "asked", one.asked().stream().sorted().toList());
            }
            if (one.over()) {
                each.put("over", true);
            }
        });
        ObjectNode reviews = root.putObject("dualReviews");
        new java.util.TreeMap<>(seen.reviews()).forEach((review, one) -> reviews.putObject(review)
                .put("first", one.first()).put("second", one.second()).put("bothInAt", one.bothInAt().toString())
                .put("finding", one.finding().name()));
        return root.toPrettyString() + "\n";
    }

    static Seen seen(String text) throws IOException {
        return read(text, root -> {
            Map<String, Seen.OfKourier> kouriers = new LinkedHashMap<>();
            root.path("kouriers").properties().forEach(one -> kouriers.put(one.getKey(), new Seen.OfKourier(
                    time(one.getValue(), "decidedAt"), time(one.getValue(), "finishedAt"),
                    Set.copyOf(words(one.getValue(), "askedAt")), time(one.getValue(), "askedSince"), time(one.getValue(), "readAt"),
                    one.getValue().path("answeredAt").isString() ? Optional.of(one.getValue().path("answeredAt").asString()) : Optional.empty(),
                    Set.copyOf(words(one.getValue(), "answers")), Set.copyOf(words(one.getValue(), "asked")), one.getValue().path("over").asBoolean(false))));
            Map<String, Seen.OfReview> reviews = new LinkedHashMap<>();
            root.path("dualReviews").properties().forEach(one -> reviews.put(one.getKey(), new Seen.OfReview(
                    one.getValue().required("first").asString(), one.getValue().required("second").asString(),
                    Instant.parse(one.getValue().required("bothInAt").asString()),
                    Finding.valueOf(one.getValue().required("finding").asString()))));
            return new Seen(kouriers, reviews);
        });
    }

    private static void words(ObjectNode node, String name, Collection<String> words) {
        ArrayNode all = node.putArray(name);
        words.forEach(all::add);
    }

    private static List<String> words(JsonNode node, String name) {
        List<String> words = new ArrayList<>();
        node.path(name).forEach(word -> words.add(word.asString()));
        return words;
    }

    private static Optional<Instant> time(JsonNode node, String name) {
        return node.path(name).isString() ? Optional.of(Instant.parse(node.path(name).asString())) : Optional.empty();
    }

    private interface Reading<T> {
        T of(JsonNode root);
    }

    private static <T> T read(String text, Reading<T> reading) throws IOException {
        try {
            return reading.of(JSON.readTree(text));
        } catch (JacksonException | DateTimeException e) {
            throw new IOException("It is not in the form this card writes.");
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage());
        }
    }
}
