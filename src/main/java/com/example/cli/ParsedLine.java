package com.example.cli;

import java.util.List;

public record ParsedLine(CommandChecker command, List<String> arguments) {

}
