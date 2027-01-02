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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings(
    value = "REDOS",
    justification = "SKILL_NAME_PATTERN uses fixed separators between character classes — runs in linear time")
public final class AiSkillMetadataValidator {

    private static final int MAX_DESCRIPTION_LENGTH = 1024;
    private static final int MAX_NAME_LENGTH = 64;
    private static final Pattern SKILL_NAME_PATTERN = Pattern.compile("^[a-zA-Z0-9]+([- ][a-zA-Z0-9]+)*$");

    private AiSkillMetadataValidator() {
    }

    public static void validateDescription(@Nullable String description) {
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException(
                "Skill description must be at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
    }

    public static void validateName(@Nullable String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Skill name must not be blank");
        }

        if (name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(
                "Skill name must be at most " + MAX_NAME_LENGTH + " characters: '" + name + "'");
        }

        Matcher matcher = SKILL_NAME_PATTERN.matcher(name);

        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                "Skill name must contain only letters, digits, single hyphens, or single spaces — " +
                    "no leading, trailing, or consecutive separators (got '" + name + "')");
        }
    }
}
