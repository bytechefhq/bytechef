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

package com.bytechef.component.definition.ai.agent;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;

/**
 * @author Ivica Cardic
 */
public interface ActionToolFunction extends ToolFunction {

    /**
     * Returns the name of the action this tool runs.
     *
     * @return the action name
     */
    String actionName();

    /**
     * Runs the action with the given action context instead of one adapted from a cluster element context.
     *
     * @param inputParameters      the input parameters of the tool call
     * @param connectionParameters the parameters of the tool's connection
     * @param actionContext        the action context to run the action with
     * @return the result of the action
     * @throws Exception if the action fails
     */
    Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext)
        throws Exception;
}
