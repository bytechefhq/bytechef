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

package com.bytechef.automation.configuration.tool;

import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.platform.workflow.validator.outline.WorkflowOutline;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
public class WorkflowOutlineRenderer {

    private static final Logger log = LoggerFactory.getLogger(WorkflowOutlineRenderer.class);

    private static final String CHECK_FAILED = "not checked for errors: the check failed";
    private static final String CHECK_FAILED_ADVICE = ", call checkWorkflow to see why";
    private static final String NO_ENVIRONMENT = "not checked for errors: no environment is set";
    private static final String NO_ENVIRONMENT_ADVICE = ", call checkWorkflow with an environment";

    private final boolean checkWorkflowAvailable;
    private final ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider;

    @SuppressFBWarnings("EI")
    public WorkflowOutlineRenderer(ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider) {
        this(persistedWorkflowCheckerProvider, true);
    }

    @SuppressFBWarnings("EI")
    public WorkflowOutlineRenderer(
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider, boolean checkWorkflowAvailable) {

        this.checkWorkflowAvailable = checkWorkflowAvailable;
        this.persistedWorkflowCheckerProvider = persistedWorkflowCheckerProvider;
    }

    public String render(String workflowId, String definition, int version) {
        PersistedWorkflowChecker persistedWorkflowChecker = persistedWorkflowCheckerProvider.getIfAvailable();

        if (persistedWorkflowChecker == null) {
            return WorkflowOutline.render(definition, version, Map.of(), Map.of());
        }

        Map<String, List<String>> errorsByNode;
        Map<String, List<String>> warningsByNode;

        try {
            errorsByNode = messagesByNode(persistedWorkflowChecker.check(workflowId));
            warningsByNode = messagesByNode(persistedWorkflowChecker.checkWarnings(workflowId));
        } catch (UnknownEnvironmentException exception) {
            log.debug("The outline of workflow {} is not checked: no environment is set", workflowId, exception);

            return renderUnchecked(definition, version, NO_ENVIRONMENT, NO_ENVIRONMENT_ADVICE);
        } catch (RuntimeException exception) {
            log.warn("The outline of workflow {} is not checked: the check failed", workflowId, exception);

            return renderUnchecked(definition, version, CHECK_FAILED, CHECK_FAILED_ADVICE);
        }

        return WorkflowOutline.render(definition, version, errorsByNode, warningsByNode);
    }

    private static Map<String, List<String>> messagesByNode(List<PersistedWorkflowChecker.Issue> issues) {
        Map<String, List<String>> messagesByNode = new HashMap<>();

        for (PersistedWorkflowChecker.Issue issue : issues) {
            String nodeName = issue.nodeName();

            if (nodeName != null) {
                messagesByNode.computeIfAbsent(nodeName, key -> new ArrayList<>())
                    .add(issue.message());
            }
        }

        return messagesByNode;
    }

    private String renderUnchecked(String definition, int version, String reason, String advice) {
        return WorkflowOutline.render(definition, version, Map.of(), Map.of()) + "\n" + reason +
            (checkWorkflowAvailable ? advice : "");
    }
}
