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

import network.ike.komet.kourier.KourierCard;

import java.util.function.Predicate;

/**
 * The window of the Kourier plugin that a person makes a decision in. This card sends them there, and decides nothing
 * itself.
 *
 * <p>The window is looked for by its class name, because a Kourier plugin made before 31 December 2026 has only the
 * curator card. This plugin can be built and used with either.
 */
enum DecisionWindow {

    /**
     * Mailboxes and their messages, with what waits at all the stations it reads in one list. A person can turn a
     * station off there. This card does not know of that choice, and still shows what waits at such a station.
     */
    KOURIERS("Kouriers", "the Kouriers window", ", except at a station that is turned off there",
            "Opens the Kouriers window. It leaves out a station that is turned off there.",
            KourierCard.class.getPackageName() + ".KouriersReaderCard$Factory"),

    /** What waits at one station at a time. A person chooses the station there. */
    CURATOR(KourierCard.CARD_NAME, KourierCard.CARD_NAME, "", "Opens " + KourierCard.CARD_NAME
            + ". It shows one station at a time, and the station is chosen there.", KourierCard.Factory.class.getName());

    /** The one the Kourier plugin of this Komet has. */
    static final DecisionWindow HERE = among(DecisionWindow::isThere);

    private final String title;
    private final String place;
    private final String exception;
    private final String hint;
    private final String provider;

    DecisionWindow(String title, String place, String exception, String hint, String provider) {
        this.title = title;
        this.place = place;
        this.exception = exception;
        this.hint = hint;
        this.provider = provider;
    }

    /**
     * Chooses the window to send a person to.
     *
     * @param there tells whether the Kourier plugin has a class of a name
     * @return the Kouriers window where there is one
     */
    static DecisionWindow among(Predicate<String> there) {
        return there.test(KOURIERS.provider) ? KOURIERS : CURATOR;
    }

    private static boolean isThere(String name) {
        try {
            Class.forName(name, false, KourierCard.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException older) {
            return false;
        }
    }

    /** The name on the window's tab and in the journal's add menu. */
    String title() {
        return title;
    }

    /** The window as a sentence names it, after "in". */
    String place() {
        return place;
    }

    /** What is to follow {@link #place} where a sentence says that all a person is asked is there; empty when all is. */
    String exception() {
        return exception;
    }

    /** What is said of the button that opens the window. */
    String hint() {
        return hint;
    }

    /** The class name of what makes the window, by which a journal finds an open one or opens one. */
    String provider() {
        return provider;
    }
}
