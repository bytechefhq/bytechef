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

package com.bytechef.component.assetfile.action;

import static com.bytechef.component.assetfile.constant.AssetFileConstants.ASSET_FILE_ID;
import static com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.component.assetfile.AssetFileContextResolver;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;

/**
 * @author Ivica Cardic
 */
public class AssetFileDownloadAction {

    private final AssetFileSystemFacade assetFileSystemFacade;
    private final AssetFileContextResolver contextResolver;

    @SuppressFBWarnings("EI")
    public static ModifiableActionDefinition of(
        AssetFileSystemFacade assetFileSystemFacade, AssetFileContextResolver contextResolver) {

        return new AssetFileDownloadAction(assetFileSystemFacade, contextResolver).build();
    }

    private AssetFileDownloadAction(
        AssetFileSystemFacade assetFileSystemFacade, AssetFileContextResolver contextResolver) {

        this.assetFileSystemFacade = assetFileSystemFacade;
        this.contextResolver = contextResolver;
    }

    private ModifiableActionDefinition build() {
        return action("downloadAssetFile")
            .title("Download Asset File")
            .description("Download the binary content of an asset file as a workflow file entry.")
            .properties(
                integer(ASSET_FILE_ID)
                    .label("Asset File ID")
                    .description("Identifier of the asset file whose content to download.")
                    .required(true))
            .output(outputSchema(fileEntry().description("File entry containing the downloaded asset file content.")))
            .perform(this::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private FileEntry perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) throws Exception {

        long workspaceId = contextResolver.resolveWorkspaceId(actionContext);
        int environment = contextResolver.resolveEnvironment(actionContext);
        long assetFileId = inputParameters.getRequiredLong(ASSET_FILE_ID);

        AssetFile assetFile = assetFileSystemFacade.findByIdInWorkspace(assetFileId, workspaceId, environment);

        try (InputStream inputStream =
            assetFileSystemFacade.downloadContentInWorkspace(assetFileId, workspaceId, environment)) {
            return actionContext.file(file -> file.storeContent(assetFile.getName(), inputStream));
        }
    }
}
