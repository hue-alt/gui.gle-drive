package com.example.cli;

public enum CommandChecker {
    LS("Wyświetla zawartość bieżącego folderu"),
    CD("Przechodzi do wskazanego folderu"),
    OPEN("Otwiera wskazany plik lub folder"),
    SEARCH("Wyszukuje pliki po nazwie"),
    SWITCH("Przełącza aktywne konto Google"),
    BACK("Cofa do poprzedniego folderu"),
    HELP("Wyświetla listę dostępnych poleceń"),
    EXIT("Kończy działanie programu");

    private final String description;

    CommandChecker(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }

    public static CommandChecker fromToken(String token) {
        String normalized = token.trim().toLowerCase();
        return switch (normalized) {
            case "ls", "dir" -> LS;
            case "cd" -> CD;
            case "open", "o" -> OPEN;
            case "search", "find", "s" -> SEARCH;
            case "switch", "sw" -> SWITCH;
            case "back", "b", ".." -> BACK;
            case "help", "h", "?" -> HELP;
            case "exit", "quit", "q" -> EXIT;
            default -> null;
        };
    }
}
