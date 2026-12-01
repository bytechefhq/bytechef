/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.a2a.promotion.contributor;

import static com.bytechef.ee.automation.promotion.test.assertion.PromotionContributorAssertions.assertEveryContributorCallsConnectionScopeCheck;
import static com.bytechef.ee.automation.promotion.test.assertion.PromotionContributorAssertions.assertPreAuthorize;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.configuration.domain.Environment;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class A2aServerPromotionContributorAuthorizationTest {

    private static final String CONTRIBUTOR_PACKAGE = "com.bytechef.ee.automation.ai.a2a.promotion.contributor";
    private static final Class<?>[] PREVIEW_PARAMETER_TYPES = {
        long.class, Environment.class, Environment.class
    };
    private static final Class<?>[] PROMOTE_PARAMETER_TYPES = {
        long.class, Environment.class, Environment.class, Map.class, String.class
    };

    @Test
    void testA2aServerPromotionContributorPreviewRequiresWorkspaceA2aCreate() {
        assertPreAuthorize(
            A2aServerPromotionContributor.class, "preview", PREVIEW_PARAMETER_TYPES,
            "hasPermission(@a2aServerPromotionAuthorizer.workspaceIdOfA2aServer(#sourceId), 'Workspace', " +
                "'A2A_CREATE')");
    }

    @Test
    void testA2aServerPromotionContributorPromoteRequiresWorkspaceA2aCreate() {
        assertPreAuthorize(
            A2aServerPromotionContributor.class, "promote", PROMOTE_PARAMETER_TYPES,
            "hasPermission(@a2aServerPromotionAuthorizer.workspaceIdOfA2aServer(#sourceId), 'Workspace', " +
                "'A2A_CREATE')");
    }

    @Test
    void testA2aServerPromotionContributorPromoteCallsConnectionScopeCheck() {
        Set<Class<?>> contributorClasses =
            assertEveryContributorCallsConnectionScopeCheck(CONTRIBUTOR_PACKAGE);

        assertThat(contributorClasses).contains(A2aServerPromotionContributor.class);
    }
}
