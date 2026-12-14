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

package com.bytechef.ai.tool.artifact;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
class ToolArtifactRecorderAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(ToolArtifactRecorderAutoConfiguration.class));

    @Test
    void testNoOpRecorderIsRegisteredWhenNoRecorderIsAvailable() {
        contextRunner.run(context -> assertThat(context).getBean(ToolArtifactRecorder.class)
            .isInstanceOf(NoOpToolArtifactRecorder.class));
    }

    @Test
    void testComponentRecorderWinsOverTheNoOpRecorder() {
        contextRunner.withUserConfiguration(TestToolArtifactRecorder.class)
            .run(context -> {
                assertThat(context).hasSingleBean(ToolArtifactRecorder.class);
                assertThat(context).getBean(ToolArtifactRecorder.class)
                    .isInstanceOf(TestToolArtifactRecorder.class);
            });
    }

    @Component
    static class TestToolArtifactRecorder extends NoOpToolArtifactRecorder {
    }
}
