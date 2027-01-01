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

import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fleets made by chance, in which only the answer of one reviewer differs. What the card shows must not differ then. Each
 * is read three times: once with all stations, so that the card knows who was asked, and then with some away. The lab may
 * ask the services again on its own review. Once it has answered that too, both are in and all is told. What was seen at first may be from a card that kept less of it.
 */
class HiddenAnswersTest {

    private static final List<String> STATIONS = List.of("desk", "lab", "clinic", "ward");
    private static final int FLEETS = 400;

    /** The first review is with the lab, and the second with the clinic. Only what the clinic does is given. */
    private static String told(long seed, String does, Optional<String> reviewer) {
        Random chance = new Random(seed);
        Fleet fleet = new Fleet(STATIONS.toArray(String[]::new));
        fleet.asked("other", "ward", 12).decided(9, "Archive mail");
        double days = 1 + chance.nextInt(8);
        Fleet.Kourier mine = chance.nextInt(4) == 0 ? fleet.arrived("a1", "lab", 0.01) : fleet.asked("a1", "lab", 1 + chance.nextInt(8));
        Fleet.Kourier other = fleet.asked("a2", "clinic", days);
        for (String station : STATIONS) {
            if (!station.equals("lab") && chance.nextInt(4) == 0) {
                mine.also(station);
            }
            if (!station.equals("clinic") && chance.nextInt(4) == 0) {
                other.also(station);
            }
        }
        for (String station : STATIONS) {
            if (!station.equals("clinic") && chance.nextInt(4) == 0) {
                other.unaware(station);
            }
        }
        Book book = new Book(List.of(new Project("p", "Pilot", List.of(new ProjectActivity("x", "Activity", Optional.empty(), Set.of(), List.of(),
                List.of("a"), "", Optional.empty())))), List.of(new DualReview("a", "Item", List.of("a1"), List.of("a2"), List.of(), Fleet.ago(30),
                        Optional.empty())), new People(Map.of(), Optional.of(reviewer.map(Set::of).orElse(Set.of()))));
        StringBuilder all = new StringBuilder();
        Seen seen = Seen.NOTHING;
        String mineDoes = List.of("nothing", "nothing", "again").get(chance.nextInt(3));
        boolean older = chance.nextInt(3) == 0;
        for (int reading = 0; reading < 3; reading++) {
            if (reading == 1) {
                answer(mine, days * 0.6, mineDoes);
                answer(other, days * 0.5, does);
            }
            Set<String> away = new HashSet<>();
            for (String station : STATIONS) {
                // Who was asked at a station that was never read since the card was first opened can only be guessed.
                if (reading > 0 && chance.nextInt(3) == 0) {
                    away.add(station);
                    fleet.away(station);
                }
            }
            Board board = Board.of(fleet.overview(), book, seen, ZoneOffset.UTC);
            if (reading > 0) {
                all.append(reviewer.isPresent() ? BoardTest.shown(board) : BoardTest.all(board)).append("\n");
            }
            seen = older && reading == 0 ? keptLess(board.seen(seen)) : board.seen(seen);
            away.forEach(fleet::back);
        }
        return all.toString();
    }

    /** What a card kept that did not yet keep who was ever asked, and who answered. */
    private static Seen keptLess(Seen seen) {
        return new Seen(seen.kouriers().entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, one -> new Seen.OfKourier(
                one.getValue().decidedAt(), one.getValue().finishedAt(), one.getValue().askedAt(), one.getValue().askedSince(),
                one.getValue().readAt(), one.getValue().answeredAt(), Set.of(), Set.of(), one.getValue().over()))), seen.reviews());
    }

    private static void answer(Fleet.Kourier kourier, double days, String does) {
        switch (does) {
            case "nothing" -> { }
            case "dismiss" -> kourier.dismissed(days);
            case "again" -> kourier.asksAgain(days);
            default -> kourier.decided(days, does);
        }
    }

    /** Whoever leads knows that the review is in, and not what was answered. */
    @Test
    void whoLeadsIsToldTheSameWhateverWasAnswered() {
        for (long seed = 0; seed < FLEETS; seed++) {
            String first = told(seed, "Archive mail", Optional.empty());
            for (String does : List.of("Mark as junk", "Defer mail", "dismiss")) {
                assertEquals(first, told(seed, does, Optional.empty()), "fleet " + seed + ", " + does);
            }
        }
    }

    /** The other reviewer is not told that it is in either. */
    @Test
    void aReviewerIsToldTheSameWhetherTheOtherAnsweredOrNot() {
        boolean some = false;
        for (long seed = 0; seed < FLEETS; seed++) {
            String nothing = told(seed, "nothing", Optional.of("lab"));
            some |= nothing.contains("a1");
            for (String does : List.of("Archive mail", "Mark as junk", "dismiss", "again")) {
                assertEquals(nothing, told(seed, does, Optional.of("lab")), "fleet " + seed + ", " + does);
            }
        }
        assertTrue(some, "a reviewer is told of their own");
    }
}
