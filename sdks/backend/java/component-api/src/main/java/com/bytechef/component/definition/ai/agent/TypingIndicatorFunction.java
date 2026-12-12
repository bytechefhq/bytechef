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

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.Parameters;
import java.time.Duration;

/**
 * @author Ivica Cardic
 */
@FunctionalInterface
public interface TypingIndicatorFunction {

    ClusterElementType TYPING_INDICATORS = new ClusterElementType(
        "TYPING_INDICATORS", "typingIndicators", "Typing Indicators", true, false);

    /**
     * @return the time after which the indicator has to be shown again to stay visible, or {@code null} when the
     *         conversation cannot show one
     */
    Duration apply(Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context)
        throws Exception;
}
