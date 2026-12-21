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

package com.bytechef.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.dto.OrganizationTemplateContentDTO;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
final class OrganizationTemplateHelper {

    private OrganizationTemplateHelper() {
    }

    static OrganizationTemplateContentDTO getOrganizationTemplateContent(
        ObjectProvider<OrganizationTemplateReader> organizationTemplateReaderProvider, String id, TemplateType type) {

        OrganizationTemplateReader organizationTemplateReader = organizationTemplateReaderProvider.getIfAvailable();

        if (organizationTemplateReader == null) {
            throw new ConfigurationException(
                "Organization templates are not available", ProjectErrorType.ORGANIZATION_TEMPLATES_NOT_AVAILABLE);
        }

        return fetchUuid(id)
            .flatMap(uuid -> organizationTemplateReader.fetchOrganizationTemplateContent(uuid, type))
            .orElseThrow(() -> new NotFoundException(
                "Organization template id=%s not found".formatted(id),
                ProjectErrorType.ORGANIZATION_TEMPLATE_NOT_FOUND));
    }

    private static Optional<UUID> fetchUuid(String id) {
        try {
            return Optional.of(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
