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

package com.bytechef.atlas.configuration.exception;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.exception.AbstractErrorType;

/**
 * @author Ivica Cardic
 */
public class WorkflowErrorType extends AbstractErrorType {

    public static final WorkflowErrorType WORKFLOW_NOT_FOUND = new WorkflowErrorType(100);
    public static final WorkflowErrorType WORKFLOW_NODE_NOT_FOUND = new WorkflowErrorType(101);
    public static final WorkflowErrorType CLUSTER_ELEMENT_NOT_FOUND = new WorkflowErrorType(102);
    public static final WorkflowErrorType WORKFLOW_NOT_DEPLOYED = new WorkflowErrorType(103);
    public static final WorkflowErrorType GIT_SERVER_TIMEOUT = new WorkflowErrorType(104);

    public WorkflowErrorType(int errorKey) {
        super(Workflow.class, errorKey);
    }
}
