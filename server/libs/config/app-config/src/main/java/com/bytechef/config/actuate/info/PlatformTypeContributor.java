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

package com.bytechef.config.actuate.info;

import com.bytechef.config.ApplicationProperties;
import java.util.Map;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.stereotype.Component;

/**
 * Tells the client which parts of the platform are enabled.
 *
 * @author Ivica Cardic
 */
@Component
public class PlatformTypeContributor implements InfoContributor {

    private final boolean automationEnabled;
    private final boolean embeddedEnabled;

    public PlatformTypeContributor(ApplicationProperties applicationProperties) {
        ApplicationProperties.Automation automation = applicationProperties.getAutomation();
        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        this.automationEnabled = automation.isEnabled();
        this.embeddedEnabled = embedded.isEnabled();
    }

    @Override
    public void contribute(Info.Builder builder) {
        builder.withDetail(
            "platformType", Map.of("automationEnabled", automationEnabled, "embeddedEnabled", embeddedEnabled));
    }
}
