/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.exception;

import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class WorkspaceSystemPromptErrorType extends AbstractErrorType {

    public static final WorkspaceSystemPromptErrorType PROMPT_TOO_LONG = new WorkspaceSystemPromptErrorType(100);

    private WorkspaceSystemPromptErrorType(int errorKey) {
        super(WorkspaceSystemPrompt.class, errorKey);
    }
}
