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

package com.bytechef.ai.copilot.facade;

import java.util.function.Supplier;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.core.Authentication;

/**
 * @author Ivica Cardic
 */
class WorkflowScopeExpressionHandler extends DefaultMethodSecurityExpressionHandler {

    private final WorkflowScopeExpressions workflowScopeExpressions;

    WorkflowScopeExpressionHandler(WorkflowScopeExpressions workflowScopeExpressions) {
        this.workflowScopeExpressions = workflowScopeExpressions;
    }

    @Override
    public EvaluationContext createEvaluationContext(
        Supplier<? extends Authentication> authentication, MethodInvocation methodInvocation) {

        StandardEvaluationContext evaluationContext =
            (StandardEvaluationContext) super.createEvaluationContext(authentication, methodInvocation);

        evaluationContext.setRootObject(workflowScopeExpressions);

        return evaluationContext;
    }

    public interface WorkflowScopeExpressions {

        boolean hasWorkflowScopeIfProjectWorkflowInEnvironmentId(String workflowId, String scope, Long environmentId);
    }
}
