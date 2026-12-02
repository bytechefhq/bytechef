/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.core.error.CliException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.shell.core.command.Command;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandOption;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.DefaultCommandParser;
import org.springframework.shell.core.command.ParsedInput;
import org.springframework.shell.core.command.annotation.EnableCommand;

/**
 * @author Ivica Cardic
 */
class CliApplicationTest {

    private static final String SECRET = "secret-value-never-printed";

    @Test
    void testValuesWithWhitespaceSurviveTheShellParser() {
        ParsedInput parsedInput = parse(
            "app", "--name", "Airtable Dashboard", "--description=Records from a table", "--empty", "",
            "--quote", "say \"hi\" now", "--path", "C:\\My Files", "--offset", "-5 days");

        assertEquals("Airtable Dashboard", getOptionValue(parsedInput, "name"));
        assertEquals("Records from a table", getOptionValue(parsedInput, "description"));
        assertEquals("", getOptionValue(parsedInput, "empty"));
        assertEquals("say \"hi\" now", getOptionValue(parsedInput, "quote"));
        assertEquals("C:\\My Files", getOptionValue(parsedInput, "path"));
        assertEquals("-5 days", getOptionValue(parsedInput, "offset"));
    }

    @Test
    void testJsonValuesWithWhitespaceSurviveTheShellParser() {
        ParsedInput parsedInput = parse(
            "app", "--data", "{\"prompt\":\"a workflow that sends mail\"}", "--values={\"name\":\"John Smith\"}",
            "--description", "Say \"hi there\" to \"everyone here\"");

        assertEquals("{\"prompt\":\"a workflow that sends mail\"}", getOptionValue(parsedInput, "data"));
        assertEquals("{\"name\":\"John Smith\"}", getOptionValue(parsedInput, "values"));
        assertEquals("Say \"hi there\" to \"everyone here\"", getOptionValue(parsedInput, "description"));
        assertEquals(List.of(), parsedInput.arguments());
    }

    @Test
    void testAnUnbalancedQuoteDoesNotJoinTheOtherWords() {
        ParsedInput parsedInput = parse("app", "--name", "Weekly report", "--label", "say\"hi");

        assertEquals("app", parsedInput.commandName());
        assertEquals("Weekly report", getOptionValue(parsedInput, "name"));
        assertEquals("say\"hi", getOptionValue(parsedInput, "label"));
    }

    @Test
    void testAQuotedValueWithoutWhitespaceKeepsItsQuotes() {
        assertEquals("\"draft\"", getOptionValue(parse("app", "--name", "\"draft\""), "name"));
    }

    @Test
    void testFailureMessageIsTheMessageOfTheRootCause() {
        IllegalArgumentException rootCause = new IllegalArgumentException("Required option '--id' is missing.");
        RuntimeException wrapper = new RuntimeException("Unable to execute command automation project get", rootCause);

        assertEquals("Required option '--id' is missing.", CliApplication.failureMessage(wrapper));
    }

    @Test
    void testFailureMessageNamesTheRootCauseWhenNoneHasAMessage() {
        RuntimeException wrapper = new RuntimeException(new NullPointerException());

        assertEquals("java.lang.NullPointerException", CliApplication.failureMessage(wrapper));
    }

    @Test
    void testFailureMessageWithoutAnyMessageNamesTheException() {
        assertEquals("Command failed: NullPointerException", CliApplication.failureMessage(new NullPointerException()));
    }

    @Test
    void testValuesWithoutWhitespaceAreLeftAsTheyAre() {
        assertArrayEquals(
            new String[] {
                "app", "--name", "dashboard", "--setting=key=value", "-x"
            },
            CliApplication.quoteArguments("app", "--name", "dashboard", "--setting=key=value", "-x"));
    }

    @Test
    void testADashAfterAnOptionIsItsValue() {
        ParsedInput parsedInput = parse("configure", "--token-file", "-", "--data", "-", "--name", "x");

        assertEquals("-", getOptionValue(parsedInput, "token-file"));
        assertEquals("-", getOptionValue(parsedInput, "data"));
        assertEquals("x", getOptionValue(parsedInput, "name"));
        assertArrayEquals(
            new String[] {
                "configure", "--token-file=-", "--data=-"
            },
            CliApplication.quoteArguments("configure", "--token-file", "-", "--data=-"));
    }

    @Test
    void testAValueStartingWithADashNeedsTheEqualsForm() {
        ParsedInput parsedInput = parse("app", "--description=-draft", "--token=-abc");

        assertEquals("-draft", getOptionValue(parsedInput, "description"));
        assertEquals("-abc", getOptionValue(parsedInput, "token"));
        assertThrows(IllegalArgumentException.class, () -> parse("app", "--description", "-draft"));
    }

    @Test
    void testValidateCommandAcceptsDeclaredLongAndShortOptionsAndHelp() {
        CommandRegistry commandRegistry = commandRegistry();

        assertDoesNotThrow(
            () -> CliApplication.validateCommand(
                commandRegistry, parse(commandRegistry, "app", "deploy", "--id", "7", "-e", "STAGING")));
        assertDoesNotThrow(
            () -> CliApplication.validateCommand(commandRegistry,
                parse(commandRegistry, "app", "deploy", "--help", "true")));
        assertDoesNotThrow(
            () -> CliApplication.validateCommand(commandRegistry,
                parse(commandRegistry, "app", "deploy", "-h", "true")));
    }

    @Test
    void testValidateCommandAcceptsACommandGroupWithoutArguments() {
        CommandRegistry commandRegistry = commandRegistry();

        assertDoesNotThrow(() -> CliApplication.validateCommand(commandRegistry, parse(commandRegistry, "app")));
        assertDoesNotThrow(
            () -> CliApplication.validateCommand(commandRegistry, parse(commandRegistry, "app", "--help")));
    }

    @Test
    void testHelpFlagsBecomeTheHelpCommandOfTheCommandBeforeThem() {
        CommandRegistry commandRegistry = commandRegistry();

        assertArrayEquals(new String[] {
            "help"
        }, CliApplication.helpArguments(commandRegistry, "--help"));
        assertArrayEquals(new String[] {
            "help"
        }, CliApplication.helpArguments(commandRegistry, "-h"));
        assertArrayEquals(new String[] {
            "help", "app", "deploy"
        }, CliApplication.helpArguments(commandRegistry, "app", "deploy", "--id", "7", "--help"));
        assertArrayEquals(new String[] {
            "app"
        }, CliApplication.helpArguments(commandRegistry, "app", "-h"));
        assertArrayEquals(new String[] {
            "app", "deploy", "--id", "7"
        }, CliApplication.helpArguments(commandRegistry, "app", "deploy", "--id", "7"));
    }

    @Test
    void testHelpFlagsAfterAPositionalArgumentStillShowHelp() {
        CommandRegistry commandRegistry = commandRegistry();

        assertArrayEquals(new String[] {
            "help", "app", "deploy"
        }, CliApplication.helpArguments(commandRegistry, "app", "deploy", "./workflows", "--help"));
        assertArrayEquals(new String[] {
            "app"
        }, CliApplication.helpArguments(commandRegistry, "app", "./workflows", "-h"));
        assertArrayEquals(new String[] {
            "nothing", "here"
        }, CliApplication.helpArguments(commandRegistry, "nothing", "here", "--help"));
    }

    @Test
    void testGroupCommandsMatchWholeWordsOnly() {
        CommandRegistry commandRegistry = commandRegistry();

        commandRegistry.registerCommand(
            Command.builder()
                .name("app-key rotate")
                .execute(commandContext -> {}));

        List<Command> groupCommands = CliApplication.groupCommands(commandRegistry, parse(commandRegistry, "app"));

        assertEquals(List.of("app deploy"), groupCommands.stream()
            .map(Command::getName)
            .toList());
        assertTrue(CliApplication.groupCommands(commandRegistry, parse(commandRegistry, "app", "deploy"))
            .isEmpty());
    }

    @Test
    void testValidateCommandRejectsAMistypedSubCommand() {
        CommandRegistry commandRegistry = commandRegistry();

        CliException cliException = assertThrows(
            CliException.class,
            () -> CliApplication.validateCommand(
                commandRegistry, parse(commandRegistry, "app", "delpoy", "--id", "7")));

        assertEquals(1, cliException.exitCode());
        assertEquals("Unknown command 'app delpoy'. Run 'bytechef help'.", cliException.getMessage());
    }

    @Test
    void testValidateCommandRejectsATopLevelTypo() {
        CommandRegistry commandRegistry = commandRegistry();

        CliException cliException = assertThrows(
            CliException.class,
            () -> CliApplication.validateCommand(commandRegistry, parse(commandRegistry, "ap", "--token", SECRET)));

        assertEquals("Unknown command 'ap'. Run 'bytechef help'.", cliException.getMessage());
    }

    @Test
    void testValidateCommandRejectsUnknownLongAndShortOptionsWithoutTheirValues() {
        CommandRegistry commandRegistry = commandRegistry();

        CliException longOptionException = assertThrows(
            CliException.class,
            () -> CliApplication.validateCommand(
                commandRegistry, parse(commandRegistry, "app", "deploy", "--id", "7", "--enviroment", SECRET)));
        CliException shortOptionException = assertThrows(
            CliException.class,
            () -> CliApplication.validateCommand(
                commandRegistry, parse(commandRegistry, "app", "deploy", "-x", SECRET)));

        assertEquals(1, longOptionException.exitCode());
        assertEquals("Unknown option '--enviroment' for 'app deploy'.", longOptionException.getMessage());
        assertEquals("Unknown option '-x' for 'app deploy'.", shortOptionException.getMessage());
    }

    @Test
    void testValidateCommandAcceptsTheUndeclaredRepeatableOptionsACommandReads() {
        CommandRegistry commandRegistry = new CommandRegistry();

        commandRegistry.registerCommand(
            Command.builder()
                .name("automation data-table row list")
                .options(CommandOption.with()
                    .longName("name")
                    .build())
                .execute(commandContext -> {}));

        assertDoesNotThrow(
            () -> CliApplication.validateCommand(
                commandRegistry,
                parse(
                    commandRegistry, "automation", "data-table", "row", "list", "--name", "orders", "--filter",
                    "status:eq:open", "--sort", "id:desc")));
    }

    @Test
    void testEveryCommandReadingRawOptionsListsThemAsUndeclaredRepeatableOptions() {
        EnableCommand enableCommand = CliApplication.class.getAnnotation(EnableCommand.class);
        List<String> commandNamesReadingRawOptions = new ArrayList<>();

        for (Class<?> commandClass : enableCommand.value()) {
            for (Method method : commandClass.getDeclaredMethods()) {
                org.springframework.shell.core.command.annotation.Command commandAnnotation = method.getAnnotation(
                    org.springframework.shell.core.command.annotation.Command.class);
                List<Class<?>> parameterTypes = List.of(method.getParameterTypes());

                if (commandAnnotation != null && parameterTypes.contains(CommandContext.class)) {
                    commandNamesReadingRawOptions.add(String.join(" ", commandAnnotation.name()));
                }
            }
        }

        assertEquals(
            new TreeSet<>(commandNamesReadingRawOptions),
            new TreeSet<>(CliApplication.UNDECLARED_REPEATABLE_OPTIONS.keySet()));
    }

    private static CommandRegistry commandRegistry() {
        CommandRegistry commandRegistry = new CommandRegistry();

        commandRegistry.registerCommand(
            Command.builder()
                .name("app deploy")
                .options(
                    CommandOption.with()
                        .longName("id")
                        .build(),
                    CommandOption.with()
                        .shortName('e')
                        .longName("environment")
                        .build())
                .execute(commandContext -> {}));

        return commandRegistry;
    }

    private static ParsedInput parse(CommandRegistry commandRegistry, String... arguments) {
        QuoteRestoringCommandParser commandParser = new QuoteRestoringCommandParser(
            new DefaultCommandParser(commandRegistry));

        return commandParser.parse(String.join(" ", CliApplication.quoteArguments(arguments)));
    }

    private static String getOptionValue(ParsedInput parsedInput, String longName) {
        List<CommandOption> options = parsedInput.options();

        return options.stream()
            .filter(option -> longName.equals(option.longName()))
            .map(CommandOption::value)
            .findFirst()
            .orElseThrow();
    }

    private static ParsedInput parse(String... arguments) {
        QuoteRestoringCommandParser commandParser = new QuoteRestoringCommandParser(
            new DefaultCommandParser(new CommandRegistry()));

        return commandParser.parse(String.join(" ", CliApplication.quoteArguments(arguments)));
    }
}
