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

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** The messages of the invented kouriers, as a station gives them for {@code curator-message} and {@code curator-pictures}. */
final class DemoMail {

    /** The message that carries a picture, and has a place for one that is on a server. */
    static final String PICTURES = "Notes of Tuesday's modeling call";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** A line that begins with # is a heading, with - an item, with > quoted, and with http a link. */
    private static final Map<String, List<String>> TEXTS = Map.of(
            "Second review of concept model, chapter 4", List.of("Hello Dana,",
                    "I have read chapter 4 once more. Two things are left before it can go to the board:",
                    "- The definition of \"stage\" is used in two senses, in 4.2 and in 4.5.", "- Table 7 still names the old value set.",
                    "Could you give the second review by the end of the month? The first one is done.",
                    "https://example.org/models/chapter-4", "Kind regards,", "Rosa"),
            "Term request: chronic wound, plantar", List.of("A new term was requested.", "#What is asked for",
                    "- Preferred name: Chronic wound of the plantar surface of the foot", "- Parent: Chronic wound",
                    "- Requested by: the outpatient wound clinic", "#Why", "The clinic records the site in free text today, and cannot count by it."),
            "Approve travel to the March working group", List.of("Please approve this trip or send it back.",
                    "- March 9 to 13, working group meeting", "- Train and four nights", "Without an answer the seats are given back on Friday."),
            PICTURES, List.of("Hi all,", "these are the notes of Tuesday.", "#Decided", "- Laterality stays a qualifier.",
                    "- The mapping file gets a column for the source.", "#Open", "- Who owns the value sets?", "!inside", "!remote", "Priya"),
            "Re: Re: Re: Fwd: Dose form review", List.of("I still think that both belong under oral solution.", "> Do we need two terms for this?",
                    "> The pharmacy list has only one."));

    private DemoMail() {
    }

    /**
     * A message.
     *
     * @param kourier  the kourier's UUID
     * @param subject  the subject line
     * @param sender   who sent it, as a name and an address in angle brackets
     * @param received when it came
     * @param round    the kourier's round
     * @param commits  how many entries the kourier has
     */
    static String message(String kourier, String subject, String sender, Instant received, int round, int commits) {
        List<String> lines = TEXTS.getOrDefault(subject, List.of("This message is invented. It is about: " + subject + ".",
                "Nobody wrote it, and nobody waits for an answer."));
        ObjectNode root = JSON.createObjectNode().put("kourier", kourier).put("subject", subject).put("sender", sender)
                .put("received", received.toString()).put("text", String.join("\n\n", lines)).put("truncated", false);
        ObjectNode message = root.putObject("message").put("subject", subject);
        who(message.putArray("from"), sender);
        who(message.putArray("to"), "Dana Example <dana@example.org>");
        message.put("sent", received.minusSeconds(4).toString());
        ArrayNode blocks = message.putObject("formatted").putArray("blocks");
        lines.forEach(line -> block(blocks, line));
        ArrayNode attachments = message.putArray("attachments");
        if (subject.startsWith("Second review")) {
            attachments.addObject().put("name", "chapter-4.pdf").put("type", "application/pdf").put("bytes", 483_000);
        }
        if (subject.equals(PICTURES)) {
            ArrayNode pictures = message.putArray("pictures");
            pictures.addObject().put("id", "inside").put("source", "inside").put("width", 240).put("height", 90);
            pictures.addObject().put("id", "remote").put("source", "remote").put("width", 200).put("height", 60);
        }
        root.put("round", round).put("commits", commits);
        ObjectNode recommended = root.putArray("suggestions").addObject();
        recommended.put("recommendation", "00000000-0000-0000-0000-000000000001").put("serviceName", "Scoring").put("byCurator", false)
                .put("disposition", "archive-mail").put("dispositionName", "Archive mail").put("probability", 0.7).put("grounds", "");
        return root.toString();
    }

    private static void who(ArrayNode all, String shown) {
        int at = shown.indexOf(" <");
        all.addObject().put("name", shown.substring(0, at)).put("address", shown.substring(at + 2, shown.length() - 1));
    }

    private static void block(ArrayNode blocks, String line) {
        ObjectNode block = blocks.addObject();
        String text = line.startsWith("#") || line.startsWith("!") ? line.substring(1)
                : line.startsWith("- ") || line.startsWith("> ") ? line.substring(2) : line;
        block.put("kind", line.startsWith("#") ? "heading" : line.startsWith("- ") ? "item" : "paragraph");
        if (line.startsWith("#")) {
            block.put("level", 2);
        } else if (line.startsWith("- ")) {
            block.put("marker", "•").put("indent", 1);
        } else if (line.startsWith("> ")) {
            block.put("quote", 1);
        }
        ObjectNode run = block.putArray("runs").addObject();
        if (line.startsWith("!")) {
            run.put("text", "the drawing of the model").put("picture", true).put("image", text);
        } else {
            run.put("text", text);
            if (line.startsWith("http")) {
                run.put("link", line);
            }
        }
    }

    /** The pictures of that message: the one it carries is given, and the one on a server was not loaded. */
    static String pictures(String kourier) throws IOException {
        BufferedImage drawn = new BufferedImage(240, 90, BufferedImage.TYPE_INT_RGB);
        Graphics2D on = drawn.createGraphics();
        on.setColor(Color.WHITE);
        on.fillRect(0, 0, 240, 90);
        on.setColor(new Color(0x25, 0x7D, 0xE0));
        on.fillRoundRect(10, 25, 70, 40, 10, 10);
        on.fillRoundRect(160, 25, 70, 40, 10, 10);
        on.drawLine(80, 45, 160, 45);
        on.dispose();
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        ImageIO.write(drawn, "png", file);
        ObjectNode root = JSON.createObjectNode().put("kourier", kourier).put("remote", "not-loaded").put("trackers", 0);
        root.putObject("sender").put("address", "priya@example.org").put("proven", true).put("safe", false);
        ArrayNode pictures = root.putArray("pictures");
        pictures.addObject().put("id", "inside").put("source", "inside").put("state", "shown").put("type", "image/png")
                .put("width", 240).put("height", 90).put("data", Base64.getEncoder().encodeToString(file.toByteArray()));
        pictures.addObject().put("id", "remote").put("source", "remote").put("state", "not-loaded");
        return root.toString();
    }
}
