package com.ucucraft.countries.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

class MessagesFillTest {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    @ParameterizedTest
    // Січ' and Січ':x are not valid names by default, but an admin's own pattern might allow them;
    // an apostrophe followed by ':' ends a quoted argument early unless it is escaped.
    @ValueSource(strings = {"Подвір'я", "Подвір’я", "Подвірʼя", "Avalon", "Січ'", "Січ':x"})
    void inviteKeepsItsButtonWithApostrophes(String country) throws Exception {
        String template = bundled("invite-received");
        Component message = MINI.deserialize(Messages.fill(template,
                "player", "Bob", "country", country, "seconds", "60"));

        assertEquals("Bob invited you to " + country + ". [Join] or type /accept Bob within 60s.",
                PLAIN.serialize(message));
        Component button = find(message, "[Join]");
        assertNotNull(button, "the [Join] button lost its events");
        ClickEvent<?> click = button.clickEvent();
        assertNotNull(click);
        assertEquals("/accept Bob", ((ClickEvent.Payload.Text) click.payload()).value());
        HoverEvent<?> hover = button.hoverEvent();
        assertNotNull(hover);
        assertEquals("Join " + country, PLAIN.serialize((Component) hover.value()));
    }

    /** Every offer in chat can be accepted by clicking, in both languages, also with an apostrophe in the name. */
    @ParameterizedTest
    @CsvSource({
            "ally-invite-click, /country ally accept Подвір'я",
            "peace-offer-click, /country peace Подвір'я",
            "war-notice-click, /country peace Подвір'я",
            "war-allied, /country ally disband Подвір'я",
            "alliance-invite-click, /country alliance accept Північ'я",
            "alliance-invite-waiting-row, /country alliance accept Північ'я"})
    void offersAreClickable(String key, String command) {
        for (String language : List.of("en", "uk")) {
            YamlConfiguration lang = YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/" + language + ".yml"));
            Component message = MINI.deserialize(Messages.fill(lang.getString(key),
                    "country", "Подвір'я", "alliance", "Північ'я", "time", "2h"));
            Component button = clickable(message);
            assertNotNull(button, language + " " + key + " has no button");
            assertEquals(command, ((ClickEvent.Payload.Text) button.clickEvent().payload()).value());
            assertNotNull(button.hoverEvent());
        }
    }

    private static Component clickable(Component component) {
        if (component.clickEvent() != null) {
            return component;
        }
        for (Component child : component.children()) {
            Component found = clickable(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Test
    void escapesOnlyInsideQuotedArguments() {
        assertEquals("<yellow>Ab'c</yellow> <hover:show_text:'Ab\\'c'>x</hover> <hover:show_text:\"Ab'c\">y",
                Messages.fill("<yellow>{n}</yellow> <hover:show_text:'{n}'>x</hover> <hover:show_text:\"{n}\">y",
                        "n", "Ab'c"));
    }

    @Test
    void leavesUnknownPlaceholdersAndDoesNotRescanValues() {
        assertEquals("{x} {b}", Messages.fill("{x} {a}", "a", "{b}", "b", "no"));
    }

    private static Component find(Component component, String text) {
        if (component.clickEvent() != null && PLAIN.serialize(component).equals(text)) {
            return component;
        }
        for (Component child : component.children()) {
            Component hit = find(child, text);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    private static String bundled(String key) throws Exception {
        try (InputStream in = MessagesFillTest.class.getResourceAsStream("/lang/en.yml")) {
            assertNotNull(in);
            String value = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getString(key);
            assertNotNull(value, key);
            return value;
        }
    }
}
