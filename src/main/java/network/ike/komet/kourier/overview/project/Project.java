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
 * A project: activities, some of which come after others.
 *
 * @param id         its identifier
 * @param name       its name, as a person typed it
 * @param activities the activities, in the order they were added
 */
public record Project(String id, String name, List<ProjectActivity> activities) {

    /** Copies the activities and refuses a project whose activities would wait for each other, or for none there is. */
    public Project {
        Objects.requireNonNull(id, "id");
        if (name.isBlank()) {
            throw new IllegalArgumentException("A project has no name.");
        }
        activities = List.copyOf(activities);
        Set<String> ids = new HashSet<>();
        for (ProjectActivity one : activities) {
            if (!ids.add(one.id())) {
                throw new IllegalArgumentException("Two activities have one identifier.");
            }
        }
        for (ProjectActivity one : activities) {
            if (!ids.containsAll(one.after())) {
                throw new IllegalArgumentException("The activity \"" + one.name() + "\" comes after one that is not there.");
            }
            if (reaches(activities, one.after(), one.id())) {
                throw new IllegalArgumentException("The activity \"" + one.name() + "\" waits for itself.");
            }
        }
    }

    /** Whether one activity is among those that some come after, directly or by way of others. */
    private static boolean reaches(List<ProjectActivity> all, Set<String> from, String wanted) {
        Set<String> seen = new HashSet<>();
        List<String> open = new ArrayList<>(from);
        while (!open.isEmpty()) {
            String id = open.removeLast();
            if (id.equals(wanted)) {
                return true;
            }
            if (seen.add(id)) {
                all.stream().filter(one -> one.id().equals(id)).forEach(one -> open.addAll(one.after()));
            }
        }
        return false;
    }

    /**
     * One activity.
     *
     * @param wanted its identifier
     * @return the activity, or empty when there is none
     */
    public Optional<ProjectActivity> activity(String wanted) {
        return activities.stream().filter(one -> one.id().equals(wanted)).findFirst();
    }

    /**
     * Whether activities would wait for each other if one came after some others.
     *
     * @param one   the identifier of the one
     * @param after the identifiers of the others
     * @return true when that cannot be
     */
    public boolean wouldWaitForItself(String one, Set<String> after) {
        return after.contains(one) || reaches(activities, after, one);
    }

    /**
     * The activities that come after one, directly or by way of others.
     *
     * @param one its identifier
     * @return the identifiers of those
     */
    public Set<String> behind(String one) {
        Set<String> behind = new LinkedHashSet<>();
        activities.stream().filter(other -> reaches(activities, other.after(), one)).forEach(other -> behind.add(other.id()));
        return behind;
    }

    /**
     * The same project with an activity added, or put in the place of the one with its identifier.
     *
     * @param one the activity
     * @return the project
     */
    public Project with(ProjectActivity one) {
        List<ProjectActivity> now = new ArrayList<>(activities);
        for (int i = 0; i < now.size(); i++) {
            if (now.get(i).id().equals(one.id())) {
                now.set(i, one);
                return new Project(id, name, now);
            }
        }
        now.add(one);
        return new Project(id, name, now);
    }

    /**
     * The same project without an activity. No other comes after it any more.
     *
     * @param gone its identifier
     * @return the project
     */
    public Project without(String gone) {
        List<ProjectActivity> now = new ArrayList<>();
        for (ProjectActivity one : activities) {
            if (!one.id().equals(gone)) {
                Set<String> after = new LinkedHashSet<>(one.after());
                now.add(after.remove(gone) ? one.withAfter(after) : one);
            }
        }
        return new Project(id, name, now);
    }

    /**
     * The same project under another name.
     *
     * @param now the name
     * @return the project
     */
    public Project named(String now) {
        return new Project(id, now, activities);
    }
}
