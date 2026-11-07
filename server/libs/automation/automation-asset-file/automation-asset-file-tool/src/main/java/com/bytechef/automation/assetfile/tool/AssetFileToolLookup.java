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

package com.bytechef.automation.assetfile.tool;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.platform.configuration.domain.Environment;

/**
 * @author Ivica Cardic
 */
final class AssetFileToolLookup {

    private AssetFileToolLookup() {
    }

    static AssetFile findInEnvironment(AssetFileFacade facade, long id, long workspaceId, int environmentId) {
        AssetFile assetFile = facade.findByIdInWorkspace(id, workspaceId);

        Environment environment = assetFile.getEnvironment();

        if (environment.ordinal() != environmentId) {
            throw new AssetFileNotFoundException("Asset file %d not found in workspace %d".formatted(id, workspaceId));
        }

        return assetFile;
    }
}
