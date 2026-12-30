/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.service;

import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.exception.WorkspaceGuardrailsErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class WorkspaceGuardrailsSettingsServiceImpl implements WorkspaceGuardrailsSettingsService {

    private static final String BLOCKED_TERMS = "blockedTerms";
    private static final String BLOCKING_MODE = "blockingMode";
    private static final String REDACT_PII = "redactPii";
    private static final String REDACT_SECRETS = "redactSecrets";
    private static final String SCAN_RESPONSES = "scanResponses";

    private final PropertyService propertyService;

    @SuppressFBWarnings("EI2")
    public WorkspaceGuardrailsSettingsServiceImpl(PropertyService propertyService) {
        this.propertyService = propertyService;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkspaceGuardrailsSettings> fetchWorkspaceGuardrailsSettings(long workspaceId) {
        return propertyService
            .fetchProperty(WorkspaceGuardrailsSettings.PROPERTY_KEY, Property.Scope.WORKSPACE, workspaceId)
            .map(property -> toSettings(property.getValue()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceGuardrailsSettings> getWorkspaceGuardrailsSettings() {
        List<Property> properties = propertyService.getProperties(
            List.of(WorkspaceGuardrailsSettings.PROPERTY_KEY), Property.Scope.WORKSPACE, null);

        return properties.stream()
            .map(property -> toSettings(property.getValue()))
            .toList();
    }

    @Override
    public WorkspaceGuardrailsSettings saveWorkspaceGuardrailsSettings(
        long workspaceId, WorkspaceGuardrailsSettings settings) {

        List<String> blockedTerms = normalizeBlockedTerms(settings.blockedTerms());
        BlockingMode blockingMode = settings.blockingMode();

        propertyService.save(
            WorkspaceGuardrailsSettings.PROPERTY_KEY,
            Map.of(
                REDACT_PII, settings.redactPii(), REDACT_SECRETS, settings.redactSecrets(), SCAN_RESPONSES,
                settings.scanResponses(), BLOCKED_TERMS, blockedTerms, BLOCKING_MODE, blockingMode.name()),
            Property.Scope.WORKSPACE, workspaceId);

        return new WorkspaceGuardrailsSettings(
            settings.redactPii(), settings.redactSecrets(), settings.scanResponses(), blockedTerms, blockingMode);
    }

    private static List<String> normalizeBlockedTerms(List<String> blockedTerms) {
        List<String> normalizedBlockedTerms = blockedTerms.stream()
            .map(String::strip)
            .filter(blockedTerm -> !blockedTerm.isEmpty())
            .distinct()
            .toList();

        if (normalizedBlockedTerms.size() > WorkspaceGuardrailsSettings.MAX_BLOCKED_TERMS) {
            throw new ConfigurationException(
                "There can be at most %d blocked terms".formatted(WorkspaceGuardrailsSettings.MAX_BLOCKED_TERMS),
                WorkspaceGuardrailsErrorType.TOO_MANY_BLOCKED_TERMS);
        }

        for (String blockedTerm : normalizedBlockedTerms) {
            if (blockedTerm.length() > WorkspaceGuardrailsSettings.MAX_BLOCKED_TERM_LENGTH) {
                throw new ConfigurationException(
                    "A blocked term can have at most %d characters".formatted(
                        WorkspaceGuardrailsSettings.MAX_BLOCKED_TERM_LENGTH),
                    WorkspaceGuardrailsErrorType.BLOCKED_TERM_TOO_LONG);
            }
        }

        return normalizedBlockedTerms;
    }

    private static WorkspaceGuardrailsSettings toSettings(Map<String, ?> value) {
        List<String> blockedTerms = ((List<?>) value.get(BLOCKED_TERMS)).stream()
            .map(String.class::cast)
            .toList();

        return new WorkspaceGuardrailsSettings(
            (Boolean) value.get(REDACT_PII), (Boolean) value.get(REDACT_SECRETS), (Boolean) value.get(SCAN_RESPONSES),
            blockedTerms, BlockingMode.valueOf((String) value.get(BLOCKING_MODE)));
    }
}
