/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.service;

import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import com.bytechef.ee.platform.ai.workspaceprompt.exception.WorkspaceSystemPromptErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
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
public class WorkspaceSystemPromptServiceImpl implements WorkspaceSystemPromptService {

    private static final String PROMPT = "prompt";

    private final PropertyService propertyService;

    @SuppressFBWarnings("EI2")
    public WorkspaceSystemPromptServiceImpl(PropertyService propertyService) {
        this.propertyService = propertyService;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkspaceSystemPrompt> fetchWorkspaceSystemPrompt(long workspaceId) {
        return propertyService
            .fetchProperty(WorkspaceSystemPrompt.PROPERTY_KEY, Property.Scope.WORKSPACE, workspaceId)
            .map(Property::getValue)
            .map(value -> (String) value.get(PROMPT))
            .filter(prompt -> !prompt.isBlank())
            .map(prompt -> new WorkspaceSystemPrompt(workspaceId, prompt));
    }

    @Override
    public Optional<WorkspaceSystemPrompt> saveWorkspaceSystemPrompt(long workspaceId, @Nullable String prompt) {
        String strippedPrompt = prompt == null ? "" : prompt.strip();

        if (strippedPrompt.isEmpty()) {
            propertyService.delete(WorkspaceSystemPrompt.PROPERTY_KEY, Property.Scope.WORKSPACE, workspaceId);

            return Optional.empty();
        }

        if (strippedPrompt.length() > WorkspaceSystemPrompt.MAX_LENGTH) {
            throw new ConfigurationException(
                "The system prompt can have at most %d characters".formatted(WorkspaceSystemPrompt.MAX_LENGTH),
                WorkspaceSystemPromptErrorType.PROMPT_TOO_LONG);
        }

        propertyService.save(
            WorkspaceSystemPrompt.PROPERTY_KEY, Map.of(PROMPT, strippedPrompt), Property.Scope.WORKSPACE, workspaceId);

        return Optional.of(new WorkspaceSystemPrompt(workspaceId, strippedPrompt));
    }
}
