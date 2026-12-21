/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import java.util.List;

/**
 * The data tables and knowledge bases that a set of workflows names.
 *
 * @param dataTableNames     the names of the data tables the workflows use
 * @param knowledgeBaseNames the names of the knowledge bases the workflows use by name
 * @param knowledgeBaseIds   the ids of the knowledge bases the workflows use by id only
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record WorkflowReferences(
    List<String> dataTableNames, List<String> knowledgeBaseNames, List<Long> knowledgeBaseIds) {

    public WorkflowReferences {
        dataTableNames = List.copyOf(dataTableNames);
        knowledgeBaseNames = List.copyOf(knowledgeBaseNames);
        knowledgeBaseIds = List.copyOf(knowledgeBaseIds);
    }
}
