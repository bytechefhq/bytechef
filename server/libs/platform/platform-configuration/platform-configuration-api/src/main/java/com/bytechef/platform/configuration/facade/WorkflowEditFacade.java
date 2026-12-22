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

package com.bytechef.platform.configuration.facade;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;

/**
 * Edits a workflow definition by naming the nodes to change. Nothing is persisted.
 *
 * @author Ivica Cardic
 */
public interface WorkflowEditFacade {

    /**
     * Applies the operations in order and returns the resulting definition.
     *
     * @param definition the workflow definition in JSON
     * @param operations the operations to apply
     * @return the new definition, the names of the nodes that differ from before and warnings about them
     * @throws IllegalArgumentException when the definition is not JSON or an operation cannot be applied; the message
     *                                  names the operation by its index
     */
    WorkflowEditResult applyOperations(String definition, List<? extends WorkflowOperation> operations);

    sealed interface WorkflowOperation permits SetParameters, DeleteParameters {

        String node();
    }

    /**
     * Sets parameters of a node.
     *
     * @param node   the name of the node
     * @param values the new values by parameter path, such as {@code text}, {@code body.id}, {@code items[0].name} or,
     *               for a key that contains a dot or a bracket, {@code headers['X.Y']}
     */
    @SuppressFBWarnings("EI")
    record SetParameters(String node, Map<String, ?> values) implements WorkflowOperation {
    }

    /**
     * Deletes parameters of a node.
     *
     * @param node  the name of the node
     * @param paths the parameter paths
     */
    @SuppressFBWarnings("EI")
    record DeleteParameters(String node, List<String> paths) implements WorkflowOperation {
    }

    @SuppressFBWarnings("EI")
    record WorkflowEditResult(String definition, List<String> changed, List<String> warnings) {
    }
}
