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

import network.ike.komet.kourier.overview.model.Doer;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.project.ActivityNow;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** Times and acts in the words a person reads. */
final class Say {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final DateTimeFormatter YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    private Say() {
    }

    /**
     * A time, as short as it can be told on the day it is read.
     *
     * @param at  the time
     * @param now the time it is read
     * @return such as "14:05" for today, "Dec 29, 14:05" for this year, and "Dec 29, 2025" for another
     */
    static String time(Instant at, Instant now) {
        ZonedDateTime local = at.atZone(ZoneId.systemDefault());
        LocalDate today = LocalDate.ofInstant(now, ZoneId.systemDefault());
        if (local.toLocalDate().equals(today)) {
            return TIME.format(local);
        }
        return (local.getYear() == today.getYear() ? DAY : YEAR).format(local);
    }

    /**
     * A day.
     *
     * @param day   the day
     * @param today the day it is
     * @return such as "Jan 4", and "Jan 4, 2028" for another year unless it is near
     */
    static String day(LocalDate day, LocalDate today) {
        return (day.getYear() == today.getYear() || Math.abs(ChronoUnit.DAYS.between(today, day)) < 180 ? DATE : YEAR).format(day);
    }

    /**
     * How an activity stands to its due day.
     *
     * @param one the activity
     * @return such as "due Jan 4", "due today", "2 days late"; empty when it is done or has no due day
     */
    static String due(ActivityNow one) {
        if (one.daysLeft().isEmpty()) {
            return "";
        }
        long left = one.daysLeft().getAsLong();
        return left < 0 ? count((int) -left, "day") + " late" : left == 0 ? "due today" : left == 1 ? "due tomorrow"
                : left <= 7 ? "due in " + left + " days" : "due " + day(one.activity().due().orElseThrow(), one.today());
    }

    /**
     * A number of things.
     *
     * @param count how many
     * @param one   what one of them is called; more of them have an s at the end
     * @return such as "1 kourier" or "3 kouriers"
     */
    static String count(int count, String one) {
        return count + " " + one + (count == 1 ? "" : "s");
    }

    /**
     * A number of things whose name has a plural of its own.
     *
     * @param count how many
     * @param one   what one of them is called
     * @param more  what more of them are called
     * @return such as "1 activity" or "3 activities"
     */
    static String count(int count, String one, String more) {
        return count + " " + (count == 1 ? one : more);
    }

    /**
     * What an empty list says. That there is nothing is said only when a station told so.
     *
     * @param overview what was read
     * @param nothing  the words for that there is nothing
     * @return those words, or why nothing is known
     */
    static String empty(Overview overview, String nothing) {
        if (overview.known()) {
            return nothing;
        }
        boolean goesOn = overview.at().equals(Overview.NOTHING.at())
                || overview.stations().stream().anyMatch(StationReading::awaited);
        return goesOn ? "The stations are being read." : "No station was read.";
    }

    /**
     * What a line of a trail tells, as a sentence.
     *
     * @param act the line
     * @return the sentence
     */
    static String act(Passage.Act act) {
        String who = act.by().orElse(Doer.UNKNOWN).label();
        String what = act.values().isEmpty() ? "" : String.join(", ", act.values());
        return switch (act.act()) {
            case "arrived" -> "The message arrived.";
            case "recommended" -> who + " recommended: " + what + ".";
            case "scored" -> who + " scored: " + what + ".";
            case "withdrew" -> who + " withdrew: " + what + ".";
            case "carried-out" -> who + " carried it out.";
            case "not-carried-out" -> who + " could not carry it out.";
            case "asked-person" -> "A person was asked to decide.";
            case "returned-choice" -> "The person's choice came back to be recorded.";
            case "asked-services" -> "The services were asked for another round.";
            case "decided" -> "Decided: " + what + ".";
            case "ended" -> "It ended with nothing decided.";
            case "chose" -> who + " picked from the list: " + what + ".";
            case "accepted" -> who + " accepted: " + what + ".";
            case "accepted-own-choice" -> "The person's choice was recorded.";
            case "asked-again" -> who + " asked the services again.";
            case "dismissed" -> who + " dismissed it.";
            case "marked-done" -> who + " marked it done.";
            case Passage.RESPONDED -> who + " responded.";
            case "moved" -> switch (act.listed()) {
                case "waiting" -> "It waits for a person from here on.";
                case "decided" -> "It waits to be carried out from here on.";
                case "finished" -> "It is finished.";
                case "stopped" -> "It stopped at its limit.";
                default -> "It moved to " + act.listed() + ".";
            };
            default -> who + ": " + act.act().replace('-', ' ') + (what.isEmpty() ? "." : ": " + what + ".");
        };
    }
}
