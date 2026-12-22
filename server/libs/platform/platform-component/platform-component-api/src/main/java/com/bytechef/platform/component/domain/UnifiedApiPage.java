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

package com.bytechef.platform.component.domain;

import com.bytechef.component.definition.unified.base.model.UnifiedOutputModel;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One page of unified API records.
 *
 * @param content          the records
 * @param cursorParameters the parameters that fetch the next page, or {@code null} when this page is the last one
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record UnifiedApiPage(List<UnifiedOutputModel> content, @Nullable Map<String, ?> cursorParameters) {
}
