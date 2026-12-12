/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalTestService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringJUnitConfig(AiAgentEvalFacadeSecurityTest.AiAgentEvalFacadeSecurityTestConfiguration.class)
class AiAgentEvalFacadeSecurityTest {

    private static final String WORKFLOW_ID = "workflow1";

    @Autowired
    private AiAgentEvalFacade aiAgentEvalFacade;

    @Autowired
    private AiAgentEvalRunFacade aiAgentEvalRunFacade;

    @Autowired
    private AiAgentEvalRunService aiAgentEvalRunService;

    @Autowired
    private AiAgentEvalTestService aiAgentEvalTestService;

    @Autowired
    private PermissionEvaluator permissionEvaluator;

    @Autowired
    private WorkflowService workflowService;

    @BeforeEach
    void setUp() {
        reset(
            aiAgentEvalRunFacade, aiAgentEvalRunService, aiAgentEvalTestService, permissionEvaluator, workflowService);

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "n/a", "ROLE_USER"));

        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testReadingNeedsTheViewPermission() {
        assertThatThrownBy(() -> aiAgentEvalFacade.getConfiguration(WORKFLOW_ID, "aiAgent_1"))
            .isInstanceOf(AccessDeniedException.class);

        verify(permissionEvaluator).hasPermission(
            any(Authentication.class), eq(WORKFLOW_ID), eq("Workflow"), eq("WORKFLOW_VIEW"));
        verifyNoInteractions(workflowService);
    }

    @Test
    void testWritingNeedsTheEditPermission() {
        assertThatThrownBy(() -> aiAgentEvalFacade.startRun(WORKFLOW_ID, 1L, "Run", 0, List.of(), List.of()))
            .isInstanceOf(AccessDeniedException.class);

        verify(permissionEvaluator).hasPermission(
            any(Authentication.class), eq(WORKFLOW_ID), eq("Workflow"), eq("WORKFLOW_EDIT"));
        verifyNoInteractions(aiAgentEvalTestService);
    }

    @Test
    void testReadingATestByIdNeedsTheViewPermission() {
        assertThatThrownBy(() -> aiAgentEvalFacade.getTest(WORKFLOW_ID, 1L))
            .isInstanceOf(AccessDeniedException.class);

        verify(permissionEvaluator).hasPermission(
            any(Authentication.class), eq(WORKFLOW_ID), eq("Workflow"), eq("WORKFLOW_VIEW"));
        verifyNoInteractions(aiAgentEvalTestService);
    }

    @Test
    void testCancellingARunNeedsTheEditPermission() {
        assertThatThrownBy(() -> aiAgentEvalFacade.cancelRun(WORKFLOW_ID, 1L))
            .isInstanceOf(AccessDeniedException.class);

        verify(permissionEvaluator).hasPermission(
            any(Authentication.class), eq(WORKFLOW_ID), eq("Workflow"), eq("WORKFLOW_EDIT"));
        verifyNoInteractions(aiAgentEvalRunFacade, aiAgentEvalRunService);
    }

    @Test
    void testEveryFacadeMethodIsGuarded() throws NoSuchMethodException {
        for (Method method : AiAgentEvalFacade.class.getMethods()) {
            Method implementationMethod = AiAgentEvalFacadeImpl.class.getMethod(
                method.getName(), method.getParameterTypes());

            PreAuthorize preAuthorize = implementationMethod.getAnnotation(PreAuthorize.class);

            assertThat(preAuthorize).as(method.getName())
                .isNotNull();

            String permission = method.getName()
                .startsWith("get") ? "WORKFLOW_VIEW" : "WORKFLOW_EDIT";

            assertThat(preAuthorize.value()).as(method.getName())
                .contains(permission);
        }
    }

    @Configuration
    @EnableMethodSecurity
    static class AiAgentEvalFacadeSecurityTestConfiguration {

        @Bean
        AiAgentEvalFileStorage aiAgentEvalFileStorage() {
            return mock(AiAgentEvalFileStorage.class);
        }

        @Bean
        AiAgentEvalResultService aiAgentEvalResultService() {
            return mock(AiAgentEvalResultService.class);
        }

        @Bean
        AiAgentEvalRunFacade aiAgentEvalRunFacade() {
            return mock(AiAgentEvalRunFacade.class);
        }

        @Bean
        AiAgentEvalRunService aiAgentEvalRunService() {
            return mock(AiAgentEvalRunService.class);
        }

        @Bean
        AiAgentEvalScenarioService aiAgentEvalScenarioService() {
            return mock(AiAgentEvalScenarioService.class);
        }

        @Bean
        AiAgentEvalTestService aiAgentEvalTestService() {
            return mock(AiAgentEvalTestService.class);
        }

        @Bean
        AiAgentJudgeService aiAgentJudgeService() {
            return mock(AiAgentJudgeService.class);
        }

        @Bean
        AiAgentJudgeVerdictService aiAgentJudgeVerdictService() {
            return mock(AiAgentJudgeVerdictService.class);
        }

        @Bean
        AiAgentScenarioJudgeService aiAgentScenarioJudgeService() {
            return mock(AiAgentScenarioJudgeService.class);
        }

        @Bean
        AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService() {
            return mock(AiAgentScenarioToolSimulationService.class);
        }

        @Bean
        WorkflowService workflowService() {
            return mock(WorkflowService.class);
        }

        @Bean
        AiAgentEvalFacade aiAgentEvalFacade(
            AiAgentEvalFileStorage aiAgentEvalFileStorage, AiAgentEvalResultService aiAgentEvalResultService,
            AiAgentEvalRunFacade aiAgentEvalRunFacade, AiAgentEvalRunService aiAgentEvalRunService,
            AiAgentEvalScenarioService aiAgentEvalScenarioService, AiAgentEvalTestService aiAgentEvalTestService,
            AiAgentJudgeService aiAgentJudgeService, AiAgentJudgeVerdictService aiAgentJudgeVerdictService,
            AiAgentScenarioJudgeService aiAgentScenarioJudgeService,
            AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService,
            WorkflowService workflowService) {

            return new AiAgentEvalFacadeImpl(
                aiAgentEvalFileStorage, aiAgentEvalResultService, aiAgentEvalRunFacade, aiAgentEvalRunService,
                aiAgentEvalScenarioService, aiAgentEvalTestService, aiAgentJudgeService, aiAgentJudgeVerdictService,
                aiAgentScenarioJudgeService, aiAgentScenarioToolSimulationService,
                mock(ClusterElementDefinitionService.class), workflowService);
        }

        @Bean
        static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
            PermissionEvaluator permissionEvaluator) {

            DefaultMethodSecurityExpressionHandler expressionHandler = new DefaultMethodSecurityExpressionHandler();

            expressionHandler.setPermissionEvaluator(permissionEvaluator);

            return expressionHandler;
        }

        @Bean
        static PermissionEvaluator permissionEvaluator() {
            return mock(PermissionEvaluator.class);
        }
    }
}
