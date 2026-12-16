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

package com.bytechef.platform.workflow.execution.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.workflow.execution.facade.ApprovalFormFacade;
import com.bytechef.platform.workflow.execution.web.rest.model.ApprovalFormModel;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.ConversionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ivica Cardic
 */
@RestController("com.bytechef.platform.workflow.execution.web.rest.ApprovalFormApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.platform:}/internal")
@ConditionalOnCoordinator
public class ApprovalFormApiController implements ApprovalFormApi {

    private static final Logger log = LoggerFactory.getLogger(ApprovalFormApiController.class);

    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "This approval is still open, but the run is waiting for another step first.";

    private final ApprovalFormFacade approvalFormFacade;
    private final ConversionService conversionService;

    @SuppressFBWarnings("EI")
    public ApprovalFormApiController(ApprovalFormFacade approvalFormFacade, ConversionService conversionService) {
        this.approvalFormFacade = approvalFormFacade;
        this.conversionService = conversionService;
    }

    @Override
    public ResponseEntity<ApprovalFormModel> getApprovalForm(String id) {
        Optional<Map<String, ?>> approvalFormOptional;
        boolean queued;

        try {
            approvalFormOptional = approvalFormFacade.fetchApprovalForm(id);

            queued = approvalFormOptional.isEmpty() && approvalFormFacade.isQueued(id);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid id: " + id, exception);
        } catch (RuntimeException exception) {
            log.error("Unable to load the approval form", exception);

            throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR, "Unable to load the approval form.", exception);
        }

        if (queued) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, WAITING_FOR_ANOTHER_STEP_TEXT);
        }

        Map<String, ?> approvalForm = approvalFormOptional.orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Approval form is no longer available."));

        return ResponseEntity.ok(conversionService.convert(approvalForm, ApprovalFormModel.class));
    }
}
