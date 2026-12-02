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

package com.bytechef.automation.configuration.tool.util;

import com.bytechef.automation.ai.tool.WorkspaceScopedSubAgentToolCallback;
import com.bytechef.automation.configuration.exception.WorkflowApplyException;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
public final class WorkflowApplyToolUtils {

    private WorkflowApplyToolUtils() {
    }

    public static boolean isAppCallable(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return false;
        }

        Map<String, Object> context = toolContext.getContext();

        return context != null
            && Boolean.TRUE.equals(context.get(WorkspaceScopedSubAgentToolCallback.APP_CALLABLE_KEY));
    }

    public static ExecutionException toExecutionException(
        WorkflowApplyException workflowApplyException, ErrorType errorType) {

        String message = workflowApplyException.getMessage();

        StringBuilder sb = new StringBuilder(message == null ? "" : message);

        for (String problem : workflowApplyException.problems()) {
            Pattern problemPattern = Pattern.compile("(?<!\\w)" + Pattern.quote(problem) + "(?!\\w)");

            Matcher problemMatcher = problemPattern.matcher(sb);

            if (!problemMatcher.find()) {
                sb.append("\n- ")
                    .append(problem);
            }
        }

        return new ExecutionException(sb.toString(), workflowApplyException, errorType);
    }
}
