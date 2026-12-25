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

import com.bytechef.cli.command.automation.AutomationApiCollectionCommand;
import com.bytechef.cli.command.automation.AutomationAppCommand;
import com.bytechef.cli.command.automation.AutomationAppInstanceCommand;
import com.bytechef.cli.command.automation.AutomationAppNeedsCommand;
import com.bytechef.cli.command.automation.AutomationAppReleaseCommand;
import com.bytechef.cli.command.automation.AutomationConnectionCommand;
import com.bytechef.cli.command.automation.AutomationDataTableCommand;
import com.bytechef.cli.command.automation.AutomationDataTableRowCommand;
import com.bytechef.cli.command.automation.AutomationExecutionCommand;
import com.bytechef.cli.command.automation.AutomationProjectCommand;
import com.bytechef.cli.command.automation.AutomationProjectDeploymentCommand;
import com.bytechef.cli.command.automation.AutomationWorkflowCommand;
import com.bytechef.cli.command.component.ComponentCommand;
import com.bytechef.cli.command.component.ComponentDeployCommand;
import com.bytechef.cli.command.config.ConfigureCommand;
import com.bytechef.cli.command.embedded.EmbeddedCodeWorkflowCommand;
import com.bytechef.cli.command.embedded.EmbeddedExecutionCommand;
import com.bytechef.cli.command.embedded.EmbeddedIntegrationCommand;
import com.bytechef.cli.command.embedded.EmbeddedTriggerSubscriptionCommand;
import com.bytechef.cli.command.embedded.EmbeddedUserCommand;
import com.bytechef.cli.command.embedded.EmbeddedWorkflowCommand;
import com.bytechef.cli.config.CliRuntimeHints;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.http.CliVersion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.shell.core.NonInteractiveShellRunner;
import org.springframework.shell.core.command.Command;
import org.springframework.shell.core.command.CommandArgument;
import org.springframework.shell.core.command.CommandOption;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.DefaultCommandParser;
import org.springframework.shell.core.command.ParsedInput;
import org.springframework.shell.core.command.Version;
import org.springframework.shell.core.command.annotation.EnableCommand;

/**
 * @author Ivica Cardic
 */
@SpringBootApplication
@EnableCommand({
    ComponentCommand.class, ComponentDeployCommand.class, ConfigureCommand.class, AutomationProjectCommand.class,
    AutomationDataTableCommand.class, AutomationDataTableRowCommand.class,
    AutomationAppCommand.class, AutomationAppNeedsCommand.class, AutomationAppReleaseCommand.class,
    AutomationAppInstanceCommand.class,
    AutomationApiCollectionCommand.class,
    AutomationConnectionCommand.class, AutomationExecutionCommand.class, AutomationWorkflowCommand.class,
    AutomationProjectDeploymentCommand.class, EmbeddedIntegrationCommand.class,
    EmbeddedWorkflowCommand.class, EmbeddedExecutionCommand.class, EmbeddedUserCommand.class,
    EmbeddedCodeWorkflowCommand.class, EmbeddedTriggerSubscriptionCommand.class
})
@ImportRuntimeHints(CliRuntimeHints.class)
public class CliApplication {

    private static final String HELP_COMMAND = "help";
    private static final Set<String> HELP_FLAGS = Set.of("--help", "-h");
    private static final String HELP_OPTION = "help";
    private static final char HELP_SHORT_OPTION = 'h';
    private static final String SCRIPT_PREFIX = "@";
    private static final String STANDARD_INPUT = "-";

    static final Map<String, Set<String>> UNDECLARED_REPEATABLE_OPTIONS = Map.of(
        "automation api-collection endpoint create", Set.of("connection"),
        "automation api-collection endpoint update", Set.of("connection"),
        "automation app confirm", Set.of("api-collection", "connection", "deployment", "table"),
        "automation app instance deployment-settings set", Set.of("setting"),
        "automation app needs set", Set.of("connection"),
        "automation app preview set", Set.of("api-collection", "connection", "deployment", "table"),
        "automation data-table create", Set.of("column", "tag"),
        "automation data-table update", Set.of("tag"),
        "automation data-table row list", Set.of("filter", "sort"));

    private static final String VERSION_COMMAND = "version";

    private static final String VERSION_FLAG = "--version";

    public static void main(String... args) {
        System.exit(execute(args));
    }

    public static int execute(String... args) {
        try {
            SpringApplication springApplication = new SpringApplication(CliApplication.class);

            springApplication.setMainApplicationClass(CliApplication.class);

            ConfigurableApplicationContext context = springApplication.run(args);

            context.close();

            return 0;
        } catch (SpringApplication.AbandonedRunException abandonedRunException) {
            throw abandonedRunException;
        } catch (Throwable throwable) {
            Throwable cause = throwable;

            while (cause != null) {
                if (cause instanceof CliException cliException) {
                    System.err.println(cliException.getMessage());

                    return cliException.exitCode();
                }

                cause = cause.getCause();
            }

            System.err.println(failureMessage(throwable));

            return 1;
        }
    }

    static String failureMessage(Throwable throwable) {
        String message = null;
        Throwable rootCause = throwable;

        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            rootCause = cause;

            String causeMessage = cause.getMessage();

            if (causeMessage != null && !causeMessage.isBlank()) {
                message = causeMessage;
            }
        }

        if (message == null) {
            Class<? extends Throwable> rootCauseClass = rootCause.getClass();

            return "Command failed: " + rootCauseClass.getSimpleName();
        }

        return message;
    }

    @Bean
    Version.BuildProperties versionBuildProperties(ObjectProvider<BuildProperties> buildPropertiesProvider) {
        BuildProperties buildProperties = buildPropertiesProvider.getIfAvailable();

        if (buildProperties == null) {
            return null;
        }

        return new Version.BuildProperties(null, null, null, buildProperties.getVersion(), null);
    }

    @Bean
    ApplicationRunner shellRunner(
        CommandRegistry commandRegistry, ApplicationArguments applicationArguments,
        ObjectProvider<BuildProperties> buildPropertiesProvider) {

        return args -> {
            BuildProperties buildProperties = buildPropertiesProvider.getIfAvailable();

            CliVersion.register(buildProperties == null ? null : buildProperties.getVersion());

            CommandParser commandParser = new QuoteRestoringCommandParser(
                new DefaultCommandParser(commandRegistry));
            NonInteractiveShellRunner runner = new NonInteractiveShellRunner(commandParser, commandRegistry);

            String[] arguments = commandArguments(applicationArguments.getSourceArgs());

            if (arguments.length > 0 && arguments[0].startsWith(SCRIPT_PREFIX)) {
                throw new CliException(1, "Script files are not supported.");
            }

            String[] quotedArguments = quoteArguments(helpArguments(commandRegistry, arguments));

            if (quotedArguments.length > 0) {
                ParsedInput parsedInput;

                try {
                    parsedInput = commandParser.parse(String.join(" ", quotedArguments));
                } catch (Exception exception) {
                    throw new CliException(1, "Invalid command line: " + exception.getMessage());
                }

                List<Command> groupCommands = groupCommands(commandRegistry, parsedInput);

                if (!groupCommands.isEmpty()) {
                    printGroupCommands(commandName(parsedInput), groupCommands);

                    return;
                }

                validateCommand(commandRegistry, parsedInput);
            }

            runner.run(quotedArguments);
        };
    }

    static String[] helpArguments(CommandRegistry commandRegistry, String... arguments) {
        boolean help = false;

        for (String argument : arguments) {
            if (HELP_FLAGS.contains(argument)) {
                help = true;
            }
        }

        if (!help) {
            return arguments;
        }

        List<String> commandWords = new ArrayList<>();

        for (String argument : arguments) {
            if (argument.startsWith("-")) {
                break;
            }

            commandWords.add(argument);
        }

        for (int wordCount = commandWords.size(); wordCount > 0; wordCount--) {
            List<String> prefixWords = commandWords.subList(0, wordCount);

            if (commandRegistry.getCommandByName(String.join(" ", prefixWords)) != null) {
                List<String> helpWords = new ArrayList<>(prefixWords);

                helpWords.addFirst(HELP_COMMAND);

                return helpWords.toArray(String[]::new);
            }
        }

        for (int wordCount = commandWords.size(); wordCount > 0; wordCount--) {
            List<String> prefixWords = commandWords.subList(0, wordCount);
            List<Command> groupCommands = commandRegistry.getCommandsByPrefix(String.join(" ", prefixWords) + " ");

            if (!groupCommands.isEmpty()) {
                return prefixWords.toArray(String[]::new);
            }
        }

        if (commandWords.isEmpty()) {
            return new String[] {
                HELP_COMMAND
            };
        }

        return commandWords.toArray(String[]::new);
    }

    static List<Command> groupCommands(CommandRegistry commandRegistry, ParsedInput parsedInput) {
        String commandName = commandName(parsedInput);
        List<CommandArgument> commandArguments = parsedInput.arguments();

        if (commandRegistry.getCommandByName(commandName) != null || !commandArguments.isEmpty()) {
            return List.of();
        }

        List<CommandOption> commandOptions = parsedInput.options();

        boolean onlyHelpOptions = commandOptions.stream()
            .allMatch(CliApplication::isHelpOption);

        if (!onlyHelpOptions) {
            return List.of();
        }

        return commandRegistry.getCommandsByPrefix(commandName + " ")
            .stream()
            .filter(command -> !command.isHidden())
            .sorted(Comparator.comparing(Command::getName))
            .toList();
    }

    private static void printGroupCommands(String commandName, List<Command> groupCommands) {
        System.out.println("Available sub-commands for '" + commandName + "':");

        for (Command groupCommand : groupCommands) {
            System.out.println("  " + groupCommand.getName() + " - " + groupCommand.getDescription());
        }
    }

    static void validateCommand(CommandRegistry commandRegistry, ParsedInput parsedInput) {
        String commandName = commandName(parsedInput);
        Command command = commandRegistry.getCommandByName(commandName);
        List<CommandArgument> commandArguments = parsedInput.arguments();
        List<CommandOption> commandOptions = parsedInput.options();

        if (command == null) {
            List<Command> subCommands = commandRegistry.getCommandsByPrefix(commandName + " ");
            boolean onlyHelpOptions = commandOptions.stream()
                .allMatch(CliApplication::isHelpOption);

            if (commandArguments.isEmpty() && onlyHelpOptions && !subCommands.isEmpty()) {
                return;
            }

            String unknownCommandWords = commandName;

            if (!commandArguments.isEmpty()) {
                CommandArgument firstArgument = commandArguments.getFirst();

                unknownCommandWords = commandName + " " + firstArgument.value();
            }

            throw new CliException(1, "Unknown command '" + unknownCommandWords + "'. Run 'bytechef help'.");
        }

        Set<String> undeclaredRepeatableOptions = UNDECLARED_REPEATABLE_OPTIONS.getOrDefault(commandName, Set.of());

        for (CommandOption commandOption : commandOptions) {
            if (isHelpOption(commandOption) || undeclaredRepeatableOptions.contains(commandOption.longName())) {
                continue;
            }

            if (!isDeclared(command, commandOption)) {
                throw new CliException(
                    1, "Unknown option '" + optionName(commandOption) + "' for '" + commandName + "'.");
            }
        }
    }

    private static String commandName(ParsedInput parsedInput) {
        List<String> words = new ArrayList<>();

        words.add(parsedInput.commandName());
        words.addAll(parsedInput.subCommands());

        return String.join(" ", words);
    }

    private static boolean isDeclared(Command command, CommandOption commandOption) {
        String longName = commandOption.longName();

        for (CommandOption declaredOption : command.getOptions()) {
            if (longName != null && !longName.isEmpty()) {
                if (longName.equals(declaredOption.longName())) {
                    return true;
                }
            } else if (commandOption.shortName() != ' ' && commandOption.shortName() == declaredOption.shortName()) {
                return true;
            }
        }

        return false;
    }

    private static boolean isHelpOption(CommandOption commandOption) {
        return HELP_OPTION.equals(commandOption.longName()) || commandOption.shortName() == HELP_SHORT_OPTION;
    }

    private static String optionName(CommandOption commandOption) {
        String longName = commandOption.longName();

        if (longName != null && !longName.isEmpty()) {
            return "--" + longName;
        }

        return "-" + commandOption.shortName();
    }

    static String[] commandArguments(String... arguments) {
        if (arguments.length == 1 && VERSION_FLAG.equals(arguments[0])) {
            return new String[] {
                VERSION_COMMAND
            };
        }

        return arguments;
    }

    static String[] quoteArguments(String... arguments) {
        List<String> quotedArguments = new ArrayList<>();

        for (String argument : arguments) {
            int lastIndex = quotedArguments.size() - 1;

            if (STANDARD_INPUT.equals(argument) && lastIndex >= 0
                && isOptionWithoutValue(quotedArguments.get(lastIndex))) {

                quotedArguments.set(lastIndex, quotedArguments.get(lastIndex) + "=" + STANDARD_INPUT);
            } else {
                quotedArguments.add(quoteArgument(argument));
            }
        }

        return quotedArguments.toArray(String[]::new);
    }

    private static boolean isOptionWithoutValue(String argument) {
        return argument.startsWith("--") && argument.indexOf('=') < 0;
    }

    private static String quoteArgument(String rawArgument) {
        String argument = QuoteRestoringCommandParser.encodeQuotes(rawArgument);

        if (argument.startsWith("-")) {
            int equalsIndex = argument.indexOf('=');

            if (equalsIndex > 0) {
                String value = argument.substring(equalsIndex + 1);

                return needsQuotes(value) ? argument.substring(0, equalsIndex + 1) + quote(value) : argument;
            }
        }

        return needsQuotes(argument) ? quote(argument) : argument;
    }

    private static boolean needsQuotes(String value) {
        if (value.isEmpty()) {
            return true;
        }

        for (int index = 0; index < value.length(); index++) {
            if (Character.isWhitespace(value.charAt(index))) {
                return true;
            }
        }

        return false;
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\") + "\"";
    }
}
