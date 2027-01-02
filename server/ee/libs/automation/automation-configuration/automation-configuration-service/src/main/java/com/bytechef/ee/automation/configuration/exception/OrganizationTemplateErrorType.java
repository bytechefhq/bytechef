/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.exception;

import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OrganizationTemplateErrorType extends AbstractErrorType {

    public static final OrganizationTemplateErrorType CHANGED_CONCURRENTLY = new OrganizationTemplateErrorType(107);
    public static final OrganizationTemplateErrorType CODE_WORKFLOW_SOURCE_MISSING =
        new OrganizationTemplateErrorType(108);
    public static final OrganizationTemplateErrorType CODE_WORKFLOW_WITHOUT_PROJECT =
        new OrganizationTemplateErrorType(109);
    public static final OrganizationTemplateErrorType CODE_WORKFLOW_WITH_OTHER_CONTENT =
        new OrganizationTemplateErrorType(110);
    public static final OrganizationTemplateErrorType DESCRIPTION_REQUIRED = new OrganizationTemplateErrorType(100);
    public static final OrganizationTemplateErrorType INVALID_NAME = new OrganizationTemplateErrorType(101);
    public static final OrganizationTemplateErrorType PROJECT_NOT_PUBLISHED = new OrganizationTemplateErrorType(102);
    public static final OrganizationTemplateErrorType SOURCE_ALREADY_PUBLISHED = new OrganizationTemplateErrorType(103);
    public static final OrganizationTemplateErrorType SOURCE_NOT_FOUND = new OrganizationTemplateErrorType(104);
    public static final OrganizationTemplateErrorType TEMPLATE_NOT_READABLE = new OrganizationTemplateErrorType(111);
    public static final OrganizationTemplateErrorType WORKFLOW_NOT_PUBLISHED = new OrganizationTemplateErrorType(105);
    public static final OrganizationTemplateErrorType WORKFLOW_NOT_REGULAR = new OrganizationTemplateErrorType(106);

    private OrganizationTemplateErrorType(int errorKey) {
        super(OrganizationTemplate.class, errorKey);
    }
}
