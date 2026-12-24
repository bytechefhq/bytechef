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

package com.bytechef.platform.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class NodeNamesTest {

    private static final String DEFINITION = """
        {"inputs": [{"name": "slack_3"}], "triggers": [{"name": "trigger_1"}],
            "tasks": [{"name": "slack_2"}, {"name": "slack_x"}, {"name": "slackBot_9"}, {"name": "gmail_01"}]}""";

    private final NodeNames nodeNames = NodeNames.of(JsonUtils.readTree(DEFINITION));

    @ParameterizedTest
    @CsvSource({
        "slack, slack_4", "slackBot, slackBot_10", "fork-join, forkJoin_1", "on-error, onError_1", "gmail, gmail_2",
        "trigger, trigger_2"
    })
    void testGivesTheNextNumber(String componentName, String name) {
        assertThat(nodeNames.next(componentName)).isEqualTo(name);
    }

    @Test
    void testRefusesANameInUse() {
        assertThatThrownBy(() -> nodeNames.add("slack_3")).hasMessage("the name 'slack_3' is already used");
        assertThatThrownBy(() -> nodeNames.add("trigger_1")).hasMessage("the name 'trigger_1' is already used");

        nodeNames.add("slack_4");

        assertThatThrownBy(() -> nodeNames.add("slack_4")).hasMessage("the name 'slack_4' is already used");
        assertThat(nodeNames.next("slack")).isEqualTo("slack_5");
    }

    @Test
    void testDoesNotGiveTheNumberOfAFreedNameAgain() {
        nodeNames.free(List.of("slack_3"));

        assertThat(nodeNames.next("slack")).isEqualTo("slack_4");

        nodeNames.add("slack_3");
    }
}
