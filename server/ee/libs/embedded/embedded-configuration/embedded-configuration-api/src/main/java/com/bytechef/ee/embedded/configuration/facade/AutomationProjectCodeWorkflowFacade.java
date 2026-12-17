/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowSourceDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowStateDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AutomationProjectCodeWorkflowFacade {

    long createEmptyCodeWorkflow(
        String name, Language language, @Nullable String description, @Nullable String category,
        @Nullable List<String> tags, @Nullable String permissionExpression);

    AutomationProjectCodeWorkflowSourceDTO getCodeWorkflowSource(long automationProjectId);

    Optional<AutomationProjectCodeWorkflowStateDTO> getCodeWorkflowState(long automationProjectId);

    List<AutomationProjectDTO> getPublishedProjects();

    List<String> save(byte[] bytes, Language language, Environment environment, boolean release);

    void updateCodeWorkflowSource(long automationProjectId, String content);
}
