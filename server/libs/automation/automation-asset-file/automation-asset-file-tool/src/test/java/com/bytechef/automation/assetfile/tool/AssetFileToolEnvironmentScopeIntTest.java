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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import com.bytechef.automation.assetfile.tool.ListAssetFilesToolCallback.AssetFileSummary;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipalSource;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class AssetFileToolEnvironmentScopeIntTest extends AbstractAssetFileToolIntTest {

    private static final String DEVELOPMENT_CONTENT = "development notes";
    private static final String PRODUCTION_CONTENT = "production secrets";

    @Autowired
    private WorkspaceFacade workspaceFacade;

    @ParameterizedTest(name = "{0}")
    @MethodSource("tools")
    void testChatInDevelopmentCannotReachAProductionFile(
        String toolName, Function<AssetFileFacade, ToolCallback> toolFactory, String toolInputTemplate) {

        AssetFile productionAssetFile = createTextFile(
            workspaceId, Environment.PRODUCTION, "notes.txt", PRODUCTION_CONTENT);

        String toolInput = toolInputTemplate.formatted(productionAssetFile.getId());

        String crossEnvironmentResult = callFromChat(toolFactory, toolInput);

        assertProductionFileUntouched(productionAssetFile, crossEnvironmentResult);

        assetFileFacade.delete(productionAssetFile.getId());

        String missingFileResult = callFromChat(toolFactory, toolInput);

        assertThat(crossEnvironmentResult)
            .contains("\"error\"")
            .isEqualTo(missingFileResult);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tools")
    void testDevelopmentBoundApiKeyOnTheFlatMcpToolCannotReachAProductionFile(
        String toolName, Function<AssetFileFacade, ToolCallback> toolFactory, String toolInputTemplate) {

        AssetFile productionAssetFile = createTextFile(
            workspaceId, Environment.PRODUCTION, "notes.txt", PRODUCTION_CONTENT);

        String toolInput = toolInputTemplate.formatted(productionAssetFile.getId());

        String crossEnvironmentResult = callThroughFlatMcpTool(toolFactory, toolInput);

        assertProductionFileUntouched(productionAssetFile, crossEnvironmentResult);

        assetFileFacade.delete(productionAssetFile.getId());

        String missingFileResult = callThroughFlatMcpTool(toolFactory, toolInput);

        assertThat(crossEnvironmentResult)
            .contains("\"error\"")
            .isEqualTo(missingFileResult);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tools")
    void testFileInTheCallersEnvironmentIsReachableFromBothCallers(
        String toolName, Function<AssetFileFacade, ToolCallback> toolFactory, String toolInputTemplate) {

        AssetFile developmentAssetFile = createTextFile(
            workspaceId, Environment.DEVELOPMENT, "notes.txt", DEVELOPMENT_CONTENT);

        String toolInput = toolInputTemplate.formatted(developmentAssetFile.getId());

        assertThat(callFromChat(toolFactory, toolInput)).doesNotContain("\"error\"");
        assertThat(callThroughFlatMcpTool(toolFactory, toolInput)).doesNotContain("\"error\"");
    }

    @ParameterizedTest(name = "flatMcpTool={0}")
    @ValueSource(booleans = {
        false, true
    })
    void testListInDevelopmentDoesNotShowAProductionFile(boolean flatMcpTool) {
        AssetFile developmentAssetFile = createTextFile(
            workspaceId, Environment.DEVELOPMENT, "development.txt", DEVELOPMENT_CONTENT);
        AssetFile productionAssetFile = createTextFile(
            workspaceId, Environment.PRODUCTION, "production.txt", PRODUCTION_CONTENT);

        Function<AssetFileFacade, ToolCallback> toolFactory = ListAssetFilesToolCallback::new;

        String result = flatMcpTool ? callThroughFlatMcpTool(toolFactory, "{}") : callFromChat(toolFactory, "{}");

        AssetFileSummary[] summaries = JsonUtils.read(result, AssetFileSummary[].class);

        assertThat(summaries).extracting(AssetFileSummary::id)
            .containsExactly(developmentAssetFile.getId())
            .doesNotContain(productionAssetFile.getId());
    }

    static Stream<Arguments> tools() {
        return Stream.of(
            Arguments.of(
                "getAssetFileContent",
                (Function<AssetFileFacade, ToolCallback>) GetAssetFileContentToolCallback::new,
                "{\"id\":%d}"),
            Arguments.of(
                "updateAssetFileContent",
                (Function<AssetFileFacade, ToolCallback>) assetFileFacade -> new UpdateAssetFileContentToolCallback(
                    assetFileFacade, null,
                    new StaticListableBeanFactory().getBeanProvider(AssetFileToolChangeGuard.class)),
                "{\"assetFileId\":%d,\"content\":\"overwritten\"}"),
            Arguments.of(
                "cloneAssetFile",
                (Function<AssetFileFacade, ToolCallback>) CloneAssetFileToolCallback::new,
                "{\"assetFileId\":%d,\"targetEnvironment\":\"DEVELOPMENT\"}"));
    }

    private void assertProductionFileUntouched(AssetFile productionAssetFile, String result) {
        List<AssetFile> developmentAssetFiles = assetFileFacade.findAllByWorkspaceIdAndEnvironment(
            workspaceId, Environment.DEVELOPMENT.ordinal(), null);

        assertThat(result).doesNotContain(PRODUCTION_CONTENT);
        assertThat(readContent(productionAssetFile.getId())).isEqualTo(PRODUCTION_CONTENT);
        assertThat(developmentAssetFiles).isEmpty();
        assertThat(countAssetFiles()).isOne();
    }

    private String callFromChat(Function<AssetFileFacade, ToolCallback> toolFactory, String toolInput) {
        ToolCallback toolCallback = toolFactory.apply(assetFileFacade);

        ToolContext chatToolContext = new ToolContext(
            Map.of(
                AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId,
                AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY,
                (long) Environment.DEVELOPMENT.ordinal()));

        return toolCallback.call(toolInput, chatToolContext);
    }

    private String callThroughFlatMcpTool(Function<AssetFileFacade, ToolCallback> toolFactory, String toolInput) {
        SecurityContext previousSecurityContext = SecurityContextHolder.getContext();
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            new ApiKeyAuthentication(new ApiKeyBoundPrincipal(Environment.DEVELOPMENT, workspaceId)));

        SecurityContextHolder.setContext(securityContext);

        ToolCallback flatToolCallback = new WorkspaceScopedFlatToolCallback(
            toolFactory.apply(assetFileFacade), workspaceFacade);

        try {
            return flatToolCallback.call(toolInput, null);
        } finally {
            SecurityContextHolder.setContext(previousSecurityContext);
        }
    }

    private static final class ApiKeyAuthentication extends AbstractAuthenticationToken
        implements ApiKeyBoundPrincipalSource {

        private final ApiKeyBoundPrincipal apiKeyBoundPrincipal;

        private ApiKeyAuthentication(ApiKeyBoundPrincipal apiKeyBoundPrincipal) {
            super(List.of());

            this.apiKeyBoundPrincipal = apiKeyBoundPrincipal;

            setAuthenticated(true);
        }

        @Override
        public Optional<ApiKeyBoundPrincipal> fetchApiKeyBoundPrincipal() {
            return Optional.of(apiKeyBoundPrincipal);
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getPrincipal() {
            return "api-key";
        }
    }
}
