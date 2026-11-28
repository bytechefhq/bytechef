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

package com.bytechef.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.config.TemplatesProperties;
import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.githubproxy.client.WorkflowTemplateProxyClient;
import com.bytechef.platform.githubproxy.client.model.FileItem;
import com.bytechef.platform.githubproxy.client.model.WorkflowTemplatePage;
import com.bytechef.platform.githubproxy.client.model.WorkflowTemplateSummary;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @author Ivica Cardic
 */
class PreBuiltTemplateServiceTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withBean(TemplatesProperties.class)
        .withBean(PreBuiltTemplateService.class);

    @Test
    void testGetWorkflowTemplatesReturnsEmptyListWithoutProxyClients() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            PreBuiltTemplateService preBuiltTemplateService = context.getBean(PreBuiltTemplateService.class);

            assertThat(preBuiltTemplateService.getWorkflowTemplates()).isEmpty();
        });
    }

    @Test
    void testGetFilesReturnsEmptyListWithoutProxyClients() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            PreBuiltTemplateService preBuiltTemplateService = context.getBean(PreBuiltTemplateService.class);

            assertThat(preBuiltTemplateService.getFiles("projects")).isEmpty();
        });
    }

    @Test
    void testGetWorkflowTemplateFailsWithoutProxyClients() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            PreBuiltTemplateService preBuiltTemplateService = context.getBean(PreBuiltTemplateService.class);

            assertThatThrownBy(() -> preBuiltTemplateService.getWorkflowTemplate("slug"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Workflow templates are disabled");
        });
    }

    @Test
    void testGetPrebuiltTemplateDataFailsWithoutProxyClients() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            PreBuiltTemplateService preBuiltTemplateService = context.getBean(PreBuiltTemplateService.class);

            assertThatThrownBy(() -> preBuiltTemplateService.getPrebuiltTemplateData("cHJvamVjdHM="))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Workflow templates are disabled");
        });
    }

    @Test
    void testGetWorkflowTemplatesUsesProxyClient() {
        WorkflowTemplateSummary workflowTemplateSummary = new WorkflowTemplateSummary(
            "slug", "Title", "Description", "other", List.of(), null, null);
        WorkflowTemplateProxyClient workflowTemplateProxyClient = mock(WorkflowTemplateProxyClient.class);

        when(workflowTemplateProxyClient.getWorkflowTemplates(0, 200))
            .thenReturn(new WorkflowTemplatePage(List.of(workflowTemplateSummary), 0, 200, 1, 1));

        contextRunner.withBean(GitHubProxyClient.class, () -> mock(GitHubProxyClient.class))
            .withBean(WorkflowTemplateProxyClient.class, () -> workflowTemplateProxyClient)
            .run(context -> {
                PreBuiltTemplateService preBuiltTemplateService = context.getBean(PreBuiltTemplateService.class);

                assertThat(preBuiltTemplateService.getWorkflowTemplates()).containsExactly(workflowTemplateSummary);
            });
    }

    @Test
    void testGetFilesUsesProxyClient() {
        FileItem fileItem = new FileItem("projects/project.zip", 1, "sha", "master", null);
        GitHubProxyClient gitHubProxyClient = mock(GitHubProxyClient.class);

        when(gitHubProxyClient.listFiles(null, null, null, "projects"))
            .thenReturn(List.of(fileItem));

        contextRunner.withBean(GitHubProxyClient.class, () -> gitHubProxyClient)
            .withBean(WorkflowTemplateProxyClient.class, () -> mock(WorkflowTemplateProxyClient.class))
            .run(context -> {
                PreBuiltTemplateService preBuiltTemplateService = context.getBean(PreBuiltTemplateService.class);

                assertThat(preBuiltTemplateService.getFiles("projects")).containsExactly(fileItem);
            });
    }
}
