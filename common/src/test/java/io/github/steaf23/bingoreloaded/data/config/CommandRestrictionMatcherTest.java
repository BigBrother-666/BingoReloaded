package io.github.steaf23.bingoreloaded.data.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommandRestrictionMatcherTest {
    private final CommandRestrictionMatcher matcher = new CommandRestrictionMatcher(
            List.of(" /TP ", "bingo   vote", "essentials:warp", "", " / "));

    @Test
    void checksWholeWordsAndIgnoresCaseAndExtraWhitespace() {
        assertTrue(matcher.matches("/tp"));
        assertTrue(matcher.matches("/TP Steve"));
        assertTrue(matcher.matches("/BINGO \t vote 1"));
        assertFalse(matcher.matches("/tpa Steve"));
        assertFalse(matcher.matches("/bingo"));
        assertFalse(matcher.matches("/bingo votes"));
        assertFalse(matcher.matches("/"));
        assertFalse(new CommandRestrictionMatcher(List.of()).matches("/home"));
    }

    @Test
    void stripsOnlyTheCommandNamespaceAndKeepsExplicitRulesSpecific() {
        assertTrue(matcher.matches("/minecraft:tp Steve"));
        assertTrue(matcher.matches("/bingoreloaded:bingo vote"));
        assertTrue(matcher.matches("/Essentials:warp shop"));
        assertFalse(matcher.matches("/warp shop"));
        assertFalse(matcher.matches("/other:warp shop"));
        assertFalse(matcher.matches("/msg user minecraft:tp"));
    }
}
