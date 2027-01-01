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

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Where a dual review is: what became of each of its two reviews, what the comparison found, and what a third
 * person decided where the two differ.
 *
 * @param review       the dual review
 * @param state        where it is
 * @param first        the kourier of the first review; empty when nobody was asked
 * @param second       the kourier of the second review; empty when nobody was asked
 * @param adjudication the kourier that asks a third person; empty when nobody was asked
 * @param points       what stands for each point that was compared; none while a review is out
 * @param bothInAt     when the second of the two reviews came in; empty while one is out
 * @param concealed    the last kourier of the one of the two that whoever looks at the card may know nothing of, because
 *                     the other review is theirs; of both, while it is not known which is theirs; none for others
 * @param cautions     what may be wrong with it, each a sentence
 * @param independent  whether nothing is known that speaks against the two answers being independent
 * @param sameAsServices whether the two are the same and both persons decided on what the services had recommended
 */
public record ReviewNow(DualReview review, State state, Optional<KourierNow> first, Optional<KourierNow> second,
                        Optional<KourierNow> adjudication, List<Adjudication> points, Optional<Instant> bothInAt,
                        Set<String> concealed, List<String> cautions, boolean independent, boolean sameAsServices) {

    /** Where a dual review can be. */
    public enum State {
        /** A review is out, or both are in and the station of one was not read. */
        IN_REVIEW("In review", false),
        /** The two reviews differ, and nobody has decided between them. */
        TO_ADJUDICATE("To be adjudicated", false),
        /** The two cannot be compared. */
        NOT_COMPARED("Cannot be compared", false),
        /** The two reviews are the same. */
        SAME("The same", true),
        /** The two reviews differed, and a third person has decided. */
        ADJUDICATED("Adjudicated", true),
        /** A person said that it ended outside Kourier. */
        OUTSIDE("Ended outside Kourier", true);

        private final String label;
        private final boolean over;

        State(String label, boolean over) {
            this.label = label;
            this.over = over;
        }

        /**
         * The state's name, as a person reads it.
         *
         * @return the name
         */
        public String label() {
            return label;
        }

        /**
         * Whether nothing is left to do.
         *
         * @return true when it is over
         */
        public boolean over() {
            return over;
        }
    }

    /** Copies the lists and refuses one with a part missing. */
    public ReviewNow {
        Objects.requireNonNull(review, "review");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        Objects.requireNonNull(adjudication, "adjudication");
        points = List.copyOf(points);
        Objects.requireNonNull(bothInAt, "bothInAt");
        concealed = Set.copyOf(concealed);
        cautions = List.copyOf(cautions);
    }

    /**
     * Works out where a dual review is.
     *
     * @param review   the dual review
     * @param kouriers gives where a kourier is
     * @param before   what was seen of it earlier; empty when nothing was
     * @param people   who answers where
     * @param mine     the stations of the person who looks at the card
     * @return where it is
     */
    static ReviewNow of(DualReview review, Function<String, KourierNow> kouriers, Optional<Seen.OfReview> before, People people,
                        Set<String> mine) {
        Optional<KourierNow> first = DualReview.last(review.first()).map(kouriers);
        Optional<KourierNow> second = DualReview.last(review.second()).map(kouriers);
        Optional<KourierNow> third = DualReview.last(review.adjudication()).map(kouriers);
        boolean one = first.isPresent() && first.map(KourierNow::kourier).equals(second.map(KourierNow::kourier));
        Optional<Seen.OfReview> seen = before.filter(was -> first.filter(now -> now.kourier().equals(was.first())).isPresent()
                && second.filter(now -> now.kourier().equals(was.second())).isPresent());
        boolean bothIn = !one && in(first) && in(second);
        Optional<Instant> bothInAt = seen.map(Seen.OfReview::bothInAt).or(() -> bothIn
                ? Optional.of(later(first.get().decidedAt().get(), second.get().decidedAt().get())) : Optional.empty());
        Optional<Finding> compared = bothIn ? compare(first.get(), second.get()) : Optional.empty();
        Optional<Finding> finding = seen.map(Seen.OfReview::finding).or(() -> compared);

        State state;
        if (review.endedAt().isPresent()) {
            state = State.OUTSIDE;
        } else if (one) {
            state = State.NOT_COMPARED;
        } else if (finding.isPresent()) {
            state = finding.get() != Finding.DIFFERENT ? State.SAME : in(third) ? State.ADJUDICATED : State.TO_ADJUDICATE;
        } else if (over(first) && over(second) && !(bothIn && !first.get().unread().isEmpty())) {
            state = State.NOT_COMPARED;                            // no station that is away could tell more
        } else {
            state = State.IN_REVIEW;
        }

        boolean changed = finding.isPresent() && compared.isPresent() && compared.get() != finding.get();
        // Two who agreed did so on what neither answer may say any longer, and one answer alone does not show that.
        List<Adjudication> points = finding.map(found -> List.of((changed || compared.isEmpty()) && found != Finding.DIFFERENT
                ? new Adjudication(Adjudication.DECISION, found, "", "", bothInAt) : point(found, first, second, third, bothInAt)))
                .orElse(List.of());
        // What the pages are given has no answer in it that they may not tell.
        boolean quiet = quiet(state, first, second);
        Set<String> concealed = quiet ? concealed(first, second, mine) : Set.of();

        List<String> cautions = new ArrayList<>();
        if (one) {
            cautions.add("Both reviews are one kourier, so only one person was asked. Two reviews need two messages.");
        }
        // Of a part that is left out nothing may be told, so not whose it is either.
        boolean onePerson = !one && concealed.isEmpty() && first.isPresent() && second.isPresent()
                && samePerson(first.get(), second.get(), people);
        if (onePerson) {
            String who = people.who(first.get().whose().iterator().next());
            cautions.add((finding.isPresent() ? "Both reviews are by one person, so they are not independent: "
                    : "Both reviews are with one person: ") + who + ".");
        }
        boolean late = bothInAt.isPresent() && first.isPresent() && second.isPresent()
                && (isBefore(first.get(), review.linkedAt()) || isBefore(second.get(), review.linkedAt()));
        if (late && !review.endedAt().isPresent()) {
            cautions.add("The two were put together after a review was in, so it is not known whether the second person had"
                    + " seen the first answer.");
        }
        if (changed) {
            cautions.add("An answer was changed after both reviews were in. The first comparison stands.");
        }
        if (finding.filter(found -> found == Finding.DIFFERENT).isPresent() && third.isPresent()
                && (first.filter(other -> samePerson(third.get(), other, people)).isPresent()
                        || second.filter(other -> samePerson(third.get(), other, people)).isPresent())) {
            cautions.add("The adjudication is with a person who gave one of the two reviews.");
        }
        boolean asServices = state == State.SAME && !changed && first.filter(KourierNow::asRecommended).isPresent()
                && second.filter(KourierNow::asRecommended).isPresent();
        return new ReviewNow(review, state, quiet ? first.map(part -> part.withoutAnswer(mine)) : first,
                quiet ? second.map(part -> part.withoutAnswer(mine)) : second, third, points, bothInAt, concealed, cautions,
                finding.isPresent() && !onePerson && !late, asServices);
    }

    private static boolean quiet(State state, Optional<KourierNow> first, Optional<KourierNow> second) {
        return state == State.IN_REVIEW && !(over(first) && over(second));
    }

    /**
     * Whether the two were compared and differ.
     *
     * @return true when they do
     */
    boolean differs() {
        return !points.isEmpty() && points.getFirst().finding() == Finding.DIFFERENT;
    }

    /**
     * Who was asked to adjudicate and can still do so.
     *
     * @return the kourier; empty when somebody has to be asked, and when it was adjudicated
     */
    public Optional<KourierNow> adjudicator() {
        return adjudication.filter(one -> !one.over() && !one.spent());
    }

    /**
     * Since when somebody has to be asked to adjudicate: since both reviews are in, or since the last who was asked gave no
     * result.
     *
     * @return the time; empty where nobody has to be asked, and where nothing tells
     */
    Optional<Instant> unasked() {
        if (state != State.TO_ADJUDICATE || adjudicator().isPresent() || bothInAt.isEmpty()) {
            return Optional.empty();
        }
        return adjudication.isEmpty() ? bothInAt : adjudication.get().gaveUpAt().map(at -> later(at, bothInAt.get()));
    }

    /**
     * Since when somebody has to be asked for another review: since both are over, where at least one gave no result.
     *
     * @return the time; empty where nobody has to be asked, and where nothing tells
     */
    Optional<Instant> unreviewed() {
        if (state != State.NOT_COMPARED || isUnpaired()) {
            return Optional.empty();
        }
        return first.flatMap(KourierNow::endedAt).flatMap(one -> second.flatMap(KourierNow::endedAt).map(other -> later(one, other)));
    }

    /**
     * Whether it does not have a message for each of the two reviews.
     *
     * @return true when one is missing, or one message stands for both
     */
    boolean isUnpaired() {
        return first.isEmpty() || second.isEmpty() || first.get().kourier().equals(second.get().kourier());
    }

    /**
     * Whether nothing of what was answered is told yet, because a review is out.
     *
     * @return true while one is
     */
    public boolean quiet() {
        return quiet(state, first, second);
    }

    private static boolean in(Optional<KourierNow> part) {
        return part.flatMap(KourierNow::decidedAt).isPresent();
    }

    private static boolean over(Optional<KourierNow> part) {
        return part.filter(KourierNow::over).isPresent();
    }

    private static boolean isBefore(KourierNow part, Instant linked) {
        return part.decidedAt().filter(at -> at.isBefore(linked)).isPresent();
    }

    private static Instant later(Instant one, Instant other) {
        return one.isAfter(other) ? one : other;
    }

    /** What the two decisions are to each other; empty when a station that was read does not tell one of them. */
    private static Optional<Finding> compare(KourierNow first, KourierNow second) {
        if (first.decision().isEmpty() || second.decision().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(first.decision().equalsIgnoreCase(second.decision()) ? Finding.SAME : Finding.DIFFERENT);
    }

    private static Adjudication point(Finding finding, Optional<KourierNow> first, Optional<KourierNow> second,
                                      Optional<KourierNow> third, Optional<Instant> bothInAt) {
        String one = first.map(KourierNow::decision).orElse("");
        String other = second.map(KourierNow::decision).orElse("");
        if (finding != Finding.DIFFERENT) {
            return new Adjudication(Adjudication.DECISION, finding, one.isEmpty() ? other : one, "taken as it is", bothInAt);
        }
        String stands = third.map(KourierNow::decision).orElse("");
        String as = stands.isEmpty() ? "" : stands.equalsIgnoreCase(one) ? "as the first" : stands.equalsIgnoreCase(other)
                ? "as the second" : one.isEmpty() || other.isEmpty() ? "" : "a third answer";
        return new Adjudication(Adjudication.DECISION, finding, stands, as, third.flatMap(KourierNow::decidedAt));
    }

    /**
     * The reviews of the two that whoever looks may know nothing of, where one is theirs or may be: each that somebody
     * else gives, gave or may give. An answer must not change what is left out, or that would tell that it is in. So this
     * goes by where a person was ever asked, and not by who is asked now: each station may ask its own person, so both may
     * be theirs to answer, and somebody else may answer first.
     */
    private static Set<String> concealed(Optional<KourierNow> first, Optional<KourierNow> second, Set<String> mine) {
        if (first.isEmpty() || second.isEmpty() || mine.isEmpty()) {
            return Set.of();
        }
        List<KourierNow> both = List.of(first.get(), second.get());
        String one = first.get().kourier();
        String other = second.get().kourier();
        if (both.stream().noneMatch(part -> isNobodys(part) || part.asked().stream().anyMatch(mine::contains))) {
            return Set.of();
        }
        // One that nobody was asked for may become theirs, so they are told where it is, unless the other one is theirs.
        // While a station is away an answer can be what tells who was asked, so then it is not told of either.
        Set<String> told = new HashSet<>();
        if (isOnly(first.get(), second.get(), mine)) {
            told.add(one);
        }
        if (isOnly(second.get(), first.get(), mine)) {
            told.add(other);
        }
        if (told.isEmpty() && both.stream().allMatch(part -> part.unread().isEmpty())) {
            both.stream().filter(ReviewNow::isNobodys).map(KourierNow::kourier).forEach(told::add);
        }
        return both.stream().map(KourierNow::kourier).filter(part -> !told.contains(part)).collect(Collectors.toSet());
    }

    /** Whether nobody was asked for a review, so that it may be given to anybody. One that the services decided alone is not. */
    private static boolean isNobodys(KourierNow part) {
        return part.asked().isEmpty() && !part.over() && part.tracked().filter(one -> one.listing().standing().over()).isEmpty();
    }

    /**
     * Whether a part is with nobody else than who looks, or they answered it, also where somebody else answered it after
     * them. Who asked the services again has not answered. A station that is away may have asked its person too. That is
     * what would show whose each is where both parts are asked of whoever looks, and what would show an answer where they
     * asked the services again, for then another person may be asked.
     */
    private static boolean isOnly(KourierNow part, KourierNow other, Set<String> mine) {
        return part.answers().stream().anyMatch(mine::contains) || !part.asked().isEmpty() && mine.containsAll(part.asked())
                && (part.unread().isEmpty() || part.answeredAt().isEmpty() && other.asked().stream().noneMatch(mine::contains));
    }

    /** Whether two kouriers are known to be with one person. */
    private static boolean samePerson(KourierNow one, KourierNow other, People people) {
        // Who has to carry a decision out is known only where there is one, so that would tell the answer.
        if (one.over() && one.answeredAt().isEmpty() || other.over() && other.answeredAt().isEmpty()) {
            return false;
        }
        Set<String> persons = new HashSet<>();
        one.whose().forEach(station -> persons.add(people.person(station)));
        Set<String> others = new HashSet<>();
        other.whose().forEach(station -> others.add(people.person(station)));
        return persons.size() == 1 && persons.equals(others);
    }

    /**
     * The kouriers whose answers are not told yet: those of both, as long as a review is out. A kourier that another
     * one replaced may have an answer too.
     *
     * @return their UUIDs
     */
    Set<String> secret() {
        Set<String> secret = new HashSet<>();
        if (quiet()) {
            secret.addAll(review.first());
            secret.addAll(review.second());
        }
        return secret;
    }

    /** The kouriers that are in no list: those of a concealed review, with the ones that were replaced. */
    Set<String> leftOut() {
        return java.util.stream.Stream.of(review.first(), review.second()).filter(part -> part.stream().anyMatch(concealed::contains))
                .flatMap(List::stream).collect(java.util.stream.Collectors.toSet());
    }

    /**
     * Whether something about it has to be put right before it can go on: it cannot be compared, or a kourier of it
     * is stuck, is held by no station, or came to nothing.
     *
     * @return true when it is blocked
     */
    public boolean blocked() {
        return state == State.NOT_COMPARED || state == State.IN_REVIEW && (blocked(first) || blocked(second))
                || state == State.TO_ADJUDICATE && (blocked(adjudication) || adjudication.filter(KourierNow::over).isPresent());
    }

    private boolean blocked(Optional<KourierNow> part) {
        // That a review came to nothing is told only once the other is over too: it is an answer.
        return part.filter(one -> !conceals(one) && one.decidedAt().isEmpty()
                && (one.what() == KourierNow.What.STUCK || one.what() == KourierNow.What.NOT_FOUND)).isPresent();
    }

    /** What is seen of it now, to be kept for when a station is away; empty while a review is out. */
    Optional<Seen.OfReview> seen() {
        return first.isEmpty() || second.isEmpty() || bothInAt.isEmpty() || points.isEmpty() ? Optional.empty()
                : Optional.of(new Seen.OfReview(first.get().kourier(), second.get().kourier(), bothInAt.get(),
                        points.getFirst().finding()));
    }

    /**
     * Whether a kourier is the one of the two that is not told of.
     *
     * @param part one of the two
     * @return true when it is
     */
    public boolean conceals(KourierNow part) {
        return concealed.contains(part.kourier());
    }
}
