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

package com.bytechef.component.commands.action;

import static com.bytechef.component.commands.constant.CommandsConstants.COMMANDS;
import static com.bytechef.component.commands.constant.CommandsConstants.WARN_ON_STD_ERR;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.commands.action.definition.CommandsActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.platform.component.runner.TaskRunnerCapability;
import com.bytechef.platform.component.runner.TaskRunnerPropertyFactory;
import com.bytechef.platform.component.runner.TaskRunnerRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public class CommandsLanguageAction {

    public static List<CommandsActionDefinition> of(TaskRunnerRegistry taskRunnerRegistry) {
        return Arrays.stream(CommandsLanguage.values())
            .map(commandsLanguage -> of(commandsLanguage, taskRunnerRegistry))
            .toList();
    }

    public static CommandsActionDefinition of(
        CommandsLanguage commandsLanguage, TaskRunnerRegistry taskRunnerRegistry) {

        String name = commandsLanguage.getName();
        String title = commandsLanguage.getTitle();

        List<ModifiableValueProperty<?, ?>> properties = new ArrayList<>();

        properties.add(
            array(COMMANDS)
                .label("Commands")
                .description(description(commandsLanguage))
                .items(string())
                .required(true)
                .expressionEnabled(false));

        properties.add(
            TaskRunnerPropertyFactory.taskRunnerProperty(
                taskRunnerRegistry, Set.of(TaskRunnerCapability.COMMANDS)));
        properties.addAll(TaskRunnerPropertyFactory.externalProperties(taskRunnerRegistry));
        properties.add(
            bool(WARN_ON_STD_ERR)
                .label("Warn On Standard Error")
                .description(
                    "Logs a warning when the code writes anything to standard error, which also comes " +
                        "back in the result's stderr. On by default; turn it off for tools that print " +
                        "progress there.")
                .defaultValue(true)
                .required(false));

        return new CommandsActionDefinition(
            action(name)
                .title(title)
                .description("Runs %s commands in the selected task runner.".formatted(title))
                .properties(properties)
                .output(),
            name, taskRunnerRegistry);
    }

    private static String description(CommandsLanguage commandsLanguage) {
        String hint = commandsLanguage.getHint();

        return ("The lines of %s, run in order as one file by %s. %sThe task fails when it exits with a non-zero " +
            "code. Write a JSON object to output.json in the folder named by the BYTECHEF_OUTPUT_DIR environment " +
            "variable to return it as the task's vars.").formatted(
                commandsLanguage.getSource(), commandsLanguage.getCommand(), hint == null ? "" : hint + " ");
    }

    private CommandsLanguageAction() {
    }
}
