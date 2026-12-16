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

package com.bytechef.automation.assetfile.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.service.AbstractAssetFileIntTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
class AssetFilePublicLinkGuardIntTest extends AbstractAssetFileIntTest {

    @Autowired
    private AssetFileFacade assetFileFacade;

    @MockitoBean(name = "firstAssetFilePublicLinkGuard")
    private AssetFilePublicLinkGuard firstAssetFilePublicLinkGuard;

    @MockitoBean(name = "secondAssetFilePublicLinkGuard")
    private AssetFilePublicLinkGuard secondAssetFilePublicLinkGuard;

    @Test
    void testEnablePublicLinkAsksEveryGuard() {
        AssetFile assetFile = createFile(workspaceId, "shared.md", "shared");

        assertThat(assetFileFacade.enablePublicLink(assetFile.getId())).isNotBlank();

        verify(firstAssetFilePublicLinkGuard).checkPublicLinkAllowed(assetFile.getId());
        verify(secondAssetFilePublicLinkGuard).checkPublicLinkAllowed(assetFile.getId());
    }

    @Test
    void testEnablePublicLinkRefusedByAGuard() {
        AssetFile assetFile = createFile(workspaceId, "guarded.md", "guarded");

        doThrow(new IllegalStateException("guarded")).when(secondAssetFilePublicLinkGuard)
            .checkPublicLinkAllowed(assetFile.getId());

        assertThatThrownBy(() -> assetFileFacade.enablePublicLink(assetFile.getId()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("guarded");

        AssetFile storedAssetFile = fetchAssetFile(assetFile.getId());

        assertThat(storedAssetFile.getPublicLinkToken()).isNull();
    }

    @Test
    void testAnExistingTokenIsNotReturnedPastAGuard() {
        AssetFile assetFile = createFile(workspaceId, "guarded.md", "guarded");

        assetFileFacade.enablePublicLink(assetFile.getId());

        doThrow(new IllegalStateException("guarded")).when(firstAssetFilePublicLinkGuard)
            .checkPublicLinkAllowed(assetFile.getId());

        assertThatThrownBy(() -> assetFileFacade.enablePublicLink(assetFile.getId()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("guarded");
    }
}
