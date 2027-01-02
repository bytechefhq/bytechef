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

package com.bytechef.automation.configuration.listener;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record ProjectPublishOptions(Set<String> acknowledgedContentKeys) {

    public static final ProjectPublishOptions DEFAULT = new ProjectPublishOptions(Set.of());

    public ProjectPublishOptions {
        acknowledgedContentKeys = Set.copyOf(acknowledgedContentKeys);
    }

    public static ProjectPublishOptions of(@Nullable Collection<String> acknowledgedContentKeys) {
        if (acknowledgedContentKeys == null) {
            return DEFAULT;
        }

        return new ProjectPublishOptions(
            acknowledgedContentKeys.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
    }
}
