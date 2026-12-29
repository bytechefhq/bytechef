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

package com.bytechef.platform.workflow.test.util;

import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.constant.MetadataConstants;
import java.util.Map;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public class TestRunInteractionUtils {

    private TestRunInteractionUtils() {
    }

    public static Optional<Map<?, ?>> fetchInteraction(Suspend suspend) {
        Map<String, ?> continueParameters = suspend.continueParameters();

        if (continueParameters == null ||
            !(continueParameters.get(MetadataConstants.TEST_RUN_INTERACTION) instanceof Map<?, ?> interaction) ||
            !(interaction.get(MetadataConstants.TYPE) instanceof String type) || type.isBlank()) {

            return Optional.empty();
        }

        return Optional.of(interaction);
    }

    public static boolean isResumable(Suspend suspend) {
        Map<String, ?> continueParameters = suspend.continueParameters();

        if (continueParameters != null &&
            Boolean.TRUE.equals(continueParameters.get(MetadataConstants.SUBFLOW_RESUME))) {

            return true;
        }

        Optional<Map<?, ?>> interactionOptional = fetchInteraction(suspend);

        return interactionOptional.isPresent();
    }
}
