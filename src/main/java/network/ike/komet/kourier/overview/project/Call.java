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

import network.ike.komet.kourier.overview.model.Hindrance;
import network.ike.komet.kourier.overview.model.StationReading;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One thing to do next so that projects go on: whom to ask, for what, and what waits for it. All that waits for one
 * person and one task is one line, however many activities need it.
 *
 * @param kind     what sort of thing it is
 * @param who      who can take it on
 * @param what     what is waited for from them
 * @param count    how many kouriers, dual reviews or activities wait for it
 * @param longest  how long the longest of those has waited; empty where nothing tells
 * @param usual    how long it usually takes, in words; empty when that is not known
 * @param holds    the activities that wait for it, first the one that has the nearest due day
 * @param late     whether that day has passed
 * @param due      the nearest due day of those and of what comes after them; empty when there is none
 * @param dueOf    the activity that has that day
 * @param kouriers the kouriers it is about
 */
public record Call(Kind kind, String who, String what, int count, Optional<Duration> longest, String usual, List<Held> holds,
                   boolean late, Optional<LocalDate> due, Optional<Held> dueOf, Set<String> kouriers) {

    /** What sort of thing is to be done. */
    public enum Kind {
        /** Something is stuck, and somebody has to put it right. */
        STUCK,
        /** A station was not read, and a person may be waited for there. */
        STATION,
        /** A person is waited for. */
        PERSON,
        /** Whoever leads the project has to do something. */
        LEAD
    }

    /**
     * An activity that waits.
     *
     * @param project  the identifier of its project
     * @param activity its identifier
     * @param name     its name and its project's
     */
    public record Held(String project, String activity, String name) {
    }

    /**
     * All that is to be done next.
     *
     * @param calls      the lines, what is most pressing first
     * @param onTheirWay how many more things wait for somebody, and not yet long enough for a line
     */
    public record Next(List<Call> calls, int onTheirWay) {

        /** Copies the lines. */
        public Next {
            calls = List.copyOf(calls);
        }
    }

    /** How long a wait must have lasted before it is worth a line, however short the usual one is: a night is no delay. */
    private static final Duration NIGHT = Duration.ofDays(1);
    /** How long it must have lasted where too few waits are over to say what is usual. */
    private static final Duration LONG = Duration.ofDays(3);
    /** How many must be over to say what is usual. */
    static final int ENOUGH = 3;
    /** From how many days before its due day on an activity's waits are all worth a line. */
    static final int SOON = 3;

    /** Copies the lists. */
    public Call {
        holds = List.copyOf(holds);
        kouriers = Set.copyOf(kouriers);
    }

    /** What makes one line of several. */
    private record Key(Kind kind, String who, String what, String usual) {
    }

    /** What was gathered for one line. */
    private static final class Line {
        private final Set<String> parts = new LinkedHashSet<>();
        private final Set<String> kouriers = new LinkedHashSet<>();
        private final Map<String, Held> holds = new LinkedHashMap<>();
        private Duration longest;
        private boolean worthIt;
        private int behind;
        private LocalDate due;
        private Held dueOf;
    }

    /** The lines of some projects, while they are gathered. */
    private static final class Gathering {
        private final Board board;
        private final Map<Work.Task, Work.Usual> usual = new java.util.EnumMap<>(Work.Task.class);
        private final Map<Key, Line> lines = new LinkedHashMap<>();
        private final Set<String> awaited;
        private ProjectNow project;
        private ActivityNow activity;
        private LocalDate today;

        Gathering(Board board) {
            this.board = board;
            awaited = board.overview().stations().stream().filter(StationReading::awaited).map(station -> station.station().station())
                    .collect(Collectors.toSet());
            List<Work> work = Work.of(board);
            for (Work.Task task : Work.Task.values()) {
                usual.put(task, Work.Usual.of(work, task));
            }
        }

        void add(Kind kind, String who, String what, String part, Optional<String> kourier, Optional<Duration> length, Optional<Work.Task> task) {
            Work.Usual known = task.map(usual::get).orElse(null);
            Line line = lines.computeIfAbsent(new Key(kind, who, what, known == null ? "" : words(known)), key -> new Line());
            line.parts.add(part);
            kourier.ifPresent(line.kouriers::add);
            line.holds.putIfAbsent(activity.activity().id(), held(activity.activity()));
            length.filter(one -> line.longest == null || one.compareTo(line.longest) > 0).ifPresent(one -> line.longest = one);
            line.behind = Math.max(line.behind, activity.behind());
            activity.due().filter(day -> line.due == null || day.isBefore(line.due) || day.equals(line.due)
                    && activity.soonest().equals(Optional.of(activity.activity()))).ifPresent(day -> {
                        line.due = day;
                        line.dueOf = held(activity.soonest().orElseThrow());
                    });
            line.worthIt |= kind != Kind.PERSON || soon() || length.filter(one -> known == null || long_(one, known)).isPresent();
        }

        private Held held(ProjectActivity one) {
            return new Held(project.project().id(), one.id(), one.name() + " (" + project.project().name() + ")");
        }

        private boolean soon() {
            return activity.due().filter(day -> !day.isAfter(activity.today().plusDays(SOON))).isPresent();
        }

        private static boolean long_(Duration length, Work.Usual usual) {
            return usual.over() < ENOUGH ? length.compareTo(LONG) > 0
                    : length.compareTo(NIGHT) > 0 && length.compareTo(usual.middle().orElseThrow().multipliedBy(2)) > 0;
        }

        /** How long it usually takes. Where more wait than were answered, those answered are the quick ones. */
        private static String words(Work.Usual usual) {
            if (usual.over() == 0) {
                return "None is over yet";
            }
            String middle = network.ike.komet.kourier.overview.model.Lengths.of(usual.middle().orElseThrow());
            return usual.over() < usual.going() ? usual.over() + " over, " + usual.going() + " wait"
                    : middle + "  (" + usual.over() + ")";
        }

        /** One kourier that something waits for. */
        void kourier(KourierNow now, Work.Task task) {
            Optional<String> kourier = Optional.of(now.kourier());
            switch (now.what()) {
                case ASKED, CARRY -> add(Kind.PERSON, now.stations().isEmpty() ? "A person" : now.stations().stream().sorted()
                        .map(board.book().people()::who).collect(Collectors.joining(" or ")),
                        (now.what() == KourierNow.What.CARRY ? Work.Task.CARRY : task).label(), now.kourier(), kourier, board.length(now),
                        Optional.of(now.what() == KourierNow.What.CARRY ? Work.Task.CARRY : task));
                case STUCK -> {
                    if (now.spent()) {                              // whoever runs the stations can do nothing about it
                        add(Kind.LEAD, "You", task == Work.Task.REVIEW ? "Ask for another review: a message can take no answer any more"
                                : "Change what needs a kourier that can take nothing more", now.kourier(), kourier, board.length(now), Optional.empty());
                        return;
                    }
                    Hindrance.Kind why = now.stuck().orElseThrow();
                    boolean stopped = why == Hindrance.Kind.STATION_STOPPED;
                    add(Kind.STUCK, stopped ? now.tracked().orElseThrow().stations() : "Whoever runs the stations",
                            stopped ? "Not running" : why.label(), now.kourier(), kourier, board.length(now), Optional.empty());
                }
                case NOT_READ -> away(now, now.stations().isEmpty() ? "Was not read, so it is not known where they are"
                        : "Was not read. A person was waited for there when it last was");
                case NOT_FOUND -> add(Kind.LEAD, "You", "Change what needs a kourier that no station has", now.kourier(), Optional.empty(),
                        Optional.empty(), Optional.empty());
                case NO_RESULT -> add(Kind.LEAD, "You", "Change what needs a kourier that was dismissed, deferred or delegated",
                        now.kourier(), kourier, Optional.empty(), Optional.empty());
                case SERVICES, FINISHED -> { }
            }
        }

        /** A station that was not read. Of one that is still being read nothing is to be said yet. */
        private void away(KourierNow now, String what) {
            String stations = now.missing().stream().filter(name -> !awaited.contains(name)).sorted().collect(Collectors.joining(", "));
            if (!stations.isEmpty()) {
                add(Kind.STATION, stations, what, now.kourier(), Optional.of(now.kourier()), board.length(now), Optional.empty());
            }
        }

        void review(ReviewNow review) {
            String id = review.review().id();
            switch (review.state()) {
                case IN_REVIEW -> {
                    for (Optional<KourierNow> part : List.of(review.first(), review.second())) {
                        if (part.isEmpty()) {
                            add(Kind.LEAD, "You", "Ask for a review, or choose the message that did", id, Optional.empty(), Optional.empty(),
                                    Optional.empty());
                        } else if (!part.get().over() && !review.conceals(part.get())) {
                            kourier(part.get(), Work.Task.REVIEW);
                        } else if (!review.quiet() && part.get().untold()) {
                            away(part.get(), "Was not read, so two reviews that are in cannot be compared yet");
                        }
                    }
                }
                case TO_ADJUDICATE -> {
                    if (review.adjudicator().isEmpty()) {
                        add(Kind.LEAD, "You", "Ask somebody to adjudicate", id, review.adjudication().filter(one -> one.tracked().isPresent())
                                .map(KourierNow::kourier), board.unasked(review), Optional.empty());
                    } else {
                        kourier(review.adjudicator().get(), Work.Task.ADJUDICATION);
                    }
                }
                case NOT_COMPARED -> add(Kind.LEAD, "You", "Ask for another review: two cannot be compared", id, Optional.empty(),
                        board.unreviewed(review), Optional.empty());
                case SAME, ADJUDICATED, OUTSIDE -> { }
            }
        }

        void project(ProjectNow of) {
            project = of;
            for (ActivityNow one : of.activities()) {
                activity = one;
                today = one.today();
                if (one.state() == ActivityNow.State.DONE || one.state() == ActivityNow.State.WAITS) {
                    continue;
                }
                if (one.activity().byHand()) {
                    add(Kind.LEAD, one.activity().doer().isEmpty() ? "You" : one.activity().doer(), "Do by hand: " + one.activity().name(),
                            one.activity().id(), Optional.empty(), Optional.empty(), Optional.empty());
                }
                for (ActivityNow.NeedNow need : one.needs()) {
                    if (!need.secret() && !need.over()) {
                        kourier(need.now(), Work.Task.DECISION);
                    }
                }
                one.reviews().forEach(this::review);
            }
        }
    }

    /**
     * What is to be done next for some projects.
     *
     * @param board    all that was worked out
     * @param projects the projects
     * @return the lines
     */
    public static Next next(Board board, List<ProjectNow> projects) {
        Gathering gathering = new Gathering(board);
        projects.forEach(gathering::project);
        record Told(Call call, int behind) {
        }
        List<Told> told = new ArrayList<>();
        Set<String> others = new LinkedHashSet<>();
        gathering.lines.forEach((key, line) -> {
            if (!line.worthIt) {
                others.addAll(line.parts);
                return;
            }
            List<Held> holds = new ArrayList<>(line.holds.values());
            if (line.dueOf != null && holds.remove(line.dueOf)) {
                holds.addFirst(line.dueOf);                         // only some are shown, and the due day is that one's
            }
            told.add(new Told(new Call(key.kind(), key.who(), key.what(), line.parts.size(), Optional.ofNullable(line.longest), key.usual(),
                    holds, line.due != null && line.due.isBefore(gathering.today),
                    Optional.ofNullable(line.due), Optional.ofNullable(line.dueOf), line.kouriers), line.behind));
        });
        told.sort(Comparator.comparing((Told one) -> !one.call().late())
                .thenComparing(one -> one.call().due().orElse(LocalDate.MAX))
                .thenComparing(Told::behind, Comparator.reverseOrder())
                .thenComparing(one -> one.call().longest().orElse(Duration.ZERO), Comparator.reverseOrder())
                .thenComparing(one -> one.call().kind()));
        return new Next(told.stream().map(Told::call).toList(), others.size());
    }
}
