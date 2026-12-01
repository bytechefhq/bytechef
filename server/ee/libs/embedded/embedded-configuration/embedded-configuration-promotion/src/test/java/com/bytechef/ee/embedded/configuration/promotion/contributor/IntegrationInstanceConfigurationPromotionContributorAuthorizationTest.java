/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.promotion.contributor;

import static com.bytechef.ee.automation.promotion.test.assertion.PromotionContributorAssertions.assertPreAuthorize;

import com.bytechef.platform.configuration.domain.Environment;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class IntegrationInstanceConfigurationPromotionContributorAuthorizationTest {

    @Test
    void testPreviewAndPromoteRequireTenantAdmin() {
        assertPreAuthorize(
            IntegrationInstanceConfigurationPromotionContributor.class, "preview",
            new Class<?>[] {
                long.class, Environment.class, Environment.class
            },
            "isTenantAdmin()");
        assertPreAuthorize(
            IntegrationInstanceConfigurationPromotionContributor.class, "promote",
            new Class<?>[] {
                long.class, Environment.class, Environment.class, Map.class, String.class
            },
            "isTenantAdmin()");
    }
}
