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

package com.bytechef.automation.assetfile.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.file.storage.AssetFileFileStorage;
import com.bytechef.automation.assetfile.util.AssetFilePublicLinkTokenUtils;
import com.bytechef.automation.assetfile.web.rest.config.AutomationAssetFileRestTestConfiguration;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = AutomationAssetFileRestTestConfiguration.class)
@WebMvcTest(value = AssetFilePublicDownloadController.class, properties = "bytechef.asset-file.enabled=true")
@WithMockUser
class AssetFilePublicDownloadControllerIntTest {

    private static final String TENANT_ID = "000042";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssetFileFacade assetFileFacade;

    @MockitoBean
    private AssetFileFileStorage assetFileFileStorage;

    @MockitoBean
    private AssetFileSystemFacade assetFileSystemFacade;

    @MockitoBean
    private TenantService tenantService;

    @BeforeEach
    void beforeEach() {
        when(tenantService.getTenantIds()).thenReturn(List.of(TenantContext.DEFAULT_TENANT_ID, TENANT_ID));
    }

    @Test
    void testPublicDownloadStreamsContentAsAttachment() throws Exception {
        String token = AssetFilePublicLinkTokenUtils.generateToken();
        FileEntry fileEntry = new FileEntry("report.html", "asset_files/report.html");
        AssetFile assetFile = new AssetFile();

        assetFile.setId(5L);
        assetFile.setName("report.html");
        assetFile.setMimeType("text/html");
        assetFile.setFile(fileEntry);

        when(assetFileSystemFacade.fetchByPublicLinkToken(token)).thenReturn(Optional.of(assetFile));
        when(assetFileFileStorage.getInputStream(fileEntry))
            .thenReturn(new ByteArrayInputStream("<h1>hi</h1>".getBytes(StandardCharsets.UTF_8)));

        MvcResult mvcResult = mockMvc
            .perform(get("/api/automation/asset-files/public/" + token))
            .andExpect(request().asyncStarted())
            .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", "attachment; filename=\"report.html\""))
            .andExpect(header().string("Content-Type", "text/html"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
            .andExpect(content().string("<h1>hi</h1>"));
    }

    @Test
    void testPublicDownloadReturns404ForUnknownToken() throws Exception {
        String token = AssetFilePublicLinkTokenUtils.generateToken();

        when(assetFileSystemFacade.fetchByPublicLinkToken(token)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/automation/asset-files/public/" + token))
            .andExpect(status().isNotFound());
    }

    @Test
    void testPublicDownloadReturns404ForMalformedTokens() throws Exception {
        Base64.Encoder encoder = Base64.getUrlEncoder()
            .withoutPadding();

        List<String> tokens = List.of(
            "bad-token", "not*base64", encoder.encodeToString("no-tenant-separator".getBytes(StandardCharsets.UTF_8)),
            encoder.encodeToString("bad tenant:random".getBytes(StandardCharsets.UTF_8)));

        for (String token : tokens) {
            mockMvc.perform(get("/api/automation/asset-files/public/" + token))
                .andExpect(status().isNotFound());
        }

        verifyNoInteractions(assetFileSystemFacade, assetFileFileStorage);
    }

    @Test
    void testPublicDownloadReturns404ForATokenOfAnUnknownTenant() throws Exception {
        String token = TenantContext.callWithTenantId("999999", AssetFilePublicLinkTokenUtils::generateToken);

        mockMvc.perform(get("/api/automation/asset-files/public/" + token))
            .andExpect(status().isNotFound());

        verifyNoInteractions(assetFileSystemFacade, assetFileFileStorage);
    }

    @Test
    void testPublicDownloadResolvesAndStreamsInTheTenantOfTheToken() throws Exception {
        String token = TenantContext.callWithTenantId(TENANT_ID, AssetFilePublicLinkTokenUtils::generateToken);
        FileEntry fileEntry = new FileEntry("tenant.txt", "asset_files/tenant.txt");
        AssetFile assetFile = new AssetFile();
        AtomicReference<String> lookupTenantId = new AtomicReference<>();
        AtomicReference<String> streamTenantId = new AtomicReference<>();

        assetFile.setId(9L);
        assetFile.setName("tenant.txt");
        assetFile.setMimeType("text/plain");
        assetFile.setFile(fileEntry);

        when(assetFileSystemFacade.fetchByPublicLinkToken(token)).thenAnswer(invocation -> {
            lookupTenantId.set(TenantContext.getCurrentTenantId());

            return Optional.of(assetFile);
        });
        when(assetFileFileStorage.getInputStream(fileEntry)).thenAnswer(invocation -> {
            streamTenantId.set(TenantContext.getCurrentTenantId());

            return new ByteArrayInputStream("tenant content".getBytes(StandardCharsets.UTF_8));
        });

        MvcResult mvcResult = mockMvc
            .perform(get("/api/automation/asset-files/public/" + token))
            .andExpect(request().asyncStarted())
            .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk())
            .andExpect(content().string("tenant content"));

        assertThat(lookupTenantId.get()).isEqualTo(TENANT_ID);
        assertThat(streamTenantId.get()).isEqualTo(TENANT_ID);
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    @WithAnonymousUser
    void testPublicDownloadResolvesThroughSystemFacadeForAnonymousCaller() throws Exception {
        String token = AssetFilePublicLinkTokenUtils.generateToken();
        FileEntry fileEntry = new FileEntry("notes.txt", "asset_files/notes.txt");
        AssetFile assetFile = new AssetFile();

        assetFile.setId(7L);
        assetFile.setName("notes.txt");
        assetFile.setMimeType("text/plain");
        assetFile.setFile(fileEntry);

        when(assetFileSystemFacade.fetchByPublicLinkToken(token)).thenReturn(Optional.of(assetFile));
        when(assetFileFileStorage.getInputStream(fileEntry))
            .thenReturn(new ByteArrayInputStream("hi".getBytes(StandardCharsets.UTF_8)));

        MvcResult mvcResult = mockMvc
            .perform(get("/api/automation/asset-files/public/" + token))
            .andExpect(request().asyncStarted())
            .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk())
            .andExpect(content().string("hi"));

        verify(assetFileSystemFacade).fetchByPublicLinkToken(token);
    }
}
