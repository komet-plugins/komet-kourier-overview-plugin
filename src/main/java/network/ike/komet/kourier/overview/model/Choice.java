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
import java.util.List;
import java.util.Objects;

/**
 * One answer a person gave, beside what the services recommended and what the process has a way for.
 *
 * <p>A person may accept a recommendation, or pick another decision from a list. The process has one
 * way on for all of the picks, and does not say which there are, so a pick is a change the person
 * made to the process. This record keeps the two questions apart: whether the pick was what the
 * services recommended, and whether the process names it.
 *
 * @param at          when the person answered
 * @param by          the person, told by their station
 * @param answer      what kind of answer it was
 * @param picked      the names of what the person picked, accepted, asked about or turned down
 * @param recommended the names of what the services recommended at that time
 * @param named       whether the process has a way of its own for the answer
 */
public record Choice(Instant at, Doer by, Answer answer, List<String> picked, List<String> recommended,
                     boolean named) {

    /** The kinds of answer. */
    public enum Answer {
        /** The person accepted a recommendation. */
        ACCEPTED("Accepted the recommendation"),
        /** The person picked a decision from the list themselves. */
        CHOSE("Picked from the list"),
        /** The person asked the services again. */
        ASKED_AGAIN("Asked the services again"),
        /** The person turned the recommendations down and closed the kourier. */
        DISMISSED("Dismissed");

        private final String label;

        Answer(String label) {
            this.label = label;
        }

        /**
         * The kind's name, as a person reads it.
         *
         * @return the name
         */
        public String label() {
            return label;
        }
    }

    /** Copies the lists and refuses a choice with a part missing. */
    public Choice {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(answer, "answer");
        picked = List.copyOf(picked);
        recommended = List.copyOf(recommended);
    }

    /**
     * Whether the person did something the process has no way of its own for.
     *
     * @return true for a pick from the list that the process does not name
     */
    public boolean outsideProcess() {
        return answer == Answer.CHOSE && !named;
    }

    /**
     * Whether the person decided on something the services had not recommended.
     *
     * @return true for a pick that none of the recommendations was for. It is false when there was
     *         no recommendation to differ from
     */
    public boolean against() {
        return answer == Answer.CHOSE && !recommended.isEmpty() && picked.stream().noneMatch(recommended::contains);
    }

    /**
     * What the answer is counted under: the pick itself for a pick, and the kind of answer for the
     * others.
     *
     * @return such as "Mark as junk" or "Accepted the recommendation"
     */
    public String countedAs() {
        return answer == Answer.CHOSE && !picked.isEmpty() ? String.join(", ", picked) : answer.label();
    }

    /**
     * The answers a kourier's passage tells of, in order.
     *
     * <p>A station with older software gives no trail. The one answer it does give, how the person
     * decided in the end, is then told without the recommendations it was given on.
     *
     * @param passage the passage
     * @return the answers
     */
    public static List<Choice> of(Passage passage) {
        if (passage.trail().isEmpty()) {
            return fromSteps(passage);
        }
        List<Choice> choices = new ArrayList<>();
        for (int line = 0; line < passage.trail().size(); line++) {
            Passage.Act act = passage.trail().get(line);
            if (act.by().isEmpty() || !act.by().get().person()) {
                continue;
            }
            Answer answer = answer(act.act());
            if (answer == null) {
                continue;
            }
            choices.add(new Choice(act.at(), act.by().get(), answer, act.values(), passage.recommended(line),
                    passage.process().names(Passage.DECIDE, words(answer, act.values(), passage))));
        }
        return List.copyOf(choices);
    }

    private static Answer answer(String act) {
        return switch (act) {
            case "accepted" -> Answer.ACCEPTED;
            case "chose" -> Answer.CHOSE;
            case "asked-again" -> Answer.ASKED_AGAIN;
            case "dismissed" -> Answer.DISMISSED;
            default -> null;                                        // such as marked-done, which answers nothing
        };
    }

    /** The words the process may have for an answer. */
    private static List<String> words(Answer answer, List<String> values, Passage passage) {
        return switch (answer) {
            case ASKED_AGAIN -> List.of("asked again");
            case DISMISSED -> List.of("dismissed");
            case ACCEPTED, CHOSE -> {
                List<String> words = new ArrayList<>(values);
                // The station's word is for what was decided in the end, which an earlier pick need not be.
                if (!passage.word().isEmpty() && values.contains(passage.decision())) {
                    words.add(passage.word());
                }
                yield words;
            }
        };
    }

    private static List<Choice> fromSteps(Passage passage) {
        return passage.step(Passage.DECIDE).filter(step -> step.at().isPresent() && !passage.decision().isEmpty())
                .map(step -> {
                    Answer answer = answer(step.how());
                    if (answer == null) {
                        return List.<Choice>of();
                    }
                    List<String> values = List.of(passage.decision());
                    return List.of(new Choice(step.at().get(), new Doer("", StationStatus.CURATOR, true), answer, values,
                            List.of(), passage.process().names(Passage.DECIDE, words(answer, values, passage))));
                }).orElse(List.of());
    }
}
