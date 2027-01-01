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

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One wait of a kourier: what it waited for, from when, and until when.
 *
 * @param stage   what it waited for
 * @param from    when the wait began
 * @param to      when it ended; empty while it lasts
 * @param endedBy who brought what it waited for; empty while it lasts, and for a wait that was broken
 *                off: a person's because the services wrote something more, the services' because the
 *                person answered once more, and any because the kourier used up its limit
 * @param start   what is known of its beginning
 */
public record Wait(Stage stage, Instant from, Optional<Instant> to, Optional<Doer> endedBy, Start start) {

    /** What is known of the time a wait began. */
    public enum Start {
        /** A clock's time. */
        KNOWN,
        /** The station does not give the time of the kernel's line, so it began at that time or later. */
        OR_LATER,
        /** The time the message was received. The station read it at that time or later. */
        RECEIVED
    }

    /** Refuses a wait with a part missing. */
    public Wait {
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(endedBy, "endedBy");
        Objects.requireNonNull(start, "start");
    }

    /**
     * How long the wait was, or has been so far.
     *
     * @param now the time it is
     * @return the time from its beginning to its end, or to now while it lasts; never less than nothing
     */
    public Duration length(Instant now) {
        Duration length = Duration.between(from, to.orElse(now));
        return length.isNegative() ? Duration.ZERO : length;
    }

    /**
     * The waits a kourier's trail tells of, in order. The last one has no end while the kourier
     * still waits.
     *
     * <p>A wait for the services ends when the kernel closed the round on what the last of them wrote,
     * and is put down to that service: the kernel closes a round in the pass that shows it complete.
     * Only a round in which no service wrote is put down to the kernel. Where the station does not give
     * the time of that either, nothing is known of how long it took, and there is no such wait. The first
     * one is there all the same, because it counts from when the message was received.
     *
     * <p>Once the kourier is decided, only the word that the decision was carried out, or another
     * decision, begins or ends a wait. A person may still answer the question at a second station, which
     * had not heard of the decision, and that takes the kourier back to nobody.
     *
     * <p>The person is waited for from the kernel's question on, also when the station listed the kourier
     * for them only later: another station's word that was on its way meanwhile comes between the two.
     *
     * <p>A service may write something while a person thinks, and the kernel then puts the kourier to
     * the person once more. That is the same wait: the person has been waited for since the first time.
     *
     * @param trail the trail
     * @return the waits; none for an empty trail
     */
    public static List<Wait> of(List<Passage.Act> trail) {
        List<Wait> waits = new ArrayList<>();
        Stage stage = null;
        Instant from = null;
        Start start = Start.KNOWN;
        Passage.Act wrote = null;                                   // the last word of a service in this wait
        Passage.Act asked = null;                                   // the question to a person, before the station lists it
        Passage.Act before = null;                                  // the last word of a service before that
        boolean over = false;                                       // the kourier is decided
        List<String> decision = List.of();
        for (Passage.Act act : trail) {
            boolean person = act.by().map(Doer::person).orElse(false);
            boolean moved = act.act().equals("moved");
            if (person && over && !act.act().equals("marked-done")) {
                continue;
            }
            Stage next;
            if (person) {
                next = switch (act.act()) {
                    case "asked-again" -> Stage.RECOMMEND;
                    case "marked-done" -> null;
                    default -> Stage.RECORD;
                };
            } else if (act.act().equals("arrived")) {
                next = Stage.RECOMMEND;
            } else if (moved) {
                next = switch (act.listed()) {
                    case "waiting" -> Stage.DECIDE;
                    case "decided" -> Stage.CARRY;
                    case "stopped" -> Stage.STOPPED;
                    default -> null;
                };
                over = next == Stage.CARRY || act.listed().equals("finished");
            } else {
                if (wrote == null || wrote.closesRound() || !act.closesRound()) {
                    wrote = act;
                }
                if (stage == Stage.RECOMMEND && asked == null && act.act().equals("asked-person")) {
                    asked = act;
                    before = wrote;
                }
                continue;
            }
            if (asked != null) {
                if (!untold(stage, start, before, asked)) {
                    waits.add(new Wait(stage, from, Optional.of(asked.at()), by(before), start));
                }
                stage = Stage.DECIDE;
                from = asked.at();
                start = asked.timed() ? Start.KNOWN : Start.OR_LATER;
            }
            // Another decision than the one before has to be carried out from then on.
            boolean goesOn = moved && next == stage && (next != Stage.CARRY || act.values().equals(decision));
            if (!goesOn) {
                if (stage != null && (person || !untold(stage, start, wrote, act))) {
                    waits.add(new Wait(stage, from, Optional.of(act.at()), !came(stage, person, next, wrote)
                            ? Optional.empty() : person ? act.by() : by(wrote), start));
                }
                stage = next;
                from = act.at();
                start = act.act().equals("arrived") ? Start.RECEIVED : act.timed() ? Start.KNOWN : Start.OR_LATER;
                decision = act.values();
            }
            wrote = null;
            asked = null;
        }
        if (stage != null) {
            waits.add(new Wait(stage, from, Optional.empty(), Optional.empty(), start));
        }
        return List.copyOf(waits);
    }

    /** Whether what a wait was for came, when a person or the kernel ended it. */
    private static boolean came(Stage stage, boolean person, Stage next, Passage.Act wrote) {
        return switch (stage) {
            case RECOMMEND -> !person && (next != Stage.STOPPED || wrote != null && wrote.act().equals("recommended"));
            case DECIDE -> person;
            case RECORD -> !person && (next == Stage.CARRY || next == null);
            // The kernel closes a kourier too, when the person dismisses it at a station that had not heard of the decision.
            case CARRY -> person && next == null;
            case STOPPED -> false;
        };
    }

    /** Whether nothing is known of how long a wait for the services took that a line of the kernel ended. */
    private static boolean untold(Stage stage, Start start, Passage.Act wrote, Passage.Act end) {
        return stage.whom() == Stage.For.SERVICES && start != Start.RECEIVED && !end.timed()
                && (wrote == null || wrote.closesRound());
    }

    private static Optional<Doer> by(Passage.Act wrote) {
        return Optional.of(wrote == null ? Doer.UNKNOWN : wrote.by().orElse(Doer.UNKNOWN));
    }
}
