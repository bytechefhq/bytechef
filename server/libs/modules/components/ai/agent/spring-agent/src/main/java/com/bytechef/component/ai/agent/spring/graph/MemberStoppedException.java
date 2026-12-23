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

package com.bytechef.component.ai.agent.spring.graph;

/**
 * Ends a walk through the graph because a guardrail found a violation. The run ends with the answer of the guardrail.
 *
 * @author Ivica Cardic
 */
class MemberStoppedException extends RuntimeException {

    private final transient GuardrailResult guardrailResult;

    MemberStoppedException(String memberName, GuardrailResult guardrailResult) {
        super("Guardrail '%s' stopped the run".formatted(memberName));

        this.guardrailResult = guardrailResult;
    }

    GuardrailResult getGuardrailResult() {
        return guardrailResult;
    }
}
