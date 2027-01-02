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

import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.kourier.curator.view.CuratorClient;
import network.ike.kourier.curator.view.CuratorException;
import network.ike.kourier.curator.view.Desk;
import network.ike.kourier.plugin.StationAddress;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The one way from this card to what a kourier carries. A person opens a kourier, and this asks a station that holds it
 * for its message.
 *
 * <p>Whether the person may see it is asked in {@link #refusal} and nowhere else. Today everybody who sees a kourier in
 * the list may open it. When Kourier knows who a person is, the question goes there. A station has to ask it
 * too, because its command answers everybody who can run it.
 *
 * <p>The panes that show a message and a process are those of the Kourier plugin, which can also write to a station. So
 * they are given a client that hands on only the words that read, and only for the kourier that is open and that the person
 * may see. It answers for the process itself, from what the card has read, which has nothing of an answer that may not be
 * told yet.
 */
final class Examiner {

    /**
     * What is said of one of two reviews whose station is too old to tell what was done to it. It may have been answered, and
     * the numbers in the message would tell that. The words are the same whether it was or not.
     */
    static final String OLDER = "This is one of two reviews of one item, and its station has older Kourier software, which does"
            + " not tell what was done to it. Its message is shown when both reviews are in.";

    /** What is said of one of two reviews of whose way the card knows nothing, for the same reason. */
    static final String NOT_READ = "This is one of two reviews of one item, and the card does not have its way through the"
            + " process. Its message is shown when both reviews are in, or earlier if the card can read that way.";

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> READING = List.of("curator-message", "curator-pictures");

    private final CuratorClient client;
    private final CuratorClient.Runner runner;
    /** The kourier that is open, for the threads that ask for what it carries; null when none is. */
    private volatile Tracked open;

    /**
     * Makes it.
     *
     * @param home   the person's home folder, under which the stations' command is
     * @param runner runs a command line
     */
    Examiner(Path home, CuratorClient.Runner runner) {
        this.runner = Objects.requireNonNull(runner, "runner");
        this.client = new CuratorClient(home, this::run);
    }

    /**
     * A kourier's message, and who gave it.
     *
     * @param station the station
     * @param message the message as the station gave it; what may be shown of it is {@link #told}
     */
    record Opened(StationAddress station, Desk.Waiting message) {
    }

    /** What the panes ask the stations with. It only reads. */
    CuratorClient client() {
        return client;
    }

    /**
     * Why a person may not see what a kourier carries.
     *
     * @param kourier the kourier
     * @return the reason, as the person reads it; empty when they may
     */
    Optional<String> refusal(Tracked kourier) {
        return !kourier.untraced() ? Optional.empty() : Optional.of(kourier.passage().isPresent() ? OLDER : NOT_READ);
    }

    /**
     * Says which kourier is open now, as the card knows it. Nothing is asked of a station for any other.
     *
     * @param kourier the kourier
     */
    void open(Tracked kourier) {
        open = Objects.requireNonNull(kourier, "kourier");
    }

    /** Says that none is open. */
    void shut() {
        open = null;
    }

    /**
     * Asks the stations that hold a kourier for its message, this machine's first, until one gives it. This waits for
     * them, so it is not called on the JavaFX thread.
     *
     * @param kourier the kourier that is open
     * @return the message
     * @throws CuratorException if the person may not see it, or no station gives it; it says why, a station a line
     */
    Opened message(Tracked kourier) throws CuratorException {
        Optional<String> refusal = refusal(kourier);
        if (refusal.isPresent()) {
            throw new CuratorException(refusal.get());
        }
        List<String> why = new ArrayList<>();
        for (Tracked.Copy copy : kourier.copies()) {
            try {
                return new Opened(copy.station(), client.message(copy.station(), kourier.listing().kourier()));
            } catch (CuratorException e) {
                if (Thread.currentThread().isInterrupted()) {
                    throw e;                                        // the person went on to another one
                }
                why.add(why(copy.station(), e.getMessage()));
            }
        }
        throw new CuratorException(String.join("\n", why));
    }

    private static String why(StationAddress station, String said) {
        if (said.startsWith("Usage:")) {
            return station.label() + " has older Kourier software, which does not give a message.";
        }
        if (said.startsWith("This station holds no kourier")) {
            return station.label() + " holds no message for it.";
        }
        if (said.startsWith("The station's answer could not be read")) {
            return station.label() + " gave an answer that could not be read. Its Kourier software may be of another version.";
        }
        return said.startsWith(station.label()) || said.startsWith(station.host()) ? said : station.label() + ": " + said;
    }

    /**
     * What may be shown of a message. The numbers of rounds and entries would tell an answer: a choice from the list takes
     * more entries than a yes. So while no answer may be told, they are counted here, up to the answer, and the station's
     * own are not used: an answer may have come since the card read. What the services recommend is beside the message.
     *
     * @param kourier the kourier, as the card knows it now
     * @param given   the message as its station gave it
     * @return the message to show
     */
    static Desk.Waiting told(Tracked kourier, Desk.Waiting given) {
        List<Passage.Act> lines = trail(kourier).stream()
                .takeWhile(act -> !act.act().equals(Passage.RESPONDED)).filter(act -> !act.act().equals("moved")).toList();
        return new Desk.Waiting(given.kourier(), given.subject(), given.sender(), given.received(), given.text(), given.truncated(),
                given.message(), kourier.quiet() ? lines.stream().filter(Passage.Act::closesRound).count() : given.round(),
                kourier.quiet() ? lines.size() : given.commits(), List.of());
    }

    private static List<Passage.Act> trail(Tracked kourier) {
        return kourier.passage().map(Passage::trail).orElse(List.of());
    }

    /**
     * Runs a command line of a pane, when it is one that reads, and the kourier is the open one and may be seen.
     *
     * @param line  the command line
     * @param input what the command is given to read
     * @return the answer
     * @throws IOException if it is another one, or the command could not be run
     */
    CuratorClient.Answer run(List<String> line, String input) throws IOException {
        // For another machine the whole command is the last word of the line, each of its words in quotes.
        List<String> words = line.contains("--station") ? line
                : Arrays.stream(line.getLast().split(" ")).map(word -> word.replace("'", "")).toList();
        List<String> asked = words.subList(words.indexOf("--station") + 2, words.size());
        Tracked now = open;
        if (asked.size() == 2 && now != null && now.listing().kourier().equals(asked.getLast())) {
            if (READING.contains(asked.getFirst()) && refusal(now).isEmpty()) {
                return runner.run(line, input);
            }
            if (asked.getFirst().equals("curator-process") && now.passage().isPresent()) {
                return new CuratorClient.Answer(0, process(now), "");
            }
        }
        throw new IOException("The Kourier Overview only reads.");
    }

    /**
     * A kourier's process as its station would give it, without what the card tells beside the drawing, and without what
     * a person can do there. How a person answered is among that: the pane would say of every person that it was
     * the one who reads it.
     */
    static String process(Tracked kourier) {
        Passage passage = kourier.passage().orElseThrow();
        ObjectNode root = JSON.createObjectNode().put("kourier", passage.kourier()).put("process", passage.process().text());
        ArrayNode steps = root.putArray("steps");
        for (Passage.Step step : passage.steps()) {
            if (step.state() != Passage.State.OTHER) {
                ObjectNode one = steps.addObject().put("step", step.id())
                        .put("state", step.state().name().toLowerCase(Locale.ROOT).replace('_', '-'));
                step.at().ifPresent(at -> one.put("at", at.toString()));
            }
        }
        Optional<Passage.State> carry = passage.step(Passage.CARRY).map(Passage.Step::state);
        if (passage.step(Passage.DECIDE).filter(step -> step.state() == Passage.State.DONE).isPresent() && !passage.word().isEmpty()
                && carry.filter(state -> state == Passage.State.HERE || state == Passage.State.DONE).isPresent()) {
            root.putObject("took").put("from", Passage.DECIDE).put("to", Passage.CARRY).put("word", passage.word());
        }
        return root.toString();
    }
}
