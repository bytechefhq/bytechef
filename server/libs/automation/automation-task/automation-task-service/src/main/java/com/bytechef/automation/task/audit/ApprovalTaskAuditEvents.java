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

package com.bytechef.automation.task.audit;

/**
 * @author Ivica Cardic
 */
public final class ApprovalTaskAuditEvents {

    public static final String APPROVAL_TASK_CREATED = "APPROVAL_TASK_CREATED";
    public static final String APPROVAL_TASK_DECIDED = "APPROVAL_TASK_DECIDED";
    public static final String APPROVAL_TASK_DELETED = "APPROVAL_TASK_DELETED";
    public static final String APPROVAL_TASK_UPDATED = "APPROVAL_TASK_UPDATED";

    private ApprovalTaskAuditEvents() {
    }
}
