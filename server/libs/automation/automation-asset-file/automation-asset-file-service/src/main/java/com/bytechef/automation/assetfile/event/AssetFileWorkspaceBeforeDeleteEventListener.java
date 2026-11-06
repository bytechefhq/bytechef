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

package com.bytechef.automation.assetfile.event;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.assetfile.service.AssetFileVersionService;
import com.bytechef.automation.assetfile.service.AssetFileWriteSupport;
import com.bytechef.automation.configuration.domain.Workspace;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.relational.core.mapping.event.AbstractRelationalEventListener;
import org.springframework.data.relational.core.mapping.event.BeforeDeleteEvent;
import org.springframework.data.relational.core.mapping.event.Identifier;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
class AssetFileWorkspaceBeforeDeleteEventListener extends AbstractRelationalEventListener<Workspace> {

    private final AssetFileService assetFileService;
    private final AssetFileVersionService assetFileVersionService;
    private final AssetFileWriteSupport assetFileWriteSupport;

    @SuppressFBWarnings("EI")
    AssetFileWorkspaceBeforeDeleteEventListener(
        AssetFileService assetFileService, AssetFileVersionService assetFileVersionService,
        AssetFileWriteSupport assetFileWriteSupport) {

        this.assetFileService = assetFileService;
        this.assetFileVersionService = assetFileVersionService;
        this.assetFileWriteSupport = assetFileWriteSupport;
    }

    @Override
    protected void onBeforeDelete(BeforeDeleteEvent<Workspace> event) {
        Identifier identifier = event.getId();

        long workspaceId = (Long) identifier.getValue();

        for (AssetFile assetFile : assetFileService.getAllByWorkspaceId(workspaceId)) {
            Long assetFileId = assetFile.getId();

            List<AssetFileVersion> assetFileVersions =
                assetFileVersionService.findAllByAssetFileId(assetFileId);

            for (AssetFileVersion assetFileVersion : assetFileVersions) {
                assetFileWriteSupport.scheduleBlobDeleteAfterCommit(assetFileId, assetFileVersion.getFile());
            }

            assetFileWriteSupport.scheduleBlobDeleteAfterCommit(assetFileId, assetFile.getFile());
        }
    }
}
