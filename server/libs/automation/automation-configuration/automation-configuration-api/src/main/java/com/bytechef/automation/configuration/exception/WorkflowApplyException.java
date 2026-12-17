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

package com.bytechef.automation.configuration.exception;

import com.bytechef.exception.AbstractException;
import java.util.List;

/**
 * @author Ivica Cardic
 */
public class WorkflowApplyException extends AbstractException {

    private final List<String> problems;
    private final Reason reason;

    public WorkflowApplyException(Reason reason, String message) {
        this(reason, message, List.of());
    }

    public WorkflowApplyException(Reason reason, String message, List<String> problems) {
        super(message, ProjectWorkflowErrorType.APPLY_WORKFLOW);

        this.problems = List.copyOf(problems);
        this.reason = reason;
    }

    public List<String> problems() {
        return problems;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {

        DISALLOWED_COMPONENTS,
        NOT_DRAFT,
        VERSION_CONFLICT,
        VALIDATION,
        KIND
    }
}
