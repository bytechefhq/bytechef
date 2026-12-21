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

package com.bytechef.platform.workflow.validator.outline;

/**
 * @author Ivica Cardic
 */
final class OutlineFixtures {

    static final String SPEC_EXAMPLE =
        """
            {
                "label": "Lead to Slack",
                "inputs": [{"name": "email", "type": "string", "required": true}, {"name": "limit", "type": "integer"}],
                "triggers": [{"name": "trigger_1", "type": "hubspot/v1/newContact", "parameters": {"list": "a"}}],
                "tasks": [
                    {
                        "name": "condition_1", "type": "condition/v1",
                        "parameters": {
                            "conditions": [],
                            "caseTrue": [{"name": "slack_1", "type": "slack/v1/sendChannelMessage", "parameters": {"text": "hi"}}],
                            "caseFalse": [{"name": "gmail_1", "type": "gmail/v1/sendEmail"}]
                        }
                    },
                    {
                        "name": "aiAgent_1", "type": "aiAgent/v1/chat",
                        "clusterElements": {
                            "model": {"name": "openAiModel_1", "type": "openAi/v1/model"},
                            "tools": [{"name": "slack_2", "type": "slack/v1/sendChannelMessage"}]
                        }
                    }
                ]
            }
            """;

    private OutlineFixtures() {
    }
}
