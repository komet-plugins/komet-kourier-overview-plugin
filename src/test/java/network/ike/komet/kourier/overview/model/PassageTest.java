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

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a kourier's way through its process tells: its waits, and what a person chose. */
class PassageTest {

    private static final Instant T = Instant.parse("2026-12-01T08:00:00Z");

    private static Instant min(long minutes) {
        return T.plus(Duration.ofMinutes(minutes));
    }

    @Test
    void aStationsAnswerIsReadWithTheNamesOfItsProcess() throws Exception {
        Passage passage = Answers.recorded("chose-junk");
        assertEquals("Person decides", passage.process().name(Passage.DECIDE));
        assertEquals("Decision is carried out", passage.process().name(Passage.CARRY));
        assertEquals("nothing-of-the-kind", passage.process().name("nothing-of-the-kind"));
        assertEquals(List.of("asked again", "dismissed"), passage.process().steps().get(Passage.DECIDE).ways());
        assertEquals(Passage.CARRY, passage.here().orElseThrow().id());
        assertEquals("Mark as junk", passage.decision());
        assertEquals("junk", passage.word());
        assertEquals(Optional.of("Done"), passage.doneWord());
        assertEquals(Optional.of(true), passage.takesDone());
        assertFalse(passage.notFollowed());
        assertEquals(10, passage.trail().size());
        assertEquals(new Doer("desk", "curator", true), passage.trail().get(4).by().orElseThrow());
    }

    @Test
    void aPickFromTheListIsNoStepOfTheProcess() throws Exception {
        List<Choice> choices = Choice.of(Answers.recorded("chose-junk"));
        assertEquals(1, choices.size(), "what the station wrote for the person afterwards is no second answer");
        Choice choice = choices.getFirst();
        assertEquals(Choice.Answer.CHOSE, choice.answer());
        assertEquals(List.of("Mark as junk"), choice.picked());
        assertEquals(List.of("Archive mail"), choice.recommended());
        assertTrue(choice.outsideProcess());
        assertTrue(choice.against());
        assertEquals("Mark as junk", choice.countedAs());
    }

    @Test
    void anAcceptedRecommendationIsNoChangeToTheProcess() throws Exception {
        Choice choice = Choice.of(Answers.recorded("accepted-archive")).getFirst();
        assertEquals(Choice.Answer.ACCEPTED, choice.answer());
        assertFalse(choice.outsideProcess());
        assertFalse(choice.against());
        assertEquals("Accepted the recommendation", choice.countedAs());
    }

    /** When the process comes to name a choice, the overview follows it with no change here. */
    @Test
    void aPickTheProcessNamesIsNotToldAsAChangeToIt() throws Exception {
        String named = Answers.json("chose-junk").replace("then carry otherwise",
                "then carry when \\\"junk\\\"\\n      then carry otherwise");
        Choice choice = Choice.of(StationAnswers.passage(named)).getFirst();
        assertTrue(choice.named());
        assertFalse(choice.outsideProcess());
        assertTrue(choice.against(), "it still is not what the services recommended");
        // Its neighbour, which the process does not name, is still a change.
        String other = Answers.json("chose-reply").replace("then carry otherwise",
                "then carry when \\\"junk\\\"\\n      then carry otherwise");
        assertTrue(Choice.of(StationAnswers.passage(other)).getFirst().outsideProcess());
    }

    @Test
    void askingAgainAndDismissingAreWaysTheProcessHas() throws Exception {
        Passage real = Answers.recorded("chose-junk");
        Passage passage = new Passage("k", real.process(), List.of(), "", "", "", Optional.empty(), Optional.empty(), List.of(
                Answers.act(T, "arrived", new Doer("desk", "mail-adapter", false)),
                Answers.act(min(1), "recommended", Answers.SCORING, "Archive mail"),
                Answers.moved(min(1), "waiting"),
                Answers.act(min(5), "asked-again", Answers.PERSON, "Archive mail"),
                Answers.act(min(6), "recommended", Answers.SCORING, "Reply needed"),
                Answers.moved(min(6), "waiting"),
                Answers.act(min(9), "dismissed", Answers.PERSON, "Reply needed"),
                Answers.moved(min(9), "finished")));
        List<Choice> choices = Choice.of(passage);
        assertEquals(List.of(Choice.Answer.ASKED_AGAIN, Choice.Answer.DISMISSED), choices.stream().map(Choice::answer).toList());
        assertTrue(choices.stream().allMatch(Choice::named));
        assertTrue(choices.stream().noneMatch(Choice::outsideProcess));
        assertEquals(List.of("Archive mail"), choices.get(0).recommended());
        assertEquals(List.of("Reply needed"), choices.get(1).recommended(),
                "what was recommended before the services were asked again counts no longer");
    }

    @Test
    void aPickOfWhatWasRecommendedIsAChangeToTheProcessAndNotAgainstTheServices() {
        Passage passage = Answers.passage("k", Answers.act(T, "recommended", Answers.SCORING, "Archive mail", "Reply needed"),
                Answers.act(min(1), "chose", Answers.PERSON, "Reply needed"));
        Choice choice = Choice.of(passage).getFirst();
        assertTrue(choice.outsideProcess());
        assertFalse(choice.against());
    }

    @Test
    void aWithdrawnRecommendationCountsNoLonger() {
        Passage passage = Answers.passage("k", Answers.act(T, "recommended", Answers.SCORING, "Archive mail"),
                Answers.act(min(1), "withdrew", Answers.SCORING, "Archive mail"),
                Answers.act(min(2), "chose", Answers.PERSON, "Reply needed"));
        Choice choice = Choice.of(passage).getFirst();
        assertEquals(List.of(), choice.recommended());
        assertFalse(choice.against(), "there was nothing to differ from");
    }

    @Test
    void waitsForPersonsAndForTheServicesAreToldApart() {
        List<Wait> waits = Wait.of(List.of(
                Answers.act(T, "arrived", new Doer("desk", "mail-adapter", false)),
                Answers.act(min(4), "recommended", Answers.SCORING, "Archive mail"),
                Answers.act(min(4), "asked-person", Answers.KERNEL),
                Answers.moved(min(4), "waiting"),
                Answers.act(min(64), "chose", Answers.PERSON, "Reply needed"),
                Answers.act(min(65), "scored", Answers.SCORING, "Reply needed"),
                Answers.act(min(66), "decided", Answers.KERNEL, "Reply needed"),
                Answers.moved(min(66), "decided"),
                Answers.act(min(200), "marked-done", Answers.PERSON, "Reply needed"),
                Answers.moved(min(200), "finished")));
        assertEquals(List.of(
                new Wait(Stage.RECOMMEND, T, Optional.of(min(4)), Optional.of(Answers.SCORING), Wait.Start.RECEIVED),
                new Wait(Stage.DECIDE, min(4), Optional.of(min(64)), Optional.of(Answers.PERSON), Wait.Start.OR_LATER),
                new Wait(Stage.RECORD, min(64), Optional.of(min(66)), Optional.of(Answers.SCORING), Wait.Start.KNOWN),
                new Wait(Stage.CARRY, min(66), Optional.of(min(200)), Optional.of(Answers.PERSON), Wait.Start.OR_LATER)), waits,
                "a wait is put down to the service that wrote before the kernel closed the round");
    }

    /** The kernel's lines come to have a clock's time. Who was waited for stays the same. */
    @Test
    void aKernelThatTellsTheTimeEndsNoWaitForAServiceItself() {
        List<Wait> waits = Wait.of(Stream.of(
                Answers.act(T, "arrived", new Doer("desk", "mail-adapter", false)),
                Answers.act(min(4), "recommended", Answers.SCORING, "Archive mail"),
                Answers.act(min(9), "asked-person", Answers.KERNEL),
                Answers.moved(min(9), "waiting"),
                Answers.act(min(64), "asked-again", Answers.PERSON, "Archive mail"),
                Answers.act(min(70), "asked-person", Answers.KERNEL),
                Answers.moved(min(70), "waiting"))
                .map(act -> new Passage.Act(act.at(), act.act(), true, act.by(), act.values(), act.listed())).toList());
        assertEquals(List.of(
                new Wait(Stage.RECOMMEND, T, Optional.of(min(9)), Optional.of(Answers.SCORING), Wait.Start.RECEIVED),
                new Wait(Stage.DECIDE, min(9), Optional.of(min(64)), Optional.of(Answers.PERSON), Wait.Start.KNOWN),
                new Wait(Stage.RECOMMEND, min(64), Optional.of(min(70)), Optional.of(Answers.KERNEL), Wait.Start.KNOWN),
                new Wait(Stage.DECIDE, min(70), Optional.empty(), Optional.empty(), Wait.Start.KNOWN)), waits,
                "only a round in which no service wrote is put down to the kernel");
    }

    /** A recommendation that was on its way when the kernel asked keeps the kourier off the person's list for a while. */
    @Test
    void aPersonIsWaitedForFromTheQuestionOn() {
        Doer laptop = new Doer("laptop", "scoring", false);
        List<Passage.Act> asked = List.of(Answers.act(T, "arrived", new Doer("desk", "mail-adapter", false)),
                Answers.act(min(1), "recommended", laptop, "Archive mail"), Answers.act(min(2), "recommended", Answers.SCORING, "Archive mail"),
                Answers.act(min(3), "asked-person", Answers.KERNEL));
        Wait first = new Wait(Stage.RECOMMEND, T, Optional.of(min(3)), Optional.of(Answers.SCORING), Wait.Start.RECEIVED);

        // It came after the person's answer, so the station never listed the kourier for the person.
        List<Passage.Act> answered = new java.util.ArrayList<>(asked);
        answered.add(Answers.act(min(360), "chose", Answers.PERSON, "Reply needed"));
        assertEquals(List.of(first, new Wait(Stage.DECIDE, min(3), Optional.of(min(360)), Optional.of(Answers.PERSON), Wait.Start.OR_LATER),
                new Wait(Stage.RECORD, min(360), Optional.empty(), Optional.empty(), Wait.Start.KNOWN)), Wait.of(answered));

        // It came while the person was thinking, and only then was the kourier listed.
        List<Passage.Act> listed = new java.util.ArrayList<>(asked);
        listed.add(Answers.act(min(300), "recommended", laptop, "Reply needed"));
        listed.add(Answers.act(min(300), "asked-person", Answers.KERNEL));
        listed.add(Answers.moved(min(300), "waiting"));
        assertEquals(List.of(first, new Wait(Stage.DECIDE, min(3), Optional.empty(), Optional.empty(), Wait.Start.OR_LATER)), Wait.of(listed));
    }

    /** When only the kernel writes after an answer, and gives no time, how long that took is not known. */
    @Test
    void aWaitWhoseEndHasNoTimeIsNotMeasured() {
        List<Passage.Act> accepted = List.of(Answers.act(T, "accepted", Answers.PERSON, "Archive mail"),
                Answers.act(T.plusMillis(1), "decided", Answers.KERNEL, "Archive mail"), Answers.moved(T.plusMillis(1), "decided"));
        assertEquals(List.of(Stage.CARRY), Wait.of(accepted).stream().map(Wait::stage).toList());
        List<Wait> timed = Wait.of(accepted.stream().map(act -> new Passage.Act(act.at(), act.act(), true, act.by(), act.values(),
                act.listed())).toList());
        assertEquals(List.of(Stage.RECORD, Stage.CARRY), timed.stream().map(Wait::stage).toList());
        assertEquals(Optional.of(Answers.KERNEL), timed.getFirst().endedBy());
        assertEquals(List.of(), Wait.of(accepted.subList(0, 1)).stream().filter(wait -> wait.to().isPresent()).toList());
        assertEquals(1, Wait.of(accepted.subList(0, 1)).size(), "while it lasts it is told");
    }

    /** After the person asked again, the kernel alone may write: it asks the person once more, at a time it does not give. */
    @Test
    void aRoundInWhichNoServiceWroteIsNotMeasuredWithoutATime() {
        List<Passage.Act> again = List.of(Answers.moved(T, "waiting"), Answers.act(min(10), "asked-again", Answers.PERSON, "Archive mail"),
                Answers.act(min(10), "asked-services", Answers.KERNEL), Answers.act(min(10), "asked-person", Answers.KERNEL),
                Answers.moved(min(10), "waiting"));
        assertEquals(List.of(Stage.DECIDE, Stage.DECIDE), Wait.of(again).stream().map(Wait::stage).toList());
        List<Wait> timed = Wait.of(timed(again));
        assertEquals(List.of(Stage.DECIDE, Stage.RECOMMEND, Stage.DECIDE), timed.stream().map(Wait::stage).toList());
        assertEquals(Optional.of(Answers.KERNEL), timed.get(1).endedBy());
    }

    private static List<Passage.Act> timed(List<Passage.Act> trail) {
        return trail.stream().map(act -> new Passage.Act(act.at(), act.act(), true, act.by(), act.values(), act.listed())).toList();
    }

    /** A second station may still ask the person, who answers there before it hears of the decision. */
    @Test
    void anAnswerAfterTheDecisionTakesTheKourierBackToNobody() {
        Doer elsewhere = new Doer("studio", "curator", true);
        for (String answer : List.of("accepted", "chose", "asked-again", "dismissed")) {
            List<Passage.Act> trail = new java.util.ArrayList<>(List.of(Answers.moved(T, "waiting"),
                    Answers.act(min(60), "accepted", Answers.PERSON, "Archive mail"), Answers.act(min(61), "decided", Answers.KERNEL, "Archive mail"),
                    Answers.decided(min(61), "Archive mail"), Answers.act(min(120), answer, elsewhere, "Archive mail"),
                    Answers.act(min(120), "asked-person", new Doer("studio", "kernel", false))));
            Wait last = Wait.of(trail).getLast();
            assertEquals(new Wait(Stage.CARRY, min(61), Optional.empty(), Optional.empty(), Wait.Start.OR_LATER), last, answer);

            // The same decision once more is the same wait, and another one is not.
            trail.add(Answers.decided(min(130), "Archive mail"));
            assertEquals(last, Wait.of(trail).getLast());
            trail.add(Answers.decided(min(140), "Reply needed"));
            assertEquals(min(140), Wait.of(trail).getLast().from());
            assertTrue(Wait.of(trail).stream().noneMatch(wait -> wait.stage() == Stage.CARRY && wait.endedBy().isPresent()));

            trail.add(Answers.act(min(200), "marked-done", Answers.PERSON, "Reply needed"));
            trail.add(Answers.moved(min(200), "finished"));
            assertEquals(new Wait(Stage.CARRY, min(140), Optional.of(min(200)), Optional.of(Answers.PERSON), Wait.Start.OR_LATER),
                    Wait.of(trail).getLast());
            trail.add(Answers.act(min(210), answer, elsewhere, "Archive mail"));
            assertEquals(min(200), Wait.of(trail).getLast().to().orElseThrow(), "it stays finished");
        }
    }

    /** What ends such a wait is not what it was for, so it tells nothing of how long that takes. */
    @Test
    void aWaitThatIsBrokenOffIsPutDownToNobody() {
        List<Passage.Act> asked = List.of(Answers.act(T, "arrived", new Doer("desk", "mail-adapter", false)),
                Answers.act(min(1), "recommended", Answers.SCORING, "Archive mail"), Answers.moved(min(1), "waiting"));

        // The limit is reached while the person thinks,
        assertEquals(List.of(Stage.RECOMMEND), ended(asked, Answers.act(min(500), "recommended", Answers.SCORING, "Reply needed"),
                Answers.moved(min(500), "stopped")));
        // or before the decision is recorded,
        assertEquals(List.of(Stage.RECOMMEND, Stage.DECIDE), ended(asked, Answers.act(min(5), "chose", Answers.PERSON, "Mark as junk"),
                Answers.act(min(6), "scored", Answers.SCORING, "Mark as junk"), Answers.moved(min(6), "stopped")));
        // or by the person's own answer.
        assertEquals(List.of(Stage.RECOMMEND, Stage.DECIDE), ended(asked, Answers.act(min(5), "chose", Answers.PERSON, "Mark as junk"),
                Answers.moved(min(5), "stopped")));
        // The person answers once more before the services come to it.
        assertEquals(List.of(Stage.RECOMMEND, Stage.DECIDE), ended(asked, Answers.act(min(5), "chose", Answers.PERSON, "Mark as junk"),
                Answers.act(min(300), "chose", Answers.PERSON, "Keep in inbox")));
        // It was stopped, and the person answers at another station.
        assertEquals(List.of(Stage.RECOMMEND), ended(asked, Answers.moved(min(5), "stopped"), Answers.act(min(60), "accepted", Answers.PERSON)));
        // A message that may take one entry is recommended on, and stops there: the services did answer.
        assertEquals(List.of(Stage.RECOMMEND), ended(asked.subList(0, 2), Answers.moved(min(1), "stopped")));
        // The services may agree with no person asked.
        assertEquals(List.of(Stage.RECOMMEND), ended(asked.subList(0, 2), Answers.act(min(2), "decided", Answers.KERNEL, "Archive mail"),
                Answers.decided(min(2), "Archive mail")));
    }

    /** The stages of the waits whose end was what they were for. */
    private static List<Stage> ended(List<Passage.Act> trail, Passage.Act... more) {
        List<Wait> waits = Wait.of(Stream.concat(trail.stream(), Stream.of(more)).toList());
        for (int i = 1; i < waits.size(); i++) {
            assertEquals(waits.get(i - 1).to(), Optional.of(waits.get(i).from()), "one begins where the one before ends");
        }
        return waits.stream().filter(wait -> wait.endedBy().isPresent()).map(Wait::stage).toList();
    }

    @Test
    void theLastWaitLastsWhileTheKourierWaits() {
        Wait last = Wait.of(List.of(Answers.act(T, "arrived", new Doer("desk", "mail-adapter", false)),
                Answers.act(min(1), "recommended", Answers.SCORING, "Archive mail"), Answers.moved(min(1), "waiting"))).getLast();
        assertEquals(Stage.DECIDE, last.stage());
        assertTrue(last.to().isEmpty());
        assertEquals(Duration.ofMinutes(59), last.length(min(60)));
        assertEquals(Duration.ZERO, last.length(T), "a clock that is behind gives no wait of less than nothing");
    }

    /** A station that was asleep adds what it recommends while the person thinks, and the kernel asks once more. */
    @Test
    void aPersonWhoIsAskedOnceMoreHasWaitedSinceTheFirstTime() {
        List<Passage.Act> twice = List.of(Answers.act(T, "arrived", new Doer("desk", "mail-adapter", false)),
                Answers.act(min(1), "recommended", Answers.SCORING, "Archive mail"), Answers.moved(min(1), "waiting"),
                Answers.act(min(600), "recommended", new Doer("studio", "scoring", false), "Reply needed"), Answers.moved(min(600), "waiting"));
        assertEquals(new Wait(Stage.DECIDE, min(1), Optional.empty(), Optional.empty(), Wait.Start.OR_LATER), Wait.of(twice).getLast());
        assertEquals(2, Wait.of(twice).size(), "no service has ended a wait for the person");

        List<Passage.Act> answered = new java.util.ArrayList<>(twice);
        answered.add(Answers.act(min(660), "accepted", Answers.PERSON, "Reply needed"));
        assertEquals(new Wait(Stage.DECIDE, min(1), Optional.of(min(660)), Optional.of(Answers.PERSON), Wait.Start.OR_LATER),
                Wait.of(answered).get(1));
    }

    @Test
    void askingAgainSendsItBackToTheServices() {
        List<Wait> waits = Wait.of(List.of(Answers.act(T, "arrived", new Doer("desk", "mail-adapter", false)),
                Answers.moved(min(1), "waiting"), Answers.act(min(3), "asked-again", Answers.PERSON)));
        assertEquals(List.of(Stage.RECOMMEND, Stage.DECIDE, Stage.RECOMMEND), waits.stream().map(Wait::stage).toList());
    }

    /** The published software of 2026-12-30 gives the steps and not what was done one by one. */
    @Test
    void anOlderStationTellsHowThePersonDecidedAndNoMore() throws Exception {
        String older = Answers.json("chose-junk");
        older = older.substring(0, older.indexOf("\"trail\"")).stripTrailing();
        Passage passage = StationAnswers.passage(older.substring(0, older.length() - 1) + "}");
        assertEquals(List.of(), passage.trail());
        assertEquals(List.of(), Wait.of(passage.trail()));
        Choice choice = Choice.of(passage).getFirst();
        assertEquals(Choice.Answer.CHOSE, choice.answer());
        assertTrue(choice.outsideProcess());
        assertEquals(List.of(), choice.recommended());
    }

    @Test
    void anAnswerInAnotherFormIsRefusedWithNoneOfItsWords() {
        for (String answer : List.of("Approval needed: travel", "{\"steps\": [{\"step\": \"arrives\"}], \"subject\": \"travel\"}",
                "{\"kourier\":\"k\",\"trail\":[{\"act\":\"x\",\"at\":\"travel\"}]}", "")) {
            StationUnreadException refused = assertThrows(StationUnreadException.class, () -> StationAnswers.passage(answer), answer);
            assertFalse(refused.getMessage().contains("travel"), refused.getMessage());
        }
    }
}
