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

package com.bytechef.platform.ai.tool;

import com.bytechef.ai.tool.ReportProblemToolCallbacks;
import com.bytechef.config.ApplicationProperties;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ReportProblemToolCallbackProvider implements ReportProblemToolCallbacks {

    private static final String GITHUB_URL_PREFIX = "https://github.com/";

    private final ApplicationProperties applicationProperties;
    private final ObjectProvider<BuildProperties> buildPropertiesProvider;
    private final String reportBugUrl;

    @SuppressFBWarnings("EI")
    public ReportProblemToolCallbackProvider(
        ApplicationProperties applicationProperties, ObjectProvider<BuildProperties> buildPropertiesProvider,
        @Value("${docs.report-bug-url:}") String reportBugUrl) {

        this.applicationProperties = applicationProperties;
        this.buildPropertiesProvider = buildPropertiesProvider;
        this.reportBugUrl = StringUtils.removeEnd(reportBugUrl, "/");
    }

    @Override
    public List<ToolCallback> getToolCallbacks() {
        return createToolCallbacks(false);
    }

    public List<ToolCallback> getLinkToolCallbacks() {
        return createToolCallbacks(true);
    }

    private List<ToolCallback> createToolCallbacks(boolean linkReturned) {
        if (!reportBugUrl.startsWith(GITHUB_URL_PREFIX)) {
            return List.of();
        }

        ApplicationProperties.Edition edition = applicationProperties.getEdition();

        return List.of(
            ToolCallbacks.from(new ReportProblemTools(edition.name(), fetchVersion(), reportBugUrl, linkReturned)));
    }

    private @Nullable String fetchVersion() {
        BuildProperties buildProperties = buildPropertiesProvider.getIfAvailable();

        return buildProperties == null ? null : buildProperties.get("image.version");
    }
}
