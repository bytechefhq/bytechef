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

package com.bytechef.platform.data.table.execution.domain;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record DataTableRowGroups(List<Group> groups, boolean truncated) {

    public DataTableRowGroups {
        groups = List.copyOf(groups);
    }

    @SuppressFBWarnings("EI")
    public record Group(Map<String, @Nullable Object> keys, Map<String, @Nullable Object> values) {
    }

    public record LinkKey(long id, String label) {

        public LinkKey {
            Objects.requireNonNull(label, "label must not be null");
        }
    }
}
