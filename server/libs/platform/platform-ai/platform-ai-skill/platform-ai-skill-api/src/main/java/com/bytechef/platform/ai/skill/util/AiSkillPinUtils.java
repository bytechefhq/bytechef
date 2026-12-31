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

package com.bytechef.platform.ai.skill.util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AiSkillPinUtils {

    public static final String SKILL_ID = "skillId";
    public static final String SKILL_VERSIONS = "skillVersions";
    public static final String VERSION = "version";

    private AiSkillPinUtils() {
    }

    public static Map<Long, Integer> getPinnedVersions(Map<?, ?> parameters) {
        Map<Long, Integer> pinnedVersions = new HashMap<>();

        if (parameters.get(SKILL_VERSIONS) instanceof List<?> skillVersions) {
            for (Object skillVersion : skillVersions) {
                if (skillVersion instanceof Map<?, ?> skillVersionMap) {
                    Long aiSkillId = toLong(skillVersionMap.get(SKILL_ID));
                    Long version = toLong(skillVersionMap.get(VERSION));

                    if (aiSkillId != null && version != null) {
                        pinnedVersions.put(aiSkillId, Math.toIntExact(version));
                    }
                }
            }
        }

        return pinnedVersions;
    }

    static @Nullable Long toLong(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }

        if (value instanceof String string) {
            try {
                return Long.valueOf(string.strip());
            } catch (NumberFormatException numberFormatException) {
                return null;
            }
        }

        return null;
    }
}
