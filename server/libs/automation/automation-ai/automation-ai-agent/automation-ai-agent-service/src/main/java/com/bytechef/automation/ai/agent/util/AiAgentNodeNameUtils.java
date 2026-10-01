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

package com.bytechef.automation.ai.agent.util;

import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.commons.util.MapUtils;
import java.util.Collection;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AiAgentNodeNameUtils {

    private static final String SEPARATOR = "_";

    private AiAgentNodeNameUtils() {
    }

    public static @Nullable String getPrefix(AiAgentElement element) {
        Map<String, ?> parameters = element.getParameters();

        return switch (element.getKind()) {
            case AiAgentElement.KIND_MODEL -> MapUtils.getString(parameters, AiAgentElement.PARAM_PROVIDER);
            case AiAgentElement.KIND_TOOL -> MapUtils.getString(parameters, AiAgentElement.PARAM_COMPONENT_NAME);
            default -> null;
        };
    }

    public static String resolve(@Nullable String nodeName, String prefix, Collection<String> takenNodeNames) {
        if (nodeName != null && getNumber(nodeName, prefix) > 0 && !takenNodeNames.contains(nodeName)) {
            return nodeName;
        }

        int lastNumber = takenNodeNames.stream()
            .mapToInt(takenNodeName -> getNumber(takenNodeName, prefix))
            .max()
            .orElse(0);

        return prefix + SEPARATOR + (lastNumber + 1);
    }

    private static int getNumber(String nodeName, String prefix) {
        String number = StringUtils.removeStart(nodeName, prefix + SEPARATOR);

        if (number.equals(nodeName) || !StringUtils.isNumeric(number) || number.startsWith("0")) {
            return 0;
        }

        return NumberUtils.toInt(number, 0);
    }
}
