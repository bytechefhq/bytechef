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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.agent.contributor.AiAgentProjectContentContributor;
import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.ee.automation.app.contributor.AppProjectContentContributor;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({
    PostgreSQLContainerConfiguration.class, ServerApplicationIntTest.ServerApplicationIntTestConfiguration.class
})
class ProjectContentContributorOrderIntTest {

    @Autowired
    private List<ProjectContentContributor> projectContentContributors;

    @Test
    void testAgentsAreImportedBeforeApps() {
        List<Class<?>> contributorClasses = projectContentContributors.stream()
            .<Class<?>>map(AopUtils::getTargetClass)
            .toList();

        assertThat(contributorClasses).containsSubsequence(
            AiAgentProjectContentContributor.class, AppProjectContentContributor.class);
        assertThat(AnnotatedElementUtils.hasAnnotation(AiAgentProjectContentContributor.class, Order.class)).isTrue();
    }
}
