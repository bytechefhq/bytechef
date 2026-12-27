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
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.audit.AssetFileAuditEvents;
import com.bytechef.automation.assetfile.config.AssetFileIntTestConfiguration;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.service.AbstractAssetFileIntTest;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.audit.aspect.AuditAspect;
import com.bytechef.ee.platform.audit.aspect.AuditCaptureAspect;
import com.bytechef.ee.platform.audit.aspect.AuditMapperResolver;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.audit.service.AuditEventServiceImpl;
import com.bytechef.platform.constant.PlatformType;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AssetFileIntTestConfiguration.class, AssetFileFacadeAuditIntTest.AuditConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "bytechef.audit.enabled=true"
    })
@MockitoBean(types = ProjectOwnershipService.class)
class AssetFileFacadeAuditIntTest extends AbstractAssetFileIntTest {

    private static final String ADMIN_LOGIN = "admin";

    @Autowired
    private AssetFileFacade assetFileFacade;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @MockitoBean
    private WorkspaceFacade workspaceFacade;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = new Workspace();

        workspace.setId(workspaceId);

        when(workspaceFacade.getUserWorkspaces(CURRENT_USER_ID)).thenReturn(List.of(workspace));

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                ADMIN_LOGIN, "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

        persistenceAuditEventRepository.deleteAll();
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    void testCreateRecordsTheFileForEveryWayToCreateOne() {
        AssetFile uploaded = assetFileFacade.createFromUpload(
            workspaceId, 0, "upload.md", "text/markdown", newInputStream("upload"));

        assertCreated(uploaded);

        AssetFile generated = assetFileFacade.createFromAi(workspaceId, 0, "note.md", "text/markdown", "note");

        assertCreated(generated);

        AssetFile generatedBinary = assetFileFacade.createBinaryFromAi(
            workspaceId, 0, "icon.png", "image/png", new byte[] {
                1, 2, 3
            });

        assertCreated(generatedBinary);
    }

    @Test
    void testCloneRecordsTheSourceAndTheNewFile() {
        AssetFile source = createFile(workspaceId, "note.md", "note");

        AssetFile clone = assetFileFacade.cloneToEnvironment(source.getId(), workspaceId, 1, "copy.md");

        Map<String, String> data = takeData(AssetFileAuditEvents.ASSET_FILE_CLONED);

        assertThat(data)
            .containsEntry("result", "SUCCESS")
            .containsEntry("assetFileId", String.valueOf(clone.getId()))
            .containsEntry("name", "copy.md")
            .containsEntry("sourceAssetFileId", String.valueOf(source.getId()))
            .containsEntry("targetEnvironmentId", "1")
            .containsEntry("workspaceId", String.valueOf(workspaceId))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testRenameRecordsTheNewName() {
        AssetFile assetFile = createFile(workspaceId, "old.md", "note");

        assetFileFacade.rename(assetFile.getId(), "new.md");

        Map<String, String> data = takeData(AssetFileAuditEvents.ASSET_FILE_RENAMED);

        assertThat(data)
            .containsEntry("result", "SUCCESS")
            .containsEntry("assetFileId", String.valueOf(assetFile.getId()))
            .containsEntry("name", "new.md")
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testContentUpdateAndVersionRestoreRecordTheFile() {
        AssetFile assetFile = createFile(workspaceId, "note.md", "first");

        assetFileFacade.updateContent(assetFile.getId(), "text/markdown", newInputStream("second"));

        assertThat(takeData(AssetFileAuditEvents.ASSET_FILE_CONTENT_UPDATED))
            .containsEntry("result", "SUCCESS")
            .containsEntry("assetFileId", String.valueOf(assetFile.getId()))
            .doesNotContainValue("second")
            .doesNotContainKeys("dataError", "errorClass");

        List<AssetFileVersion> versions = assetFileFacade.getVersions(assetFile.getId());

        AssetFileVersion version = versions.getFirst();

        assetFileFacade.restoreVersion(assetFile.getId(), version.getId());

        assertThat(takeData(AssetFileAuditEvents.ASSET_FILE_VERSION_RESTORED))
            .containsEntry("result", "SUCCESS")
            .containsEntry("assetFileId", String.valueOf(assetFile.getId()))
            .containsEntry("versionId", String.valueOf(version.getId()))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testPublicLinkEventsNeverRecordTheToken() {
        ApplicationProperties.AssetFile assetFileProperties = applicationProperties.getAssetFile();

        ApplicationProperties.AssetFile.Sharing sharing = assetFileProperties.getSharing();

        sharing.setPublicLinkEnabled(true);

        AssetFile assetFile = createFile(workspaceId, "note.md", "note");

        String token = assetFileFacade.enablePublicLink(assetFile.getId());

        assertThat(takeData(AssetFileAuditEvents.ASSET_FILE_PUBLIC_LINK_ENABLED))
            .containsEntry("result", "SUCCESS")
            .containsEntry("assetFileId", String.valueOf(assetFile.getId()))
            .doesNotContainValue(token)
            .doesNotContainKeys("dataError", "errorClass");

        assetFileFacade.disablePublicLink(assetFile.getId());

        assertThat(takeData(AssetFileAuditEvents.ASSET_FILE_PUBLIC_LINK_DISABLED))
            .containsEntry("result", "SUCCESS")
            .containsEntry("assetFileId", String.valueOf(assetFile.getId()))
            .doesNotContainValue(token)
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testDeleteRecordsTheFile() {
        AssetFile assetFile = createFile(workspaceId, "note.md", "note");

        assetFileFacade.delete(assetFile.getId());

        assertThat(takeData(AssetFileAuditEvents.ASSET_FILE_DELETED))
            .containsEntry("result", "SUCCESS")
            .containsEntry("assetFileId", String.valueOf(assetFile.getId()))
            .doesNotContainKeys("dataError", "errorClass");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testRestoreOfAnUnknownVersionRecordsAnError() {
        AssetFile assetFile = createFile(workspaceId, "note.md", "note");

        assertThatThrownBy(() -> assetFileFacade.restoreVersion(assetFile.getId(), Long.MAX_VALUE))
            .isInstanceOf(AssetFileNotFoundException.class);

        assertThat(takeData(AssetFileAuditEvents.ASSET_FILE_VERSION_RESTORED))
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", AssetFileNotFoundException.class.getName())
            .containsEntry("assetFileId", String.valueOf(assetFile.getId()))
            .containsEntry("versionId", String.valueOf(Long.MAX_VALUE));
    }

    private void assertCreated(AssetFile assetFile) {
        assertThat(takeData(AssetFileAuditEvents.ASSET_FILE_CREATED))
            .containsEntry("result", "SUCCESS")
            .containsEntry("assetFileId", String.valueOf(assetFile.getId()))
            .containsEntry("environmentId", "0")
            .containsEntry("name", assetFile.getName())
            .containsEntry("workspaceId", String.valueOf(workspaceId))
            .doesNotContainKeys("dataError", "errorClass");
    }

    private static InputStream newInputStream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    private Map<String, String> takeData(String eventType) {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent()
            .stream()
            .filter(persistentAuditEvent -> eventType.equals(persistentAuditEvent.getEventType()))
            .toList();

        assertThat(persistentAuditEvents).hasSize(1);

        PersistentAuditEvent persistentAuditEvent = persistentAuditEvents.getFirst();

        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo(ADMIN_LOGIN);
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);

        persistenceAuditEventRepository.deleteAll();

        return persistentAuditEvent.getData();
    }

    @Configuration
    @Import({
        AuditAspect.class, AuditCaptureAspect.class, AuditEventServiceImpl.class, AuditMapperResolver.class
    })
    static class AuditConfiguration {
    }
}
