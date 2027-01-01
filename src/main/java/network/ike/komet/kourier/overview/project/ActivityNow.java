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

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Where an activity of a project is.
 *
 * @param activity the activity
 * @param state    where it is
 * @param needs    each kourier it needs, and where that is
 * @param reviews  the dual reviews it needs, and where they are
 * @param behind   how many activities that are not done come after it
 * @param today    the day it is
 * @param soonest  of the activity and those that come after it and are not done, the one with the nearest due day; empty
 *                 when none has one
 */
public record ActivityNow(ProjectActivity activity, State state, List<NeedNow> needs, List<ReviewNow> reviews, int behind,
                          LocalDate today, Optional<ProjectActivity> soonest) {

    /** Where an activity can be. */
    public enum State {
        /** All it needs is there, or a person said that it was done. */
        DONE("Done"),
        /** An activity it comes after is not done. */
        WAITS("Waits for other activities"),
        /** Something it needs cannot come as things are. */
        BLOCKED("Blocked"),
        /** What it needs is on its way. */
        GOING("On its way"),
        /** It needs no kourier, and nobody has said that it is done. */
        BY_HAND("To be done by hand");

        private final String label;

        State(String label) {
            this.label = label;
        }

        /**
         * The state's name, as a person reads it.
         *
         * @return the name
         */
        public String label() {
            return label;
        }
    }

    /**
     * A kourier an activity needs, and where it is.
     *
     * @param need    what is needed
     * @param now     where the kourier is
     * @param secret  whether the kourier is a review whose answer is not told yet, so nothing is told of it here
     */
    public record NeedNow(ProjectActivity.Need need, KourierNow now, boolean secret) {

        /**
         * Whether what is needed is there.
         *
         * @return true when it is
         */
        public boolean over() {
            return !secret && (need.finished() ? now.finishedAt().isPresent() : now.decidedAt().isPresent());
        }

        /**
         * Whether what is needed cannot come as things are.
         *
         * @return true when it cannot
         */
        public boolean blocked() {
            return !secret && !over() && (now.what() == KourierNow.What.STUCK || now.what() == KourierNow.What.NO_RESULT
                    || now.what() == KourierNow.What.NOT_FOUND);
        }
    }

    /** Copies the lists and refuses one with a part missing. */
    public ActivityNow {
        Objects.requireNonNull(activity, "activity");
        Objects.requireNonNull(state, "state");
        needs = List.copyOf(needs);
        reviews = List.copyOf(reviews);
        Objects.requireNonNull(today, "today");
        Objects.requireNonNull(soonest, "soonest");
    }

    /** Whether all an activity needs is there. */
    static boolean over(ProjectActivity activity, List<NeedNow> needs, List<ReviewNow> reviews) {
        return activity.byHand() ? activity.doneAt().isPresent()
                : needs.stream().allMatch(NeedNow::over) && reviews.stream().allMatch(review -> review.state().over());
    }

    /** Works out where an activity is, once it is known which others are done. */
    static ActivityNow of(Project project, ProjectActivity activity, List<NeedNow> needs, List<ReviewNow> reviews, Set<String> done,
                          LocalDate today) {
        State state;
        if (done.contains(activity.id())) {
            state = State.DONE;
        } else if (!done.containsAll(activity.after())) {
            state = State.WAITS;
        } else if (activity.byHand()) {
            state = State.BY_HAND;
        } else {
            state = needs.stream().anyMatch(NeedNow::blocked) || reviews.stream().anyMatch(ReviewNow::blocked) ? State.BLOCKED
                    : State.GOING;
        }
        List<ProjectActivity> behind = project.behind(activity.id()).stream().filter(id -> !done.contains(id))
                .flatMap(id -> project.activity(id).stream()).toList();
        Optional<ProjectActivity> soonest = java.util.stream.Stream.concat(java.util.stream.Stream.of(activity), behind.stream())
                .filter(one -> one.due().isPresent()).min(java.util.Comparator.comparing(one -> one.due().orElseThrow()));
        return new ActivityNow(activity, state, needs, reviews, behind.size(), today, state == State.DONE ? Optional.empty() : soonest);
    }

    /**
     * The nearest due day of the activity and of those that come after it and are not done.
     *
     * @return the day; empty when none has one
     */
    public Optional<LocalDate> due() {
        return soonest.flatMap(ProjectActivity::due);
    }

    /**
     * How many kouriers and dual reviews it needs.
     *
     * @return the number
     */
    public int parts() {
        return needs.size() + reviews.size();
    }

    /**
     * How many of those are over.
     *
     * @return the number
     */
    public int partsOver() {
        return (int) (needs.stream().filter(NeedNow::over).count() + reviews.stream().filter(review -> review.state().over()).count());
    }

    /**
     * How many of those are blocked.
     *
     * @return the number
     */
    public int partsBlocked() {
        return (int) (needs.stream().filter(NeedNow::blocked).count() + reviews.stream().filter(ReviewNow::blocked).count());
    }

    /**
     * How many days are left until its own due day. The number is negative once that day has passed.
     *
     * @return the number; empty when it is done or has no due day
     */
    public OptionalLong daysLeft() {
        return state == State.DONE || activity.due().isEmpty() ? OptionalLong.empty()
                : OptionalLong.of(ChronoUnit.DAYS.between(today, activity.due().get()));
    }

    /**
     * Whether its due day has passed and it is not done.
     *
     * @return true when it is late
     */
    public boolean late() {
        return daysLeft().isPresent() && daysLeft().getAsLong() < 0;
    }
}
