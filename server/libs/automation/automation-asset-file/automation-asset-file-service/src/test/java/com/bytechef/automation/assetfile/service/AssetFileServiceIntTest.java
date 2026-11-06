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

package com.bytechef.automation.assetfile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @author Ivica Cardic
 */
class AssetFileServiceIntTest extends AbstractAssetFileIntTest {

    @Autowired
    private AssetFileService assetFileService;

    @Test
    void testCreatePersistsWorkspaceIdOnEntity() {
        AssetFile input = new AssetFile();

        input.setName("spec.md");
        input.setMimeType("text/markdown");
        input.setSizeBytes(4);
        input.setFile(new FileEntry("spec.md", "base64:c3BlYw=="));
        input.setSource(AssetFileSource.USER_UPLOAD);
        input.setEnvironment(Environment.DEVELOPMENT);

        AssetFile result = assetFileService.create(input, workspaceId);

        assertThat(result.getId()).isNotNull();
        assertThat(input.getWorkspaceId()).isEqualTo(workspaceId);

        AssetFile stored = fetchAssetFile(result.getId());

        assertThat(stored.getWorkspaceId()).isEqualTo(workspaceId);
    }

    @Test
    void testFindByIdThrowsWhenMissing() {
        assertThatThrownBy(() -> assetFileService.findById(Long.MAX_VALUE))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
