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
import org.jspecify.annotations.Nullable;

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

    sealed interface WorkflowOperation permits SetParameters, DeleteParameters, RemoveNode, PutTask, PutClusterElement {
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
     * Replaces the task of the same name or, when there is none, adds the task. A replaced task keeps its place and the
     * fields and nested nodes the given task leaves out; when its type changes, only those that still apply. Nodes
     * without a name get one.
     *
     * @param task     the task, with at least its type
     * @param position where a new task goes, or {@code null} for the end of the workflow
     */
    @SuppressFBWarnings("EI")
    record PutTask(Map<String, ?> task, @Nullable TaskPosition position) implements WorkflowOperation {
    }

    /**
     * Replaces the cluster element of the same name or, when there is none, adds the element to the slot. Replacing
     * follows the rules of {@link PutTask}. A slot for one element takes no second one.
     *
     * @param node               the name of the task or cluster element that holds the element
     * @param clusterElementType the slot, such as {@code model} or {@code tools}
     * @param element            the cluster element, with at least its type
     */
    @SuppressFBWarnings("EI")
    record PutClusterElement(
        String node, String clusterElementType, Map<String, ?> element) implements WorkflowOperation {
    }

    /**
     * The place of a new task: next to a node, or in a slot of a task that holds nested tasks.
     *
     * @param after       the name of the task or trigger it follows
     * @param before      the name of the task it precedes
     * @param parent      the name of the task that will hold it
     * @param slot        the slot of the parent, such as {@code caseTrue}; optional when the parent has only one
     * @param index       the index in the slot, or {@code null} for its end
     * @param caseKey     the key of the case, for the slot {@code cases}; an unknown key adds a case
     * @param branchIndex the index of the branch, for the slot {@code branches}; the number of branches adds one
     */
    record TaskPosition(
        @Nullable String after, @Nullable String before, @Nullable String parent, @Nullable String slot,
        @Nullable Integer index, @Nullable String caseKey, @Nullable Integer branchIndex) {
    }

    /**
     * @param definition the new definition
     * @param modified   whether the new definition differs from the given one
     * @param created    the names of the nodes that are new
     * @param changed    the names of the remaining nodes that differ from before or sit in another slot
     * @param removed    the names of the nodes that are gone, nested ones included
     * @param warnings   what the caller should check
     */
    @SuppressFBWarnings("EI")
    record WorkflowEditResult(
        String definition, boolean modified, List<String> created, List<String> changed, List<String> removed,
        List<String> warnings) {
    }
}
