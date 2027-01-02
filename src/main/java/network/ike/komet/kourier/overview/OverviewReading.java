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

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.StationReader;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.model.StationStatus;
import network.ike.kourier.plugin.KourierPluginContext;
import network.ike.kourier.plugin.StationAddress;

import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Reads the person's stations again and again, and gives the overview of what they answered.
 *
 * <p>Every method is called on the JavaFX thread, and so the properties change there. The stations
 * are asked on threads of their own, which end with {@link #close()}.
 */
final class OverviewReading {

    /** How long after the beginning of one reading the next one begins. The Kourier cards of Komet all use this time. */
    static final Duration EVERY = Duration.ofMinutes(5);

    /**
     * How often it is seen whether that time has passed. A Mac that sleeps does not count the time it
     * slept, so one wait of the whole time would end long after it.
     */
    private static final Duration LOOK = Duration.ofMinutes(1);

    /**
     * How long a station that runs may not have worked, by its own word, before that is taken as so. A station
     * on a Mac that just woke has not worked since that Mac went to sleep, and will within a minute or two.
     */
    private static final Duration WAKES = EVERY.minus(LOOK);

    /** How many decided kouriers' ways are read at first, and how many more each time a person asks. */
    static final int DECIDED = 200;

    private final Supplier<KourierPluginContext> context;
    private final Function<KourierPluginContext, StationReader> readers;
    private final Supplier<Instant> clock;
    /** The kouriers a project or a dual review needs, and those a person opened. Their ways are read however old they are. */
    private Set<String> needed = Set.of();

    private final ReadOnlyObjectWrapper<Overview> overview = new ReadOnlyObjectWrapper<>(Overview.NOTHING);
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private List<StationAddress> stations = List.of();
    private final Map<StationAddress, StationReading> readings = new HashMap<>();
    /** The last reading in which each station told its kouriers. It is not shown once a later one failed. */
    private final Map<StationAddress, StationReading> good = new HashMap<>();
    /** When the reading began in which each station gave its answers. A Mac may sleep before a reading ends. */
    private final Map<StationAddress, Instant> given = new HashMap<>();
    private final Map<StationAddress, Pass> passes = new HashMap<>();
    private Optional<Instant> readAt = Optional.empty();
    /** When the last reading began, also one in which no station could be asked. */
    private Optional<Instant> triedAt = Optional.empty();
    private String problem = "";
    private int decided = DECIDED;
    private boolean more;
    private boolean again;
    private boolean closed;
    private ExecutorService asking;
    private ScheduledExecutorService timer;

    /**
     * When a station that runs worked last, by its own word.
     *
     * @param last  that time
     * @param since when the first of the readings in a row began in which it told that time
     */
    private record Pass(Instant last, Instant since) {
    }

    /**
     * Makes the readings; none is made before {@link #start()}.
     *
     * @param context gives the person's home folder and stations, asked for at each reading
     * @param readers makes what reads a station
     * @param clock   says what time it is
     */
    OverviewReading(Supplier<KourierPluginContext> context, Function<KourierPluginContext, StationReader> readers,
                    Supplier<Instant> clock) {
        this.context = Objects.requireNonNull(context, "context");
        this.readers = Objects.requireNonNull(readers, "readers");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** What the stations answered so far. */
    ReadOnlyObjectProperty<Overview> overview() {
        return overview.getReadOnlyProperty();
    }

    /** Whether the stations are being read now. */
    ReadOnlyBooleanProperty busy() {
        return busy.getReadOnlyProperty();
    }

    /** When the last reading began that asked the stations. */
    Optional<Instant> readAt() {
        return readAt;
    }

    /** Why the person's stations could not be listed; empty when they could. */
    String problem() {
        return problem;
    }

    /** Says whose ways are read however old they are, from the next reading on. */
    void need(Set<String> kouriers) {
        needed = Set.copyOf(kouriers);
    }

    /** Reads the stations, and again every {@link #EVERY}. */
    void start() {
        asking = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("kourier-overview-", 0).factory());
        timer = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("kourier-overview-timer")
                .daemon().factory());
        timer.scheduleWithFixedDelay(() -> onFx(this::readWhenDue), LOOK.toMillis(), LOOK.toMillis(), TimeUnit.MILLISECONDS);
        read();
    }

    /** Reads the stations when the last reading began {@link #EVERY} ago by the clock, or will have before the next look. */
    void readWhenDue() {
        boolean due = triedAt.map(at -> Duration.between(at, clock.get()).abs().compareTo(EVERY.minus(LOOK.dividedBy(2))) >= 0)
                .orElse(true);
        if (due && !busy.get()) {
            read();
        }
    }

    /** Ends the readings. A command that runs is stopped: it only reads, so nothing is left half done. */
    void close() {
        closed = true;
        if (timer != null) {
            timer.shutdownNow();
            asking.shutdownNow();
        }
    }

    /** Reads the ways of more of the decided kouriers: once more, however often this is asked in one reading. */
    void readMore() {
        if (!more) {
            more = true;
            decided += DECIDED;
        }
        read();
    }

    /** Reads the stations again. While they are being read, this asks for one more reading after that. */
    void read() {
        if (closed || asking == null) {
            return;
        }
        if (busy.get()) {
            again = true;
            return;
        }
        again = false;
        more = false;
        Instant began = clock.get();
        if (triedAt.filter(at -> Duration.between(at, began).compareTo(EVERY.plus(LOOK.multipliedBy(2))) > 0).isPresent()) {
            passes.clear();                                         // this Mac slept, and its station with it
        }
        triedAt = Optional.of(began);
        Map<StationAddress, StationReading> before = Map.copyOf(good);
        busy.set(true);
        int ways = decided;
        Set<String> always = needed;
        asking.submit(() -> {
            KourierPluginContext home;
            List<StationAddress> stations;
            try {
                home = context.get();
                stations = home.stations();
            } catch (RuntimeException e) {
                String why = e instanceof UncheckedIOException io ? io.getCause().getMessage() : e.getMessage();
                onFx(() -> done(began, Objects.requireNonNullElse(why, "The stations could not be listed.")));
                return;
            }
            onFx(() -> listed(stations));
            StationReader reader = readers.apply(home);
            List<Future<?>> each = new ArrayList<>();
            for (StationAddress station : stations) {
                each.add(asking.submit(() -> {
                    try {
                        StationReading reading = reader.read(station, before.get(station), ways, always, asking,
                                soFar -> onFx(() -> put(soFar, began)));
                        onFx(() -> put(reading, began));
                    } catch (InterruptedException e) {
                        return;                                     // the card was closed
                    } catch (RuntimeException e) {
                        // The reason may have words of an answer in it, so it is not told.
                        onFx(() -> put(StationReading.failed(station, "Its answers could not be read."), began));
                    }
                }));
            }
            try {
                for (Future<?> one : each) {
                    one.get();
                }
            } catch (InterruptedException e) {
                return;                                             // the card was closed
            } catch (ExecutionException e) {
                onFx(() -> done(began, "The stations could not be read."));
                return;
            }
            onFx(() -> done(began, ""));
        });
    }

    /** Keeps the readings of the stations there are, and drops those of the others. */
    private void listed(List<StationAddress> now) {
        stations = List.copyOf(now);
        good.keySet().retainAll(stations);
        given.keySet().retainAll(stations);
        passes.keySet().retainAll(stations);
        boolean changed = readings.keySet().retainAll(stations);
        for (StationAddress station : stations) {
            changed |= readings.putIfAbsent(station, StationReading.awaited(station)) == null;
        }
        if (changed) {
            tell();
        }
    }

    private void put(StationReading reading, Instant began) {
        readings.put(reading.station(), reading);
        given.put(reading.station(), began);
        Optional<Instant> last = reading.failed() ? Optional.empty()
                : reading.status().filter(StationStatus::running).flatMap(StationStatus::lastPass);
        passes.compute(reading.station(), (station, known) -> last.isEmpty() ? null
                : known != null && known.last().equals(last.get()) ? known : new Pass(last.get(), began));
        if (reading.listed()) {
            good.put(reading.station(), reading);
        }
        tell();
    }

    private void done(Instant began, String why) {
        problem = why;
        if (why.isEmpty()) {
            readAt = Optional.of(began);
        }
        readings.replaceAll((station, reading) ->
                reading.awaited() ? StationReading.failed(station, "Its answers could not be read.") : reading);
        tell();
        busy.set(false);
        if (again) {
            read();
        }
    }

    private void tell() {
        Instant now = clock.get();
        List<StationReading> shown = stations.stream().map(readings::get).toList();
        Instant oldest = shown.stream().filter(StationReading::listed).map(reading -> known(reading.station()))
                .min(Comparator.naturalOrder()).orElse(now);
        overview.set(Overview.of(now, shown, oldest));
    }

    /** Up to when it is known what a station has not written. */
    private Instant known(StationAddress station) {
        Instant read = given.get(station);
        Pass pass = passes.get(station);
        boolean waking = pass != null && pass.last().isBefore(read) && Duration.between(pass.since(), read).compareTo(WAKES) < 0;
        return waking ? pass.last() : read;
    }

    /** Runs something on the JavaFX thread, unless the readings have ended by then. */
    private void onFx(Runnable work) {
        try {
            Platform.runLater(() -> {
                if (!closed) {
                    work.run();
                }
            });
        } catch (IllegalStateException e) {
            // The toolkit is gone: Komet is closing.
        }
    }
}
