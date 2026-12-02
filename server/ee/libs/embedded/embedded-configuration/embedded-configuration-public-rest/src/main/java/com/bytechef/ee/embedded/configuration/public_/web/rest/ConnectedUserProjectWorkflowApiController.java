/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.public_.web.rest;

import com.bytechef.atlas.configuration.exception.WorkflowErrorType;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserProjectWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowExecutionDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowExecutionPageDTO;
import com.bytechef.ee.embedded.configuration.exception.AutomationTemplateNotVisibleException;
import com.bytechef.ee.embedded.configuration.exception.CodeWorkflowNotCopyableException;
import com.bytechef.ee.embedded.configuration.exception.ConnectionNotEntitledException;
import com.bytechef.ee.embedded.configuration.exception.InvalidWorkflowException;
import com.bytechef.ee.embedded.configuration.exception.MissingConnectionException;
import com.bytechef.ee.embedded.configuration.exception.MissingInputException;
import com.bytechef.ee.embedded.configuration.exception.ProvidedValueLockedException;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserComponentInputFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowExecutionFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.public_.web.rest.converter.CaseInsensitiveEnumPropertyEditorSupport;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.AutomationComponentInputOptionsRequestModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.ConnectedUserProjectWorkflowModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.ConnectedUserWorkflowExecutionModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.ConnectedUserWorkflowExecutionPageModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.CreateFrontendProjectWorkflowFromPromptRequestModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.CreateFrontendProjectWorkflowRequestModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.EnableConnectedUserWorkflowResponseModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.OptionModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.ProvisionWorkflowReferenceRequestModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.PublishFrontendProjectWorkflowRequestModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.UpdateFrontendWorkflowConfigurationConnectionRequestModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.UpdateWorkflowInputsRequestModel;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentications;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.ConversionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController(" com.bytechef.ee.embedded.configuration.public_.web.rest.WorkflowApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.embedded:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ConnectedUserProjectWorkflowApiController implements ConnectedUserProjectWorkflowApi {
    private static final Logger log = LoggerFactory.getLogger(ConnectedUserProjectWorkflowApiController.class);

    private final ConnectedUserWorkflowExecutionFacade connectedUserWorkflowExecutionFacade;
    private final ConnectedUserComponentInputFacade connectedUserComponentInputFacade;
    private final ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade;
    private final ConnectedUserProjectFacade connectedUserProjectFacade;
    private final ConversionService conversionService;
    private final EnvironmentService environmentService;
    private final McpAutomationWorkflowFacade mcpAutomationWorkflowFacade;

    @SuppressFBWarnings("EI")
    public ConnectedUserProjectWorkflowApiController(
        ConnectedUserWorkflowExecutionFacade connectedUserWorkflowExecutionFacade,
        ConnectedUserComponentInputFacade connectedUserComponentInputFacade,
        ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade,
        ConnectedUserProjectFacade connectedUserProjectFacade, ConversionService conversionService,
        EnvironmentService environmentService, McpAutomationWorkflowFacade mcpAutomationWorkflowFacade) {
        this.connectedUserWorkflowExecutionFacade = connectedUserWorkflowExecutionFacade;
        this.connectedUserComponentInputFacade = connectedUserComponentInputFacade;
        this.connectedUserWorkflowReferenceFacade = connectedUserWorkflowReferenceFacade;
        this.connectedUserProjectFacade = connectedUserProjectFacade;
        this.conversionService = conversionService;
        this.environmentService = environmentService;
        this.mcpAutomationWorkflowFacade = mcpAutomationWorkflowFacade;
    }

    @Override
    @CrossOrigin
    public ResponseEntity<String> createFrontendProjectWorkflow(
        CreateFrontendProjectWorkflowRequestModel createFrontendProjectWorkflowRequestModel,
        EnvironmentModel xEnvironment) {
        return workflowUuidResponse(
            connectedUserProjectFacade.createProjectWorkflow(
                ConnectedUserAuthentications.getCurrentExternalUserId(),
                createFrontendProjectWorkflowRequestModel.getDefinition(), getEnvironment(xEnvironment)));
    }

    @Override
    public ResponseEntity<String> createProjectWorkflow(
        String externalUserId, CreateFrontendProjectWorkflowRequestModel createFrontendProjectWorkflowRequestModel,
        EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        return workflowUuidResponse(
            connectedUserProjectFacade.createProjectWorkflow(
                externalUserId,
                createFrontendProjectWorkflowRequestModel.getDefinition(), getEnvironment(xEnvironment)));
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Void> deleteFrontendProjectWorkflow(
        String workflowUuid, EnvironmentModel xEnvironment) {
        connectedUserProjectFacade.deleteProjectWorkflow(
            ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid,
            getEnvironment(xEnvironment));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> deleteProjectWorkflow(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        connectedUserProjectFacade.deleteProjectWorkflow(
            externalUserId, workflowUuid, getEnvironment(xEnvironment));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> disableFrontendProjectWorkflow(
        String workflowUuid, EnvironmentModel xEnvironment) {
        return doDisableProjectWorkflow(
            ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid, xEnvironment);
    }

    @Override
    public ResponseEntity<Void> disableProjectWorkflow(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        return doDisableProjectWorkflow(externalUserId, workflowUuid, xEnvironment);
    }

    @Override
    @CrossOrigin
    public ResponseEntity<EnableConnectedUserWorkflowResponseModel> enableFrontendProjectWorkflow(
        String workflowUuid, EnvironmentModel xEnvironment) {
        return doEnableProjectWorkflow(
            ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid, xEnvironment);
    }

    @Override
    public ResponseEntity<EnableConnectedUserWorkflowResponseModel> enableProjectWorkflow(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        return doEnableProjectWorkflow(
            externalUserId, workflowUuid, xEnvironment);
    }

    private ResponseEntity<EnableConnectedUserWorkflowResponseModel> doEnableProjectWorkflow(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment) {
        String attentionReason = connectedUserProjectFacade.enableProjectWorkflow(
            externalUserId, workflowUuid, true, (long) getEnvironment(xEnvironment).ordinal());

        EnableConnectedUserWorkflowResponseModel enableConnectedUserWorkflowResponseModel =
            new EnableConnectedUserWorkflowResponseModel(true);

        enableConnectedUserWorkflowResponseModel.setAttentionReason(attentionReason);

        return ResponseEntity.ok(enableConnectedUserWorkflowResponseModel);
    }

    private ResponseEntity<Void> doDisableProjectWorkflow(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment) {
        connectedUserProjectFacade.enableProjectWorkflow(
            externalUserId, workflowUuid, false, (long) getEnvironment(xEnvironment).ordinal());

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    @CrossOrigin
    public ResponseEntity<ConnectedUserWorkflowExecutionPageModel> getFrontendProjectWorkflowExecutions(
        String workflowUuid, EnvironmentModel xEnvironment, Integer page) {

        ConnectedUserWorkflowExecutionPageDTO workflowExecutionPageDTO;

        try {
            workflowExecutionPageDTO = connectedUserWorkflowExecutionFacade.getWorkflowExecutions(
                OptionalUtils.get(SecurityUtils.fetchCurrentUserLogin(), "User not found"),
                getEnvironment(xEnvironment), workflowUuid, page == null ? 0 : page);
        } catch (ConfigurationException configurationException) {
            if (configurationException.getErrorKey() != WorkflowErrorType.WORKFLOW_NOT_FOUND.getErrorKey()) {
                throw configurationException;
            }

            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .build();
        }

        List<ConnectedUserWorkflowExecutionDTO> workflowExecutionDTOs = workflowExecutionPageDTO.content();

        List<ConnectedUserWorkflowExecutionModel> executionModels = workflowExecutionDTOs.stream()
            .map(ConnectedUserProjectWorkflowApiController::toWorkflowExecutionModel)
            .toList();

        return ResponseEntity.ok(
            new ConnectedUserWorkflowExecutionPageModel(executionModels,
                workflowExecutionPageDTO.totalPages()));
    }

    @Override
    @CrossOrigin
    public ResponseEntity<ConnectedUserProjectWorkflowModel> getFrontendProjectWorkflow(
        String workflowUuid, EnvironmentModel xEnvironment) {
        return ResponseEntity.ok(
            toModel(
                connectedUserProjectFacade.getConnectedUserProjectWorkflow(
                    ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid,
                    (long) getEnvironment(xEnvironment).ordinal())));
    }

    @Override
    @CrossOrigin
    public ResponseEntity<List<ConnectedUserProjectWorkflowModel>> getFrontendProjectWorkflows(
        EnvironmentModel xEnvironment) {
        return ResponseEntity.ok(
            toModels(
                connectedUserProjectFacade.getConnectedUserProjectWorkflows(
                    ConnectedUserAuthentications.getCurrentExternalUserId(),
                    getEnvironment(xEnvironment))));
    }

    @Override
    public ResponseEntity<ConnectedUserProjectWorkflowModel> getProjectWorkflow(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        return ResponseEntity.ok(
            toModel(
                connectedUserProjectFacade.getConnectedUserProjectWorkflow(
                    externalUserId, workflowUuid, (long) getEnvironment(xEnvironment).ordinal())));
    }

    @Override
    public ResponseEntity<List<ConnectedUserProjectWorkflowModel>> getProjectWorkflows(
        String externalUserId, EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        return ResponseEntity.ok(
            toModels(
                connectedUserProjectFacade.getConnectedUserProjectWorkflows(
                    externalUserId, getEnvironment(xEnvironment))));
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Void> publishFrontendProjectWorkflow(
        String workflowUuid,
        PublishFrontendProjectWorkflowRequestModel publishFrontendProjectWorkflowRequestModel,
        EnvironmentModel xEnvironment) {
        connectedUserProjectFacade.publishProjectWorkflow(
            ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid,
            publishFrontendProjectWorkflowRequestModel.getDescription(), (long) getEnvironment(xEnvironment).ordinal());

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> publishProjectWorkflow(
        String externalUserId, String workflowUuid,
        PublishFrontendProjectWorkflowRequestModel publishFrontendProjectWorkflowRequestModel,
        EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        connectedUserProjectFacade.publishProjectWorkflow(
            externalUserId, workflowUuid,
            publishFrontendProjectWorkflowRequestModel.getDescription(), (long) getEnvironment(xEnvironment).ordinal());

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Void> updateFrontendProjectWorkflowInputs(
        String workflowUuid, UpdateWorkflowInputsRequestModel updateWorkflowInputsRequestModel,
        EnvironmentModel xEnvironment) {
        connectedUserProjectFacade.updateProjectWorkflowInputs(
            ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid,
            updateWorkflowInputsRequestModel.getInputs(), (long) getEnvironment(xEnvironment).ordinal());

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> updateProjectWorkflowInputs(
        String externalUserId, String workflowUuid, UpdateWorkflowInputsRequestModel updateWorkflowInputsRequestModel,
        EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        connectedUserProjectFacade.updateProjectWorkflowInputs(
            externalUserId, workflowUuid, updateWorkflowInputsRequestModel.getInputs(),
            (long) getEnvironment(xEnvironment).ordinal());

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Void> updateFrontendProjectWorkflow(
        String workflowUuid,
        CreateFrontendProjectWorkflowRequestModel createFrontendProjectWorkflowRequestModel,
        EnvironmentModel xEnvironment) {
        connectedUserProjectFacade.updateProjectWorkflow(
            ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid,
            createFrontendProjectWorkflowRequestModel.getDefinition(), getEnvironment(xEnvironment));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> updateFrontendWorkflowConfigurationConnection(
        String workflowUuid, String workflowNodeName, String componentName,
        UpdateFrontendWorkflowConfigurationConnectionRequestModel updateFrontendWorkflowConfigurationConnectionRequestModel,
        EnvironmentModel xEnvironment) {
        String externalUserId = ConnectedUserAuthentications.getCurrentExternalUserId();
        Environment environment = xEnvironment == null
            ? Environment.PRODUCTION : environmentService.getEnvironment(xEnvironment.name());

        connectedUserProjectFacade.updateWorkflowConfigurationConnection(
            externalUserId, workflowUuid, workflowNodeName, componentName,
            Objects.requireNonNull(updateFrontendWorkflowConfigurationConnectionRequestModel.getConnectionId()),
            environment);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> updateProjectWorkflow(
        String externalUserId, String workflowUuid,
        CreateFrontendProjectWorkflowRequestModel createFrontendProjectWorkflowRequestModel,
        EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        connectedUserProjectFacade.updateProjectWorkflow(
            externalUserId, workflowUuid,
            createFrontendProjectWorkflowRequestModel.getDefinition(), getEnvironment(xEnvironment));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> updateWorkflowConfigurationConnection(
        String externalUserId, String workflowUuid, String workflowNodeName, String componentName,
        UpdateFrontendWorkflowConfigurationConnectionRequestModel updateFrontendWorkflowConfigurationConnectionRequestModel,
        EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        Environment environment = xEnvironment == null
            ? Environment.PRODUCTION : environmentService.getEnvironment(xEnvironment.name());

        connectedUserProjectFacade.updateWorkflowConfigurationConnection(
            externalUserId, workflowUuid, workflowNodeName, componentName,
            Objects.requireNonNull(updateFrontendWorkflowConfigurationConnectionRequestModel.getConnectionId()),
            environment);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    @CrossOrigin
    public ResponseEntity<String> copyFrontendWorkflowTemplate(String workflowUuid, EnvironmentModel xEnvironment) {
        try {
            return workflowUuidResponse(
                connectedUserProjectFacade.copyWorkflowTemplate(
                    ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid,
                    getEnvironment(xEnvironment)));
        } catch (IllegalArgumentException illegalArgumentException) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .build();
        }
    }

    @Override
    public ResponseEntity<String> copyWorkflowTemplate(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        try {
            return workflowUuidResponse(
                connectedUserProjectFacade.copyWorkflowTemplate(
                    externalUserId, workflowUuid, getEnvironment(xEnvironment)));
        } catch (IllegalArgumentException illegalArgumentException) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .build();
        }
    }

    @Override
    @CrossOrigin
    public ResponseEntity<String> createFrontendProjectWorkflowFromPrompt(
        CreateFrontendProjectWorkflowFromPromptRequestModel requestModel, EnvironmentModel xEnvironment) {
        return workflowUuidResponse(
            connectedUserProjectFacade.createProjectWorkflow(
                ConnectedUserAuthentications.getCurrentExternalUserId(), requestModel.getPrompt(),
                requestModel.getSystemPrompt(), getEnvironment(xEnvironment), true));
    }

    @Override
    public ResponseEntity<String> createProjectWorkflowFromPrompt(
        String externalUserId, CreateFrontendProjectWorkflowFromPromptRequestModel requestModel,
        EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        return workflowUuidResponse(
            connectedUserProjectFacade.createProjectWorkflow(
                externalUserId, requestModel.getPrompt(), requestModel.getSystemPrompt(), getEnvironment(xEnvironment),
                true));
    }

    @Override
    @CrossOrigin
    public ResponseEntity<String> updateFrontendProjectWorkflowFromPrompt(
        String workflowUuid, CreateFrontendProjectWorkflowFromPromptRequestModel requestModel,
        EnvironmentModel xEnvironment) {
        return workflowUuidResponse(
            connectedUserProjectFacade.updateProjectWorkflow(
                ConnectedUserAuthentications.getCurrentExternalUserId(), workflowUuid,
                requestModel.getPrompt(), requestModel.getSystemPrompt(), getEnvironment(xEnvironment), true));
    }

    @Override
    public ResponseEntity<String> updateProjectWorkflowFromPrompt(
        String externalUserId, String workflowUuid, CreateFrontendProjectWorkflowFromPromptRequestModel requestModel,
        EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        return workflowUuidResponse(
            connectedUserProjectFacade.updateProjectWorkflow(
                externalUserId, workflowUuid, requestModel.getPrompt(), requestModel.getSystemPrompt(),
                getEnvironment(xEnvironment), true));
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Void> provisionFrontendWorkflowReference(
        String workflowUuid, EnvironmentModel xEnvironment,
        ProvisionWorkflowReferenceRequestModel provisionWorkflowReferenceRequestModel) {
        String externalUserId = ConnectedUserAuthentications.getCurrentExternalUserId();

        try {
            connectedUserWorkflowReferenceFacade.getOrCreateReference(
                externalUserId, workflowUuid, getEnvironment(xEnvironment),
                getRequestedConnectionIds(provisionWorkflowReferenceRequestModel),
                getRequestedInputs(provisionWorkflowReferenceRequestModel));
        } catch (AutomationTemplateNotVisibleException automationTemplateNotVisibleException) {
            return notFoundForRejectedProvisioning(workflowUuid, automationTemplateNotVisibleException);
        }

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    @CrossOrigin
    public ResponseEntity<List<OptionModel>> getFrontendAutomationComponentInputOptions(
        AutomationComponentInputOptionsRequestModel automationComponentInputOptionsRequestModel,
        EnvironmentModel xEnvironment) {

        Map<String, Object> lookupDependsOnValues =
            automationComponentInputOptionsRequestModel.getLookupDependsOnValues();

        List<Option> options = connectedUserComponentInputFacade.getComponentInputOptions(
            ConnectedUserAuthentications.getCurrentExternalUserId(), getEnvironment(xEnvironment),
            automationComponentInputOptionsRequestModel.getComponentName(),
            automationComponentInputOptionsRequestModel.getComponentVersion(),
            automationComponentInputOptionsRequestModel.getGroupName(),
            automationComponentInputOptionsRequestModel.getPropertyName(),
            lookupDependsOnValues == null ? Map.of() : lookupDependsOnValues,
            automationComponentInputOptionsRequestModel.getSearchText(),
            automationComponentInputOptionsRequestModel.getConnectionId());

        return ResponseEntity.ok(
            options.stream()
                .map(option -> new OptionModel()
                    .label(option.getLabel())
                    .value(String.valueOf(option.getValue())))
                .toList());
    }

    @Override
    public ResponseEntity<Void> provisionWorkflowReference(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment,
        ProvisionWorkflowReferenceRequestModel provisionWorkflowReferenceRequestModel) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        try {
            connectedUserWorkflowReferenceFacade.getOrCreateReference(
                externalUserId, workflowUuid, getEnvironment(xEnvironment),
                getRequestedConnectionIds(provisionWorkflowReferenceRequestModel),
                getRequestedInputs(provisionWorkflowReferenceRequestModel));
        } catch (AutomationTemplateNotVisibleException automationTemplateNotVisibleException) {
            return notFoundForRejectedProvisioning(workflowUuid, automationTemplateNotVisibleException);
        }

        return ResponseEntity.noContent()
            .build();
    }

    private static @Nullable Map<String, ?> getRequestedInputs(
        @Nullable ProvisionWorkflowReferenceRequestModel provisionWorkflowReferenceRequestModel) {

        if (provisionWorkflowReferenceRequestModel == null) {
            return null;
        }

        Map<String, Object> inputs = provisionWorkflowReferenceRequestModel.getInputs();

        return inputs == null || inputs.isEmpty() ? null : inputs;
    }

    private static Map<String, Long> getRequestedConnectionIds(
        ProvisionWorkflowReferenceRequestModel provisionWorkflowReferenceRequestModel) {
        if (provisionWorkflowReferenceRequestModel == null ||
            provisionWorkflowReferenceRequestModel.getConnections() == null) {
            return Map.of();
        }

        Map<String, Long> connections = provisionWorkflowReferenceRequestModel.getConnections();

        if (connections.containsValue(null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every requested connection needs an id");
        }

        return connections;
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Void> deprovisionFrontendWorkflowReference(
        String workflowUuid, EnvironmentModel xEnvironment) {
        String externalUserId = ConnectedUserAuthentications.getCurrentExternalUserId();

        connectedUserWorkflowReferenceFacade.deleteReference(
            externalUserId, workflowUuid, getEnvironment(xEnvironment));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> deprovisionWorkflowReference(
        String externalUserId, String workflowUuid, EnvironmentModel xEnvironment) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        connectedUserWorkflowReferenceFacade.deleteReference(
            externalUserId, workflowUuid, getEnvironment(xEnvironment));

        return ResponseEntity.noContent()
            .build();
    }

    private <T> ResponseEntity<T> notFoundForRejectedProvisioning(
        String workflowUuid,
        AutomationTemplateNotVisibleException automationTemplateNotVisibleException) {
        if (log.isDebugEnabled()) {
            log.debug(
                "Provisioning of automation workflow {} was rejected for the connected user; returning 404: {}",
                workflowUuid, automationTemplateNotVisibleException.getMessage());
        }

        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .build();
    }

    @ExceptionHandler(MissingConnectionException.class)
    public ResponseEntity<Object> handleMissingConnectionException(
        MissingConnectionException missingConnectionException) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(Map.of("missingConnectionComponentName", missingConnectionException.getComponentName()));
    }

    @ExceptionHandler(CodeWorkflowNotCopyableException.class)
    public ResponseEntity<Object> handleCodeWorkflowNotCopyableException(
        CodeWorkflowNotCopyableException codeWorkflowNotCopyableException) {

        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(Map.of("reason", "CODE_WORKFLOW_NOT_COPYABLE"));
    }

    @ExceptionHandler(ConnectionNotEntitledException.class)
    public ResponseEntity<Void> handleConnectionNotEntitledException(
        ConnectionNotEntitledException connectionNotEntitledException) {
        return ResponseEntity.badRequest()
            .build();
    }

    @ExceptionHandler(InvalidWorkflowException.class)
    public ResponseEntity<Object> handleInvalidWorkflowException(InvalidWorkflowException invalidWorkflowException) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(Map.of("invalidWorkflowErrorCount", invalidWorkflowException.getErrorCount()));
    }

    @ExceptionHandler(MissingInputException.class)
    public ResponseEntity<Object> handleMissingInputException(MissingInputException missingInputException) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(Map.of("missingInputName", missingInputException.getInputName()));
    }

    @ExceptionHandler(ProvidedValueLockedException.class)
    public ResponseEntity<Object> handleProvidedValueLockedException(
        ProvidedValueLockedException providedValueLockedException) {

        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(Map.of("providedComponentName", providedValueLockedException.getComponentName()));
    }

    @InitBinder
    public void initBinder(WebDataBinder dataBinder) {
        dataBinder.registerCustomEditor(EnvironmentModel.class, new CaseInsensitiveEnumPropertyEditorSupport());
    }

    private Environment getEnvironment(EnvironmentModel xEnvironment) {
        return environmentService.getEnvironment(xEnvironment == null ? null : xEnvironment.name());
    }

    private ConnectedUserProjectWorkflowModel toModel(ConnectedUserProjectWorkflowDTO connectedUserProjectWorkflowDTO) {
        return toModel(
            connectedUserProjectWorkflowDTO,
            mcpAutomationWorkflowFacade
                .getMcpEnabledByAutomationUuid(connectedUserProjectWorkflowDTO.connectedUserId()));
    }

    private ConnectedUserProjectWorkflowModel toModel(
        ConnectedUserProjectWorkflowDTO connectedUserProjectWorkflowDTO,
        Map<String, Boolean> mcpEnabledByAutomationUuid) {

        ConnectedUserProjectWorkflowModel connectedUserProjectWorkflowModel = Objects.requireNonNull(
            conversionService.convert(connectedUserProjectWorkflowDTO, ConnectedUserProjectWorkflowModel.class));

        String automationUuid = connectedUserProjectWorkflowDTO.automationUuid();

        if (automationUuid != null) {
            connectedUserProjectWorkflowModel.setMcpEnabled(mcpEnabledByAutomationUuid.get(automationUuid));
        }

        return connectedUserProjectWorkflowModel;
    }

    private List<ConnectedUserProjectWorkflowModel> toModels(
        List<ConnectedUserProjectWorkflowDTO> connectedUserProjectWorkflowDTOs) {

        if (connectedUserProjectWorkflowDTOs.isEmpty()) {
            return List.of();
        }

        ConnectedUserProjectWorkflowDTO firstConnectedUserProjectWorkflowDTO =
            connectedUserProjectWorkflowDTOs.getFirst();

        Map<String, Boolean> mcpEnabledByAutomationUuid = mcpAutomationWorkflowFacade.getMcpEnabledByAutomationUuid(
            firstConnectedUserProjectWorkflowDTO.connectedUserId());

        return connectedUserProjectWorkflowDTOs.stream()
            .map(
                connectedUserProjectWorkflowDTO -> toModel(connectedUserProjectWorkflowDTO, mcpEnabledByAutomationUuid))
            .toList();
    }

    private static ConnectedUserWorkflowExecutionModel toWorkflowExecutionModel(
        ConnectedUserWorkflowExecutionDTO workflowExecutionDTO) {

        ConnectedUserWorkflowExecutionModel executionModel = new ConnectedUserWorkflowExecutionModel(
            workflowExecutionDTO.id(), workflowExecutionDTO.status());

        executionModel.setStartDate(toOffsetDateTime(workflowExecutionDTO.startDate()));
        executionModel.setEndDate(toOffsetDateTime(workflowExecutionDTO.endDate()));
        executionModel.setError(workflowExecutionDTO.error());

        return executionModel;
    }

    private static @Nullable OffsetDateTime toOffsetDateTime(@Nullable Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static ResponseEntity<String> workflowUuidResponse(String workflowUuid) {
        return ResponseEntity.ok("\"" + workflowUuid + "\"");
    }
}
