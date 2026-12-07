package com.example.cli;

import java.util.Scanner;

public class DriveCli {
    public static void main(String[] args) {
        CommandParser commandParser = new CommandParser();
        if (args.length > 0) {
            ParsedLine parsedLine = commandParser.parseArgs(args);
            execute(parsedLine);
        } else {
            try (Scanner scanner = new Scanner(System.in)) {
                while (true) {
                    System.out.print("> ");
                    if (!scanner.hasNextLine()) {
                        break;
                    }
                    String line = scanner.nextLine();
                    if (line.isBlank()) {
                        continue;
                    }
                    ParsedLine parsedLine = commandParser.parse(line);
                    execute(parsedLine);
                    if (parsedLine.command() == CommandChecker.EXIT) {
                        break;
                    }
                }
            }
        }
    }

    private static void execute(ParsedLine parsedLine) {
        if (parsedLine.command() == null) {
            System.out.println("Nieznane polecenie. Wpisz \"help\", aby zobaczyć dostępne polecenia.");
            return;
        }
        String arguments = String.join(" ", parsedLine.arguments());
        switch (parsedLine.command()) {
            case LS -> System.out.println("Wyświetlanie zawartości bieżącego folderu...");
            case CD -> {
                if (arguments.isEmpty()) {
                    System.out.println("Brak folderu, obiektu, na którym można wykonać dane polecenie.");
                }else{
                    System.out.println("Otwieranie folderu: " + arguments);
                }
            }
            case OPEN -> {
                if (arguments.isEmpty()) {
                    System.out.println("Brak folderu, obiektu, na którym można wykonać dane polecenie.");
                }else{
                    System.out.println("Otwieranie pliku: " + arguments);
                }
            }
            case SEARCH ->{
                if (arguments.isEmpty()) {
                    System.out.println("Brak folderu, obiektu, na którym można wykonać dane polecenie.");
                }else{
                    System.out.println("Wyszukiwanie: " + arguments);
                }
            }
            case SWITCH ->{
                if (arguments.isEmpty()) {
                    System.out.println("Brak folderu, obiektu, na którym można wykonać dane polecenie.");
                }else{
                    System.out.println("Przełączanie konta na: " + arguments);
                }
            }
            case BACK -> System.out.println("Powrót do poprzedniego folderu.");
            case HELP -> {
                System.out.println("Dostępne polecenia:");
                for (CommandChecker command : CommandChecker.values()) {
                    System.out.println("  " + command.name().toLowerCase() + " - " + command.description());
                }
            }
            case EXIT -> System.out.println("Zamykanie aplikacji. Do zobaczenia!");
        }
    }
}