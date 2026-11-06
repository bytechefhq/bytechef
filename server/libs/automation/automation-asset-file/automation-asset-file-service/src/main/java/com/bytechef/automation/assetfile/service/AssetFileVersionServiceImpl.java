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

import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.repository.AssetFileVersionRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
public class AssetFileVersionServiceImpl implements AssetFileVersionService {

    private final AssetFileVersionRepository assetFileVersionRepository;

    public AssetFileVersionServiceImpl(AssetFileVersionRepository assetFileVersionRepository) {
        this.assetFileVersionRepository = assetFileVersionRepository;
    }

    @Override
    public AssetFileVersion create(AssetFileVersion assetFileVersion) {
        Optional<AssetFileVersion> latestAssetFileVersion =
            assetFileVersionRepository.findFirstByAssetFileIdOrderByVersionNumberDesc(
                assetFileVersion.getAssetFileId());

        int nextVersionNumber = latestAssetFileVersion.map(latest -> latest.getVersionNumber() + 1)
            .orElse(1);

        assetFileVersion.setVersionNumber(nextVersionNumber);

        return assetFileVersionRepository.save(assetFileVersion);
    }

    @Override
    public void delete(Long id) {
        assetFileVersionRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssetFileVersion> fetchAssetFileVersion(Long id) {
        return assetFileVersionRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssetFileVersion> findAllByAssetFileId(Long assetFileId) {
        return assetFileVersionRepository.findAllByAssetFileIdOrderByVersionNumberDesc(assetFileId);
    }
}
