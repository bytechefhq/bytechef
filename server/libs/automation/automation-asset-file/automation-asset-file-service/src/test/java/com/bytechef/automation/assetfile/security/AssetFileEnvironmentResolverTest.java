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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AssetFileEnvironmentResolverTest {

    private static final long ASSET_FILE_ID = 1402L;

    private final AssetFileService assetFileService = mock(AssetFileService.class);

    private final AssetFileEnvironmentResolver assetFileEnvironmentResolver =
        new AssetFileEnvironmentResolver(assetFileService);

    @Test
    void testAssetFileReportsItsEnvironment() {
        AssetFile assetFile = new AssetFile();

        assetFile.setEnvironment(Environment.PRODUCTION);

        when(assetFileService.fetchById(ASSET_FILE_ID)).thenReturn(Optional.of(assetFile));

        assertThat(assetFileEnvironmentResolver.resourceType()).isEqualTo("AssetFile");
        assertThat(assetFileEnvironmentResolver.fetchEnvironment(ASSET_FILE_ID)).contains(Environment.PRODUCTION);
    }

    @Test
    void testMissingAssetFileReportsNoEnvironment() {
        when(assetFileService.fetchById(ASSET_FILE_ID)).thenReturn(Optional.empty());

        assertThat(assetFileEnvironmentResolver.fetchEnvironment(ASSET_FILE_ID)).isEmpty();
    }

    @Test
    void testNonNumericIdReportsNoEnvironment() {
        assertThat(assetFileEnvironmentResolver.fetchEnvironment("not-a-number")).isEmpty();
    }
}
