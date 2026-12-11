import {WorkflowInput, WorkflowTask, WorkflowTrigger} from '@/shared/middleware/platform/configuration';

import {WorkflowIssueI} from '../stores/useWorkflowIssuesStore';
import getAvailableTaskNamesByTaskName from './getAvailableTaskNamesByTaskName';
import {getDisabledNodeReferences} from './getDisabledNodeReferences';
import getDuplicateNodeNames from './getDuplicateNodeNames';
import {getEffectivelyDisabledTaskNames} from './getEffectivelyDisabledTaskNames';
import {forEachNestedTaskGroup} from './taskTraversalUtils';

const DATA_PILL_PATTERN = /\$\{([^}]+)}/g;
const REFERENCE_ROOT_PATTERN = /^([a-zA-Z_][a-zA-Z0-9_]*)/;
const NESTED_TASK_KEYS = new Set([
    'branches',
    'caseFalse',
    'caseTrue',
    'cases',
    'default',
    'iteratee',
    'main-branch',
    'on-error-branch',
    'tasks',
]);

interface CollectWorkflowIssuesProps {
    inputs?: Array<Pick<WorkflowInput, 'name'>>;
    tasks?: Array<WorkflowTask>;
    triggers?: Array<WorkflowTrigger>;
}

function collectNestedTasks(
    tasks: Array<WorkflowTask>,
    collectedTasks: Array<WorkflowTask>,
    collectedNames: Set<string>
): void {
    for (const currentTask of tasks) {
        if (!collectedNames.has(currentTask.name)) {
            collectedNames.add(currentTask.name);

            collectedTasks.push(currentTask);
        }

        if (currentTask.parameters) {
            forEachNestedTaskGroup(currentTask.parameters as Record<string, unknown>, (nestedTasks) =>
                collectNestedTasks(nestedTasks, collectedTasks, collectedNames)
            );
        }
    }
}

function collectTasks(tasks: Array<WorkflowTask>, collectedTasks: Array<WorkflowTask>): void {
    const collectedNames = new Set<string>();

    for (const currentTask of tasks) {
        collectedTasks.push(currentTask);
        collectedNames.add(currentTask.name);
    }

    for (const currentTask of tasks) {
        if (currentTask.parameters) {
            forEachNestedTaskGroup(currentTask.parameters as Record<string, unknown>, (nestedTasks) =>
                collectNestedTasks(nestedTasks, collectedTasks, collectedNames)
            );
        }
    }
}

function collectExpressions(value: unknown, expressions: Array<string>): void {
    if (typeof value === 'string') {
        for (const match of value.matchAll(DATA_PILL_PATTERN)) {
            expressions.push(match[1]);
        }

        return;
    }

    if (Array.isArray(value)) {
        for (const item of value) {
            collectExpressions(item, expressions);
        }

        return;
    }

    if (value && typeof value === 'object') {
        for (const [key, nestedValue] of Object.entries(value)) {
            if (!NESTED_TASK_KEYS.has(key)) {
                collectExpressions(nestedValue, expressions);
            }
        }
    }
}

function getDisabledReferenceMessage(disabledTaskName: string): string {
    return `References disabled node ${disabledTaskName} — it will not run, so this value will not resolve`;
}

function collectDisabledReferenceIssues(
    nodeName: string,
    parameters: unknown,
    disabledTaskNames: Set<string>,
    issues: Array<WorkflowIssueI>
): void {
    for (const disabledTaskName of getDisabledNodeReferences(parameters, disabledTaskNames)) {
        issues.push({
            kind: 'DISABLED_REFERENCE',
            message: getDisabledReferenceMessage(disabledTaskName),
            nodeName,
            severity: 'WARNING',
            source: 'SWEEP',
        });
    }
}

function collectClusterElementDisabledReferenceIssues(
    clusterElements: unknown,
    disabledTaskNames: Set<string>,
    issues: Array<WorkflowIssueI>
): void {
    if (!clusterElements || typeof clusterElements !== 'object') {
        return;
    }

    for (const clusterElementValue of Object.values(clusterElements)) {
        const clusterElementItems = Array.isArray(clusterElementValue) ? clusterElementValue : [clusterElementValue];

        for (const clusterElementItem of clusterElementItems) {
            if (!clusterElementItem || typeof clusterElementItem !== 'object' || !clusterElementItem.name) {
                continue;
            }

            collectDisabledReferenceIssues(
                clusterElementItem.name,
                clusterElementItem.parameters,
                disabledTaskNames,
                issues
            );

            collectClusterElementDisabledReferenceIssues(clusterElementItem.clusterElements, disabledTaskNames, issues);
        }
    }
}

export default function collectWorkflowIssues({
    inputs = [],
    tasks = [],
    triggers = [],
}: CollectWorkflowIssuesProps): Array<WorkflowIssueI> {
    const allTasks: Array<WorkflowTask> = [];

    collectTasks(tasks, allTasks);

    const taskNames = new Set(allTasks.map((currentTask) => currentTask.name));
    const availableTaskNamesByTaskName = getAvailableTaskNamesByTaskName(tasks);
    const disabledTaskNames = getEffectivelyDisabledTaskNames(tasks);

    const knownNames = new Set<string>([
        ...triggers.map((currentTrigger) => currentTrigger.name),
        ...allTasks.map((currentTask) => currentTask.name),
        ...inputs.map((input) => input.name),
    ]);

    const issues: Array<WorkflowIssueI> = getDuplicateNodeNames(allTasks, triggers).map((duplicateNodeName) => ({
        kind: 'DUPLICATE_NODE_NAME',
        message: `Node names must be unique. Duplicate node name: ${duplicateNodeName}`,
        nodeName: duplicateNodeName,
        severity: 'ERROR',
        source: 'SWEEP',
    }));

    for (const currentTask of allTasks) {
        if (disabledTaskNames.has(currentTask.name)) {
            continue;
        }

        const expressions: Array<string> = [];
        const reportedExpressions = new Set<string>();

        collectExpressions(currentTask.parameters, expressions);

        const availableTaskNames = availableTaskNamesByTaskName.get(currentTask.name);

        for (const expression of expressions) {
            const rootMatch = REFERENCE_ROOT_PATTERN.exec(expression);

            if (!rootMatch || reportedExpressions.has(expression)) {
                continue;
            }

            const isFunctionCall = expression[rootMatch[0].length] === '(';

            if (isFunctionCall) {
                continue;
            }

            const referencedName = rootMatch[1];

            if (knownNames.has(referencedName)) {
                if (availableTaskNames && taskNames.has(referencedName) && !availableTaskNames.has(referencedName)) {
                    reportedExpressions.add(expression);

                    issues.push({
                        kind: 'TASK_ORDER',
                        message: `"${referencedName}" does not run before this node, so its output is not available here (referenced as ${expression})`,
                        nodeName: currentTask.name,
                        propertyPath: expression,
                        severity: 'ERROR',
                        source: 'SWEEP',
                    });
                }

                continue;
            }

            reportedExpressions.add(expression);

            issues.push({
                kind: 'BROKEN_REFERENCE',
                message: `"${referencedName}" is missing from the workflow (referenced as ${expression})`,
                nodeName: currentTask.name,
                propertyPath: expression,
                severity: 'ERROR',
                source: 'SWEEP',
            });
        }
    }

    if (disabledTaskNames.size > 0) {
        for (const currentTask of allTasks) {
            if (disabledTaskNames.has(currentTask.name)) {
                continue;
            }

            collectDisabledReferenceIssues(currentTask.name, currentTask.parameters, disabledTaskNames, issues);

            collectClusterElementDisabledReferenceIssues(currentTask.clusterElements, disabledTaskNames, issues);
        }
    }

    return issues;
}
