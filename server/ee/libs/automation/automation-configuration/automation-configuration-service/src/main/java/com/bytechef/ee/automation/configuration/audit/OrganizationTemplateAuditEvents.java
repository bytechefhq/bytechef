/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.audit;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class OrganizationTemplateAuditEvents {

    public static final String ORGANIZATION_TEMPLATE_PUBLISHED = "ORGANIZATION_TEMPLATE_PUBLISHED";
    public static final String ORGANIZATION_TEMPLATE_REPUBLISHED = "ORGANIZATION_TEMPLATE_REPUBLISHED";
    public static final String ORGANIZATION_TEMPLATE_UNPUBLISHED = "ORGANIZATION_TEMPLATE_UNPUBLISHED";
    public static final String ORGANIZATION_TEMPLATE_UPDATED = "ORGANIZATION_TEMPLATE_UPDATED";

    private OrganizationTemplateAuditEvents() {
    }
}
