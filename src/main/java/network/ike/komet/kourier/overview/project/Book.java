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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The projects and dual reviews persons made on this machine. It names kouriers by their UUIDs and has nothing
 * of a message in it: the other words are those a person typed.
 *
 * @param projects the projects
 * @param reviews  the dual reviews, those of a project's activities and those of none
 * @param people   who answers where
 */
public record Book(List<Project> projects, List<DualReview> reviews, People people) {

    /** A book with nothing in it. */
    public static final Book EMPTY = new Book(List.of(), List.of(), People.NONE);

    /**
     * An activity and its project.
     *
     * @param project  the project
     * @param activity the activity
     */
    public record Place(Project project, ProjectActivity activity) {
    }

    /** Copies the lists and refuses a book whose parts do not fit together. */
    public Book {
        projects = List.copyOf(projects);
        reviews = List.copyOf(reviews);
        Objects.requireNonNull(people, "people");
        Set<String> ids = new HashSet<>();
        for (Project project : projects) {
            if (!ids.add(project.id())) {
                throw new IllegalArgumentException("Two projects have one identifier.");
            }
        }
        Set<String> known = new HashSet<>();
        for (DualReview review : reviews) {
            if (!known.add(review.id())) {
                throw new IllegalArgumentException("Two dual reviews have one identifier.");
            }
        }
        Set<String> used = new HashSet<>();
        for (Project project : projects) {
            for (ProjectActivity activity : project.activities()) {
                for (String review : activity.reviews()) {
                    if (!known.contains(review)) {
                        throw new IllegalArgumentException("The activity \"" + activity.name()
                                + "\" needs a dual review that is not there.");
                    }
                    if (!used.add(review)) {
                        throw new IllegalArgumentException("Two activities need one dual review.");
                    }
                }
            }
        }
    }

    /**
     * One project.
     *
     * @param id its identifier
     * @return the project, or empty when there is none
     */
    public Optional<Project> project(String id) {
        return projects.stream().filter(one -> one.id().equals(id)).findFirst();
    }

    /**
     * One dual review.
     *
     * @param id its identifier
     * @return the dual review, or empty when there is none
     */
    public Optional<DualReview> review(String id) {
        return reviews.stream().filter(one -> one.id().equals(id)).findFirst();
    }

    /**
     * The activity that needs a dual review.
     *
     * @param review its identifier
     * @return the activity, or empty when none does
     */
    public Optional<Place> place(String review) {
        return projects.stream().flatMap(project -> project.activities().stream()
                .filter(activity -> activity.reviews().contains(review)).map(activity -> new Place(project, activity)))
                .findFirst();
    }

    /**
     * The dual review a kourier belongs to.
     *
     * @param kourier its UUID
     * @return the dual review, or empty when it is in none
     */
    public Optional<DualReview> reviewOf(String kourier) {
        return reviews.stream().filter(one -> one.kouriers().contains(kourier)).findFirst();
    }

    /**
     * Why a kourier cannot be put into a dual review, or be needed by an activity itself.
     *
     * @param kourier its UUID
     * @param review  the identifier of the dual review it is wanted for; empty for an activity
     * @return why, in a sentence; empty when it can
     */
    public String taken(String kourier, String review) {
        Optional<DualReview> held = reviewOf(kourier).filter(one -> !one.id().equals(review));
        if (review.isEmpty()) {
            return held.map(one -> "This is a kourier of the dual review \"" + one.item() + "\". An activity waits for the whole dual"
                    + " review, which is set on the page Dual review.").orElse("");
        }
        return held.map(one -> "It belongs to the dual review \"" + one.item() + "\".")
                .or(() -> projects.stream().flatMap(project -> project.activities().stream())
                        .filter(one -> one.kouriers().stream().anyMatch(need -> need.kourier().equals(kourier))).findFirst()
                        .map(one -> "The activity \"" + one.name() + "\" waits for this kourier itself. Take it out there first."))
                .orElse("");
    }

    /**
     * Why an activity cannot wait for one thing more.
     *
     * @param project  the identifier of its project
     * @param activity its identifier
     * @return why, in a sentence; empty when it can
     */
    public String closed(String project, String activity) {
        return project(project).flatMap(one -> one.activity(activity)).map(one -> one.doneAt().isPresent()
                ? "Somebody said that the activity \"" + one.name() + "\" is done. Say first that it is not." : "")
                .orElse("The activity is no longer there. Choose another one.");
    }

    /**
     * Every kourier that is named here.
     *
     * @return their UUIDs
     */
    public Set<String> kouriers() {
        Set<String> all = new LinkedHashSet<>();
        projects.forEach(project -> project.activities().forEach(activity -> activity.kouriers()
                .forEach(need -> all.add(need.kourier()))));
        reviews.forEach(review -> all.addAll(review.kouriers()));
        return all;
    }

    /**
     * The same book with a project added, or put in the place of the one with its identifier.
     *
     * @param one the project
     * @return the book
     */
    public Book with(Project one) {
        List<Project> now = new ArrayList<>(projects);
        for (int i = 0; i < now.size(); i++) {
            if (now.get(i).id().equals(one.id())) {
                now.set(i, one);
                return new Book(now, reviews, people);
            }
        }
        now.add(one);
        return new Book(now, reviews, people);
    }

    /**
     * The same book with a dual review added, or put in the place of the one with its identifier.
     *
     * @param one the dual review
     * @return the book
     */
    public Book with(DualReview one) {
        List<DualReview> now = new ArrayList<>(reviews);
        for (int i = 0; i < now.size(); i++) {
            if (now.get(i).id().equals(one.id())) {
                now.set(i, one);
                return new Book(projects, now, people);
            }
        }
        now.add(one);
        return new Book(projects, now, people);
    }

    /**
     * The same book with a dual review needed by one activity and by no other.
     *
     * @param review  the identifier of the dual review
     * @param project the identifier of the activity's project; empty for no activity
     * @param wanted  the identifier of the activity
     * @return the book
     */
    public Book neededBy(String review, String project, String wanted) {
        List<Project> now = new ArrayList<>();
        for (Project one : projects) {
            Project changed = one;
            for (ProjectActivity activity : one.activities()) {
                boolean has = activity.reviews().contains(review);
                boolean should = one.id().equals(project) && activity.id().equals(wanted);
                if (has != should) {
                    List<String> reviews = new ArrayList<>(activity.reviews());
                    if (should) {
                        reviews.add(review);
                    } else {
                        reviews.remove(review);
                    }
                    changed = changed.with(activity.withReviews(reviews));
                }
            }
            now.add(changed);
        }
        return new Book(now, reviews, people);
    }

    /**
     * The same book without a project and its dual reviews.
     *
     * @param id its identifier
     * @return the book
     */
    public Book withoutProject(String id) {
        Set<String> gone = new HashSet<>();
        project(id).ifPresent(one -> one.activities().forEach(activity -> gone.addAll(activity.reviews())));
        return new Book(projects.stream().filter(one -> !one.id().equals(id)).toList(),
                reviews.stream().filter(one -> !gone.contains(one.id())).toList(), people);
    }

    /**
     * The same book without an activity and its dual reviews.
     *
     * @param project the identifier of its project
     * @param id      its identifier
     * @return the book
     */
    public Book withoutActivity(String project, String id) {
        Optional<Project> held = project(project);
        Set<String> gone = new HashSet<>();
        held.flatMap(one -> one.activity(id)).ifPresent(activity -> gone.addAll(activity.reviews()));
        List<Project> now = projects.stream().map(one -> one.id().equals(project) ? one.without(id) : one).toList();
        return new Book(now, reviews.stream().filter(one -> !gone.contains(one.id())).toList(), people);
    }

    /**
     * The same book without a dual review.
     *
     * @param id its identifier
     * @return the book
     */
    public Book withoutReview(String id) {
        Book none = neededBy(id, "", "");
        return new Book(none.projects(), reviews.stream().filter(one -> !one.id().equals(id)).toList(), people);
    }

    /**
     * The same book with other names for who answers where.
     *
     * @param now who answers where
     * @return the book
     */
    public Book with(People now) {
        return new Book(projects, reviews, now);
    }
}
