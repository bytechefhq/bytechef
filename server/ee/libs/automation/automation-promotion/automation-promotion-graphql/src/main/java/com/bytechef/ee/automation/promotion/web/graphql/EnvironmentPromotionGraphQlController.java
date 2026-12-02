/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.web.graphql;

import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.dto.PromotionLinkCandidate;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.facade.EnvironmentPromotionFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
public class EnvironmentPromotionGraphQlController {

    private final EnvironmentPromotionFacade environmentPromotionFacade;

    @SuppressFBWarnings("EI")
    public EnvironmentPromotionGraphQlController(EnvironmentPromotionFacade environmentPromotionFacade) {
        this.environmentPromotionFacade = environmentPromotionFacade;
    }

    @QueryMapping
    public EnvironmentPromotionPreviewModel environmentPromotionPreview(
        @Argument String resourceType, @Argument long sourceId, @Argument long sourceEnvironmentId,
        @Argument long targetEnvironmentId, @Argument @Nullable List<PromotionParameterInput> parameters) {

        EnvironmentPromotionPreview preview = environmentPromotionFacade.preview(
            resourceType, sourceId, sourceEnvironmentId, targetEnvironmentId, toParameters(parameters));

        List<PromotionLinkCandidate> linkCandidates = List.of();

        if (preview.existingTargetId() == null) {
            linkCandidates = environmentPromotionFacade.linkCandidates(
                resourceType, sourceId, sourceEnvironmentId, targetEnvironmentId);
        }

        return toModel(preview, linkCandidates);
    }

    @MutationMapping
    public boolean linkEnvironmentPromotionTarget(@Argument LinkEnvironmentPromotionTargetInput input) {
        environmentPromotionFacade.link(
            input.resourceType(), input.sourceId(), input.sourceEnvironmentId(), input.targetId());

        return true;
    }

    @MutationMapping
    public EnvironmentPromotionResult promoteToEnvironment(@Argument PromoteToEnvironmentInput input) {
        Map<Long, Long> connectionMappings = new HashMap<>();

        for (PromotionConnectionMappingInput mapping : input.connectionMappings()) {
            connectionMappings.put(mapping.sourceConnectionId(), mapping.targetConnectionId());
        }

        return environmentPromotionFacade.promote(
            input.resourceType(), input.sourceId(), input.sourceEnvironmentId(), input.targetEnvironmentId(),
            connectionMappings, input.expectedDestructiveChangesHash(), toParameters(input.parameters()));
    }

    private static Map<String, String> toParameters(@Nullable List<PromotionParameterInput> parameterInputs) {
        if (parameterInputs == null) {
            return Map.of();
        }

        Map<String, String> parameters = new LinkedHashMap<>();

        for (PromotionParameterInput parameterInput : parameterInputs) {
            String key = parameterInput.key();

            if (parameters.putIfAbsent(key, parameterInput.value()) != null) {
                throw new ConfigurationException(
                    "Promotion parameter '%s' is given more than once".formatted(key),
                    EnvironmentPromotionErrorType.PARAMETER_DUPLICATED);
            }
        }

        return parameters;
    }

    private static EnvironmentPromotionPreviewModel toModel(
        EnvironmentPromotionPreview preview, List<PromotionLinkCandidate> linkCandidates) {

        Environment sourceEnvironment = preview.sourceEnvironment();
        Environment targetEnvironment = preview.targetEnvironment();

        return new EnvironmentPromotionPreviewModel(
            preview.resourceType(), preview.sourceId(), sourceEnvironment.ordinal(), targetEnvironment.ordinal(),
            preview.existingTargetId(), preview.existingTargetName(), preview.connections(), preview.changes(),
            preview.destructiveChangesHash(), linkCandidates, preview.warnings());
    }

    record PromoteToEnvironmentInput(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        List<PromotionConnectionMappingInput> connectionMappings, @Nullable String expectedDestructiveChangesHash,
        @Nullable List<PromotionParameterInput> parameters) {
    }

    record PromotionParameterInput(String key, String value) {
    }

    record PromotionConnectionMappingInput(long sourceConnectionId, long targetConnectionId) {
    }

    record LinkEnvironmentPromotionTargetInput(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetId) {
    }

    record EnvironmentPromotionPreviewModel(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        @Nullable Long existingTargetId, @Nullable String existingTargetName,
        List<PromotionConnectionMapping> connections, List<PromotionChange> changes, String destructiveChangesHash,
        List<PromotionLinkCandidate> linkCandidates, List<String> warnings) {
    }
}
