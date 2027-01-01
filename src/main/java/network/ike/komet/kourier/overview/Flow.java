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

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Boxes that come after each other, from left to right, with a line from each to those that wait for it. A line that
 * passes a column goes between its boxes. What a box waits for through another one is not drawn twice.
 */
final class Flow extends Region {

    /** The space between two columns, and between two boxes. */
    private static final double ACROSS = 34;
    private static final double DOWN = 10;
    /** The room a line has that passes a column. */
    private static final double PASS = 12;

    /**
     * One box.
     *
     * @param id    its identifier
     * @param node  what is shown
     * @param after those it comes after
     */
    record Box(String id, Region node, Set<String> after) {
    }

    /** A place in a column: a box, or the way of a line that passes. */
    private static final class Place {
        private final Region node;
        private final List<Place> before = new ArrayList<>();
        private double top;
        private double height;

        Place(Region node) {
            this.node = node;
        }
    }

    private final List<List<Place>> columns = new ArrayList<>();
    private final Path lines = new Path();

    /**
     * Makes the picture.
     *
     * @param boxes the boxes, none of which comes after itself
     */
    Flow(List<Box> boxes) {
        getStyleClass().add("overview-flow");
        lines.getStyleClass().add("overview-flow-line");
        lines.setManaged(false);
        lines.setMouseTransparent(true);
        getChildren().add(lines);
        Map<String, Box> byId = new HashMap<>();
        boxes.forEach(box -> byId.put(box.id(), box));
        Map<String, Integer> depths = new HashMap<>();
        Map<String, Place> places = new HashMap<>();
        for (Box box : boxes) {
            int depth = depth(box, byId, depths);
            while (columns.size() <= depth) {
                columns.add(new ArrayList<>());
            }
            Place place = new Place(box.node());
            places.put(box.id(), place);
            columns.get(depth).add(place);
            getChildren().add(box.node());
        }
        Map<String, Set<String>> behind = new HashMap<>();
        for (Box box : boxes) {
            for (String before : box.after()) {
                boolean twice = box.after().stream().anyMatch(other -> !other.equals(before) && all(byId.get(other), byId, behind).contains(before));
                if (!twice) {
                    Place from = places.get(before);
                    for (int column = depths.get(before) + 1; column < depths.get(box.id()); column++) {
                        Place pass = new Place(null);
                        pass.before.add(from);
                        columns.get(column).add(pass);
                        from = pass;
                    }
                    places.get(box.id()).before.add(from);
                }
            }
        }
        for (int i = 1; i < columns.size(); i++) {
            List<Place> left = columns.get(i - 1);
            columns.get(i).sort(Comparator.comparingDouble(place -> place.before.stream().mapToInt(left::indexOf).filter(at -> at >= 0)
                    .average().orElse(left.size())));
        }
    }

    private static int depth(Box box, Map<String, Box> all, Map<String, Integer> known) {
        Integer depth = known.get(box.id());
        if (depth == null) {
            depth = box.after().stream().mapToInt(before -> depth(all.get(before), all, known) + 1).max().orElse(0);
            known.put(box.id(), depth);
        }
        return depth;
    }

    /** All that a box comes after, near and far. What was found is kept, because the number of ways through a picture can be huge. */
    private static Set<String> all(Box box, Map<String, Box> boxes, Map<String, Set<String>> known) {
        Set<String> all = known.get(box.id());
        if (all == null) {
            all = new HashSet<>(box.after());
            for (String before : box.after()) {
                all.addAll(all(boxes.get(before), boxes, known));
            }
            known.put(box.id(), all);
        }
        return all;
    }

    private double wide() {
        return columns.stream().flatMap(List::stream).filter(place -> place.node != null).mapToDouble(place -> place.node.prefWidth(-1))
                .max().orElse(0);
    }

    private double tall(List<Place> column, double wide) {
        double tall = 0;
        for (Place place : column) {
            place.height = place.node == null ? PASS : place.node.prefHeight(wide);
            place.top = tall;
            tall += place.height + DOWN;
        }
        return Math.max(0, tall - DOWN);
    }

    @Override
    protected double computePrefWidth(double height) {
        Insets around = getInsets();
        return around.getLeft() + around.getRight() + columns.size() * (wide() + ACROSS) - ACROSS;
    }

    @Override
    protected double computePrefHeight(double width) {
        double wide = wide();
        return getInsets().getTop() + getInsets().getBottom() + columns.stream().mapToDouble(column -> tall(column, wide)).max().orElse(0);
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected void layoutChildren() {
        double wide = snapSizeX(wide());
        double most = columns.stream().mapToDouble(column -> tall(column, wide)).max().orElse(0);
        double top = getInsets().getTop();
        lines.getElements().clear();
        for (int i = 0; i < columns.size(); i++) {
            double x = getInsets().getLeft() + i * (wide + ACROSS);
            double down = (most - tall(columns.get(i), wide)) / 2;
            for (Place place : columns.get(i)) {
                place.top += top + down;
                double middle = place.top + place.height / 2;
                if (place.node != null) {
                    layoutInArea(place.node, x, place.top, wide, place.height, 0, javafx.geometry.HPos.LEFT, javafx.geometry.VPos.TOP);
                }
                for (Place before : place.before) {
                    double from = before.top + before.height / 2;
                    lines.getElements().addAll(new MoveTo(x - ACROSS, from), new CubicCurveTo(x - ACROSS / 2, from, x - ACROSS / 2, middle, x, middle));
                }
                if (place.node == null) {
                    lines.getElements().addAll(new MoveTo(x, middle), new LineTo(x + wide, middle));
                } else if (!place.before.isEmpty()) {
                    lines.getElements().addAll(new MoveTo(x - 5, middle - 4), new LineTo(x, middle), new LineTo(x - 5, middle + 4));
                }
            }
        }
    }

    /** The boxes. */
    List<Node> boxes() {
        return List.copyOf(getChildren().subList(1, getChildren().size()));
    }
}
