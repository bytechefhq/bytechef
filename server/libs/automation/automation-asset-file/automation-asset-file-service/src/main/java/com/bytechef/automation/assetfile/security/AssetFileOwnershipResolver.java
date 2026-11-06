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
import com.bytechef.automation.assetfile.repository.AssetFileRepository;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
public class AssetFileOwnershipResolver implements ResourceOwnershipResolver {

    private final AssetFileRepository assetFileRepository;

    @SuppressFBWarnings("EI")
    public AssetFileOwnershipResolver(AssetFileRepository assetFileRepository) {
        this.assetFileRepository = assetFileRepository;
    }

    @Override
    public String resourceType() {
        return "AssetFile";
    }

    @Override
    public ResourceOwner resolveOwner(long id) {
        return assetFileRepository.findById(id)
            .map(AssetFile::getWorkspaceId)
            .map(ResourceOwner::ofWorkspace)
            .orElseGet(ResourceOwner::unknown);
    }
}
