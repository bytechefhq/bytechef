/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.contributor;

import static com.bytechef.ee.automation.promotion.test.assertion.PromotionContributorAssertions.assertEveryContributorCallsConnectionScopeCheck;
import static com.bytechef.ee.automation.promotion.test.assertion.PromotionContributorAssertions.assertPreAuthorize;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.promotion.apply.AppInstancePromotionApplier;
import com.bytechef.platform.configuration.domain.Environment;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppInstancePromotionContributorAuthorizationTest {

    private static final String CONTRIBUTOR_PACKAGE = "com.bytechef.ee.automation.app.promotion";
    private static final String PREVIEW_EXPRESSION =
        "@appInstancePromotionAuthorizer.canPreview(#sourceId, #targetEnvironment)";
    private static final Class<?>[] PREVIEW_PARAMETER_TYPES = {
        long.class, Environment.class, Environment.class
    };
    private static final Class<?>[] PREVIEW_WITH_PARAMETERS_PARAMETER_TYPES = {
        long.class, Environment.class, Environment.class, Map.class
    };
    private static final String PROMOTE_EXPRESSION =
        "@appInstancePromotionAuthorizer.canPromote(#sourceId, #targetEnvironment)";
    private static final Class<?>[] PROMOTE_PARAMETER_TYPES = {
        long.class, Environment.class, Environment.class, Map.class, String.class
    };
    private static final Class<?>[] PROMOTE_WITH_PARAMETERS_PARAMETER_TYPES = {
        long.class, Environment.class, Environment.class, Map.class, String.class, Map.class
    };

    @Test
    void testPreviewRequiresTheAuthorizer() {
        assertPreAuthorize(
            AppInstancePromotionContributor.class, "preview", PREVIEW_PARAMETER_TYPES, PREVIEW_EXPRESSION);
    }

    @Test
    void testPreviewWithParametersRequiresTheAuthorizer() {
        assertPreAuthorize(
            AppInstancePromotionContributor.class, "preview", PREVIEW_WITH_PARAMETERS_PARAMETER_TYPES,
            PREVIEW_EXPRESSION);
    }

    @Test
    void testPromoteRequiresTheAuthorizer() {
        assertPreAuthorize(
            AppInstancePromotionContributor.class, "promote", PROMOTE_PARAMETER_TYPES, PROMOTE_EXPRESSION);
    }

    @Test
    void testPromoteWithParametersRequiresTheAuthorizer() {
        assertPreAuthorize(
            AppInstancePromotionContributor.class, "promote", PROMOTE_WITH_PARAMETERS_PARAMETER_TYPES,
            PROMOTE_EXPRESSION);
    }

    @Test
    void testPreviewIsReadOnlyAndPromoteRunsWithoutATransaction() throws NoSuchMethodException {
        Transactional previewTransactional = transactional("preview", PREVIEW_PARAMETER_TYPES);
        Transactional previewWithParametersTransactional =
            transactional("preview", PREVIEW_WITH_PARAMETERS_PARAMETER_TYPES);

        assertThat(previewTransactional.readOnly()).isTrue();
        assertThat(previewWithParametersTransactional.readOnly()).isTrue();

        Method promoteMethod = AppInstancePromotionContributor.class.getDeclaredMethod(
            "promote", PROMOTE_PARAMETER_TYPES);
        Method promoteWithParametersMethod = AppInstancePromotionContributor.class.getDeclaredMethod(
            "promote", PROMOTE_WITH_PARAMETERS_PARAMETER_TYPES);

        assertThat(promoteMethod.getAnnotation(Transactional.class)).isNull();
        assertThat(promoteWithParametersMethod.getAnnotation(Transactional.class)).isNull();
        assertThat(AppInstancePromotionContributor.class.getAnnotation(Transactional.class)).isNull();
    }

    @Test
    void testEveryApplierEntryPointStartsItsOwnTransaction() {
        for (Method method : AppInstancePromotionApplier.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers())) {
                continue;
            }

            Transactional transactional = method.getAnnotation(Transactional.class);

            assertThat(transactional)
                .as("@Transactional on %s", method.getName())
                .isNotNull();
            assertThat(transactional.propagation())
                .as("propagation of %s", method.getName())
                .isEqualTo(Propagation.REQUIRES_NEW);
        }
    }

    @Test
    void testPromoteCallsConnectionScopeCheck() {
        Set<Class<?>> contributorClasses = assertEveryContributorCallsConnectionScopeCheck(CONTRIBUTOR_PACKAGE);

        assertThat(contributorClasses).contains(AppInstancePromotionContributor.class);
    }

    private static Transactional transactional(String methodName, Class<?>[] parameterTypes)
        throws NoSuchMethodException {

        Method method = AppInstancePromotionContributor.class.getDeclaredMethod(methodName, parameterTypes);

        Transactional transactional = method.getAnnotation(Transactional.class);

        assertThat(transactional)
            .as("@Transactional on %s with %d parameters", methodName, parameterTypes.length)
            .isNotNull();

        return transactional;
    }
}
