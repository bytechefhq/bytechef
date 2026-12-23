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

package com.bytechef.automation.workflow.execution.web.rest;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.workflow.execution.web.rest.model.TriggerFormModel;
import com.bytechef.commons.util.HtmlSanitizerUtils;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.springframework.core.convert.ConversionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ivica Cardic
 */
@RestController("com.bytechef.automation.workflow.execution.web.rest.TriggerFormApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/internal")
@ConditionalOnCoordinator
public class TriggerFormApiController implements TriggerFormApi {

    private final ConversionService conversionService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public TriggerFormApiController(
        ConversionService conversionService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.conversionService = conversionService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    public ResponseEntity<TriggerFormModel> getTriggerForm(String id) {
        WorkflowExecutionId workflowExecutionId;

        try {
            workflowExecutionId = WorkflowExecutionId.parse(id);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid id: " + id, e);
        }

        String currentTenantId = TenantContext.getCurrentTenantId();

        try {
            // The page is public, so there is no session to take the tenant from: it comes from the id, as for the
            // webhook that receives the submitted form.
            TenantContext.setCurrentTenantId(workflowExecutionId.getTenantId());

            String workflowId = projectWorkflowService.getProjectWorkflowWorkflowId(
                workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());

            Workflow workflow = workflowService.getWorkflow(workflowId);

            List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);

            for (WorkflowTrigger workflowTrigger : workflowTriggers) {
                if (Objects.equals(workflowTrigger.getName(), workflowExecutionId.getTriggerName()) &&
                    !workflowTrigger.isEnabled()) {

                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Trigger is disabled: " + id);
                }
            }

            Map<String, Object> parameters = getParameters(workflowExecutionId, workflowId, workflowTriggers);

            return ResponseEntity.ok(conversionService.convert(parameters, TriggerFormModel.class));
        } finally {
            TenantContext.setCurrentTenantId(currentTenantId);
        }
    }

    private static Map<String, Object> getParameters(
        WorkflowExecutionId workflowExecutionId, String workflowId, List<WorkflowTrigger> workflowTriggers) {

        String triggerName = workflowExecutionId.getTriggerName();

        WorkflowTrigger workflowTrigger = getWorkflowTrigger(workflowId, workflowTriggers, triggerName);

        Map<String, Object> parameters = new HashMap<>(workflowTrigger.getParameters());

        if (parameters.containsKey("customFormStyling")) {
            parameters.put(
                "customFormStyling", HtmlSanitizerUtils.sanitizeCss((String) parameters.get("customFormStyling")));
        }

        return parameters;
    }

    private static @NonNull WorkflowTrigger getWorkflowTrigger(
        String workflowId, List<WorkflowTrigger> workflowTriggers, String triggerName) {

        WorkflowTrigger workflowTrigger = null;

        for (WorkflowTrigger curWorkflowTrigger : workflowTriggers) {
            if (triggerName != null && triggerName.equals(curWorkflowTrigger.getName())) {
                workflowTrigger = curWorkflowTrigger;

                break;
            }
        }

        if (workflowTrigger == null) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Workflow does not contain trigger: " + triggerName + " for workflowId: " + workflowId);
        }

        return workflowTrigger;
    }
}
