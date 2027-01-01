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

import dev.ikm.komet.layout_engine.host.KlCardProvider;
import network.ike.komet.kourier.KourierCard;
import org.junit.jupiter.api.Test;

import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where a person is sent to decide, with a Kourier plugin that has the Kouriers window and with one that has not. */
class DecisionWindowTest {

    @Test
    void theKouriersWindowIsTakenWhereThereIsOne() {
        assertEquals(DecisionWindow.KOURIERS, DecisionWindow.among(name -> true));
        assertEquals(DecisionWindow.CURATOR, DecisionWindow.among(name -> !name.equals(DecisionWindow.KOURIERS.provider())));
    }

    /**
     * A journal finds the window by the class name of its provider, and a person by its name. Both are read here from
     * the Kourier plugin this one is built with, the name from the journal's add menu, so that a change there is seen.
     */
    @Test
    void theWindowIsOneTheKourierPluginProvidesUnderThatName() throws Exception {
        List<String> cards = cardsOfTheKourierPlugin();
        assertTrue(cards.contains(DecisionWindow.HERE.provider()), cards.toString());
        assertEquals(cards.size() == 1 ? DecisionWindow.CURATOR : DecisionWindow.KOURIERS, DecisionWindow.HERE,
                "a Kourier plugin with more than the curator card has the Kouriers window: " + cards);
        for (DecisionWindow window : DecisionWindow.values()) {
            if (cards.contains(window.provider())) {
                KlCardProvider made = (KlCardProvider) Class.forName(window.provider()).getConstructor().newInstance();
                assertEquals(made.cardName(), window.title());
                assertTrue(window.place().contains(made.cardName()), window.place());
            }
        }
    }

    private static List<String> cardsOfTheKourierPlugin() throws Exception {
        Path plugin = Path.of(KourierCard.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        return ModuleFinder.of(plugin).find("komet.kourier").orElseThrow().descriptor().provides().stream()
                .filter(provides -> provides.service().equals(KlCardProvider.class.getName()))
                .map(ModuleDescriptor.Provides::providers).flatMap(List::stream).toList();
    }
}
