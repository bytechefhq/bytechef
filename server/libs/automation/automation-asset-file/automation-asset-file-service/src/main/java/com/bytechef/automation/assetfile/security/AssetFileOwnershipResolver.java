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

package com.bytechef.automation.assetfile.security;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Resolves an asset file id to the workspace it belongs to, for {@code hasPermission(#id, 'AssetFile', ...)}.
 *
 * @author Ivica Cardic
 */
@Component
public class AssetFileOwnershipResolver implements ResourceOwnershipResolver {

    private final AssetFileService assetFileService;

    @SuppressFBWarnings("EI")
    public AssetFileOwnershipResolver(AssetFileService assetFileService) {
        this.assetFileService = assetFileService;
    }

    @Override
    public String resourceType() {
        return "AssetFile";
    }

    @Override
    public ResourceOwner resolveOwner(long id) {
        Optional<AssetFile> assetFileOptional = assetFileService.fetchById(id);

        return assetFileOptional.map(AssetFile::getWorkspaceId)
            .map(ResourceOwner::ofWorkspace)
            .orElseGet(ResourceOwner::unknown);
    }
}
