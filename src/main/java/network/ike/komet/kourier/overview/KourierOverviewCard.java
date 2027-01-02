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

import dev.ikm.komet.kview.controls.KLWorkspace;
import dev.ikm.komet.kview.klwindows.CardKlWindow;
import dev.ikm.komet.kview.klwindows.EntityKlWindowState;
import dev.ikm.komet.layout.KlArea;
import dev.ikm.komet.layout.area.AreaGridSettings;
import dev.ikm.komet.layout.preferences.KlPreferencesFactory;
import dev.ikm.komet.layout_engine.blueprint.CardBlueprint;
import dev.ikm.komet.layout_engine.host.AbstractHostCard;
import dev.ikm.komet.layout_engine.host.KlCardProvider;
import dev.ikm.komet.layout_engine.host.MakeCardWindowEvent;
import dev.ikm.komet.preferences.KometPreferences;
import dev.ikm.tinkar.events.EvtBusFactory;
import network.ike.komet.kourier.KourierHome;
import network.ike.komet.kourier.overview.model.StationReader;
import network.ike.kourier.curator.view.CuratorClient;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * The Kourier Overview card of a journal: where each kourier is, how long it has waited and for
 * whom, what is stuck, what persons chose beside what the process names, and what holds up the person's
 * projects and dual reviews.
 *
 * <p>The card reads the person's stations through the station's command, and only reads them. A person
 * decides in a window of the Kourier plugin, which this card opens ({@link DecisionWindow}).
 *
 * <p>The card keeps nothing of a message. What a person enters about projects and dual reviews is in files
 * beside the stations' folder ({@link network.ike.komet.kourier.overview.project.BookStore}), with the identifiers of kouriers.
 * It writes nothing to the knowledge base and logs nothing.
 * The preferences it saves are which of its views was open, and its own name for the journal's Tiles
 * menu. Its title is the fixed name
 * {@value #CARD_NAME}, because the Komet Assistant can list the cards of a journal by their titles
 * (IKE-Network/ike-issues#1506).
 */
public final class KourierOverviewCard extends AbstractHostCard {

    /** The card's name in the journal's add menu and on its tab. */
    public static final String CARD_NAME = "Kourier Overview";

    /**
     * Three bars of different length, for the journal's add menu: on a 16 by 16 grid, to be shown
     * filled, as the icons of {@code dev.ikm.komet.layout.KlMenuIcons} are.
     */
    static final String BARS = "M2 2.6L12.4 2.6L12.4 5L2 5ZM2 6.8L8.6 6.8L8.6 9.2L2 9.2ZM2 11L14 11L14 13.4L2 13.4Z";

    /** The width and the height the card asks a journal to open it at: a list beside one kourier's way. */
    static final double OPENING_WIDTH = 1240;
    static final double OPENING_HEIGHT = 800;

    /** The preference that names the view that was open. */
    static final String VIEW = "kourier-overview-view";

    /** How long a station's command may take. */
    private static final Duration WITHIN = Duration.ofMinutes(1);

    private OverviewView view;
    private OverviewView.Page page = OverviewView.Page.KOURIERS;

    private KourierOverviewCard(KometPreferences preferences) {
        super(preferences);
        askForOpeningSize();
    }

    private KourierOverviewCard(KlPreferencesFactory preferencesFactory, KlArea.Factory areaFactory) {
        super(preferencesFactory, areaFactory);
        askForOpeningSize();
    }

    /**
     * Tells the journal's workspace the size to open this card at, by the properties it reads. The
     * workspace opens a restored card at this height too, so the factory then gives the saved one.
     */
    private void askForOpeningSize() {
        fxObject().getProperties().put(KLWorkspace.WINDOW_AUTHORED_WIDTH_KEY, OPENING_WIDTH);
        fxObject().getProperties().put(KLWorkspace.WINDOW_AUTHORED_HEIGHT_KEY, OPENING_HEIGHT);
    }

    @Override
    protected String cardTitle() {
        return CARD_NAME;
    }

    /**
     * Shows the overview and starts its readings. The view is made once for as long as the card is
     * bound: a change of the journal's coordinate draws the card again, and the view does not read
     * the knowledge base, so it stays as it is.
     */
    @Override
    protected void renderContent() {
        if (view != null) {
            return;
        }
        OverviewReading reading = new OverviewReading(KourierHome::context, context -> {
            CuratorClient.Runner runner = CuratorClient.processes(WITHIN);
            return new StationReader(new CuratorClient(context.home(), runner), runner);
        }, Instant::now);
        view = new OverviewView(reading, new Projects(KourierHome::folder, Instant::now),
                new Examiner(KourierHome.folder(), CuratorClient.processes(WITHIN)), this::openDecisions);
        view.show(page);
        setCardContent(view);
        reading.start();
    }

    /** Ends the readings when the card is unbound. A card bound again makes a new view. */
    @Override
    protected void clearContent() {
        if (view == null) {
            return;
        }
        page = view.page();
        OverviewView closing = view;
        view = null;
        setCardContent(null);
        closing.close();
    }

    @Override
    protected void subCardSave() {
        preferences().put(VIEW, (view == null ? page : view.page()).name());
        preferences().put(CardKlWindow.TILE_LABEL_KEY, CARD_NAME);
    }

    @Override
    protected void subCardRestore() {
        page = OverviewView.Page.of(preferences().get(VIEW, page.name()));
        if (view != null) {
            view.show(page);
        }
    }

    /**
     * Brings the journal's window to decide in to the front, or opens one. The event's source is a
     * name and not this card or a node: Komet's event bus writes the source to the log.
     */
    private void openDecisions() {
        if (getJournalTopic() != null) {
            EvtBusFactory.getDefaultEvtBus().publish(getJournalTopic(), new MakeCardWindowEvent(CARD_NAME,
                    MakeCardWindowEvent.FOCUS_OR_CREATE, DecisionWindow.HERE.provider()));
        }
    }

    /**
     * The overview the card shows.
     *
     * @return the view, or empty before the card is bound and after it is unbound
     */
    Optional<OverviewView> view() {
        return Optional.ofNullable(view);
    }

    /** Lists the card in the journal's add menu, and makes and restores it. */
    public static final class Factory implements KlCardProvider {

        /** Makes the provider; ServiceLoader calls this. */
        public Factory() {
        }

        @Override
        public String cardName() {
            return CARD_NAME;
        }

        @Override
        public String getMenuIconShape() {
            return BARS;
        }

        @Override
        public AbstractHostCard createCard(KometPreferences windowPreferences, UUID journalTopic) {
            KlPreferencesFactory cardPreferencesFactory =
                    KlPreferencesFactory.create(windowPreferences, KourierOverviewCard.class);
            KourierOverviewCard card = new CardFactory().create(cardPreferencesFactory);
            card.setJournalTopic(journalTopic);
            return card;
        }

        @Override
        public AbstractHostCard restoreCard(KometPreferences windowPreferences) {
            KometPreferences cardNode = windowPreferences.node(KourierOverviewCard.class.getSimpleName());
            KourierOverviewCard card = new CardFactory().restore(cardNode);
            double height = windowPreferences.getDouble(EntityKlWindowState.WINDOW_HEIGHT, -1);
            if (height > 0) {
                card.fxObject().getProperties().put(KLWorkspace.WINDOW_AUTHORED_HEIGHT_KEY, height);
            }
            card.revert();
            return card;
        }
    }

    private static final class CardFactory implements CardBlueprint.Factory<KourierOverviewCard> {

        @Override
        public KourierOverviewCard restore(KometPreferences preferences) {
            return new KourierOverviewCard(preferences);
        }

        @Override
        public KourierOverviewCard create(KlPreferencesFactory preferencesFactory, AreaGridSettings areaGridSettings) {
            KourierOverviewCard card = new KourierOverviewCard(preferencesFactory, this);
            card.setAreaLayout(areaGridSettings.with(this.getClass()));
            return card;
        }
    }
}
