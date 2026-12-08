package com.example.cli;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CommandParserTest {

    private final CommandParser parser = new CommandParser();

    @Test
    void parsesQuotedArgumentsAndExtraSpaces() {
        ParsedLine parsed = parser.parse("  cd   \"Projekty Java\"  ");
        assertEquals(CommandChecker.CD, parsed.command());
        assertEquals(List.of("Projekty Java"), parsed.arguments());
    }

    @Test
    void parsesSingleArgumentAndMultipleSpaces() {
        ParsedLine parsed = parser.parse("open   raport.pdf");
        assertEquals(CommandChecker.OPEN, parsed.command());
        assertEquals(List.of("raport.pdf"), parsed.arguments());
    }

    @Test
    void parsesCommandAliasesAndCaseInsensitivity() {
        assertEquals(CommandChecker.EXIT, parser.parse("q").command());
        assertEquals(CommandChecker.EXIT, parser.parse("QUIT").command());
        assertEquals(CommandChecker.LS, parser.parse("Ls").command());
        assertEquals(CommandChecker.HELP, parser.parse("?").command());
    }

    @Test
    void unknownCommandReturnsNullCommand() {
        ParsedLine parsed = parser.parse("nieznana");
        assertNull(parsed.command());
    }

    @Test
    void parsesStartupArgsArray() {
        ParsedLine parsed = parser.parseArgs(new String[]{"switch", "praca@gmail.com"});
        assertEquals(CommandChecker.SWITCH, parsed.command());
        assertEquals(List.of("praca@gmail.com"), parsed.arguments());
    }
}
