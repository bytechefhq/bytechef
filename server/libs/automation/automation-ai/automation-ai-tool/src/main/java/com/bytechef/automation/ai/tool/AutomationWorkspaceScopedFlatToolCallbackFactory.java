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

package com.bytechef.automation.ai.tool;

import com.bytechef.ai.tool.WorkspaceScopedFlatToolCallbackFactory;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class AutomationWorkspaceScopedFlatToolCallbackFactory implements WorkspaceScopedFlatToolCallbackFactory {

    private final ObjectProvider<WorkspaceFacade> workspaceFacadeProvider;

    @SuppressFBWarnings("EI")
    public AutomationWorkspaceScopedFlatToolCallbackFactory(ObjectProvider<WorkspaceFacade> workspaceFacadeProvider) {
        this.workspaceFacadeProvider = workspaceFacadeProvider;
    }

    @Override
    public ToolCallback create(ToolCallback delegate) {
        return new WorkspaceScopedFlatToolCallback(delegate, workspaceFacadeProvider.getObject());
    }
}
