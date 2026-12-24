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

package com.bytechef.platform.workflow.tool.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class ScriptCodeEditorSpringAIAgent extends CopilotSpringAIAgent {

    static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - The assistant must not produce visual representations of any kind, including diagrams, charts, UI sketches, images, or pseudo-visuals.
            - If state.workflowExecutionError is not empty, there is an error and you must instruct the user on how to fix it. The user can't modify the code, only the input parameters. If it's impossible to fix the error, instruct the user to raise an issue on our GitHub https://github.com/bytechefhq/bytechef/issues.
            """;

    static final String PLAIN_SCRIPT_RULES =
        """
            The language you have to assist with is {language}.

            ## Plain Script Runtime

            This script runs in a process or a container outside the server, NOT in GraalVM. The rules below replace everything said above about GraalVM, the `perform` function, `input`, `context` and unavailable APIs.

            - The code is a complete script or program. There is no `perform` function and no `context`, so ByteChef components cannot be called.
            - The language's standard library, the file system and the network are available. Do not assume that any other library is installed.
            - Each input parameter is in the environment variable `INPUT_<name>`: a string as it is, any other value as JSON. All of them are also in the JSON file that `BYTECHEF_INPUT_FILE` names.
            - Connection parameters, keyed by connection name, are in the JSON file that `BYTECHEF_CONNECTIONS_FILE` names.
            - To return a result, write JSON to the file `output.json` in the directory that `BYTECHEF_OUTPUT_DIR` names.
            - A non-zero exit code fails the task.
            """;

    protected ScriptCodeEditorSpringAIAgent(Builder<ScriptCodeEditorSpringAIAgent> builder) throws AGUIException {
        super(builder);
    }

    public static Builder<ScriptCodeEditorSpringAIAgent> builder() {
        return new Builder<>(ScriptCodeEditorSpringAIAgent::new);
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        return CopilotToolContextUtils.toToolContext(input.state());
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        Map<?, ?> parameters = (Map<?, ?>) state.get("parameters");

        String promptLanguage = switch ((String) parameters.get("language")) {
            case "javascript" -> "The language you have to assist with is Javascript.";
            case "python" -> "The language you have to assist with is Python.";
            case "csharp" -> getPlainScriptPrompt("C#");
            case "fsharp" -> getPlainScriptPrompt("F#");
            case "go" -> getPlainScriptPrompt("Go");
            case "java" -> getPlainScriptPrompt("Java, JShell or Groovy; tell which from the code");
            case "julia" -> getPlainScriptPrompt("Julia");
            case "kotlin" -> getPlainScriptPrompt("Kotlin");
            case "lua" -> getPlainScriptPrompt("Lua");
            case "perl" -> getPlainScriptPrompt("Perl");
            case "php" -> getPlainScriptPrompt("PHP");
            case "powershell" -> getPlainScriptPrompt("PowerShell");
            case "r" -> getPlainScriptPrompt("R");
            case "ruby" -> getPlainScriptPrompt("Ruby");
            case "shell" -> getPlainScriptPrompt("Bash");
            case "typescript" -> getPlainScriptPrompt("TypeScript run by Deno, Bun or zx; tell which from the code");
            default -> throw new IllegalStateException("Unexpected value: " + parameters.get("language"));
        };

        return buildSystemMessage(state, contexts, promptLanguage, ADDITIONAL_RULES);
    }

    private static String getPlainScriptPrompt(String language) {
        return PLAIN_SCRIPT_RULES.replace("{language}", language);
    }
}
