/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.facade;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob;
import com.bytechef.ee.platform.apiconnector.configuration.dto.ApiConnectorDTO;
import com.bytechef.ee.platform.apiconnector.configuration.dto.GenerateSpecificationRequestDTO;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ApiConnectorFacade {

    boolean cancelGenerationJob(String jobId);

    ApiConnector createApiConnector(String componentName, @Nullable String icon, String specification);

    void deleteApiConnector(long id);

    ApiConnector enableApiConnector(long id, boolean enable);

    Optional<ApiConnectorGenerationJob> fetchGenerationJob(String jobId);

    String generateSpecification(GenerateSpecificationRequestDTO generateSpecificationRequestDTO);

    ApiConnectorDTO getApiConnector(long id);

    List<ApiConnectorDTO> getApiConnectors();

    ApiConnector importOpenApiSpecification(
        String componentName, @Nullable String icon, String specification, @Nullable Integer version);

    ApiConnectorGenerationJob startGenerateFromDocumentationPreview(
        String documentationUrl, @Nullable String userPrompt);

    ApiConnector updateApiConnector(
        long id, @Nullable String componentName, @Nullable String title, @Nullable String description,
        @Nullable String icon, @Nullable Integer version);

    ApiConnector updateApiConnector(
        long id, @Nullable String componentName, @Nullable String icon, String specification,
        @Nullable Integer version);
}
