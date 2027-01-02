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

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A kourier's way through its process, as a station tells it. It has nothing of the message.
 *
 * @param kourier  the kourier's UUID
 * @param process  the process it goes through
 * @param steps    each step, and what it is to the kourier
 * @param note     why the kourier stays where it is, in the station's words; empty when it does not
 * @param decision what was decided; empty when nothing was
 * @param word     the process's word for what was decided, such as {@code junk}; empty when the
 *                 station gives none
 * @param doneWord the station's word for the decision once a person carried it out, such as
 *                 {@code Replied}; an empty word when the station takes no such record on what was
 *                 decided, as for a deferred message; nothing when its software is too old to say
 * @param takesDone whether the station would take a person's word now that the decision was carried out;
 *                 nothing when its software is too old to say
 * @param trail    everything that was done to the kourier, in order; empty for a station whose
 *                 software is too old to tell it
 */
public record Passage(String kourier, ProcessText process, List<Step> steps, String note, String decision,
                      String word, Optional<String> doneWord, Optional<Boolean> takesDone, List<Act> trail) {

    /** The identifier of the step where the message arrives. */
    public static final String ARRIVES = "arrives";

    /** The identifier of the step where the services recommend. */
    public static final String RECOMMEND = "recommend";

    /** The identifier of the step where a person decides. */
    public static final String DECIDE = "decide";

    /** The identifier of the step where what was decided is done. */
    public static final String CARRY = "carry";

    /** The word for that a person did something that is not told. No station gives it. */
    public static final String RESPONDED = "responded";

    /** How a step stands at which a person's answer is there and was not settled on yet. */
    public static final String RECORDING = "recording";

    /** What a step is to a kourier. */
    public enum State {
        /** The kourier has been through the step. */
        DONE,
        /** The kourier is at the step now. */
        HERE,
        /** The kourier may come to the step yet. */
        AHEAD,
        /** The kourier went another way. */
        PASSED_BY,
        /** A word this program does not know. */
        OTHER;

        /**
         * Reads the word a station gives.
         *
         * @param word such as {@code passed-by}
         * @return the state, {@link #OTHER} for a word this program does not know
         */
        public static State of(String word) {
            for (State state : values()) {
                if (state.name().equalsIgnoreCase(word.replace('-', '_'))) {
                    return state;
                }
            }
            return OTHER;
        }
    }

    /**
     * One step as the kourier has it.
     *
     * @param id    the step's identifier in the process
     * @param state what the step is to the kourier
     * @param at    when it was done, where that is known
     * @param how   how a person decided at it, such as {@code chose}; empty when the station does not say
     */
    public record Step(String id, State state, Optional<Instant> at, String how) {

        /** Refuses a step with a part missing. */
        public Step {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(at, "at");
            Objects.requireNonNull(how, "how");
        }
    }

    /**
     * One line of the trail.
     *
     * @param at     when
     * @param act    the station's word for what was done, such as {@code chose}
     * @param timed  whether the time is sure to be a clock's. Where it is not, the line is the
     *               kernel's and has the time of the line before it, so what it tells happened at that
     *               time or later. Until 31 December 2026 the kernel took no time of day
     * @param by     who did it; empty for a move from one list into another
     * @param values the names of what the act names, such as the decision a person chose
     * @param listed the list the kourier moved into, such as {@code waiting}; empty for any other act
     */
    public record Act(Instant at, String act, boolean timed, Optional<Doer> by, List<String> values, String listed) {

        /** Copies the values and refuses a line with a part missing. */
        public Act {
            Objects.requireNonNull(at, "at");
            Objects.requireNonNull(act, "act");
            Objects.requireNonNull(by, "by");
            Objects.requireNonNull(listed, "listed");
            values = List.copyOf(values);
        }

        /**
         * Whether the line tells that the kernel closed a round on what others had written.
         *
         * @return true for the kernel's lines
         */
        public boolean closesRound() {
            return switch (act) {
                case "asked-person", "returned-choice", "asked-services", "decided", "ended" -> true;
                default -> false;
            };
        }
    }

    /** Copies the lists and refuses a passage with a part missing. */
    public Passage {
        Objects.requireNonNull(kourier, "kourier");
        Objects.requireNonNull(process, "process");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(word, "word");
        Objects.requireNonNull(doneWord, "doneWord");
        Objects.requireNonNull(takesDone, "takesDone");
        steps = List.copyOf(steps);
        trail = List.copyOf(trail);
    }

    /**
     * The same way with nothing in it of what was answered: the trail ends with the first answer, or with the decision, and
     * of what came later it has only that a person responded.
     *
     * @param over     whether the kourier is decided, or ended with nothing decided
     * @param services whether it is with the services again. An answer that is being recorded is at the step where the
     *                 person decides, and a question to the services at an earlier one, so all are shown at theirs
     * @return the way without the answer
     */
    Passage withoutAnswer(boolean over, boolean services) {
        List<Step> told = new ArrayList<>();
        boolean after = false;
        for (Step step : steps) {
            if (services) {
                told.add(new Step(step.id(), step.id().equals(ARRIVES) ? State.DONE : step.id().equals(RECOMMEND) ? State.HERE
                        : State.AHEAD, step.id().equals(ARRIVES) ? step.at() : Optional.empty(), ""));
                continue;
            }
            told.add(over && (after || step.id().equals(CARRY)) ? new Step(step.id(), State.AHEAD, Optional.empty(), "")
                    : new Step(step.id(), step.id().equals(DECIDE) && over ? State.DONE : step.state(), step.at(), ""));
            after |= step.id().equals(DECIDE);
        }
        List<Act> lines = new ArrayList<>();
        boolean answered = false;
        for (Act act : trail) {
            boolean person = act.by().map(Doer::person).orElse(false);
            // Without a person the services would have decided it, which no station lets them do today.
            answered |= person || act.act().equals("decided") || act.act().equals("ended");
            if (!answered) {
                lines.add(act);
            } else if (person && !act.act().equals("marked-done")) {
                lines.add(new Act(act.at(), RESPONDED, act.timed(), act.by(), List.of(), ""));
            }
        }
        return new Passage(kourier, process, told, "", "", "", Optional.empty(), Optional.empty(), lines);
    }

    /**
     * The step the kourier is at.
     *
     * @return the step, or empty when the kourier is through
     */
    public Optional<Step> here() {
        return steps.stream().filter(step -> step.state() == State.HERE).findFirst();
    }

    /**
     * One step.
     *
     * @param id its identifier
     * @return the step, or empty when the station does not give it
     */
    public Optional<Step> step(String id) {
        return steps.stream().filter(step -> step.id().equals(id)).findFirst();
    }

    /**
     * Whether the kourier stays where it is for good: it was decided on, what was decided is not done,
     * and the station takes no word that it was. A deferred or a delegated message is such a one.
     *
     * @return true when nobody can take it on; false also when the station does not say
     */
    public boolean notFollowed() {
        // A copy whose own kernel asked a person after the decision has the step to decide as the present one.
        return doneWord.filter(String::isEmpty).isPresent() && (here().filter(step -> step.id().equals(CARRY)).isPresent()
                || trail.stream().filter(act -> act.act().equals("moved")).reduce((first, last) -> last)
                        .filter(act -> act.listed().equals("decided")).isPresent());
    }

    /**
     * What the services recommend at a point of the trail: what they recommended before it and did not
     * withdraw. What was recommended before they were asked again counts until they have answered.
     *
     * @param lines how many lines of the trail to read
     * @return the names of the decisions
     */
    public List<String> recommended(int lines) {
        Set<String> recommended = new LinkedHashSet<>();
        boolean again = false;
        for (Act act : trail.subList(0, lines)) {
            switch (act.act()) {
                case "asked-again" -> again = true;
                case "recommended" -> {
                    if (again) {
                        recommended.clear();
                        again = false;
                    }
                    recommended.addAll(act.values());
                }
                case "withdrew" -> act.values().forEach(recommended::remove);
                default -> { }
            }
        }
        return List.copyOf(recommended);
    }
}
