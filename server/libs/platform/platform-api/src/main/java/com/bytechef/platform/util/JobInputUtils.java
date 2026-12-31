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

package com.bytechef.platform.util;

import com.bytechef.platform.constant.JobInputConstants;
import java.util.Collection;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class JobInputUtils {

    private JobInputUtils() {
    }

    public static boolean containsCaller(@Nullable Object value) {
        return switch (value) {
            case Map<?, ?> map -> containsCaller(map.keySet()) || containsCaller(map.values());
            case Collection<?> items -> items.stream()
                .anyMatch(JobInputUtils::containsCaller);
            case String text -> text.contains(JobInputConstants.CALLER_INPUT);
            case null, default -> false;
        };
    }
}
