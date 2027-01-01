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

import network.ike.komet.kourier.overview.model.Doer;
import network.ike.komet.kourier.overview.model.Listing;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.ProcessText;
import network.ike.komet.kourier.overview.model.Standing;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.model.StationStatus;
import network.ike.kourier.plugin.StationAddress;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Stations that do not exist, with kouriers made up for a test. The first station is on this machine. */
public final class Fleet {

    static final Instant NOW = Instant.parse("2027-01-04T12:00:00Z");

    private final List<String> stations;
    private final Set<String> away = new HashSet<>();
    private final Set<String> wayless = new HashSet<>();
    private final Set<String> trailless = new HashSet<>();
    private final Map<String, Kourier> kouriers = new LinkedHashMap<>();
    private boolean older;

    public Fleet(String... stations) {
        this.stations = List.of(stations);
    }

    /** Its software does not tell when the kernel wrote a line, as that before 2026-12-31. */
    Fleet older() {
        older = true;
        return this;
    }

    public static Instant ago(double days) {
        return NOW.minus(Duration.ofMinutes(Math.round(days * 24 * 60)));
    }

    /** Lets a station give no answer. */
    public Fleet away(String station) {
        away.add(station);
        return this;
    }

    /** Lets a station give its list and no way. */
    Fleet wayless(String station) {
        wayless.add(station);
        return this;
    }

    /** Lets a station tell the steps and nothing of what was done. */
    Fleet trailless(String station) {
        trailless.add(station);
        return this;
    }

    public Fleet back(String station) {
        away.remove(station);
        return this;
    }

    /** A kourier at every station. Its person is at one of them, and was asked some days ago. */
    public Kourier asked(String id, String station, double days) {
        Kourier kourier = new Kourier(id, station);
        kourier.act(ago(days + 0.01), "arrived", "mail-adapter", false);
        kourier.act(ago(days), "recommended", "scoring", false, "Archive mail");
        kourier.act(ago(days), "asked-person", "kernel", false);
        kourier.moved(ago(days), "waiting");
        kourier.standing = Standing.WAITING_FOR_CURATOR;
        kouriers.put(id, kourier);
        return kourier;
    }

    /** One that the services still have. */
    Kourier arrived(String id, String station, double days) {
        Kourier kourier = new Kourier(id, station);
        kourier.act(ago(days), "arrived", "mail-adapter", false);
        kouriers.put(id, kourier);
        return kourier;
    }

    /** One that only its own station has. */
    public final class Kourier {
        private final String id;
        private String station;
        private final List<Passage.Act> trail = new ArrayList<>();
        private final Set<String> also = new HashSet<>();
        private final Map<String, Integer> first = new HashMap<>();
        private final Map<String, Kourier> unaware = new HashMap<>();
        private int limit = 40;
        private Standing standing = Standing.IN_DIALOG;
        private String decision = "";
        private boolean alone;
        private Instant last = NOW;

        Kourier(String id, String station) {
            this.id = id;
            this.station = station;
        }

        Kourier alone() {
            alone = true;
            return this;
        }

        /** It has as many entries as it may take. */
        Kourier limited() {
            limit = trail.size() - 1;
            return this;
        }

        /** Another station asks its person too. */
        public Kourier also(String other) {
            also.add(other);
            return this;
        }

        /** Another station asks its person too, this time and not again. */
        Kourier alsoNow(String other) {
            first.put(other, trail.size());
            return this;
        }

        /** A station hears nothing of what is done from here on. */
        Kourier unaware(String name) {
            Kourier before = new Kourier(id, station);
            before.trail.addAll(trail);
            before.also.addAll(also);
            before.limit = limit;
            before.standing = standing;
            before.alone = alone;
            before.last = last;
            unaware.put(name, before);
            return this;
        }

        /** The person asks the services to look again, and they have it. */
        Kourier asksAgain(double days) {
            act(ago(days), "asked-again", "curator", true);
            standing = Standing.IN_DIALOG;
            return this;
        }

        /** The services decide, and nobody answered. */
        Kourier byServices(double days, String what) {
            act(ago(days), "decided", "kernel", false, what);
            moved(ago(days), "decided", what);
            standing = Standing.SETTLED;
            decision = what;
            return this;
        }

        /** The person asks the services to look again, and then the person at another station is asked. */
        Kourier again(double days, String other) {
            act(ago(days), "asked-again", "curator", true);
            act(ago(days), "recommended", "scoring", false, "Archive mail");
            station = other;
            act(ago(days), "asked-person", "kernel", false);
            moved(ago(days), "waiting");
            return this;
        }

        /** The person picked something from the list, and the kernel has not recorded it yet. */
        Kourier picked(double days, String what) {
            act(ago(days), "chose", "curator", true, what);
            standing = Standing.IN_DIALOG;
            return this;
        }

        private void act(Instant at, String act, String role, boolean person, String... values) {
            trail.add(new Passage.Act(at, act, !older || !role.equals("kernel"), Optional.of(new Doer(station, role, person)), List.of(values), ""));
            last = at;
        }

        private void moved(Instant at, String list, String... decision) {
            trail.add(new Passage.Act(at, "moved", !older, Optional.empty(), List.of(decision), list));
        }

        /** What is done from here on is done at another station that asks its person too. */
        Kourier at(String other) {
            also.add(station);
            station = other;
            return this;
        }

        /** The person at another station picks a decision. */
        public Kourier answeredAt(String other, double days, String what) {
            return at(other).decided(days, what);
        }

        /** The person picks a decision. */
        public Kourier decided(double days, String what) {
            act(ago(days), what.equals("Archive mail") ? "accepted" : "chose", "curator", true, what);
            act(ago(days), "decided", "kernel", false, what);
            moved(ago(days), "decided", what);
            standing = Standing.SETTLED;
            decision = what;
            return this;
        }

        Kourier dismissed(double days) {
            act(ago(days), "dismissed", "curator", true);
            act(ago(days), "ended", "kernel", false);
            moved(ago(days), "finished");
            standing = Standing.CLOSED_UNSETTLED;
            return this;
        }

        Kourier done(double days) {
            act(ago(days), "marked-done", "curator", true, decision);
            moved(ago(days), "finished");
            return this;
        }

        private boolean finished() {
            return trail.getLast().listed().equals("finished");
        }

        private boolean here(String name) {
            return station.equals(name) || also.contains(name);
        }

        private Listing listing(boolean here) {
            boolean asks = standing == Standing.WAITING_FOR_CURATOR;
            return new Listing(id, "Subject of " + id, "Dana Example <dana@example.org>", asks && !here ? Standing.IN_DIALOG : standing,
                    decision, trail.size() - (here ? 0 : 1), limit, 1, last);
        }

        /** What a station tells of its way. Each has the question to its own person, and keeps it to itself. */
        private Passage wayAt(String name) {
            Passage way = way(here(name));
            if (!also.contains(name) && !first.containsKey(name)) {
                return way;
            }
            List<Passage.Act> told = new ArrayList<>(way.trail());
            if (!also.contains(name)) {
                told = new ArrayList<>(trail.subList(0, first.get(name)));
                trail.subList(first.get(name), trail.size()).stream().filter(way.trail()::contains).forEach(told::add);
            }
            for (int i = told.size() - 1; i >= 0; i--) {
                if (told.get(i).act().equals("asked-person")) {
                    told.set(i, new Passage.Act(told.get(i).at(), "asked-person", !older, Optional.of(new Doer(name, "kernel", false)), List.of(), ""));
                    break;
                }
            }
            return new Passage(id, way.process(), way.steps(), way.note(), way.decision(), way.word(), way.doneWord(), way.takesDone(), told);
        }

        private Passage way(boolean here) {
            // A person's own station alone has the question to them, and the word that something was carried out.
            List<Passage.Act> told = here ? trail : trail.stream().filter(act -> !act.act().equals("asked-person") && !act.act().equals("marked-done")
                    && !act.listed().equals("waiting") && !(act.listed().equals("finished") && standing == Standing.SETTLED)).toList();
            boolean recording = standing == Standing.IN_DIALOG && Set.of("chose", "accepted").contains(trail.getLast().act());
            boolean decides = recording || standing == Standing.WAITING_FOR_CURATOR && here;
            return new Passage(id, ProcessText.NONE, List.of(
                    step(Passage.ARRIVES, Passage.State.DONE, ""),
                    step(Passage.RECOMMEND, standing.over() || decides ? Passage.State.DONE : Passage.State.HERE, ""),
                    step(Passage.DECIDE, standing.over() ? Passage.State.DONE : decides ? Passage.State.HERE : Passage.State.AHEAD,
                            recording ? "recording" : decision),
                    step(Passage.CARRY, standing.over() && !finished() ? Passage.State.HERE : Passage.State.AHEAD, "")), "", decision, "",
                    Optional.of(decision.equals("Defer mail") || decision.equals("Delegate mail") || decision.isEmpty() ? "" : "Done"),
                    Optional.empty(), told);
        }
    }

    private static Passage.Step step(String id, Passage.State state, String note) {
        return new Passage.Step(id, state, Optional.empty(), note);
    }

    public Overview overview() {
        List<StationReading> readings = new ArrayList<>();
        for (String name : stations) {
            StationAddress address = new StationAddress(name + ".local", name, name.equals(stations.getFirst()));
            if (away.contains(name)) {
                readings.add(StationReading.failed(address, name + " did not answer."));
                continue;
            }
            List<Listing> listed = new ArrayList<>();
            Map<String, Passage> ways = new HashMap<>();
            for (Kourier each : kouriers.values()) {
                Kourier kourier = each.unaware.getOrDefault(name, each);
                boolean here = kourier.here(name);
                if (here || !kourier.alone) {
                    listed.add(kourier.listing(here));
                    if (!wayless.contains(name)) {
                        Passage way = kourier.wayAt(name);
                        ways.put(kourier.id, !trailless.contains(name) ? way : new Passage(way.kourier(), way.process(), way.steps(), way.note(),
                                way.decision(), way.word(), way.doneWord(), way.takesDone(), List.of()));
                    }
                }
            }
            readings.add(new StationReading(address, Optional.of(new StationStatus("1", true, Optional.of(NOW), List.of(), 0, true,
                    Set.of("scoring", "kernel", "curator"))), listed, ways, StationReading.Gaps.NONE, ""));
        }
        return Overview.of(NOW, readings);
    }
}
