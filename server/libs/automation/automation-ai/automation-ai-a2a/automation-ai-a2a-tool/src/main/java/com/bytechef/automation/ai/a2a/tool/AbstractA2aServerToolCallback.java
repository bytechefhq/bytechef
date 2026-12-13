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

package com.bytechef.automation.ai.a2a.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public abstract class AbstractA2aServerToolCallback implements ToolCallback {

    static final String ACCESS_DENIED_MESSAGE =
        "You do not have permission to perform this operation on the A2A server.";

    static final String WORKSPACE_UNAVAILABLE_MESSAGE =
        "Workspace context unavailable; open this chat from an A2A server of a workspace.";

    protected final A2aServerToolSupport a2aServerToolSupport;

    private final ToolDefinition toolDefinition;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    protected AbstractA2aServerToolCallback(
        String name, String description, String inputSchema, A2aServerToolSupport a2aServerToolSupport) {

        this.a2aServerToolSupport = a2aServerToolSupport;
        this.toolDefinition = ToolDefinition.builder()
            .name(name)
            .description(description)
            .inputSchema(inputSchema)
            .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            Long workspaceId = a2aServerToolSupport.resolveWorkspaceId(toolContext);

            if (workspaceId == null) {
                return ToolErrors.toolError(WORKSPACE_UNAVAILABLE_MESSAGE);
            }

            String input = toolInput == null || toolInput.isBlank() ? "{}" : toolInput;

            return JsonUtils.write(execute(input, workspaceId));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (AccessDeniedException exception) {
            return ToolErrors.toolError(ACCESS_DENIED_MESSAGE);
        } catch (IllegalArgumentException | ConfigurationException exception) {
            String message = exception.getMessage();

            if (message == null) {
                return ToolErrors.runtimeFailure(getClass(), toolDefinition.name(), exception);
            }

            return ToolErrors.toolError(message);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(getClass(), toolDefinition.name(), exception);
        }
    }

    protected abstract Object execute(String toolInput, long workspaceId);

    protected static long requireId(@Nullable Long id, String name) {
        if (id == null) {
            throw new IllegalArgumentException(name + " is required");
        }

        return id;
    }
}
