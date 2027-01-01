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

import network.ike.komet.kourier.overview.model.Overview;
import network.ike.komet.kourier.overview.model.StationReading;
import network.ike.komet.kourier.overview.model.StationStatus;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * All that is worked out from the {@link Book} and from where the kouriers are. The overview in it is the one the
 * pages of the card show: what a person answered in a review is not in it while the other review is out.
 *
 * @param book      the projects and dual reviews
 * @param overview  what the pages show of the kouriers
 * @param projects  where each project is
 * @param reviews   where each dual review is
 * @param mine      the stations of the person who looks at the card, with all that have the name of one of them
 * @param leftOut   how many kouriers are in no list and no number, because they are the other half of a review of
 *                  whoever looks
 * @param kouriers  where each kourier is that is named in the book, by its UUID
 */
public record Board(Book book, Overview overview, List<ProjectNow> projects, List<ReviewNow> reviews, Set<String> mine, int leftOut,
                    Map<String, KourierNow> kouriers) {

    /** Nothing, before the first reading. */
    public static final Board NOTHING = of(Overview.NOTHING, Book.EMPTY, Seen.NOTHING, ZoneId.systemDefault());

    /** Copies the lists. */
    public Board {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(overview, "overview");
        projects = List.copyOf(projects);
        reviews = List.copyOf(reviews);
        mine = Set.copyOf(mine);
        kouriers = Map.copyOf(kouriers);
    }

    /**
     * Works all of it out.
     *
     * @param told what the stations tell
     * @param book the projects and dual reviews
     * @param seen what was seen of their kouriers earlier
     * @param zone where the person is, for what day it is
     * @return all of it
     */
    public static Board of(Overview told, Book book, Seen seen, ZoneId zone) {
        Set<String> mine = book.people().alike(own(told, book.people()));
        Map<String, KourierNow> kouriers = new HashMap<>();
        for (String kourier : book.kouriers()) {
            kouriers.put(kourier, KourierNow.of(kourier, told, seen.kourier(kourier)));
        }
        List<ReviewNow> reviews = new LinkedReviews(book, seen, mine).reviews(told, kouriers);
        Map<String, ReviewNow> byId = new HashMap<>();
        Set<String> secret = new HashSet<>();
        Set<String> concealed = new HashSet<>();
        for (ReviewNow review : reviews) {
            byId.put(review.review().id(), review);
            secret.addAll(review.secret());
            concealed.addAll(review.leftOut());
        }
        LocalDate today = LocalDate.ofInstant(told.at(), zone);
        List<ProjectNow> projects = book.projects().stream()
                .map(project -> project(project, kouriers, byId, secret, today)).toList();
        Overview shown = told.withoutAnswersOn(secret).without(concealed);
        return new Board(book, shown, projects, reviews, mine, told.kouriers().size() - shown.kouriers().size(), kouriers);
    }

    /**
     * The stations somebody said are of the person who looks at the card. While nobody did, a Mac's own station is
     * taken for its person's.
     *
     * @param told   what the stations tell
     * @param people who answers where
     * @return the names of those stations
     */
    public static Set<String> own(Overview told, People people) {
        return people.mine().orElseGet(() -> told.stations().stream()
                .filter(station -> station.station().local() && station.status().map(StationStatus::roles)
                        .map(roles -> roles.contains(StationStatus.CURATOR)).orElse(true))
                .map(station -> station.station().station()).collect(Collectors.toSet()));
    }

    private static ProjectNow project(Project project, Map<String, KourierNow> kouriers, Map<String, ReviewNow> reviews,
                                      Set<String> secret, LocalDate today) {
        Map<ProjectActivity, List<ActivityNow.NeedNow>> needs = new LinkedHashMap<>();
        Map<ProjectActivity, List<ReviewNow>> needed = new LinkedHashMap<>();
        Set<String> done = new HashSet<>();
        for (ProjectActivity activity : project.activities()) {
            needs.put(activity, activity.kouriers().stream().map(need -> new ActivityNow.NeedNow(need, kouriers.get(need.kourier()),
                    secret.contains(need.kourier()))).toList());
            needed.put(activity, activity.reviews().stream().map(reviews::get).toList());
            if (ActivityNow.over(activity, needs.get(activity), needed.get(activity))) {
                done.add(activity.id());
            }
        }
        List<ActivityNow> activities = new ArrayList<>();
        for (ProjectActivity activity : project.activities()) {
            activities.add(ActivityNow.of(project, activity, needs.get(activity), needed.get(activity), done, today));
        }
        return new ProjectNow(project, activities);
    }

    /**
     * What is seen now, to be kept for when a station is away. Of a kourier or a dual review that is no longer in the
     * book nothing is kept.
     *
     * @param before what was seen earlier
     * @return what is seen now
     */
    public Seen seen(Seen before) {
        Map<String, Seen.OfKourier> now = new HashMap<>();
        kouriers.forEach((kourier, one) -> now.put(kourier, one.seen(before.kourier(kourier), overview.at())));
        Map<String, Seen.OfReview> compared = new HashMap<>();
        reviews.forEach(review -> review.seen().ifPresent(one -> compared.put(review.review().id(), one)));
        return new Seen(now, compared);
    }

    /**
     * Where one project is.
     *
     * @param id its identifier
     * @return where it is; empty when there is none
     */
    public Optional<ProjectNow> project(String id) {
        return projects.stream().filter(one -> one.project().id().equals(id)).findFirst();
    }

    /**
     * Where one dual review is.
     *
     * @param id its identifier
     * @return where it is; empty when there is none
     */
    public Optional<ReviewNow> review(String id) {
        return reviews.stream().filter(one -> one.review().id().equals(id)).findFirst();
    }

    /**
     * How long a kourier has been waited for, as far as is known. At a station that was not read that is the time until it
     * last was. Whoever was asked early to adjudicate is waited for only since both reviews are in.
     *
     * @param now where the kourier is
     * @return the time; empty where nothing tells
     */
    public Optional<Duration> length(KourierNow now) {
        Instant to = now.what() == KourierNow.What.NOT_READ ? now.readAt().orElse(overview.at()) : overview.at();
        Instant least = reviews.stream().filter(one -> one.review().adjudication().contains(now.kourier()))
                .flatMap(one -> one.bothInAt().stream()).findFirst().orElse(Instant.MIN);
        return now.since().map(since -> since.isAfter(least) ? since : least).map(from -> from.isAfter(to) ? Duration.ZERO : Duration.between(from, to));
    }

    /**
     * Where each kourier is that is named in the book, with nothing in it of an answer that may not be told yet.
     *
     * @return that, by the kourier's UUID
     */
    Map<String, KourierNow> told() {
        Map<String, KourierNow> told = new HashMap<>(kouriers);
        reviews.stream().flatMap(one -> one.secret().stream()).forEach(id -> told.computeIfPresent(id, (key, now) -> now.withoutAnswer()));
        return told;
    }

    /**
     * For how long somebody would have to be asked to adjudicate.
     *
     * @param review a dual review
     * @return the time; empty where nobody has to be asked, and where nothing tells
     */
    public Optional<Duration> unasked(ReviewNow review) {
        return review.unasked().map(since -> Duration.between(since, overview.at())).filter(Duration::isPositive);
    }

    /**
     * For how long somebody would have to be asked for another review, because two are over and cannot be compared.
     *
     * @param review a dual review
     * @return the time; empty where nobody has to be asked, and where nothing tells
     */
    public Optional<Duration> unreviewed(ReviewNow review) {
        return review.unreviewed().map(since -> Duration.between(since, overview.at())).filter(Duration::isPositive);
    }

    /**
     * The stations that were not read.
     *
     * @return their names
     */
    public List<String> unread() {
        return overview.stations().stream().filter(station -> !station.listed()).map(StationReading::station)
                .map(network.ike.kourier.plugin.StationAddress::station).toList();
    }
}
