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

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Where the {@link Book} is kept: two files in the folder {@value #FOLDER}, which stands beside that of the
 * stations. One has what persons typed. The other has what the card {@linkplain Seen saw}, so that a reading of
 * the stations never writes over what a person typed.
 *
 * <p>A change reads the file again before it writes it, so that another card, or another Komet, loses nothing.
 * A file that cannot be read is never written over. What persons typed stays where it is then, and what the card saw is
 * put aside under another name.
 */
public final class BookStore {

    /** The name of the folder. */
    public static final String FOLDER = "kourier-projects";

    private static final String BOOK = "projects.json";
    private static final String SEEN = "seen.json";
    private static final Pattern UUIDS = Pattern.compile("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");

    private final Path folder;

    /**
     * Makes the store. It creates no folder before something is written.
     *
     * @param home the folder that has {@code .ike} in it
     */
    public BookStore(Path home) {
        folder = Objects.requireNonNull(home, "home").resolve(".ike").resolve(FOLDER);
    }

    /**
     * Reads the book.
     *
     * @return the book, an empty one when none was written yet
     * @throws IOException if there is one that cannot be read; the message says why in a sentence
     */
    public Book read() throws IOException {
        try {
            return BookText.book(Files.readString(folder.resolve(BOOK)));
        } catch (NoSuchFileException e) {
            return Book.EMPTY;
        }
    }

    /**
     * What is named in a file that is no book this card can read.
     *
     * @param uuids every UUID in it, those of kouriers among them
     * @param whole whether that is all it named. It is not when the text cannot be read, or when only a part of it is left
     */
    public record Named(Set<String> uuids, boolean whole) {

        /** Copies the UUIDs. */
        public Named {
            uuids = Set.copyOf(uuids);
        }
    }

    /**
     * What is named in the file of the book, for when that cannot be read. A newer Komet may have written it, in a form this
     * card does not know.
     *
     * @return what is named in it
     */
    public Named named() {
        try {
            String text = Files.readString(folder.resolve(BOOK));
            return new Named(UUIDS.matcher(text).results().map(MatchResult::group).collect(Collectors.toSet()), BookText.whole(text));
        } catch (IOException e) {
            return new Named(Set.of(), false);
        }
    }

    /**
     * Changes the book as it is in its file now.
     *
     * @param change gives the changed book
     * @return the changed book
     * @throws IOException if the file cannot be read or written; nothing was changed then
     */
    public Book change(UnaryOperator<Book> change) throws IOException {
        return alone(() -> {
            Book before = read();
            Book after = change.apply(before);
            if (!after.equals(before)) {
                write(BOOK, BookText.of(after));
            }
            return after;
        });
    }

    private interface Task<T> {
        T run() throws IOException;
    }

    /** Runs something while no other card and no other Komet changes the files. */
    private <T> T alone(Task<T> task) throws IOException {
        synchronized (BookStore.class) {                            // a lock on a file is one of the whole program
            Files.createDirectories(folder);
            try (FileChannel channel = FileChannel.open(folder.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock held = channel.lock()) {
                return task.run();
            }
        }
    }

    /**
     * Reads what the card saw.
     *
     * @return that, nothing when it was not written yet
     * @throws IOException if there is a file that cannot be read
     */
    public Seen seen() throws IOException {
        try {
            return BookText.seen(Files.readString(folder.resolve(SEEN)));
        } catch (NoSuchFileException e) {
            return Seen.NOTHING;
        }
    }

    /**
     * Keeps what the card saw.
     *
     * @param now gives what is to be kept, from the book as it is in its file now and from what is kept now: another card may
     *            have changed the one and seen more. It is given nothing for the second when that cannot be read, and then that
     *            file is put aside
     * @return the name under which a file that could not be read was put aside; empty when there was none
     * @throws IOException if the book cannot be read, or if what was seen cannot be written; nothing was changed then
     */
    public Optional<String> keep(BiFunction<Book, Optional<Seen>, Seen> now) throws IOException {
        return alone(() -> {
            Book book = read();
            Optional<Seen> before = Optional.empty();
            Optional<String> aside = Optional.empty();
            try {
                before = Optional.of(seen());
            } catch (IOException e) {
                aside = Optional.of(putAside());
            }
            Seen after = now.apply(book, before);
            if (!before.equals(Optional.of(after))) {
                write(SEEN, BookText.of(after));
            }
            return aside;
        });
    }

    private String putAside() throws IOException {
        int number = 1;
        while (Files.exists(folder.resolve("seen-" + number + ".json"))) {
            number++;
        }
        Path aside = folder.resolve("seen-" + number + ".json");
        Files.move(folder.resolve(SEEN), aside);
        return aside.getFileName().toString();
    }

    /** Writes a file whole beside the one it replaces, and then puts it in its place. */
    private void write(String name, String text) throws IOException {
        Path made = Files.createTempFile(folder, name, ".new");
        try {
            Files.writeString(made, text);
            if (made.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                Files.setPosixFilePermissions(made, PosixFilePermissions.fromString("rw-------"));
            }
            Files.move(made, folder.resolve(name), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(made);
        }
    }
}
