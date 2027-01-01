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
package network.ike.komet.kourier.overview;

import network.ike.komet.kourier.overview.model.Hindrance;
import network.ike.komet.kourier.overview.model.Lengths;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.project.Board;
import network.ike.komet.kourier.overview.project.KourierNow;
import network.ike.komet.kourier.overview.project.ReviewNow;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** Where the kouriers and the dual reviews of projects are, in the words a person reads. */
final class Told {

    /** Said of the other review of an item whose one review is the person's own. */
    static final String CONCEALED = "Not told";
    /** Said where the book names no kourier. Somebody may have been asked all the same. */
    static final String NONE = "No kourier chosen";

    /**
     * Two lines of words.
     *
     * @param first  what is read first
     * @param second what is said under it; empty when nothing is
     */
    record Lines(String first, String second) {
    }

    /**
     * A wait.
     *
     * @param whom   for whom it is
     * @param length how long it has lasted; empty where nothing tells
     */
    record Waits(String whom, Optional<Duration> length) {
    }

    private Told() {
    }

    /** The names of those a kourier was given to. */
    static String whose(KourierNow now, Board board) {
        return now.whose().stream().sorted().map(board.book().people()::place).distinct().collect(Collectors.joining(" or "));
    }

    private static String lasted(KourierNow now, Board board) {
        return now.since().map(since -> Lengths.of(Duration.between(since, board.overview().at()))).orElse("");
    }

    private static String time(Optional<Instant> at, Board board) {
        return at.map(when -> " " + Say.time(when, board.overview().at())).orElse("");
    }

    /** Why it is not known where a kourier is. */
    private static String unread(KourierNow now, Board board) {
        if (board.overview().stations().isEmpty() || board.overview().stations().stream().anyMatch(StationReading::awaited)) {
            return "The stations are being read";
        }
        List<String> missing = now.missing().stream().sorted().toList();
        return missing.isEmpty() ? "Its way was not read" : String.join(", ", missing) + (missing.size() == 1 ? " was" : " were") + " not read";
    }

    private static String stuck(KourierNow now) {
        return now.stuck().map(Hindrance.Kind::label).orElse("");
    }

    /** Who was asked. That nobody was yet is said only where the way of the kourier tells so. */
    private static String name(KourierNow now, Board board) {
        String who = whose(now, board);
        if (who.isEmpty() && !now.over()) {                         // somebody was asked, and the services go on
            who = now.asked().stream().sorted().map(board.book().people()::place).distinct().collect(Collectors.joining(" or "));
        }
        return !who.isEmpty() ? who : (now.what() == KourierNow.What.SERVICES || now.what() == KourierNow.What.STUCK) && !now.given()
                ? "Not given to a person yet" : "Not known who";
    }

    /** Where a kourier is that an activity needs. */
    static String need(KourierNow now, Board board) {
        String who = whose(now, board);
        return switch (now.what()) {
            case ASKED -> "Waits for " + (who.isEmpty() ? "a person" : who) + ", " + lasted(now, board);
            case CARRY -> "Decided" + (now.decision().isEmpty() ? "" : ": " + now.decision()) + ". Not carried out, " + lasted(now, board);
            case SERVICES -> "With the services, " + lasted(now, board);
            case STUCK -> "Stuck. " + stuck(now);
            case FINISHED -> "Decided" + (now.decision().isEmpty() ? "" : ": " + now.decision()) + ", and carried out";
            case NO_RESULT -> nothing(now) + ", so nothing comes of it here";
            case NOT_READ -> (now.decidedAt().isPresent() ? "Decided. Whether it was carried out is not known. " : "Not known. ")
                    + unread(now, board) + (who.isEmpty() || now.decidedAt().isPresent() ? "" : ". " + who + " was waited for there");
            case NOT_FOUND -> "No station has it";
        };
    }

    /** One of the two reviews: by whom, and whether it is in. What was answered is told only when both are. */
    static Lines review(Optional<KourierNow> part, ReviewNow review, Board board) {
        if (part.isEmpty()) {
            return new Lines(NONE, "");
        }
        KourierNow now = part.get();
        if (review.conceals(now)) {
            // The same words whoever was asked for it, for that can change with an answer of somebody else.
            return new Lines(CONCEALED, "until both are in, or you answer it");
        }
        String name = name(now, board);
        if (now.over()) {
            return new Lines(name, review.quiet() ? "Is in" : now.decidedAt().isEmpty() ? nothing(now) : now.decision().isEmpty() ? "Is in" : now.decision());
        }
        return new Lines(name, open(now, board));
    }

    /** What the third person was asked, and what came of it. */
    static Lines adjudication(ReviewNow review, Board board) {
        if (review.adjudication().isEmpty()) {
            return new Lines(NONE, "");
        }
        KourierNow now = review.adjudication().get();
        String name = name(now, board);
        if (now.over()) {
            return new Lines(name, now.decidedAt().isEmpty() ? nothing(now) : now.decision().isEmpty() ? "Has decided" : now.decision());
        }
        return new Lines(name, open(now, board));
    }

    /** What a person did who gave no answer. */
    private static String nothing(KourierNow now) {
        return now.what() != KourierNow.What.NO_RESULT ? "Gave no result"
                : now.tracked().map(one -> one.listing().decision()).filter(what -> !what.isEmpty()).orElse("Dismissed it");
    }

    private static String open(KourierNow now, Board board) {
        return switch (now.what()) {
            case ASKED -> "Asked " + lasted(now, board) + " ago";
            case SERVICES -> "With the services, " + lasted(now, board);
            case STUCK -> "Stuck. " + stuck(now);
            case NOT_READ -> unread(now, board);
            case NOT_FOUND -> "No station has it";
            case CARRY, FINISHED, NO_RESULT -> "";
        };
    }

    /** What stands for the item, or how it came to its state. */
    static String outcome(ReviewNow review) {
        if (review.points().isEmpty() || review.points().getFirst().outcome().isEmpty()) {
            return "";
        }
        String as = review.points().getFirst().as();
        return review.points().getFirst().outcome() + (review.state() == ReviewNow.State.ADJUDICATED && !as.isEmpty() ? ", " + as : "");
    }

    /** All that a dual review waits for. */
    static List<Waits> waits(ReviewNow review, Board board) {
        List<Waits> waits = new ArrayList<>();
        switch (review.state()) {
            case IN_REVIEW -> {
                for (Optional<KourierNow> part : List.of(review.first(), review.second())) {
                    if (part.isEmpty()) {
                        waits.add(new Waits("You: ask or choose one", Optional.empty()));
                    } else if (!part.get().over() && !review.conceals(part.get())) {
                        waits.add(wait(part.get(), board));
                    } else if (!review.quiet() && part.get().untold()) {
                        waits.add(new Waits(unread(part.get(), board), Optional.empty()));
                    }
                }
            }
            case TO_ADJUDICATE -> waits.add(review.adjudicator().map(one -> wait(one, board))
                    .orElseGet(() -> new Waits("You: ask a third", board.unasked(review))));
            case NOT_COMPARED -> waits.add(new Waits("You: ask again", board.unreviewed(review)));
            case SAME, ADJUDICATED, OUTSIDE -> { }
        }
        return waits;
    }

    private static Waits wait(KourierNow now, Board board) {
        String who = whose(now, board);
        String whom = switch (now.what()) {
            case SERVICES -> "The services";
            case STUCK -> now.spent() ? "You: ask again" : "Stuck. " + stuck(now);
            case NOT_FOUND -> "You: no station has it";
            case NOT_READ -> unread(now, board);
            default -> who.isEmpty() ? "A person" : who;
        };
        return new Waits(whom, board.length(now));
    }

    /** The longest of some waits. */
    static Optional<Duration> longest(List<Waits> waits) {
        return waits.stream().flatMap(one -> one.length().stream()).max(Duration::compareTo);
    }
}
