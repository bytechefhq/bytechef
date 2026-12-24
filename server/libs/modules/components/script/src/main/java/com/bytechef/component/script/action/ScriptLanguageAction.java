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

package com.bytechef.component.script.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.date;
import static com.bytechef.component.definition.ComponentDsl.dateTime;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.nullable;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.time;
import static com.bytechef.component.script.constant.ScriptConstants.INPUT;
import static com.bytechef.platform.component.definition.ScriptComponentDefinition.SCRIPT;

import com.bytechef.component.definition.Property;
import com.bytechef.component.script.action.definition.ScriptActionDefinition;
import com.bytechef.platform.component.runner.TaskRunnerCapability;
import com.bytechef.platform.component.runner.TaskRunnerPropertyFactory;
import com.bytechef.platform.component.runner.TaskRunnerRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public class ScriptLanguageAction {

    private static final String DOCUMENTATION_URL = "https://docs.bytechef.io/reference/components/script_v1#";

    private static final Set<TaskRunnerCapability> REQUIRED_CAPABILITIES = Set.of(
        TaskRunnerCapability.INLINE_SCRIPT, TaskRunnerCapability.COMMANDS);

    public static List<ScriptActionDefinition> of(TaskRunnerRegistry taskRunnerRegistry) {
        return Arrays.stream(ScriptLanguage.values())
            .map(scriptLanguage -> of(scriptLanguage, taskRunnerRegistry))
            .toList();
    }

    public static ScriptActionDefinition of(ScriptLanguage scriptLanguage, TaskRunnerRegistry taskRunnerRegistry) {
        String name = scriptLanguage.getName();
        String title = scriptLanguage.getTitle();

        List<Property> properties = new ArrayList<>();

        properties.add(
            object(INPUT)
                .label("Input")
                .description(
                    "Initialize parameter values used in the script. Each one is in the environment variable " +
                        "INPUT_<name>, a non-string value as JSON; all of them are also in the JSON file named by " +
                        "BYTECHEF_INPUT_FILE.")
                .additionalProperties(
                    array(), bool(), date(), dateTime(), integer(), nullable(), number(), object(), string(),
                    time())
                .expressionEnabled(false));
        properties.add(
            string(SCRIPT)
                .label("%s Script".formatted(title))
                .description(
                    ("Add your %s script here. Write a JSON result to output.json in the folder named by " +
                        "BYTECHEF_OUTPUT_DIR to return it as vars.").formatted(title))
                .controlType(Property.ControlType.CODE_EDITOR)
                .languageId(scriptLanguage.getEditorLanguageId())
                .defaultValue(scriptLanguage.getDefaultScript())
                .required(true)
                .expressionEnabled(false));
        properties.add(TaskRunnerPropertyFactory.taskRunnerProperty(taskRunnerRegistry, REQUIRED_CAPABILITIES));
        properties.addAll(TaskRunnerPropertyFactory.externalProperties(taskRunnerRegistry));

        return new ScriptActionDefinition(
            action(name)
                .title(title)
                .description(
                    "Executes a %s script in the selected task runner.".formatted(scriptLanguage.getDescription()))
                .properties(properties)
                .output()
                .help("", DOCUMENTATION_URL + getDocumentationAnchor(title)),
            name, REQUIRED_CAPABILITIES, taskRunnerRegistry);
    }

    /**
     * The docs site derives a heading's anchor from its text and drops the # of C# and F#.
     */
    private static String getDocumentationAnchor(String title) {
        return title.toLowerCase(Locale.ROOT)
            .replace("#", "");
    }

    private ScriptLanguageAction() {
    }
}
