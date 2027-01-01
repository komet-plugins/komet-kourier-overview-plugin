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

import network.ike.kourier.curator.view.CuratorClient;
import network.ike.kourier.plugin.StationAddress;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Reads stations through their command, as the other Kourier programs do. It only reads: none of
 * the words it gives a station changes anything there.
 *
 * <p>A station answers for all its kouriers at once where each is, and for one at a time how it got
 * there. The second is asked for every kourier that is not decided yet, for the decided ones changed last,
 * up to a number, and for those a project needs; and not for a kourier whose way is known and that has not changed
 * since. The ways that were kept are asked for again when a way comes with a trail or with another
 * process than before: the station's software was replaced then. A station that goes away while it is
 * read, or does not know the question, is asked no more.
 */
public final class StationReader {

    /** How many commands run at a time, over all stations. Each is a program of its own. */
    static final int AT_A_TIME = 4;

    /** How often a reading that goes on tells what it has so far. */
    private static final long TELL_NANOS = 500_000_000L;

    private final CuratorClient lines;
    private final CuratorClient.Runner runner;
    private final Semaphore running = new Semaphore(AT_A_TIME);

    /**
     * Makes the reader.
     *
     * @param lines  gives the command line for a station
     * @param runner runs it
     */
    public StationReader(CuratorClient lines, CuratorClient.Runner runner) {
        this.lines = Objects.requireNonNull(lines, "lines");
        this.runner = Objects.requireNonNull(runner, "runner");
    }

    /**
     * Reads one station.
     *
     * @param station the station
     * @param before  the last reading in which it told its kouriers, or null: what has not changed since
     *                is taken from it
     * @param decided how many decided kouriers' ways to read, those changed last first
     * @param always  the kouriers whose ways are read however long ago they changed
     * @param asking  runs the commands
     * @param soFar   is told what is known while the reading goes on
     * @return the reading; one that failed when the station cannot be asked, or not to the end
     * @throws InterruptedException if the reading was ended
     */
    public StationReading read(StationAddress station, StationReading before, int decided, Set<String> always, ExecutorService asking,
                               Consumer<StationReading> soFar) throws InterruptedException {
        StationStatus status;
        List<Listing> kouriers;
        try {
            status = StationAnswers.status(ask(station, List.of("status")));
            kouriers = StationAnswers.kouriers(ask(station, List.of("kouriers")));
        } catch (StationUnreadException e) {
            return StationReading.failed(station, e.getMessage());
        }

        List<Listing> wanted = new ArrayList<>(kouriers.stream().filter(one -> !one.standing().over()).toList());
        List<Listing> over = kouriers.stream().filter(one -> one.standing().over())
                .sorted(Comparator.comparing(Listing::lastChange).reversed()).toList();
        over.stream().limit(decided).forEach(wanted::add);
        over.stream().skip(decided).filter(one -> always.contains(one.kourier())).forEach(wanted::add);

        Map<String, Passage> known = new HashMap<>();
        List<Listing> toAsk = new ArrayList<>();
        List<Listing> noTrail = new ArrayList<>();
        List<Listing> kept = new ArrayList<>();
        for (Listing one : wanted) {
            Optional<Passage> way = kept(one, before);
            if (way.isEmpty()) {
                toAsk.add(one);
                continue;
            }
            known.put(one.kourier(), way.get());
            kept.add(one);
            if (way.get().trail().isEmpty()) {
                noTrail.add(one);
            }
        }
        // Why nothing more is asked of the station in this reading, once that is so.
        AtomicReference<StationUnreadException> stop = new AtomicReference<>();
        // The processes that kouriers were on and that the station's software has replaced since.
        Set<ProcessText> replaced = new HashSet<>();
        // Older station software tells no trail, and ways with two versions of a process are from before and
        // after the software was replaced. One way that is given shows what the station tells now.
        Set<ProcessText> texts = known.values().stream().map(Passage::process).collect(Collectors.toSet());
        boolean versions = texts.stream().anyMatch(one -> texts.stream().anyMatch(one::versionOf));
        for (Listing one : (noTrail.isEmpty() && versions ? kept : noTrail).stream().limit(AT_A_TIME).toList()) {
            Optional<Passage> way = passage(station, one.kourier(), stop);
            if (way.isPresent()) {
                known.put(one.kourier(), way.get());
                replaced.addAll(replacedBy(way.get(), known));
                boolean trail = !way.get().trail().isEmpty();
                kept.stream().filter(other -> trail && known.get(other.kourier()).trail().isEmpty()
                        || replaced.contains(known.get(other.kourier()).process())).forEach(toAsk::add);
            }
            if (way.isPresent() || stop.get() != null) {
                break;
            }
        }
        if (toAsk.isEmpty() && stop.get() == null) {
            return new StationReading(station, Optional.of(status), kouriers, known, StationReading.Gaps.NONE, "");
        }
        Set<String> coming = new HashSet<>();
        toAsk.forEach(one -> coming.add(one.kourier()));
        Set<String> notGiven = new HashSet<>();
        soFar.accept(new StationReading(station, Optional.of(status), kouriers, known,
                new StationReading.Gaps(coming, notGiven, false), ""));

        CompletionService<Way> answers = new ExecutorCompletionService<>(asking);
        Set<String> asked = new HashSet<>();
        long told = System.nanoTime();
        for (int answered = 0; ; answered++) {
            if (answered == asked.size()) {
                // At first those that changed, and then those whose way was kept with a process that was replaced.
                List<Listing> next = answered == 0 ? toAsk : stop.get() != null ? List.of() : wanted.stream()
                        .filter(one -> !asked.contains(one.kourier()) && known.containsKey(one.kourier())
                                && replaced.contains(known.get(one.kourier()).process())).toList();
                for (Listing one : next) {
                    asked.add(one.kourier());
                    answers.submit(() -> new Way(one.kourier(), passage(station, one.kourier(), stop)));
                }
                if (next.isEmpty()) {
                    break;
                }
            }
            try {
                Way way = answers.take().get();
                coming.remove(way.kourier());
                way.passage().ifPresent(passage -> {
                    known.put(way.kourier(), passage);
                    replaced.addAll(replacedBy(passage, known));
                });
                if (!known.containsKey(way.kourier())) {
                    notGiven.add(way.kourier());
                }
            } catch (ExecutionException e) {
                if (e.getCause() instanceof InterruptedException) {
                    throw new InterruptedException();
                }
                throw new IllegalStateException(e.getCause());
            }
            if (System.nanoTime() - told > TELL_NANOS) {
                told = System.nanoTime();
                soFar.accept(new StationReading(station, Optional.of(status), kouriers, known,
                        new StationReading.Gaps(coming, notGiven, false), ""));
            }
        }
        StationUnreadException why = stop.get();
        if (why != null) {
            // To ask for more of them would end the same way.
            kouriers.stream().map(Listing::kourier).filter(kourier -> !known.containsKey(kourier)).forEach(notGiven::add);
        }
        boolean older = why != null && why.kind() == StationUnreadException.Kind.OLDER;
        return new StationReading(station, Optional.of(status), kouriers, known,
                new StationReading.Gaps(coming, notGiven, older), why == null || older ? "" : why.getMessage());
    }

    /** One kourier's way, or nothing where the station did not give it. */
    private record Way(String kourier, Optional<Passage> passage) {
    }

    /** The processes among known ways that are another version of the one a station just told. */
    private static Set<ProcessText> replacedBy(Passage told, Map<String, Passage> known) {
        return known.values().stream().map(Passage::process).filter(told.process()::versionOf).collect(Collectors.toSet());
    }

    /** The way read before of a kourier that has not changed since. */
    private static Optional<Passage> kept(Listing one, StationReading before) {
        if (before == null) {
            return Optional.empty();
        }
        return before.kouriers().stream().filter(one::equals).findFirst()
                .map(same -> before.passages().get(same.kourier()));
    }

    /** One kourier's way, or nothing when the station does not give it: the kourier is told of without it. */
    private Optional<Passage> passage(StationAddress station, String kourier, AtomicReference<StationUnreadException> stop)
            throws InterruptedException {
        running.acquire();
        try {
            if (stop.get() != null) {
                return Optional.empty();
            }
            return Optional.of(StationAnswers.passage(run(station, List.of("curator-process", kourier))));
        } catch (StationUnreadException e) {
            if (e.kind() != StationUnreadException.Kind.THIS_ONE) {
                stop.compareAndSet(null, e);
            }
            return Optional.empty();
        } finally {
            running.release();
        }
    }

    private String ask(StationAddress station, List<String> words) throws StationUnreadException, InterruptedException {
        running.acquire();
        try {
            return run(station, words);
        } finally {
            running.release();
        }
    }

    /** Runs one command. The caller has one of the {@link #AT_A_TIME} places. */
    private String run(StationAddress station, List<String> words) throws StationUnreadException, InterruptedException {
        CuratorClient.Answer answer;
        try {
            answer = runner.run(lines.commandLine(station, words), "");
        } catch (IOException e) {
            if (Thread.interrupted()) {
                throw new InterruptedException();
            }
            throw new StationUnreadException(StationUnreadException.Kind.AWAY,
                    Objects.requireNonNullElse(e.getMessage(), "The command could not be run."));
        }
        if (answer.exit() == 0) {
            return answer.out();
        }
        String said = answer.err().strip();
        if (!station.local() && answer.exit() == 255) {
            throw new StationUnreadException(StationUnreadException.Kind.AWAY, station.host() + " could not be reached over ssh."
                    + (said.isEmpty() ? "" : "\n" + said));
        }
        // An older command answers a word it does not know by saying how it is used.
        throw new StationUnreadException(said.startsWith("Usage:") ? StationUnreadException.Kind.OLDER
                : StationUnreadException.Kind.THIS_ONE,
                said.isEmpty() ? "The station's command ended with exit code " + answer.exit() + "." : said);
    }
}
