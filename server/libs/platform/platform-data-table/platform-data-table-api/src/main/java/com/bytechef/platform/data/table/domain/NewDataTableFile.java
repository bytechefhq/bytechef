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

package com.bytechef.platform.data.table.domain;

import java.util.Objects;

/**
 * @author Ivica Cardic
 */
public record NewDataTableFile(
    long dataTableId, long environmentId, String columnName, String name, String mimeType, boolean picture,
    long uploadedBy, long appInstanceId) {

    public NewDataTableFile {
        Objects.requireNonNull(columnName, "'columnName' must not be null");
        Objects.requireNonNull(name, "'name' must not be null");
        Objects.requireNonNull(mimeType, "'mimeType' must not be null");
    }
}
