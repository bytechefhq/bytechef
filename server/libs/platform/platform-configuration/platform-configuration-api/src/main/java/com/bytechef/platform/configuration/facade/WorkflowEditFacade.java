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
     * @return the new definition and how it differs from the given one
     * @throws IllegalArgumentException when the definition is not JSON or an operation cannot be applied; the message
     *                                  names the operation by its index
     */
    WorkflowEditResult applyOperations(String definition, List<? extends WorkflowOperation> operations);

    sealed interface WorkflowOperation permits SetParameters, DeleteParameters, RemoveNode {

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

    /**
     * Removes a task or a cluster element with everything nested in it, and a graph's transitions from and to it.
     *
     * @param node the name of the node
     */
    record RemoveNode(String node) implements WorkflowOperation {
    }

    /**
     * @param definition the new definition
     * @param modified   whether the new definition differs from the given one
     * @param changed    the names of the remaining nodes that differ from before
     * @param removed    the names of the nodes that are gone, nested ones included
     * @param warnings   what the caller should check
     */
    @SuppressFBWarnings("EI")
    record WorkflowEditResult(
        String definition, boolean modified, List<String> changed, List<String> removed, List<String> warnings) {
    }
}
