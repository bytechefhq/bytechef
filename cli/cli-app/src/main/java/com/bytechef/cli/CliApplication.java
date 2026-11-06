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
import com.bytechef.cli.command.automation.AutomationAppBindingCommand;
import com.bytechef.cli.command.automation.AutomationAppCommand;
import com.bytechef.cli.command.automation.AutomationAppDeploymentCommand;
import com.bytechef.cli.command.automation.AutomationAppInstanceCommand;
import com.bytechef.cli.command.automation.AutomationConnectionCommand;
import com.bytechef.cli.command.automation.AutomationDataTableCommand;
import com.bytechef.cli.command.automation.AutomationDataTableRowCommand;
import com.bytechef.cli.command.automation.AutomationExecutionCommand;
import com.bytechef.cli.command.automation.AutomationProjectCommand;
import com.bytechef.cli.command.automation.AutomationWorkflowCommand;
import com.bytechef.cli.command.component.ComponentCommand;
import com.bytechef.cli.command.component.ComponentDeployCommand;
import com.bytechef.cli.command.config.ConfigureCommand;
import com.bytechef.cli.command.embedded.EmbeddedCodeWorkflowCommand;
import com.bytechef.cli.command.embedded.EmbeddedExecutionCommand;
import com.bytechef.cli.command.embedded.EmbeddedIntegrationCommand;
import com.bytechef.cli.command.embedded.EmbeddedUserCommand;
import com.bytechef.cli.command.embedded.EmbeddedWorkflowCommand;
import com.bytechef.cli.config.CliRuntimeHints;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.http.CliVersion;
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
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.DefaultCommandParser;
import org.springframework.shell.core.command.Version;
import org.springframework.shell.core.command.annotation.EnableCommand;

/**
 * @author Ivica Cardic
 */
@SpringBootApplication
@EnableCommand({
    ComponentCommand.class, ComponentDeployCommand.class, ConfigureCommand.class, AutomationProjectCommand.class,
    AutomationDataTableCommand.class, AutomationDataTableRowCommand.class,
    AutomationAppCommand.class, AutomationAppBindingCommand.class, AutomationAppDeploymentCommand.class,
    AutomationAppInstanceCommand.class,
    AutomationApiCollectionCommand.class,
    AutomationConnectionCommand.class, AutomationExecutionCommand.class, AutomationWorkflowCommand.class,
    EmbeddedIntegrationCommand.class,
    EmbeddedWorkflowCommand.class, EmbeddedExecutionCommand.class, EmbeddedUserCommand.class,
    EmbeddedCodeWorkflowCommand.class
})
@ImportRuntimeHints(CliRuntimeHints.class)
public class CliApplication {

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

            String message = throwable.getMessage();

            System.err.println(message == null ? "Command failed: " + throwable.getClass()
                .getSimpleName() : message);

            return 1;
        }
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

            DefaultCommandParser commandParser = new DefaultCommandParser(commandRegistry);
            NonInteractiveShellRunner runner = new NonInteractiveShellRunner(commandParser, commandRegistry);

            String[] quotedArguments = quoteArguments(commandArguments(applicationArguments.getSourceArgs()));

            if (quotedArguments.length > 0 && !quotedArguments[0].startsWith("@")) {
                try {
                    commandParser.parse(String.join(" ", quotedArguments));
                } catch (Exception exception) {
                    throw new CliException(1, "Invalid command line: " + exception.getMessage());
                }
            }

            runner.run(quotedArguments);
        };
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
        String[] quotedArguments = new String[arguments.length];

        for (int index = 0; index < arguments.length; index++) {
            quotedArguments[index] = quoteArgument(arguments[index]);
        }

        return quotedArguments;
    }

    private static String quoteArgument(String argument) {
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
        String escapedValue = value.replace("\\", "\\\\");

        escapedValue = escapedValue.replace("\"", "\\\"");

        return "\"" + escapedValue + "\"";
    }
}
