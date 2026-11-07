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

import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.repository.AssetFileRepository;
import com.bytechef.automation.assetfile.tool.config.AssetFileToolIntTestConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AssetFileToolIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
public abstract class AbstractAssetFileToolIntTest {

    protected static final long CURRENT_USER_ID = 1L;

    @Autowired
    protected AssetFileFacade assetFileFacade;

    @Autowired
    protected AssetFileRepository assetFileRepository;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @MockitoBean
    protected UserService userService;

    protected Long otherWorkspaceId;
    protected Long workspaceId;

    @BeforeEach
    void beforeEachAssetFileToolIntTest() {
        deleteAll();

        workspaceId = insertWorkspace("test-workspace");
        otherWorkspaceId = insertWorkspace("other-workspace");

        User user = new User();

        user.setId(CURRENT_USER_ID);

        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken("user", null, List.of()));

        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void afterEachAssetFileToolIntTest() {
        SecurityContextHolder.clearContext();

        deleteAll();
    }

    protected int countAssetFiles() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM asset_file", Integer.class);

        return Objects.requireNonNull(count);
    }

    protected AssetFile createTextFile(Long workspaceId, Environment environment, String filename, String content) {
        return assetFileFacade.createFromAi(workspaceId, environment.ordinal(), filename, "text/plain", content);
    }

    protected byte[] readBytes(Long id) {
        try (InputStream inputStream = assetFileFacade.downloadContent(id)) {
            return inputStream.readAllBytes();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    protected String readContent(Long id) {
        return new String(readBytes(id), StandardCharsets.UTF_8);
    }

    protected static ToolContext workspaceToolContext(Long workspaceId) {
        return new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId));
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
