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

package com.bytechef.automation.assetfile.web.rest.dto;

import com.bytechef.automation.assetfile.domain.AssetFile;
import java.time.Instant;

/**
 * @author Ivica Cardic
 */
public record AssetFileDTO(
    Long id,
    String name,
    String description,
    String mimeType,
    long sizeBytes,
    String source,
    String createdBy,
    Instant createdDate,
    String lastModifiedBy,
    Instant lastModifiedDate) {

    public static AssetFileDTO from(AssetFile assetFile) {
        return new AssetFileDTO(
            assetFile.getId(),
            assetFile.getName(),
            assetFile.getDescription(),
            assetFile.getMimeType(),
            assetFile.getSizeBytes(),
            assetFile.getSource()
                .name(),
            assetFile.getCreatedBy(),
            assetFile.getCreatedDate(),
            assetFile.getLastModifiedBy(),
            assetFile.getLastModifiedDate());
    }
}
