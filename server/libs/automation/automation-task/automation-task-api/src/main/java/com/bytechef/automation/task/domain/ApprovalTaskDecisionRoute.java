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

package com.bytechef.automation.task.domain;

/**
 * How the approval a task tracks is decided: through the hosted form, not at all yet because the run has not paused for
 * it, or, when a component rule raised it, as the signed-in user. The current user cannot approve a
 * {@link #RULE_SELF_STARTED} one because they started the run.
 *
 * @author Ivica Cardic
 */
public enum ApprovalTaskDecisionRoute {

    FORM, NOT_PAUSED, RULE, RULE_SELF_STARTED
}
