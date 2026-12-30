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

import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.ai.a2a.facade.A2aProjectWorkflowFacade;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public class A2aServerToolCallbacksFactory {

    private final A2aProjectFacade a2aProjectFacade;
    private final A2aProjectWorkflowFacade a2aProjectWorkflowFacade;
    private final A2aServerFacade a2aServerFacade;
    private final A2aServerToolSupport a2aServerToolSupport;
    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public A2aServerToolCallbacksFactory(
        A2aProjectFacade a2aProjectFacade, A2aProjectWorkflowFacade a2aProjectWorkflowFacade,
        A2aServerFacade a2aServerFacade, A2aServerToolSupport a2aServerToolSupport,
        ProjectDeploymentFacade projectDeploymentFacade) {

        this.a2aProjectFacade = a2aProjectFacade;
        this.a2aProjectWorkflowFacade = a2aProjectWorkflowFacade;
        this.a2aServerFacade = a2aServerFacade;
        this.a2aServerToolSupport = a2aServerToolSupport;
        this.projectDeploymentFacade = projectDeploymentFacade;
    }

    public List<ToolCallback> readToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.add(new ListA2aServersToolCallback(a2aServerToolSupport));
        toolCallbacks.add(new GetA2aServerToolCallback(a2aServerToolSupport));
        toolCallbacks.add(new ListA2aEligibleProjectsToolCallback(a2aServerToolSupport));
        toolCallbacks.add(new ListA2aEligibleWorkflowsToolCallback(a2aProjectFacade, a2aServerToolSupport));

        return toolCallbacks;
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        toolCallbacks.add(
            new UpdateA2aServerToolCallback(a2aServerFacade, a2aServerToolSupport, projectDeploymentFacade));
        toolCallbacks.add(
            new CreateA2aProjectToolCallback(a2aProjectFacade, a2aServerToolSupport, projectDeploymentFacade));
        toolCallbacks.add(
            new UpdateA2aProjectToolCallback(a2aProjectFacade, a2aServerToolSupport, projectDeploymentFacade));
        toolCallbacks.add(new DeleteA2aProjectToolCallback(a2aProjectFacade, a2aServerToolSupport));
        toolCallbacks.add(
            new UpdateA2aSkillToolCallback(a2aProjectWorkflowFacade, a2aServerToolSupport, projectDeploymentFacade));

        return toolCallbacks;
    }
}
