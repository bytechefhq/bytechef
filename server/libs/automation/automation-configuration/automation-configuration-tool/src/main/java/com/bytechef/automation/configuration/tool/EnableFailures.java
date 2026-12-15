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

package com.bytechef.automation.configuration.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ExecutionException;

/**
 * @author Ivica Cardic
 */
final class EnableFailures {

    private EnableFailures() {
    }

    /**
     * Says why a deployment could not be enabled. A trigger that registers a webhook fails with the answer of the
     * provider, and one that is scheduled with the answer of the scheduler, which is what the user needs to see.
     */
    static String getReason(RuntimeException exception) {
        if (exception instanceof ProviderException && exception.getMessage() != null) {
            return exception.getMessage();
        }

        if (exception instanceof ExecutionException && exception.getCause() != null) {
            Throwable cause = exception.getCause();

            if (cause.getMessage() != null) {
                return cause.getMessage();
            }
        }

        return ToolErrors.toUserFacingDetail(exception);
    }
}
