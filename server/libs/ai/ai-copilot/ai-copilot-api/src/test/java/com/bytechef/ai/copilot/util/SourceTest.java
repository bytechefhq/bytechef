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

package com.bytechef.ai.copilot.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ai.copilot.util.Source.WorkflowOwner;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SourceTest {

    @Test
    void testIdIsTheLowerCaseName() {
        assertThat(TestSource.WORKFLOW_EDITOR.id()).isEqualTo("workflow_editor");
    }

    @Test
    void testAgentIdCombinesTheSourceAndMode() {
        assertThat(TestSource.WORKFLOW_EDITOR.agentId(Mode.ASK)).isEqualTo("workflow_editor_ask");
        assertThat(TestSource.WORKFLOW_EDITOR.agentId(Mode.BUILD)).isEqualTo("workflow_editor_build");
        assertThat(Source.agentId("WORKFLOW_EDITOR", Mode.BUILD)).isEqualTo("workflow_editor_build");
    }

    @Test
    void testBuildOnlySourcesAlwaysResolveToBuild() {
        assertThat(TestSource.CONVERTER.resolveMode(Mode.ASK)).isEqualTo(Mode.BUILD);
        assertThat(TestSource.CONVERTER.resolveMode(null)).isEqualTo(Mode.BUILD);
        assertThat(TestSource.CONVERTER.agentId(Mode.ASK)).isEqualTo("converter_build");
    }

    @Test
    void testResolveModeRequiresAModeForNonBuildOnlySources() {
        assertThat(TestSource.WORKFLOW_EDITOR.resolveMode(Mode.ASK)).isEqualTo(Mode.ASK);

        assertThatThrownBy(() -> TestSource.WORKFLOW_EDITOR.resolveMode(null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testSourcesAreOwnedByTheDefaultOwnerUnlessTheyDeclareOtherwise() {
        assertThat(TestSource.WORKFLOW_EDITOR.workflowOwner()).isEqualTo(WorkflowOwner.DEFAULT);
    }

    private enum TestSource implements Source {

        WORKFLOW_EDITOR(false),
        CONVERTER(true);

        private final boolean buildOnly;

        TestSource(boolean buildOnly) {
            this.buildOnly = buildOnly;
        }

        @Override
        public boolean isBuildOnly() {
            return buildOnly;
        }
    }
}
