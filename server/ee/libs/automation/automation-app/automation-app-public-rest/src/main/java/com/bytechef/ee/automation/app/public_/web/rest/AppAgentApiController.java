/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Block;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Tool;
import com.bytechef.ee.automation.app.dto.AppAgentDTO;
import com.bytechef.ee.automation.app.dto.AppBindableAgentDTO;
import com.bytechef.ee.automation.app.facade.AppAgentFacade;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.ee.automation.app.public_.web.rest.management.AppAgentApi;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentAbilitiesModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentApprovalModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentBlockModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentSourceModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentStateModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentToolKindModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentToolModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppBindableAgentModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.EnvironmentModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.public_.web.rest.AppAgentApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppAgentApiController extends AbstractAppApiController implements AppAgentApi {

    private final AppAgentFacade appAgentFacade;
    private final AppInstanceFacade appInstanceFacade;

    @SuppressFBWarnings("EI2")
    public AppAgentApiController(AppAgentFacade appAgentFacade, AppInstanceFacade appInstanceFacade) {
        this.appAgentFacade = appAgentFacade;
        this.appInstanceFacade = appInstanceFacade;
    }

    @Override
    public ResponseEntity<List<AppAgentModel>> getAppInstanceAgents(Long id, @Nullable EnvironmentModel xEnvironment) {
        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(
            appAgentFacade.getAppInstanceAgents(id)
                .stream()
                .map(AppAgentApiController::toModel)
                .toList());
    }

    @Override
    public ResponseEntity<List<AppBindableAgentModel>> getAppInstanceBindableAgents(
        Long id, @Nullable EnvironmentModel xEnvironment) {

        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(
            appAgentFacade.getBindableAgents(id)
                .stream()
                .map(AppAgentApiController::toModel)
                .toList());
    }

    private void requireInEnvironment(long id, @Nullable EnvironmentModel xEnvironment) {
        appInstanceFacade.requireAppInstanceInEnvironment(id, xEnvironment == null ? null : xEnvironment.name());
    }

    private static AppAgentAbilitiesModel toModel(AppAgentAbilitiesDTO abilities) {
        State state = abilities.state();
        Source source = abilities.source();

        return new AppAgentAbilitiesModel()
            .state(AppAgentStateModel.valueOf(state.name()))
            .source(source == null ? null : AppAgentSourceModel.valueOf(source.name()))
            .label(abilities.label())
            .chatMemory(abilities.chatMemory())
            .mayAskByItself(abilities.mayAskByItself())
            .notesAndSkillChangesOff(abilities.notesAndSkillChangesOff())
            .rulesRead(abilities.rulesRead())
            .tools(
                abilities.tools()
                    .stream()
                    .map(AppAgentApiController::toModel)
                    .toList());
    }

    private static AppAgentModel toModel(AppAgentDTO appAgent) {
        return new AppAgentModel()
            .key(appAgent.key())
            .projectUuid(String.valueOf(appAgent.projectUuid()))
            .projectName(appAgent.projectName())
            .workflowUuid(appAgent.workflowUuid())
            .projectDeploymentId(appAgent.projectDeploymentId())
            .usedAsWorkflow(appAgent.usedAsWorkflow())
            .abilities(toModel(appAgent.abilities()));
    }

    private static AppAgentToolModel toModel(Tool tool) {
        Approval approval = tool.approval();
        Block block = tool.block();
        Kind kind = tool.kind();
        State state = tool.state();

        return new AppAgentToolModel()
            .kind(AppAgentToolKindModel.valueOf(kind.name()))
            .label(tool.label())
            .componentName(tool.componentName())
            .name(tool.name())
            .approval(AppAgentApprovalModel.valueOf(approval.name()))
            .block(AppAgentBlockModel.valueOf(block.name()))
            .viaAgent(tool.viaAgent())
            .state(AppAgentStateModel.valueOf(state.name()));
    }

    private static AppBindableAgentModel toModel(AppBindableAgentDTO appBindableAgent) {
        return new AppBindableAgentModel()
            .projectDeploymentId(appBindableAgent.projectDeploymentId())
            .projectDeploymentName(appBindableAgent.projectDeploymentName())
            .projectId(appBindableAgent.projectId())
            .projectUuid(String.valueOf(appBindableAgent.projectUuid()))
            .projectName(appBindableAgent.projectName())
            .workflowUuid(appBindableAgent.workflowUuid())
            .label(appBindableAgent.label());
    }
}
