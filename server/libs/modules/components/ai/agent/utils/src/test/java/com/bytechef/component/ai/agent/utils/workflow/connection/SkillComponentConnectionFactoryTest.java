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

package com.bytechef.component.ai.agent.utils.workflow.connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.ai.agent.utils.test.util.AiAgentUtilsTestUtils;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionDownload;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionSelector;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Marko Kriskovic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
public class SkillComponentConnectionFactoryTest {

    private static final String DRAFT_WORKFLOW_ID = "draft-workflow";
    private static final String PUBLISHED_WORKFLOW_ID = "published-workflow";
    private static final long SKILL_ID = 1L;

    private final AiSkillFacade aiSkillFacade = mock(AiSkillFacade.class);
    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);
    private final SkillComponentConnectionFactory skillComponentConnectionFactory =
        new SkillComponentConnectionFactory(aiSkillFacade, componentDefinitionService);

    @BeforeEach
    void beforeEach() {
        byte[] firstVersionBytes = createSkillArchive("context.component.slack.sendMessage({'text': 'hi'})");
        byte[] secondVersionBytes = createSkillArchive(
            "context.component.slack.sendMessage({'text': 'hi'})\n" +
                "context.component.gmail.sendEmail({'to': 'a@b.com'})");

        when(aiSkillFacade.getAiSkillDownload(SKILL_ID)).thenReturn(secondVersionBytes);
        when(aiSkillFacade.getAiSkillVersionDownload(anyLong(), any()))
            .thenThrow(new IllegalArgumentException("Skill not found"));
        stubSkillVersion(PUBLISHED_WORKFLOW_ID, 1, firstVersionBytes);
        stubSkillVersion(DRAFT_WORKFLOW_ID, 2, secondVersionBytes);
        stubSkillVersion(null, 2, secondVersionBytes);
        stubComponentDefinition("gmail");
        stubComponentDefinition("slack");
    }

    @Test
    void testUsesTheVersionOfTheWorkflow() {
        assertEquals(List.of("slack"), getComponentNames(PUBLISHED_WORKFLOW_ID, SKILL_ID));
        assertEquals(List.of("slack", "gmail"), getComponentNames(DRAFT_WORKFLOW_ID, SKILL_ID));
    }

    @Test
    void testUsesTheLatestVersionWithoutAWorkflow() {
        assertEquals(List.of("slack", "gmail"), getComponentNames(null, SKILL_ID));
    }

    @Test
    void testUsesThePinnedVersion() {
        doReturn(new AiSkillVersionDownload("my-skill", "desc", 1, createSkillArchive("context.component.slack.a()")))
            .when(aiSkillFacade)
            .getAiSkillVersionDownload(SKILL_ID, new AiSkillVersionSelector(DRAFT_WORKFLOW_ID, null, 1));

        List<ComponentConnection> componentConnections = skillComponentConnectionFactory.create(
            DRAFT_WORKFLOW_ID, "aiAgent_1",
            Map.of(
                "skills", List.of(SKILL_ID),
                "skillVersions", List.of(Map.of("skillId", SKILL_ID, "version", 1))));

        assertThat(componentConnections).extracting(ComponentConnection::componentName)
            .containsExactly("slack");
    }

    @Test
    void testSkipsASkillThatCannotBeRead() {
        assertEquals(List.of(), getComponentNames(PUBLISHED_WORKFLOW_ID, 2L));
        assertEquals(List.of("slack"), getComponentNames(PUBLISHED_WORKFLOW_ID, 2L, SKILL_ID));
    }

    @Test
    void testExtractComponentCallsParsesMultipleCalls() {
        String content = """
            context.component.slack.sendMessage({'channel': 'dev'})
            context.component.gmail.sendEmail({'to': 'a@b.com', 'subject': 'hi'})
            """;

        List<SkillComponentConnectionFactory.ComponentCall> calls =
            SkillComponentConnectionFactory.extractComponentCalls(content);

        assertEquals(2, calls.size());

        SkillComponentConnectionFactory.ComponentCall componentCall1 = calls.getFirst();

        assertEquals("slack", componentCall1.componentName());
        assertEquals("sendMessage", componentCall1.actionName());

        SkillComponentConnectionFactory.ComponentCall componentCall2 = calls.get(1);

        assertEquals("gmail", componentCall2.componentName());
        assertEquals("sendEmail", componentCall2.actionName());
    }

    @Test
    void testExtractComponentCallsReturnsEmptyWhenNonePresent() {
        assertTrue(SkillComponentConnectionFactory.extractComponentCalls("return null;")
            .isEmpty());
    }

    @Test
    void testGetSkillScriptsFindsComponentCallsInScriptsFolder() {
        String script = """
            function perform(input, context) {
                context.component.slack.sendMessage({'channel': 'general', 'text': 'hello'})
                context.component.logger.info({'text': 'done'})
                return null;
            }
            """;

        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithEntries(
            Map.of(
                "my-skill/SKILL.md", AiAgentUtilsTestUtils.createSkillMd("My Skill", "desc"),
                "my-skill/scripts/main.js", script));

        Map<String, List<SkillComponentConnectionFactory.ComponentCall>> result =
            SkillComponentConnectionFactory.getSkillScripts(zipBytes);

        assertFalse(result.isEmpty());

        List<SkillComponentConnectionFactory.ComponentCall> calls = result.get("my-skill/scripts/main.js");

        assertNotNull(calls);
        assertEquals(2, calls.size());

        SkillComponentConnectionFactory.ComponentCall componentCall1 = calls.getFirst();

        assertEquals("slack", componentCall1.componentName());
        assertEquals("sendMessage", componentCall1.actionName());

        SkillComponentConnectionFactory.ComponentCall componentCall2 = calls.get(1);

        assertEquals("logger", componentCall2.componentName());
        assertEquals("info", componentCall2.actionName());
    }

    @Test
    void testGetSkillScriptsIgnoresFilesOutsideScriptsFolder() {
        String script = """
            function perform(input, context) {
                context.component.slack.sendMessage({'text': 'hi'})
                return null;
            }
            """;

        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithEntries(
            Map.of(
                "my-skill/SKILL.md", AiAgentUtilsTestUtils.createSkillMd("My Skill", "desc"),
                "my-skill/references/notes.js", script));

        Map<String, List<SkillComponentConnectionFactory.ComponentCall>> result =
            SkillComponentConnectionFactory.getSkillScripts(zipBytes);

        assertTrue(result.isEmpty());
    }

    @Test
    void testGetSkillScriptsSkipsScriptWithoutPerformFunction() {
        String script = "context.component.slack.sendMessage({'text': 'hi'})";

        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithEntries(Map.of("my-skill/scripts/helper.js", script));

        Map<String, List<SkillComponentConnectionFactory.ComponentCall>> result =
            SkillComponentConnectionFactory.getSkillScripts(zipBytes);

        assertTrue(result.isEmpty());
    }

    @Test
    void testGetSkillScriptsReturnsEmptyWhenPerformHasNoComponentCalls() {
        String script = """
            function perform(input, context) {
                return null;
            }
            """;

        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithEntries(Map.of("my-skill/scripts/main.js", script));

        Map<String, List<SkillComponentConnectionFactory.ComponentCall>> result =
            SkillComponentConnectionFactory.getSkillScripts(zipBytes);

        assertTrue(result.isEmpty());
    }

    @Test
    void testGetSkillScriptsHandlesEmptyParameterList() {
        String script = """
            function perform(input, context) {
                context.component.http.get()
                return null;
            }
            """;

        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithEntries(Map.of("skill/scripts/main.js", script));

        Map<String, List<SkillComponentConnectionFactory.ComponentCall>> result =
            SkillComponentConnectionFactory.getSkillScripts(zipBytes);

        List<SkillComponentConnectionFactory.ComponentCall> calls = result.get("skill/scripts/main.js");

        assertNotNull(calls);
        assertEquals(1, calls.size());

        SkillComponentConnectionFactory.ComponentCall componentCall = calls.getFirst();

        assertEquals("", componentCall.rawParameters());
    }

    private static byte[] createSkillArchive(String componentCalls) {
        String script = "function perform(input, context) {\n" + componentCalls + "\nreturn null;\n}";

        return AiAgentUtilsTestUtils.createZipWithEntries(Map.of("my-skill/scripts/main.js", script));
    }

    private List<String> getComponentNames(@Nullable String workflowId, Long... skillIds) {
        List<ComponentConnection> componentConnections = skillComponentConnectionFactory.create(
            workflowId, "aiAgent_1", Map.of("skills", List.of(skillIds)));

        return componentConnections.stream()
            .map(ComponentConnection::componentName)
            .toList();
    }

    private void stubComponentDefinition(String componentName) {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getConnection()).thenReturn(mock(ConnectionDefinition.class));
        when(componentDefinition.getVersion()).thenReturn(1);
        when(componentDefinitionService.getComponentDefinition(componentName, null)).thenReturn(componentDefinition);
    }

    private void stubSkillVersion(@Nullable String workflowId, int version, byte[] bytes) {
        doReturn(new AiSkillVersionDownload("my-skill", "desc", version, bytes))
            .when(aiSkillFacade)
            .getAiSkillVersionDownload(SKILL_ID, new AiSkillVersionSelector(workflowId, null, null));
    }
}
