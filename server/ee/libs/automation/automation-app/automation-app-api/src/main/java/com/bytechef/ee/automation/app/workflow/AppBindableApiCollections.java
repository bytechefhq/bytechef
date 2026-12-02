/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.workflow;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppBindableApiCollections {

    List<BindableApiCollection> getVisibleBindableApiCollections(long workspaceId, Environment environment);

    @SuppressFBWarnings("EI")
    record BindableApiCollection(
        ApiCollection apiCollection, ProjectDeployment projectDeployment, Project project) {
    }
}
