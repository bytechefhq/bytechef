/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.ee.automation.configuration.repository.EmbeddedUserRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.service.EmbeddedScopeCacheService;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.embedded.security.audit.TrustedLoginAuditEvents;
import com.bytechef.ee.embedded.security.config.EmbeddedSecurityIntTestConfiguration;
import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.repository.TrustedLoginRepository;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        EmbeddedSecurityIntTestConfiguration.class, SigningKeyFacadeAuditIntTest.AuditConfiguration.class
    },
    properties = {
        "bytechef.edition=ee",
        "bytechef.audit.enabled=true",
        "spring.liquibase.change-log=classpath:config/liquibase/embedded-security-audit-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = {
    EmbeddedScopeCacheService.class, EmbeddedUserRepository.class, PermissionScopeRegistry.class,
    ProjectRepository.class, ResourceVisibilityResolver.class, UserService.class, WorkspaceScopeCache.class,
    WorkspaceUserRepository.class
})
class TrustedLoginFacadeIntTest {

    private static final long ENVIRONMENT_ID = Environment.PRODUCTION.ordinal();
    private static final String ISSUER_URI = "https://login.example.test";

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private TrustedLoginFacade trustedLoginFacade;

    @Autowired
    private TrustedLoginRepository trustedLoginRepository;

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        trustedLoginRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    void testTenantAdminManagesTrustedLoginsAndEveryChangeIsAudited() {
        authenticate(AuthorityConstants.ADMIN);

        TrustedLogin trustedLogin = trustedLoginFacade.create(newTrustedLogin());

        long id = trustedLogin.getId();

        assertThat(trustedLoginFacade.getTrustedLogins(ENVIRONMENT_ID)).hasSize(1);

        TrustedLogin renamedTrustedLogin = newTrustedLogin();

        renamedTrustedLogin.setId(id);
        renamedTrustedLogin.setName("Renamed");

        trustedLoginFacade.update(renamedTrustedLogin);

        TrustedLogin updatedTrustedLogin = trustedLoginFacade.getTrustedLogin(id);

        assertThat(updatedTrustedLogin.getName()).isEqualTo("Renamed");

        trustedLoginFacade.delete(id);

        assertThat(trustedLoginRepository.findById(id)).isEmpty();
        assertThat(getEvent(TrustedLoginAuditEvents.TRUSTED_LOGIN_CREATED).getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("trustedLoginId", String.valueOf(id))
            .containsEntry("environment", Environment.PRODUCTION.name())
            .containsEntry("externalUserIdClaim", "company_id")
            .containsEntry("issuerUri", ISSUER_URI);
        assertThat(getEvent(TrustedLoginAuditEvents.TRUSTED_LOGIN_UPDATED).getData())
            .containsEntry("trustedLoginId", String.valueOf(id))
            .containsEntry("externalUserIdClaim", "company_id")
            .containsEntry("issuerUri", ISSUER_URI);
        assertThat(getEvent(TrustedLoginAuditEvents.TRUSTED_LOGIN_DELETED).getData())
            .containsEntry("trustedLoginId", String.valueOf(id));
    }

    @Test
    void testNonAdminIsDeniedOnEveryMethod() {
        TrustedLogin trustedLogin = trustedLoginRepository.save(newTrustedLogin());

        long id = trustedLogin.getId();

        authenticate(AuthorityConstants.USER);

        assertThatThrownBy(() -> trustedLoginFacade.create(newTrustedLogin()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> trustedLoginFacade.delete(id)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> trustedLoginFacade.getTrustedLogin(id)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> trustedLoginFacade.getTrustedLogins(ENVIRONMENT_ID))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> trustedLoginFacade.update(trustedLogin)).isInstanceOf(AccessDeniedException.class);

        assertThat(trustedLoginRepository.findAll()).hasSize(1);
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "login", "n/a", List.of(new SimpleGrantedAuthority(authority))));
    }

    private PersistentAuditEvent getEvent(String eventType) {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent()
            .stream()
            .filter(persistentAuditEvent -> eventType.equals(persistentAuditEvent.getEventType()))
            .toList();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    private static TrustedLogin newTrustedLogin() {
        TrustedLogin trustedLogin = new TrustedLogin();

        trustedLogin.setEnvironment(Environment.PRODUCTION);
        trustedLogin.setExternalUserIdClaim("company_id");
        trustedLogin.setIssuerUri(ISSUER_URI);
        trustedLogin.setName("Product login");

        return trustedLogin;
    }
}
