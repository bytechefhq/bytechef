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

package com.bytechef.component.script;

import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.platform.component.definition.ScriptComponentDefinition.SCRIPT;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.script.action.ScriptBashAction;
import com.bytechef.component.script.action.ScriptJavaScriptAction;
import com.bytechef.component.script.action.ScriptLanguageAction;
import com.bytechef.component.script.action.ScriptPythonAction;
import com.bytechef.component.script.action.definition.ScriptActionDefinition;
import com.bytechef.component.script.cluster.datastream.ScriptJavaScriptItemProcessor;
import com.bytechef.component.script.cluster.datastream.ScriptPythonItemProcessor;
import com.bytechef.component.script.cluster.tool.ScriptJavaScriptTool;
import com.bytechef.component.script.cluster.tool.ScriptPythonTool;
import com.bytechef.platform.component.definition.AbstractComponentDefinitionWrapper;
import com.bytechef.platform.component.definition.ScriptComponentDefinition;
import com.bytechef.platform.component.runner.PolyglotEngine;
import com.bytechef.platform.component.runner.TaskRunnerRegistry;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * @author Matija Petanjek
 * @author Ivica Cardic
 */
@Component(SCRIPT + "_v1_ComponentHandler")
public class ScriptComponentHandler implements ComponentHandler {

    private final ScriptComponentDefinition componentDefinition;

    public ScriptComponentHandler(PolyglotEngine polyglotEngine, TaskRunnerRegistry taskRunnerRegistry) {
        this.componentDefinition = new ScriptComponentDefinitionImpl(polyglotEngine, taskRunnerRegistry);
    }

    @Override
    public ComponentDefinition getDefinition() {
        return componentDefinition;
    }

    private static class ScriptComponentDefinitionImpl extends AbstractComponentDefinitionWrapper
        implements ScriptComponentDefinition {

        private ScriptComponentDefinitionImpl(PolyglotEngine polyglotEngine, TaskRunnerRegistry taskRunnerRegistry) {
            super(
                component(SCRIPT)
                    .title("Script")
                    .description(
                        "Executes user-defined code. User can write custom workflow logic in JavaScript, Python, Bash and 17 "
                            +
                            "other languages, such as Go, Java, PHP, PowerShell, R and Ruby.")
                    .icon("path:assets/script.svg")
                    .categories(ComponentCategory.HELPERS, ComponentCategory.DEVELOPER_TOOLS)
                    .actions(getActions(taskRunnerRegistry))
                    .clusterElements(
                        ScriptJavaScriptTool.of(polyglotEngine),
                        ScriptPythonTool.of(polyglotEngine),
//                        ScriptJavaItemProcessor.of(polyglotEngine),
                        ScriptJavaScriptItemProcessor.of(polyglotEngine),
                        ScriptPythonItemProcessor.of(polyglotEngine)));
        }

        private static List<ScriptActionDefinition> getActions(TaskRunnerRegistry taskRunnerRegistry) {
            List<ScriptActionDefinition> actionDefinitions = new ArrayList<>();

            actionDefinitions.add(ScriptJavaScriptAction.of(taskRunnerRegistry));
            actionDefinitions.add(ScriptPythonAction.of(taskRunnerRegistry));
            actionDefinitions.add(ScriptBashAction.of(taskRunnerRegistry));
            actionDefinitions.addAll(ScriptLanguageAction.of(taskRunnerRegistry));

            return actionDefinitions;
        }
    }
}
