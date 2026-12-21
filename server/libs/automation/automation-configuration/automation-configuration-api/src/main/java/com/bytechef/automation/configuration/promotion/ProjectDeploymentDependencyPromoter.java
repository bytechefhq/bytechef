/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.promotion;

import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;

/**
 * Promotes the resources that a project version's workflows use, such as data tables and knowledge bases, to the
 * environment the version is deployed to. Implemented where environment promotion is available.
 *
 * @author Ivica Cardic
 */
public interface ProjectDeploymentDependencyPromoter {

    /**
     * Creates or updates, in the target environment, the resources the workflows of the project version use, copying
     * them from the environment below the target. Does nothing for the lowest environment.
     */
    PromotedDependencies promoteDependencies(long projectId, int projectVersion, Environment targetEnvironment);

    /**
     * @param promotedDependencies the promoted resources, each as {@code RESOURCE_TYPE:sourceId}
     * @param warnings             what the user needs to know about resources that were or could not be promoted
     */
    record PromotedDependencies(List<String> promotedDependencies, List<String> warnings) {

        public static final PromotedDependencies NONE = new PromotedDependencies(List.of(), List.of());

        public PromotedDependencies {
            promotedDependencies = List.copyOf(promotedDependencies);
            warnings = List.copyOf(warnings);
        }
    }
}
