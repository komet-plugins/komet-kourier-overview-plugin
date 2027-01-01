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

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Where a project is.
 *
 * @param project    the project
 * @param activities its activities, and where they are
 */
public record ProjectNow(Project project, List<ActivityNow> activities) {

    /** Copies the activities. */
    public ProjectNow {
        Objects.requireNonNull(project, "project");
        activities = List.copyOf(activities);
    }

    /**
     * How many activities are done.
     *
     * @return the number
     */
    public int done() {
        return (int) activities.stream().filter(one -> one.state() == ActivityNow.State.DONE).count();
    }

    /**
     * Where one activity is.
     *
     * @param id its identifier
     * @return where it is; empty when there is none
     */
    public Optional<ActivityNow> activity(String id) {
        return activities.stream().filter(one -> one.activity().id().equals(id)).findFirst();
    }

    /**
     * The activity that is not done and has the nearest due day.
     *
     * @return the activity; empty when none has a due day
     */
    public Optional<ActivityNow> nextDue() {
        return activities.stream().filter(one -> one.daysLeft().isPresent())
                .min(java.util.Comparator.comparingLong(one -> one.daysLeft().getAsLong()));
    }
}
