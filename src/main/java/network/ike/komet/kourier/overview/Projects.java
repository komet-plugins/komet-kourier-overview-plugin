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

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import network.ike.komet.kourier.overview.model.Choice;
import network.ike.komet.kourier.overview.model.Doer;
import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.Passage;
import network.ike.komet.kourier.overview.model.Tracked;
import network.ike.komet.kourier.overview.project.Board;
import network.ike.komet.kourier.overview.project.Book;
import network.ike.komet.kourier.overview.project.BookStore;
import network.ike.komet.kourier.overview.project.DualReview;
import network.ike.komet.kourier.overview.project.Seen;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * The person's projects and dual reviews, and what follows from them for the kouriers the stations tell of. The
 * projects are kept in the person's home folder, where each Kourier Overview card of every Komet reads and changes them.
 *
 * <p>Every method is called on the JavaFX thread.
 */
final class Projects {

    /** What a change that no longer fits what is there now is answered with. */
    private static final class ChangedMeanwhile extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private final Supplier<Path> home;
    private final Supplier<Instant> clock;
    private final ReadOnlyObjectWrapper<Board> board = new ReadOnlyObjectWrapper<>(Board.NOTHING);
    private Runnable readWays = () -> { };
    private Overview told = Overview.NOTHING;
    private Book book = Book.EMPTY;
    private Seen seen = Seen.NOTHING;
    private String problem = "";
    /** Whether the projects were ever read. While they were not, it is not known which answers may not be told. */
    private boolean known;
    private Set<String> withheld = Set.of();
    private boolean open;
    private String aside = "";

    /**
     * Makes them; no file is read before {@link #load()}.
     *
     * @param home  gives the person's home folder
     * @param clock says what time it is
     */
    Projects(Supplier<Path> home, Supplier<Instant> clock) {
        this.home = Objects.requireNonNull(home, "home");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** What the pages show: the projects, the dual reviews, and the kouriers without what may not be told yet. */
    ReadOnlyObjectProperty<Board> board() {
        return board.getReadOnlyProperty();
    }

    /** The projects and dual reviews. */
    Book book() {
        return book;
    }

    /** What time it is. */
    Instant now() {
        return clock.get();
    }

    /** Why the projects could not be read; empty when they could. */
    String problem() {
        return problem;
    }

    /**
     * How many kouriers are in no list and no number, because the file of the projects names them and could not be read. Two
     * of them can be the reviews of one item.
     */
    int withheld() {
        return (int) told.kouriers().stream().filter(one -> withheld.contains(one.listing().kourier())).count();
    }

    /** Whether an answer may be told that may not be, because only a part of the file could be read, or nothing. */
    boolean open() {
        return open;
    }

    /** The name under which a file was put aside that had what this card saw and could not be read; empty when none was. */
    String aside() {
        return aside;
    }

    /** Says what reads the ways of kouriers that were just named in a project for the first time. */
    void readWaysWith(Runnable reader) {
        readWays = Objects.requireNonNull(reader, "reader");
    }

    /** Reads the file, which another card may have changed. */
    void load() {
        BookStore store = new BookStore(home.get());
        try {
            read(store.read());
        } catch (IOException e) {
            problem = Objects.requireNonNullElse(e.getMessage(), "The file could not be read.");
            if (!known) {
                BookStore.Named named = store.named();
                withheld = named.uuids();
                open = !named.whole();
            }
        }
        try {
            seen = store.seen();
        } catch (IOException e) {
            // What this card saw itself still counts, and keep() puts the file aside.
        }
        work();
    }

    private void read(Book now) {
        book = now;
        problem = "";
        known = true;
        withheld = Set.of();
        open = false;
    }

    /** Takes in what the stations tell. */
    void take(Overview now) {
        told = now;
        work();
    }

    /**
     * Keeps what was seen of the kouriers of projects and dual reviews, for when a station is away. While the projects cannot
     * be read it is not known which kouriers those are, and what was kept of them stays. Another card may have added some
     * since this reading began, and what it saw of them stays too.
     */
    void keep() {
        if (!problem.isEmpty() || board.get().seen(seen).equals(seen)) {
            return;
        }
        try {
            new BookStore(home.get()).keep((now, before) -> {
                if (!now.equals(book) || before.isPresent() && !before.get().equals(seen)) {
                    read(now);
                    seen = before.orElse(seen);
                    work();
                }
                seen = board.get().seen(seen);
                return seen;
            }).ifPresent(name -> aside = name);
        } catch (IOException e) {
            // It is what the stations told, and they tell it again.
        }
    }

    private void work() {
        board.set(Board.of(told.without(withheld), book, seen, ZoneId.systemDefault()));
    }

    /**
     * Changes the projects. What the change itself throws as an {@link IllegalArgumentException} is why it cannot be made with
     * what is in the file now.
     *
     * @param part   what of the projects the change rests on
     * @param before that part when the person saw it
     * @param change makes the change
     * @return why it was not made; empty when it was
     */
    String change(Function<Book, Object> part, Object before, UnaryOperator<Book> change) {
        return change(part, before, change, "Close this and look at it again.");
    }

    /**
     * The same where no form is open.
     *
     * @param then what the person is to do where another card changed that part since
     */
    String change(Function<Book, Object> part, Object before, UnaryOperator<Book> change, String then) {
        Set<String> named = book.kouriers();
        try {
            read(new BookStore(home.get()).change(now -> {
                if (!part.apply(now).equals(before)) {
                    throw new ChangedMeanwhile();
                }
                return change.apply(now);
            }));
        } catch (ChangedMeanwhile e) {
            load();
            return "Nothing was done. This was changed in another card since. " + then;
        } catch (IllegalArgumentException e) {
            return "Nothing was done. " + e.getMessage();
        } catch (IOException e) {
            return "Nothing was done, because the file could not be read or written. " + Objects.requireNonNullElse(e.getMessage(), "");
        }
        work();
        if (!named.containsAll(book.kouriers())) {
            readWays.run();
        }
        return "";
    }

    /** Refuses a change when there is something that speaks against it. */
    static void refuse(String why) {
        if (!why.isEmpty()) {
            throw new IllegalArgumentException(why);
        }
    }

    /**
     * What becomes of the kouriers when something that names them is removed.
     *
     * @param reviews whether a dual review goes, and with it what hid the answers
     */
    static String stay(boolean reviews) {
        return "The kouriers stay as they are" + (reviews ? ", and what was answered is shown, also where a review is still out." : ".");
    }

    /** All kouriers the stations tell of, those too that no page shows. Only what the messages are is to be told of them. */
    List<Tracked> all() {
        return told.kouriers();
    }

    /** The kourier of a UUID. */
    Optional<Tracked> kourier(String id) {
        return told.kouriers().stream().filter(one -> one.listing().kourier().equals(id)).findFirst();
    }

    /** What a kourier's message is about, as a person finds it again. */
    String subject(String id) {
        return kourier(id).map(one -> one.listing().subject().isBlank() ? "(No subject)" : one.listing().subject())
                .orElse("A message that no station gave");
    }

    /** The dual review a kourier belongs to. */
    Optional<DualReview> reviewOf(String kourier) {
        return book.reviewOf(kourier);
    }

    /** The stations of the persons a kourier was given to: those that ask now, or that of the last answer. */
    static String persons(Tracked kourier) {
        Set<String> stations = new TreeSet<>();
        kourier.persons().stream().map(Doer::station).forEach(stations::add);
        if (stations.isEmpty()) {
            kourier.choices().stream().map(Choice::by).map(Doer::station).reduce((first, last) -> last).ifPresent(stations::add);
        }
        return String.join(", ", stations);
    }

    /** When a kourier's message arrived; empty when its station does not tell. */
    static Optional<Instant> arrived(Tracked kourier) {
        return kourier.passage().flatMap(way -> way.trail().stream().map(Passage.Act::at).findFirst());
    }
}
