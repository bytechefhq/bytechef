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

import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.config.AssetFileIntTestConfiguration;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.file.storage.AssetFileFileStorage;
import com.bytechef.automation.assetfile.repository.AssetFileRepository;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.search.Search;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AssetFileIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
public abstract class AbstractAssetFileIntTest {

    protected static final long CURRENT_USER_ID = 1L;

    @Autowired
    protected ApplicationProperties applicationProperties;

    @MockitoSpyBean
    protected AssetFileFileStorage assetFileFileStorage;

    @Autowired
    protected AssetFileRepository assetFileRepository;

    @Autowired
    protected AssetFileSystemFacade assetFileSystemFacade;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected MeterRegistry meterRegistry;

    @MockitoBean
    protected UserService userService;

    protected Long otherWorkspaceId;
    protected Long workspaceId;

    private long maxFileSizeBytes;
    private int maxVersionsPerFile;
    private long perWorkspaceTotalBytes;
    private boolean publicLinkEnabled;

    @BeforeEach
    void beforeEachAssetFileIntTest() {
        deleteAll();

        workspaceId = insertWorkspace("test-workspace");
        otherWorkspaceId = insertWorkspace("other-workspace");

        User user = new User();

        user.setId(CURRENT_USER_ID);

        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));

        meterRegistry.clear();

        ApplicationProperties.AssetFile assetFileProperties = applicationProperties.getAssetFile();

        maxFileSizeBytes = assetFileProperties.getMaxFileSizeBytes();
        maxVersionsPerFile = assetFileProperties.getMaxVersionsPerFile();
        perWorkspaceTotalBytes = assetFileProperties.getPerWorkspaceTotalBytes();

        ApplicationProperties.AssetFile.Sharing sharing = assetFileProperties.getSharing();

        publicLinkEnabled = sharing.isPublicLinkEnabled();
    }

    @AfterEach
    void afterEachAssetFileIntTest() {
        ApplicationProperties.AssetFile assetFileProperties = applicationProperties.getAssetFile();

        assetFileProperties.setMaxFileSizeBytes(maxFileSizeBytes);
        assetFileProperties.setMaxVersionsPerFile(maxVersionsPerFile);
        assetFileProperties.setPerWorkspaceTotalBytes(perWorkspaceTotalBytes);

        ApplicationProperties.AssetFile.Sharing sharing = assetFileProperties.getSharing();

        sharing.setPublicLinkEnabled(publicLinkEnabled);

        deleteAll();
    }

    protected AssetFile createFile(Long workspaceId, String filename, String content) {
        return createFile(workspaceId, 0, filename, content.getBytes(StandardCharsets.UTF_8));
    }

    protected AssetFile createFile(Long workspaceId, int environment, String filename, byte[] content) {
        return assetFileSystemFacade.createFromUpload(
            workspaceId, environment, filename, "application/octet-stream", new ByteArrayInputStream(content));
    }

    protected double counterCount(String name, String tagKey, String tagValue) {
        Search search = meterRegistry.find(name);

        Search taggedSearch = search.tag(tagKey, tagValue);

        Counter counter = taggedSearch.counter();

        return counter == null ? 0 : counter.count();
    }

    protected AssetFile fetchAssetFile(Long id) {
        Optional<AssetFile> assetFile = assetFileRepository.findById(id);

        return assetFile.orElseThrow();
    }

    protected int countAssetFiles() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM asset_file", Integer.class);

        return Objects.requireNonNull(count);
    }

    protected String readContent(InputStream inputStream) {
        try (InputStream closeable = inputStream) {
            return new String(closeable.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    protected String readStoredContent(Long id) {
        AssetFile assetFile = fetchAssetFile(id);

        return readContent(assetFileFileStorage.getInputStream(assetFile.getFile()));
    }

    private void deleteAll() {
        assetFileRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM tag");
        jdbcTemplate.update("DELETE FROM workspace");
    }

    private Long insertWorkspace(String name) {
        Timestamp now = Timestamp.from(Instant.now());

        jdbcTemplate.update(
            "INSERT INTO workspace (name, created_date, created_by, last_modified_date, last_modified_by, version) "
                + "VALUES (?, ?, ?, ?, ?, ?)",
            name, now, "tester", now, "tester", 0);

        return Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT id FROM workspace WHERE name = ?", Long.class, name));
    }
}
