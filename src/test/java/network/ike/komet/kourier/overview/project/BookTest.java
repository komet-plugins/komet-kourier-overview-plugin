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
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The file a person's projects are in. */
class BookTest {

    private static final Instant AT = Instant.parse("2026-12-31T20:00:00Z");

    @TempDir
    Path home;

    private static ProjectActivity activity(String id, Set<String> after, String... reviews) {
        return new ProjectActivity(id, "Activity " + id, Optional.empty(), after, List.of(), List.of(reviews), "", Optional.empty());
    }

    private static Book full() {
        return new Book(List.of(new Project("p", "Release \"4\"", List.of(
                new ProjectActivity("a", "Übersetzung", Optional.of(LocalDate.of(2027, 1, 8)), Set.of(),
                        List.of(new ProjectActivity.Need("k1", true), new ProjectActivity.Need("k2", false)), List.of("r"), "", Optional.empty()),
                new ProjectActivity("b", "Notes", Optional.empty(), Set.of("a"), List.of(), List.of(), "Dana", Optional.of(AT))))),
                List.of(new DualReview("r", "Item 7", List.of("k3", "k4"), List.of("k5"), List.of(), AT, Optional.empty()),
                        new DualReview("s", "Item 8", List.of(), List.of(), List.of("k6"), AT, Optional.of(AT))),
                new People(Map.of("desk", "Anna"), Optional.of(Set.of("desk"))));
    }

    @Test
    void whatIsWrittenIsReadAgain() throws IOException {
        BookStore store = new BookStore(home);
        assertEquals(Book.EMPTY, store.read());
        assertFalse(Files.exists(home.resolve(".ike")), "looking makes no folder");
        assertEquals(full(), store.change(book -> full()));
        assertEquals(full(), new BookStore(home).read());
        assertEquals(Set.of("k1", "k2", "k3", "k4", "k5", "k6"), full().kouriers());
        Seen seen = new Seen(Map.of("k1", new Seen.OfKourier(Optional.of(AT), Optional.empty(), Set.of("lab", "desk"), Optional.of(AT), Optional.of(AT), Optional.of("lab"),
                        Set.of("lab"), Set.of("lab", "ward"), false), "k2", new Seen.OfKourier(Optional.empty(), Optional.empty(), Set.of(), Optional.empty(), Optional.empty(), Optional.of("desk"),
                        Set.of(), Set.of(), true)),
                Map.of("r", new Seen.OfReview("k4", "k5", AT, Finding.DIFFERENT)));
        assertEquals(Optional.empty(), store.keep((book, before) -> {
            assertEquals(full(), book);
            assertEquals(Optional.of(Seen.NOTHING), before);
            return seen;
        }));
        assertEquals(seen, store.seen());
        try (var files = Files.list(home.resolve(".ike").resolve(BookStore.FOLDER))) {
            assertEquals(List.of("lock", "projects.json", "seen.json"), files.map(file -> file.getFileName().toString()).sorted().toList());
        }
    }

    @Test
    void aFileThatCannotBeReadIsNeverWrittenOver() throws IOException {
        Path file = Files.createDirectories(home.resolve(".ike").resolve(BookStore.FOLDER)).resolve("projects.json");
        for (String text : List.of("{ not json", "{}", "{\"form\": 2, \"projects\": []}",
                "{\"form\": 1, \"projects\": [{\"id\": \"p\", \"name\": \"P\", \"activities\": [{\"id\": \"a\", \"name\": \"A\", \"after\": [\"a\"]}]}]}")) {
            Files.writeString(file, text);
            BookStore store = new BookStore(home);
            IOException why = assertThrows(IOException.class, store::read);
            assertTrue(why.getMessage().endsWith("."), why.getMessage());
            assertThrows(IOException.class, () -> store.change(book -> full()));
            assertThrows(IOException.class, () -> store.keep((book, before) -> Seen.NOTHING), "it is not known which kouriers count");
            assertFalse(Files.exists(file.resolveSibling("seen.json")));
            assertEquals(text, Files.readString(file));
        }
    }

    /** What the card saw is worth more than a new beginning, so a file with it that cannot be read is put aside. */
    @Test
    void whatWasSeenIsPutAsideWhereItCannotBeRead() throws IOException {
        Path folder = Files.createDirectories(home.resolve(".ike").resolve(BookStore.FOLDER));
        BookStore store = new BookStore(home);
        for (int i = 1; i <= 2; i++) {
            Files.writeString(folder.resolve("seen.json"), "nothing " + i);
            assertThrows(IOException.class, store::seen);
            assertEquals(Optional.of("seen-" + i + ".json"), store.keep((book, before) -> {
                assertEquals(Optional.empty(), before);
                return Seen.NOTHING;
            }));
            assertEquals(Seen.NOTHING, store.seen());
            assertEquals("nothing " + i, Files.readString(folder.resolve("seen-" + i + ".json")));
        }
    }

    /** A newer Komet may have written the file. Then its form is not known, and it is still known which kouriers are in it. */
    @Test
    void theKouriersAreKnownThoughTheFormIsNot() throws IOException {
        BookStore store = new BookStore(home);
        assertEquals(new BookStore.Named(Set.of(), false), store.named());
        Path file = Files.createDirectories(home.resolve(".ike").resolve(BookStore.FOLDER)).resolve("projects.json");
        String one = "0b2f1c1e-7a55-4c0d-9a63-0123456789ab";
        String other = "0B2F1C1E-7A55-5C0D-9A63-0123456789AC";
        Files.writeString(file, "{\"form\": 9, \"pairs\": [[\"" + one + "\", \"" + other + "\"]], \"none\": \"0b2f1c1e-7a55\"}");
        assertThrows(IOException.class, store::read);
        assertEquals(new BookStore.Named(Set.of(one, other), true), store.named());
        // Of a file that was cut short, or that somebody emptied, it is not known what else it named.
        for (String left : List.of("{\"form\": 1, \"pairs\": [[\"" + one + "\", \"0B2F1C", "{\"pairs\": \"" + one + "\"}")) {
            Files.writeString(file, left);
            assertEquals(new BookStore.Named(Set.of(one), false), store.named(), left);
        }
        Files.writeString(file, "");
        assertEquals(new BookStore.Named(Set.of(), false), store.named());
    }

    @Test
    void whatCannotBeAddedIsRefusedWithTheReason() {
        Book book = full();
        assertEquals("", book.taken("k3", "r"));
        assertEquals("", book.taken("new", "r"));
        assertEquals("It belongs to the dual review \"Item 7\".", book.taken("k3", "s"));
        assertEquals("The activity \"Übersetzung\" waits for this kourier itself. Take it out there first.", book.taken("k1", "s"));
        assertEquals("", book.taken("k1", ""));
        assertTrue(book.taken("k6", "").startsWith("This is a kourier of the dual review \"Item 8\"."));
        assertEquals("", book.closed("p", "a"));
        assertEquals("Somebody said that the activity \"Notes\" is done. Say first that it is not.", book.closed("p", "b"));
        assertEquals("The activity is no longer there. Choose another one.", book.closed("p", "gone"));
        assertEquals("The activity is no longer there. Choose another one.", book.closed("gone", "a"));
    }

    @Test
    void cardsThatWriteAtTheSameTimeLoseNothing() throws Exception {
        try (ExecutorService cards = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 40; i++) {
                String id = "p" + i;
                cards.submit(() -> new BookStore(home).change(book -> book.with(new Project(id, id, List.of()))));
            }
        }
        assertEquals(40, new BookStore(home).read().projects().size());
    }

    @Test
    void activitiesCannotWaitForEachOther() {
        Project project = new Project("p", "P", List.of(activity("a", Set.of()), activity("b", Set.of("a")), activity("c", Set.of("b"))));
        assertTrue(project.wouldWaitForItself("a", Set.of("c")));
        assertTrue(project.wouldWaitForItself("a", Set.of("a")));
        assertFalse(project.wouldWaitForItself("c", Set.of("a")));
        assertEquals(Set.of("b", "c"), project.behind("a"));
        assertThrows(IllegalArgumentException.class, () -> project.with(activity("a", Set.of("c"))));
        assertThrows(IllegalArgumentException.class, () -> project.with(activity("a", Set.of("gone"))));
        assertEquals(Set.of(), project.without("b").activity("c").orElseThrow().after());
    }

    @Test
    void aDualReviewIsNeededByOneActivity() {
        Book book = new Book(List.of(new Project("p", "P", List.of(activity("a", Set.of(), "r"), activity("b", Set.of())))),
                List.of(new DualReview("r", "R", List.of(), List.of(), List.of(), AT, Optional.empty())), People.NONE);
        assertEquals("a", book.place("r").orElseThrow().activity().id());
        Book moved = book.neededBy("r", "p", "b");
        assertEquals("b", moved.place("r").orElseThrow().activity().id());
        assertEquals(List.of(), moved.withoutActivity("p", "b").reviews());
        assertEquals(1, moved.withoutActivity("p", "a").reviews().size());
        assertEquals(Optional.empty(), book.neededBy("r", "", "").place("r"));
        assertEquals(Book.EMPTY, book.withoutProject("p"));
        assertEquals(List.of(), book.withoutReview("r").projects().getFirst().activity("a").orElseThrow().reviews());
        assertThrows(IllegalArgumentException.class, () -> new Book(book.projects(), List.of(), People.NONE));
    }
}
