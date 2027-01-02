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

import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.BookStore;
import network.ike.komet.kourier.overview.project.DualReview;
import network.ike.komet.kourier.overview.project.People;
import network.ike.komet.kourier.overview.project.Project;
import network.ike.komet.kourier.overview.project.ProjectActivity;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A folder that stands for a person's home folder, with stations that do not exist: their command
 * prints answers written here. The kouriers are invented, and of every age and in every place,
 * which a real station made for a test a moment ago cannot have.
 *
 * <p>The card can be tried on it in a real Komet: run {@link #main} with a folder, and start Komet
 * with {@code -Dnetwork.ike.komet.kourier.home=<folder>}.
 */
final class DemoHome {

    /** One line per invented kourier that is not finished. */
    static final int OPEN = 18;
    /** The invented kouriers that are. */
    static final int FINISHED = 12;

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Duration MINUTE = Duration.ofMinutes(1);

    private final Path home;
    private final Instant now;
    private String hidden = "";
    private final String process;
    private final ArrayNode desk = JSON.createArrayNode();
    private final ArrayNode studio = JSON.createArrayNode();
    private final Map<String, ArrayNode> lists = Map.of("lab", JSON.createArrayNode(), "clinic", JSON.createArrayNode());

    private DemoHome(Path home, Instant now) throws IOException {
        this.home = home;
        this.now = now;
        try (InputStream in = DemoHome.class.getResourceAsStream("model/chose-junk.json")) {
            this.process = JSON.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8)).get("process").asString();
        }
    }

    /**
     * Writes a folder with invented stations.
     *
     * @param arguments the folder
     */
    public static void main(String[] arguments) throws IOException {
        writeWithProjects(Path.of(arguments[0]), Instant.now());
    }

    /** Writes the folder. */
    static Path write(Path home, Instant now) throws IOException {
        new DemoHome(home, now).write();
        return home;
    }

    /** The reviewers' stations, which only a folder with projects has. */
    private static final List<String> REVIEWERS = List.of("lab", "clinic");

    /**
     * Writes a folder with the same stations and kouriers, and with two stations more, whose persons review items for
     * projects.
     */
    static Path writeWithProjects(Path home, Instant now) throws IOException {
        return writeWithProjects(home, now, NO);
    }

    /** Writes it with another answer in the review of "Malignant wound" that is in while the other one is out. */
    static Path writeWithProjects(Path home, Instant now, String hidden) throws IOException {
        DemoHome demo = new DemoHome(home, now);
        demo.hidden = hidden;
        demo.reviews();
        demo.write();
        for (String station : REVIEWERS) {
            demo.station(station, demo.lists.get(station), true, List.of(), 0, "Mail adapter", "Scoring", "Kernel", "Curator");
        }
        demo.projects();
        return home;
    }

    private String kourier(String subject) {
        return UUID.nameUUIDFromBytes(subject.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** One of the two messages that ask for a review of an item, or the one that asks for its adjudication. */
    private Story asks(String item, String station, String sender, double days) {
        return new Story(subject(item, station), sender, d(days), station).clock().recommend(m(4), "Keep in inbox");
    }

    private static String subject(String item, String station) {
        return (station.equals("desk") ? "Please adjudicate: " : "Please review for the " + station + ": ") + item;
    }

    /** Every station of the fleet has it, and its person's station has the last entry alone. */
    private void fleet(Story story) throws IOException {
        for (String station : List.of("desk", "lab", "clinic")) {
            put(station, station.equals("desk") ? desk : lists.get(station), story, 40,
                    station.equals(story.station) || !story.lastEntryStaysHere() ? 0 : 1);
        }
    }

    /**
     * One item of a dual review.
     *
     * @param item      its name
     * @param days      how long ago the two were asked
     * @param first     how many days the first took, and what they answered; how long they are waited for when it is empty
     * @param second    the same for the second; null when nobody was asked
     * @param third     the same for the third
     */
    private record Item(String item, double days, Answer first, Answer second, Answer third) {
    }

    private record Answer(String station, double days, String what) {
    }

    private static final String YES = "Keep in inbox";
    private static final String NO = "Archive mail";

    private static Answer lab(double days, String what) {
        return new Answer("lab", days, what);
    }

    private static Answer clinic(double days, String what) {
        return new Answer("clinic", days, what);
    }

    private static final List<Item> TERMS = List.of(
            new Item("Pressure injury, stage 1", 15, lab(6.2, YES), clinic(0.8, YES), null),
            new Item("Pressure injury, stage 2", 15, lab(7.1, YES), clinic(1.1, YES), null),
            new Item("Deep tissue injury", 15, lab(7.9, NO), clinic(1.4, NO), null),
            new Item("Venous leg ulcer", 14, lab(8.3, YES), clinic(0.6, NO), new Answer("desk", 1.2, YES)),
            new Item("Arterial leg ulcer", 14, lab(6.6, YES), clinic(2.1, YES), null),
            new Item("Diabetic foot ulcer", 12, lab(5.4, NO), clinic(0.9, YES), new Answer("desk", 3.6, "")),
            new Item("Surgical wound dehiscence", 12, lab(7.7, YES), clinic(1.9, NO), null),
            new Item("Skin tear, category 3", 9, lab(9, ""), clinic(0.7, YES), null),
            new Item("Malignant wound", 8, lab(8, ""), clinic(1.6, NO), null),
            new Item("Pilonidal sinus", 6, lab(6, ""), clinic(6, ""), null),
            new Item("Burn, partial thickness", 2, lab(2, ""), clinic(0.4, YES), null),
            new Item("Frostbite", 1, lab(1, ""), null, null));

    private static final List<Item> SIDES = List.of(
            new Item("Laterality of the hand", 11, lab(4.8, YES), clinic(0.5, YES), null),
            new Item("Laterality of the foot", 11, lab(5.2, "Defer mail"), clinic(1.3, YES), null),
            new Item("Laterality of the kidney", 10, lab(3.9, YES), clinic(0.9, "Defer mail"), null),
            new Item("Laterality of the lung", 3, new Answer("desk", 3, ""), clinic(1.0, YES), null));

    private void reviews() throws IOException {
        for (List<Item> items : List.of(TERMS, SIDES)) {
            for (Item item : items) {
                for (Answer one : new Answer[] {item.first(), item.second(), item.third()}) {
                    if (one != null) {
                        double days = one == item.third() ? one.what().isEmpty() ? one.days()
                                : item.days() - Math.max(item.first().days(), item.second().days()) - 0.1 : item.days();
                        Story story = asks(item.item(), one.station(), "Term Desk <terms@example.org>", days);
                        if (item.item().equals("Malignant wound") && !one.what().isEmpty()) {
                            story.choose(d(one.days()), hidden).done(d(0.1));
                        } else if (one.what().equals(YES)) {
                            story.accept(d(one.days())).done(d(0.1));
                        } else if (!one.what().isEmpty()) {
                            story.choose(d(one.days()), one.what());
                            if (one.what().equals(NO)) {
                                story.done(d(0.1));
                            }
                        }
                        fleet(story);
                    }
                }
            }
        }
    }

    private void projects() throws IOException {
        LocalDate today = LocalDate.ofInstant(now, ZoneId.systemDefault());
        Optional<LocalDate> none = Optional.empty();
        List<DualReview> reviews = new ArrayList<>();
        Project release = new Project("release", "Wound terminology, release 4", List.of(
                new ProjectActivity("choose", "Choose the terms", none, Set.of(), List.of(), List.of(), "Dana", Optional.of(now.minus(d(16)))),
                activity("terms", "Review the terms", today.plusDays(2), Set.of("choose"), "").withReviews(needed(TERMS, reviews)),
                activity("questions", "Answer the questions about the mapping", today.plusDays(4), Set.of(), "", "Question about the mapping file",
                        "Please forward to whoever owns the value sets"),
                activity("notes", "Write the release notes", today.plusDays(6), Set.of("terms"), "Priya"),
                activity("publish", "Publish the release", today.plusDays(9), Set.of("notes", "questions"), "Dana")));
        Project pilot = new Project("pilot", "Laterality pilot", List.of(
                activity("sides", "Pilot review", today.minusDays(1), Set.of(), "").withReviews(needed(SIDES, reviews)),
                activity("report", "Report what the pilot showed", today.plusDays(12), Set.of("sides"), "")));
        Project march = new Project("march", "March working group", List.of(
                activity("travel", "Get the travel approved", today.plusDays(10), Set.of(), "", "Approve travel to the March working group"),
                new ProjectActivity("book", "Book the trip", none, Set.of("travel"), List.of(), List.of(), "", Optional.empty())));
        // All these stations are on one Mac, and only one of them is the person's own.
        new BookStore(home).change(nothing -> new Book(List.of(release, pilot, march), reviews,
                new People(Map.of(), Optional.of(Set.of("desk")))));
    }

    private ProjectActivity activity(String id, String name, LocalDate due, Set<String> after, String doer, String... subjects) {
        return new ProjectActivity(id, name, Optional.of(due), after, Arrays.stream(subjects)
                .map(subject -> new ProjectActivity.Need(kourier(subject), false)).toList(), List.of(), doer, Optional.empty());
    }

    /** Adds the dual reviews of some items, and gives their identifiers. */
    private List<String> needed(List<Item> items, List<DualReview> reviews) {
        for (Item item : items) {
            reviews.add(new DualReview("review-" + kourier(item.item()), item.item(), part(item, item.first()), part(item, item.second()),
                    part(item, item.third()), now.minus(d(16)), Optional.empty()));
        }
        return items.stream().map(item -> "review-" + kourier(item.item())).toList();
    }

    private List<String> part(Item item, Answer one) {
        return one == null ? List.of() : List.of(kourier(subject(item.item(), one.station())));
    }

    /** One invented kourier, written line by line. */
    private final class Story {

        private final String kourier;
        private final String subject;
        private final String sender;
        private final List<ObjectNode> trail = new ArrayList<>();
        private Instant at;
        private int commits;
        private int round;
        private String station;
        private String state = "IN_DIALOG";
        private String decision = "";
        private String how = "";
        private Instant decidedAt;
        private boolean finished;
        private boolean recording;
        private String recommended = "";
        private boolean clock;

        Story(String subject, String sender, Duration age) {
            this(subject, sender, age, "desk");
        }

        Story(String subject, String sender, Duration age, String station) {
            this.station = station;
            this.kourier = UUID.nameUUIDFromBytes(subject.getBytes(StandardCharsets.UTF_8)).toString();
            this.subject = subject;
            this.sender = sender;
            this.at = now.minus(age);
            act("arrived", "mail-adapter", false);
        }

        private Story act(String act, String role, boolean person, String... values) {
            ObjectNode line = JSON.createObjectNode();
            boolean timed = clock || !role.equals("kernel");
            line.put("at", at.toString()).put("act", act).put("timed", timed).put("station", station).put("role", role)
                    .put("person", person);
            ArrayNode all = line.putArray("values");
            Arrays.stream(values).forEach(all::add);
            if (role.equals("kernel")) {
                line.put("round", ++round);
            }
            trail.add(line);
            commits++;
            return this;
        }

        private void moved(String list) {
            ObjectNode line = JSON.createObjectNode();
            line.put("at", at.toString()).put("act", "moved").put("timed", clock).put("listed", list);
            if (list.equals("decided")) {
                line.put("disposition", "x").put("name", decision);
            }
            trail.add(line);
        }

        Story after(Duration length) {
            at = at.plus(length);
            return this;
        }

        Story recommend(Duration after, String... what) {
            after(after).act("recommended", "scoring", false, what).act("asked-person", "kernel", false).moved("waiting");
            recommended = what[0];
            state = "WAITING_FOR_CURATOR";
            return this;
        }

        /** Its station has the software of 2026-12-31, whose kernel gives the time of what it writes. */
        Story clock() {
            clock = true;
            return this;
        }

        Story at(String name) {
            station = name;
            return this;
        }

        Story choose(Duration after, String what) {
            return decide(after, "chose", what);
        }

        Story accept(Duration after) {
            return decide(after, "accepted", recommended);
        }

        /** A person picks from the list, and the station has not recorded that yet. */
        Story pick(Duration after, String what) {
            after(after).act("chose", "curator", true, what);
            state = "IN_DIALOG";
            recording = true;
            return this;
        }

        private Story decide(Duration after, String act, String what) {
            after(after).act(act, "curator", true, what);
            how = act;
            decidedAt = at;
            decision = what;
            after(MINUTE.multipliedBy(4)).act("scored", "scoring", false, what).act("returned-choice", "kernel", false, what);
            after(MINUTE).act("accepted-own-choice", "curator", false, what).act("decided", "kernel", false, what).moved("decided");
            state = "SETTLED";
            return this;
        }

        Story askAgain(Duration after) {
            after(after).act("asked-again", "curator", true, recommended);
            state = "IN_DIALOG";
            return this;
        }

        Story dismiss(Duration after) {
            after(after).act("dismissed", "curator", true, recommended).act("ended", "kernel", false).moved("finished");
            state = "CLOSED_UNSETTLED";
            finished = true;
            return this;
        }

        Story done(Duration after) {
            after(after).act("marked-done", "curator", true, decision).moved("finished");
            finished = true;
            return this;
        }

        Story stop() {
            moved("stopped");
            state = "SET_ASIDE";
            return this;
        }

        /** Whether another station's copy lacks the last entry, as it does in a fleet that works as it should. */
        private boolean lastEntryStaysHere() {
            return state.equals("WAITING_FOR_CURATOR") || finished && state.equals("SETTLED");
        }

        ObjectNode listed(int limit, int fewer) {
            String state = fewer > 0 && !finished ? "IN_DIALOG" : this.state;
            String decision = fewer > 0 && !finished ? "" : this.decision;
            ObjectNode one = JSON.createObjectNode();
            one.put("kourier", kourier).put("subject", subject).put("sender", sender).put("state", state);
            if (decision.isEmpty()) {
                one.putNull("disposition");
            } else {
                one.put("disposition", decision);
            }
            return one.put("commits", commits - fewer).put("hopBudget", limit).put("rounds", round).put("heads", 1)
                    .put("lastChange", (at.isAfter(now) ? now : at).toString());
        }

        ObjectNode way(int fewer) {
            List<ObjectNode> trail = new ArrayList<>(this.trail);
            for (int left = fewer; left > 0; trail.removeLast()) {
                left -= trail.getLast().get("act").asString().equals("moved") ? 0 : 1;
            }
            String state = fewer > 0 && !this.finished ? "IN_DIALOG" : this.state;
            boolean finished = this.finished && fewer == 0;
            Instant decidedAt = fewer > 0 && !this.finished ? null : this.decidedAt;
            String decision = decidedAt == null ? "" : this.decision;
            ObjectNode way = JSON.createObjectNode();
            way.put("kourier", kourier).put("process", process);
            ArrayNode steps = way.putArray("steps");
            boolean recommendedYet = recording || !recommended.isEmpty() && !state.equals("IN_DIALOG") && !state.equals("SET_ASIDE");
            step(steps, "arrives", "done", trail.getFirst().get("at").asString(), "");
            step(steps, "recommend", recommendedYet ? "done" : "here", "", "");
            step(steps, "needed", recommendedYet ? "done" : "ahead", "", "");
            step(steps, "decide", decidedAt != null ? "done" : recording || state.equals("WAITING_FOR_CURATOR") ? "here"
                    : state.equals("CLOSED_UNSETTLED") ? "done" : "ahead", decidedAt == null ? "" : decidedAt.toString(),
                    recording ? "recording" : decidedAt == null ? "" : how);
            step(steps, "carry", decidedAt == null ? state.equals("CLOSED_UNSETTLED") ? "passed-by" : "ahead"
                    : finished ? "done" : "here", "", "");
            step(steps, "finished", finished ? "here" : "ahead", "", "");
            way.put("note", decidedAt == null || finished ? ""
                    : "Kourier does not change the mailbox yet, so the message is still where it was.");
            way.put("decision", decision);
            way.put("personCanSayDone", decidedAt != null && !finished && !List.of("Defer mail", "Delegate mail").contains(decision));
            way.put("doneWord", switch (decision) {
                case "", "Defer mail", "Delegate mail" -> "";
                case "Reply needed" -> "Replied";
                default -> "Done";
            });
            if (decidedAt != null) {
                way.putObject("took").put("from", "decide").put("to", "carry").put("word", switch (decision) {
                    case "Mark as junk" -> "junk";
                    case "Delegate mail" -> "delegated";
                    case "Unsubscribe from list" -> "unsubscribe";
                    case "Keep in inbox" -> "kept in inbox";
                    case "Reply needed" -> "reply needed";
                    default -> "archive";
                });
            }
            ArrayNode lines = way.putArray("trail");
            trail.forEach(lines::add);
            return way;
        }

        private static void step(ArrayNode steps, String id, String state, String at, String how) {
            ObjectNode step = steps.addObject().put("step", id).put("state", state);
            if (!at.isEmpty()) {
                step.put("at", at);
            }
            if (!how.isEmpty()) {
                step.put("how", how);
            }
        }
    }

    private static Duration d(double days) {
        return Duration.ofMinutes(Math.round(days * 24 * 60));
    }

    private static Duration m(long minutes) {
        return Duration.ofMinutes(minutes);
    }

    private void write() throws IOException {
        // The studio stopped 0.9 days ago, so nothing that came after that is there.
        // For a person
        both(new Story("Second review of concept model, chapter 4", "Rosa Marsh <rosa@example.org>", d(34)).recommend(m(6), "Reply needed"), 40);
        both(new Story("Term request: chronic wound, plantar", "Term Desk <terms@example.org>", d(16)).recommend(m(4), "Delegate mail"), 40);
        both(new Story("Adjudicate: laterality of the finding", "Ilya Brandt <ilya@example.org>", d(9)).recommend(m(5), "Reply needed", "Defer mail"), 40);
        both(new Story("Approve travel to the March working group", "Travel Office <travel@example.org>", d(3.2)).recommend(m(3), "Reply needed"), 40);
        here(new Story("Notes of Tuesday's modeling call", "Priya Nolan <priya@example.org>", d(1.6)).recommend(m(4), "Archive mail"), 40);
        here(new Story("Can you look at the draft agenda?", "Dana Example <dana@example.org>", d(0.4)).recommend(m(8), "Reply needed")
                .askAgain(m(90)).recommend(m(5), "Defer mail"), 13);
        here(new Story("Quarterly storage report", "Reports <reports@example.org>", m(38)).recommend(m(4), "Archive mail"), 40);
        // With the services
        here(new Story("Room change for Friday", "Facilities <rooms@example.org>", m(3)), 40);
        here(new Story("Quick question about lunch", "Sam Ortiz <sam@example.org>", m(56)).recommend(m(4), "Archive mail").pick(m(51), "Reply needed"), 40);
        here(new Story("Question about the mapping file", "Sam Ortiz <sam@example.org>", d(0.2)).recommend(m(5), "Archive mail").askAgain(m(280)), 40);
        // Stuck
        here(new Story("Re: Re: Re: Fwd: Dose form review", "Lab List <lab-list@example.org>", d(5)).recommend(m(4), "Archive mail").askAgain(m(30))
                .after(m(4)).act("recommended", "scoring", false, "Archive mail").stop(), 4);
        there(new Story("Vendor newsletter, winter issue", "News <news@example.net>", d(0.9)), 40);
        // Decided, not carried out
        both(new Story("Invitation to review a manuscript", "Editor <editor@example.org>", d(26)).recommend(m(5), "Reply needed").accept(d(2)), 40);
        both(new Story("New badge photo", "Security Desk <badge@example.org>", d(12)).recommend(m(3), "Archive mail").choose(d(0.5), "Reply needed"), 40);
        here(new Story("50% off label printers", "Deals <deals@example.net>", d(6)).recommend(m(3), "Archive mail").choose(d(0.1), "Mark as junk"), 40);
        both(new Story("Please forward to whoever owns the value sets", "Ilya Brandt <ilya@example.org>", d(4)).recommend(m(6), "Reply needed")
                .choose(d(1), "Delegate mail"), 40);
        // The studio stopped before it was told of the decision, so its copy is behind.
        Story minutes = new Story("Minutes of the terminology board", "Priya Nolan <priya@example.org>", d(2.4)).recommend(m(4), "Archive mail").accept(d(1.9));
        put("desk", desk, minutes, 40, 0);
        put("studio", studio, minutes, 40, 6);
        here(new Story("Your subscription renews soon", "Billing <billing@example.net>", d(0.7)).recommend(m(2), "Archive mail")
                .choose(d(0.3), "Unsubscribe from list"), 40);
        // Finished
        String[] ends = {"accept", "junk", "accept", "dismiss", "accept", "reply", "accept", "junk", "accept", "keep", "accept", "accept"};
        for (int i = 0; i < FINISHED; i++) {
            Story story = new Story("Finished message " + (i + 1), "Archive <archive@example.org>", d(20 + 2.5 * i))
                    .recommend(m(3 + i % 4), "Archive mail").at(i % 3 == 0 ? "studio" : "desk");
            Duration length = d(0.05 + 0.35 * i);
            switch (ends[i]) {
                case "junk" -> story.choose(length, "Mark as junk").done(d(0.5 + i));
                case "reply" -> story.choose(length, "Reply needed").done(d(3));
                case "keep" -> story.choose(length, "Keep in inbox").done(d(1));
                case "dismiss" -> story.dismiss(length);
                default -> story.accept(length).done(d(0.2 + 0.4 * i));
            }
            both(story, 40);
        }
        station("desk", desk, true, List.of("The mailbox did not answer within 30 seconds."), 0, "Mail adapter", "Scoring", "Kernel", "Curator");
        station("studio", studio, false, List.of(), 3, "Kernel", "Curator");
        writeCommand();
    }

    private void here(Story story, int limit) throws IOException {
        put("desk", desk, story, limit, 0);
    }

    private void there(Story story, int limit) throws IOException {
        put("studio", studio, story, limit, 0);
    }

    /**
     * A kourier both stations hold. The question to a person is at the person's station only, and so is
     * the person's word that a decision was carried out.
     */
    private void both(Story story, int limit) throws IOException {
        int fewer = story.lastEntryStaysHere() ? 1 : 0;
        boolean here = story.station.equals("desk");
        put("desk", desk, story, limit, here ? 0 : fewer);
        put("studio", studio, story, limit, here ? fewer : 0);
    }

    private void put(String station, ArrayNode list, Story story, int limit, int fewer) throws IOException {
        list.add(story.listed(limit, fewer));
        Path answers = Files.createDirectories(answers(station));
        Files.writeString(answers.resolve("curator-process-" + story.kourier), story.way(fewer).toString());
        Files.writeString(answers.resolve("curator-message-" + story.kourier), DemoMail.message(story.kourier, story.subject, story.sender,
                Instant.parse(story.trail.getFirst().get("at").asString()), story.round, story.commits - fewer));
        if (story.subject.equals(DemoMail.PICTURES)) {
            Files.writeString(answers.resolve("curator-pictures-" + story.kourier), DemoMail.pictures(story.kourier));
        }
    }

    private Path answers(String station) {
        return home.resolve(".ike").resolve("kourier").resolve("answers").resolve(station);
    }

    private void station(String name, ArrayNode kouriers, boolean running, List<String> failures, int refused, String... services)
            throws IOException {
        ObjectNode status = JSON.createObjectNode();
        status.put("station", name).put("version", "1").put("running", running);
        if (running) {
            status.put("lastPassAt", now.minus(m(1)).toString());
        } else {
            status.putNull("lastPassAt");                           // a station that does not run does not tell
        }
        ArrayNode failed = status.putArray("lastPassFailures");
        failures.forEach(failed::add);
        status.put("deadLetters", refused).put("inFleet", true);
        ArrayNode all = status.putArray("services");
        for (String service : services) {
            all.addObject().put("name", service);
        }
        Files.writeString(answers(name).resolve("status"), status.toString());
        Files.writeString(answers(name).resolve("kouriers"), kouriers.toString());
        Path folder = Files.createDirectories(home.resolve(".ike").resolve("kourier").resolve("stations").resolve(name));
        Files.writeString(folder.resolve("station.properties"), "");
    }

    /** The command, which prints the answer that was written for its words. */
    private void writeCommand() throws IOException {
        Path command = home.resolve(".ike").resolve("kourier").resolve("bin").resolve("kourier");
        Files.createDirectories(command.getParent());
        Files.writeString(command, """
                #!/bin/sh
                # Prints the answer an invented station gives: --station <name> <question> [<kourier>]
                # A test can hold the answers to a question back with a file.
                while [ -f "$(dirname "$0")/../answers/hold-$3" ]; do sleep 0.1; done
                file="$(dirname "$0")/../answers/$2/$3${4:+-$4}"
                if [ -f "$file" ]; then exec cat "$file"; fi
                echo "This is an invented station. It answers only what the Kourier Overview asks." >&2
                exit 1
                """);
        Files.setPosixFilePermissions(command, PosixFilePermissions.fromString("rwx------"));
    }
}
