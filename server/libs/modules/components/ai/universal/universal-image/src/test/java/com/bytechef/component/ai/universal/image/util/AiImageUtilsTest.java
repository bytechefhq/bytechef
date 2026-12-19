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

package com.bytechef.component.ai.universal.image.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.Option;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.configuration.service.PropertyService;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AiImageUtilsTest {

    @Test
    void testGetProviderOptionsListsOnlySupportedProvidersWithANonBlankApiKey() {
        ApplicationProperties.Ai.Provider aiProvider = new ApplicationProperties.Ai.Provider();

        ApplicationProperties.Ai.Provider.Anthropic anthropic = aiProvider.getAnthropic();

        anthropic.setApiKey("anthropic-api-key");

        ApplicationProperties.Ai.Provider.OpenAi openAi = aiProvider.getOpenAi();

        openAi.setApiKey(" ");

        ApplicationProperties.Ai.Provider.Stability stability = aiProvider.getStability();

        stability.setApiKey("stability-api-key");

        List<? extends Option<String>> options = AiImageUtils.getProviderOptions(
            aiProvider, mock(PropertyService.class), 1L);

        assertThat(options).extracting(Option::getValue)
            .containsExactly("STABILITY");
    }
}
