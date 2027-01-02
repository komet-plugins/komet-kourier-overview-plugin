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

/**
 * An overview of kouriers in Komet: a card of a journal that shows where each kourier is, how long
 * it has waited and for whom, what keeps it from going on, and what persons chose beside what its
 * process names.
 *
 * <p>A person can put kouriers into projects and dual reviews. The card keeps those in files of its own. It asks each
 * station through the station's command, and changes no kourier, decision or mail there; a decision is made in a window of the
 * Kourier plugin, which this card opens. Nothing of a message
 * is written to the knowledge base, to Komet's preferences or to its log, and nothing of a message
 * is given to the Komet Assistant (IKE-Network/ike-issues#1506).
 */
module komet.kourier.overview {
    // The Kourier plugin: the folder the stations are under, and the window a decision is made in. With
    // the libraries below it is in Komet's plugins/ folder, so all are modules of the one plugin layer.
    requires komet.kourier;
    // How a station's command is run, and how a station is named.
    requires network.ike.kourier.curator.view;
    requires transitive network.ike.kourier.plugin;
    // The stations answer in JSON.
    requires tools.jackson.databind;

    // The host card of a journal, the provider the journal's add menu reads, and the journal's event bus.
    requires dev.ikm.komet.kview;
    requires dev.ikm.komet.layout;
    requires dev.ikm.komet.preferences;
    requires dev.ikm.tinkar.events;
    requires javafx.controls;

    exports network.ike.komet.kourier.overview;
    exports network.ike.komet.kourier.overview.model;

    // The journal's add menu lists the card by its name; ServiceLoader makes the provider with its
    // public constructor.
    provides dev.ikm.komet.layout_engine.host.KlCardProvider
            with network.ike.komet.kourier.overview.KourierOverviewCard.Factory;
}
