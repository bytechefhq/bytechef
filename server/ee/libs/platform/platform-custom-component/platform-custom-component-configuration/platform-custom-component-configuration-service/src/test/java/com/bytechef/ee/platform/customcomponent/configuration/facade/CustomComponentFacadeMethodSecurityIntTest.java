/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.customcomponent.configuration.config.CustomComponentConfigurationIntTestConfiguration;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent.Language;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = CustomComponentConfigurationIntTestConfiguration.class)
class CustomComponentFacadeMethodSecurityIntTest {

    @Autowired
    private CustomComponentFacade customComponentFacade;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM custom_component");

        SecurityContextHolder.clearContext();
    }

    @Test
    void testNonAdminIsDeniedTheAdminOperations() {
        long id = createCustomComponent("example");

        authenticate(AuthorityConstants.USER);

        assertDenied(() -> customComponentFacade.getCustomComponent(id));
        assertDenied(() -> customComponentFacade.getCustomComponentDefinition(id));
        assertDenied(() -> customComponentFacade.getCustomComponentSource(id));
        assertDenied(() -> customComponentFacade.createEmptyCustomComponent("other", Language.JAVASCRIPT));
        assertDenied(() -> customComponentFacade.save(new byte[0], Language.JAVASCRIPT));
        assertDenied(() -> customComponentFacade.updateCustomComponentSource(id, "source"));
        assertDenied(() -> customComponentFacade.publishCustomComponent(id));
        assertDenied(() -> customComponentFacade.delete(id));

        authenticate(AuthorityConstants.ADMIN);

        CustomComponent customComponent = customComponentFacade.getCustomComponent(id);

        assertThat(customComponent.getStatus()).isEqualTo(CustomComponent.Status.DRAFT);
        assertThat(customComponentFacade.getCustomComponents()).hasSize(1);
    }

    @Test
    void testNonAdminListsTheCustomComponents() {
        long id = createCustomComponent("example");

        authenticate(AuthorityConstants.USER);

        List<CustomComponent> customComponents = customComponentFacade.getCustomComponents();

        assertThat(customComponents).extracting(CustomComponent::getId)
            .containsExactly(id);
    }

    @Test
    void testAdminReadsACustomComponentAndItsSource() {
        long id = createCustomComponent("example");

        CustomComponent customComponent = customComponentFacade.getCustomComponent(id);

        assertThat(customComponent.getId()).isEqualTo(id);
        assertThat(customComponentFacade.getCustomComponentSource(id)).isNotBlank();
    }

    @Test
    void testAdminPublishesAndDeletesACustomComponent() {
        long id = createCustomComponent("example");

        CustomComponent customComponent = customComponentFacade.publishCustomComponent(id);

        assertThat(customComponent.getStatus()).isEqualTo(CustomComponent.Status.PUBLISHED);

        customComponentFacade.delete(id);

        assertThat(customComponentFacade.getCustomComponents()).isEmpty();
    }

    private long createCustomComponent(String name) {
        authenticate(AuthorityConstants.ADMIN);

        CustomComponent customComponent = customComponentFacade.createEmptyCustomComponent(name, Language.JAVASCRIPT);

        return customComponent.getId();
    }

    private static void assertDenied(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable).isInstanceOf(AccessDeniedException.class);
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                "user@localhost.com", null, List.of(new SimpleGrantedAuthority(authority))));

        SecurityContextHolder.setContext(securityContext);
    }
}
