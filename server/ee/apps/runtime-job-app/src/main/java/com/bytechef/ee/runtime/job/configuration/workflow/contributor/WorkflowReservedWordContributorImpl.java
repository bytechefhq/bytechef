/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.runtime.job.configuration.workflow.contributor;

import com.bytechef.atlas.configuration.workflow.contributor.WorkflowReservedWordContributor;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class WorkflowReservedWordContributorImpl implements WorkflowReservedWordContributor {

    @Override
    public List<String> getReservedWords() {
        return WorkflowExtConstants.WORKFLOW_RESERVED_WORDS;
    }
}
