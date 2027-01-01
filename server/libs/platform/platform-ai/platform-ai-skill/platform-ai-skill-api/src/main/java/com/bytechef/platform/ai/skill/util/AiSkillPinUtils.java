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

import java.math.BigDecimal;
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
        if (hasUnreadableVersions(parameters)) {
            throw new IllegalArgumentException(
                "Skill Versions has an entry without a skill or without a version number. Complete the entry or " +
                    "remove it.");
        }

        return getReadablePinnedVersions(parameters);
    }

    public static Map<Long, Integer> getReadablePinnedVersions(Map<?, ?> parameters) {
        Map<Long, Integer> pinnedVersions = new HashMap<>();

        if (parameters.get(SKILL_VERSIONS) instanceof List<?> skillVersions) {
            for (Object skillVersion : skillVersions) {
                if (isReadable(skillVersion) && skillVersion instanceof Map<?, ?> skillVersionMap) {
                    pinnedVersions.put(toLong(skillVersionMap.get(SKILL_ID)), toVersion(skillVersionMap.get(VERSION)));
                }
            }
        }

        return pinnedVersions;
    }

    public static boolean hasUnreadableVersions(Map<?, ?> parameters) {
        Object value = parameters.get(SKILL_VERSIONS);

        if (value == null) {
            return false;
        }

        if (!(value instanceof List<?> skillVersions)) {
            return true;
        }

        for (Object skillVersion : skillVersions) {
            if (!isReadable(skillVersion)) {
                return true;
            }
        }

        return false;
    }

    public static @Nullable Integer toVersion(@Nullable Object value) {
        Long version = toLong(value);

        if (version == null || version < 1 || version > Integer.MAX_VALUE) {
            return null;
        }

        return version.intValue();
    }

    private static boolean isReadable(@Nullable Object skillVersion) {
        return skillVersion instanceof Map<?, ?> skillVersionMap && toLong(skillVersionMap.get(SKILL_ID)) != null &&
            toVersion(skillVersionMap.get(VERSION)) != null;
    }

    static @Nullable Long toLong(@Nullable Object value) {
        if (value instanceof Number number) {
            try {
                BigDecimal bigDecimal = new BigDecimal(number.toString());

                return bigDecimal.longValueExact();
            } catch (ArithmeticException | NumberFormatException exception) {
                return null;
            }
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
