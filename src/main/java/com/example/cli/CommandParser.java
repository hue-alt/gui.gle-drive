package com.example.cli;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;


public class CommandParser {
    public ParsedLine parse(String line) {
        List<String> argsParsed = new ArrayList<>();
        StringBuilder temporary = new StringBuilder();
        boolean inQuotes = false;
        String lineConent = line + " ";
        for (int i = 0; i < line.length(); i++) {
            char c = lineConent.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (Character.isWhitespace(c) && !inQuotes) {
                if (!temporary.isEmpty()) {
                    argsParsed.add(temporary.toString());
                    temporary.setLength(0);
                }
            } else {
                temporary.append(c);
            }
        }
        if (!temporary.isEmpty()) {
            argsParsed.add(temporary.toString());
        }
        CommandChecker command = CommandChecker.fromToken(argsParsed.getFirst()); //.get(0)
        return new ParsedLine(command, List.copyOf(argsParsed.subList(1, argsParsed.size())));
    }

    public ParsedLine parseArgs(String[] args) {
        CommandChecker command = CommandChecker.fromToken(args[0]);
        List<String>arguments = new ArrayList<>();
        for(int i = 1; i < args.length; i++) {
            arguments.add(args[i]);
        }
        return new ParsedLine(command, arguments);
    }
}