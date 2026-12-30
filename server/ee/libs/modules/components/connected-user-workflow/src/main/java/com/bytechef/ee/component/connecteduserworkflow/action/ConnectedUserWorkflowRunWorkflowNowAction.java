/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow.action;

import static com.bytechef.component.definition.ComponentDsl.action;

import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowProperties;
import com.bytechef.ee.component.connecteduserworkflow.util.ConnectedUserWorkflowResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowFacade;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserWorkflowRunWorkflowNowAction {

    private final ConnectedUserWorkflowResolver connectedUserWorkflowResolver;
    private final ObjectProvider<PrincipalJobFacade> principalJobFacadeProvider;

    @SuppressFBWarnings("EI")
    private ConnectedUserWorkflowRunWorkflowNowAction(
        ConnectedUserWorkflowResolver connectedUserWorkflowResolver,
        ObjectProvider<PrincipalJobFacade> principalJobFacadeProvider) {

        this.connectedUserWorkflowResolver = connectedUserWorkflowResolver;
        this.principalJobFacadeProvider = principalJobFacadeProvider;
    }

    public static ModifiableActionDefinition of(
        ConnectedUserWorkflowResolver connectedUserWorkflowResolver,
        ObjectProvider<PrincipalJobFacade> principalJobFacadeProvider) {

        ConnectedUserWorkflowRunWorkflowNowAction runWorkflowNowAction = new ConnectedUserWorkflowRunWorkflowNowAction(
            connectedUserWorkflowResolver, principalJobFacadeProvider);

        return action("runWorkflowNow")
            .title("Run Workflow Now")
            .description("Runs one of the user's workflows once, right now. Its final step receives the result.")
            .properties(
                ConnectedUserWorkflowProperties
                    .withConnectedUserWorkflowTarget(ConnectedUserWorkflowProperties.workflowUuid()))
            .perform(runWorkflowNowAction::perform);
    }

    private static void createJob(
        PrincipalJobFacade principalJobFacade, JobParametersDTO jobParametersDTO, long projectDeploymentId) {

        try {
            AutomationAuthorizationContext.callSkippingChecks(
                () -> principalJobFacade.createJob(
                    jobParametersDTO, projectDeploymentId, PlatformType.AUTOMATION, JobStartSource.AGENT));
        } catch (RuntimeException | Error exception) {
            throw exception;
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {
        ConnectedUserRun connectedUserRun = connectedUserWorkflowResolver.resolveRun(
            (ActionContextAware) actionContext);

        ConnectedUserWorkflowFacade connectedUserWorkflowFacade =
            connectedUserWorkflowResolver.getConnectedUserWorkflowFacade();

        ConnectedUserWorkflowRunTarget connectedUserWorkflowRunTarget = connectedUserWorkflowFacade.getRunTarget(
            connectedUserRun, ConnectedUserWorkflowProperties.getConnectedUserWorkflowTarget(inputParameters),
            inputParameters.getRequiredString(ConnectedUserWorkflowProperties.WORKFLOW_UUID));

        String missingConnectionComponentName = connectedUserWorkflowRunTarget.missingConnectionComponentName();

        if (missingConnectionComponentName != null) {
            return Map.of(
                "message",
                "The " + missingConnectionComponentName + " connection is not set for this workflow. " +
                    "Ask the user to connect " + missingConnectionComponentName + ", then try again.");
        }

        PrincipalJobFacade principalJobFacade = principalJobFacadeProvider.getObject();

        JobParametersDTO jobParametersDTO = new JobParametersDTO(
            connectedUserWorkflowRunTarget.workflowId(), new HashMap<>(connectedUserWorkflowRunTarget.inputs()));

        createJob(principalJobFacade, jobParametersDTO, connectedUserWorkflowRunTarget.projectDeploymentId());

        return Map.of("message", "Running it now. Its final step receives the result.");
    }
}
