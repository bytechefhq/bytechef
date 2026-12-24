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

package com.bytechef.platform.component.log.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityExpressionHandler;
import com.bytechef.automation.configuration.security.AutomationPermissionEvaluator;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.security.web.expression.MethodSecurityExpressionContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.authorization.method.PreAuthorizeAuthorizationManager;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("CT_CONSTRUCTOR_THROW")
class TriggerLogFileFacadeTest {

    private static final String BODY_REACHED = "body reached";
    private static final long JOB_ID = 7L;
    private static final String RESOURCE_TYPE = "TriggerExecution";
    private static final long TASK_EXECUTION_ID = 8L;

    private final PermissionService permissionService = mock(PermissionService.class);
    private final TriggerLogFileFacade securedTriggerLogFileFacade = secure(
        new TriggerLogFileFacadeImpl(
            mock(TriggerLogFileStorage.class, invocation -> {
                throw new IllegalStateException(BODY_REACHED);
            })));

    @BeforeEach
    void beforeEach() {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken("alice", "credentials", List.of()));

        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @MethodSource("guardedOperations")
    void testGuardDeniesWhenTheScopeIsRefused(GuardedOperation guardedOperation) {
        assertThatThrownBy(() -> guardedOperation.invocation()
            .accept(securedTriggerLogFileFacade))
                .isInstanceOf(AccessDeniedException.class);

        verify(permissionService).hasResourceScope(JOB_ID, RESOURCE_TYPE, guardedOperation.scope());
    }

    @ParameterizedTest
    @MethodSource("guardedOperations")
    void testGuardAllowsWhenTheScopeIsGranted(GuardedOperation guardedOperation) {
        when(permissionService.hasResourceScope(JOB_ID, RESOURCE_TYPE, guardedOperation.scope())).thenReturn(true);

        assertThatThrownBy(() -> guardedOperation.invocation()
            .accept(securedTriggerLogFileFacade))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BODY_REACHED);
    }

    @Test
    void testEveryPublicMethodIsGuardedAndHasAnEvaluatedCase() {
        Set<String> guardedMethodNames = Arrays.stream(TriggerLogFileFacadeImpl.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(PreAuthorize.class))
            .map(Method::getName)
            .collect(Collectors.toSet());

        Set<String> publicMethodNames = Arrays.stream(TriggerLogFileFacadeImpl.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers()))
            .map(Method::getName)
            .collect(Collectors.toSet());

        Set<String> coveredMethodNames = guardedOperations()
            .map(Named::getPayload)
            .map(GuardedOperation::methodName)
            .collect(Collectors.toSet());

        assertThat(guardedMethodNames).isEqualTo(publicMethodNames);
        assertThat(coveredMethodNames).isEqualTo(guardedMethodNames);
    }

    static Stream<Named<GuardedOperation>> guardedOperations() {
        return Stream.of(
            named("deleteLogEntries", "EXECUTION_DELETE", facade -> facade.deleteLogEntries(JOB_ID)),
            named("logsExist", "EXECUTION_VIEW", facade -> facade.logsExist(JOB_ID)),
            named("readLogEntries", "EXECUTION_DETAILS_VIEW",
                facade -> facade.readLogEntries(JOB_ID, TASK_EXECUTION_ID)),
            named(
                "readLogEntries", "EXECUTION_DETAILS_VIEW",
                facade -> facade.readLogEntries(JOB_ID, TASK_EXECUTION_ID, "callId")),
            named("readLogEntriesByJobId", "EXECUTION_DETAILS_VIEW", facade -> facade.readLogEntriesByJobId(JOB_ID)));
    }

    private static Named<GuardedOperation>
        named(String methodName, String scope, Consumer<TriggerLogFileFacade> invocation) {
        return Named.of(methodName, new GuardedOperation(methodName, scope, invocation));
    }

    private TriggerLogFileFacade secure(TriggerLogFileFacade targetTriggerLogFileFacade) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        ObjectProvider<MethodSecurityExpressionContributor> contributorProvider =
            beanFactory.getBeanProvider(MethodSecurityExpressionContributor.class);

        AutomationMethodSecurityExpressionHandler expressionHandler =
            new AutomationMethodSecurityExpressionHandler(permissionService, contributorProvider);

        expressionHandler.setPermissionEvaluator(new AutomationPermissionEvaluator(permissionService));

        PreAuthorizeAuthorizationManager preAuthorizeAuthorizationManager = new PreAuthorizeAuthorizationManager();

        preAuthorizeAuthorizationManager.setExpressionHandler(expressionHandler);

        ProxyFactory proxyFactory = new ProxyFactory(targetTriggerLogFileFacade);

        proxyFactory.addAdvisor(
            AuthorizationManagerBeforeMethodInterceptor.preAuthorize(preAuthorizeAuthorizationManager));

        return (TriggerLogFileFacade) proxyFactory.getProxy();
    }

    record GuardedOperation(String methodName, String scope, Consumer<TriggerLogFileFacade> invocation) {
    }
}
