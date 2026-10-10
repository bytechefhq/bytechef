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

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SourceRegistryTest {

    @Test
    void testFromIdResolvesTheLowerCaseWireId() {
        SourceRegistry sourceRegistry = new SourceRegistry(List.of(FirstSource.values()));

        assertThat(sourceRegistry.fromId("workflow_editor")).contains(FirstSource.WORKFLOW_EDITOR);
        assertThat(sourceRegistry.fromId("WORKFLOW_EDITOR")).isEmpty();
        assertThat(sourceRegistry.fromId("no_such_source")).isEmpty();
    }

    @Test
    void testTwoSourcesWithTheSameIdAreRejected() {
        List<Source> sources = List.of(FirstSource.WORKFLOW_EDITOR, SecondSource.WORKFLOW_EDITOR);

        assertThatThrownBy(() -> new SourceRegistry(sources))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("workflow_editor");
    }

    private enum FirstSource implements Source {
        WORKFLOW_EDITOR
    }

    private enum SecondSource implements Source {
        WORKFLOW_EDITOR
    }
}
