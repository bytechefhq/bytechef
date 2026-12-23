import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import getAllTasksRecursively from '@/pages/platform/workflow-editor/utils/getAllTasksRecursively';
import getFormattedName from '@/pages/platform/workflow-editor/utils/getFormattedName';
import saveWorkflowDefinition from '@/pages/platform/workflow-editor/utils/saveWorkflowDefinition';
import {TASK_DISPATCHER_NAMES} from '@/shared/constants';
import {WorkflowTask} from '@/shared/middleware/platform/configuration';
import {
    BranchCaseType,
    ClusterElementItemType,
    ClusterElementsType,
    GraphTransitionType,
    NodeDataType,
    TaskDispatcherContextType,
    UpdateWorkflowMutationType,
} from '@/shared/types';

import {isDynamicTransitionTarget} from './graph/graphTransitionMutations';

type TaskParametersType = NonNullable<WorkflowTask['parameters']>;

interface PasteNodeI {
    cancelWorkflowQueries?: () => void;
    nodeIndex?: number;
    sourceNodeName?: string;
    taskDispatcherContext?: TaskDispatcherContextType;
    updateWorkflowMutation: UpdateWorkflowMutationType;
}

const isTaskDispatcher = (componentName: string): boolean => TASK_DISPATCHER_NAMES.includes(componentName);

function collectClusterElementNames(clusterElements: ClusterElementsType | undefined, names: Set<string>) {
    if (!clusterElements || Array.isArray(clusterElements)) {
        return;
    }

    for (const elementValue of Object.values(clusterElements)) {
        if (!elementValue) {
            continue;
        }

        const elements = Array.isArray(elementValue) ? elementValue : [elementValue];

        for (const element of elements) {
            if (element.name) {
                names.add(element.name);
            }

            collectClusterElementNames(element.clusterElements as ClusterElementsType | undefined, names);
        }
    }
}

function collectWorkflowNames(
    tasks: Array<WorkflowTask>,
    triggers: Array<{name: string}>,
    nodes: Array<{data?: unknown}>
): Set<string> {
    const names = new Set<string>();

    for (const task of getAllTasksRecursively(tasks)) {
        names.add(task.name);

        collectClusterElementNames(task.clusterElements as ClusterElementsType | undefined, names);
    }

    for (const trigger of triggers) {
        names.add(trigger.name);
    }

    for (const node of nodes) {
        const nodeName = (node.data as NodeDataType | undefined)?.name;

        if (nodeName) {
            names.add(nodeName);
        }
    }

    return names;
}

function reservePastedName(originalName: string | undefined, componentName: string, reservedNames: Set<string>) {
    const pastedName =
        originalName && !reservedNames.has(originalName)
            ? originalName
            : getFormattedName(componentName, reservedNames);

    reservedNames.add(pastedName);

    return pastedName;
}

const getNextAvailableName = (copiedLabel: string, existingLabels: string[]): string => {
    let counter = 1;

    const escapedCopiedLabel = copiedLabel.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

    const labelWithCounterRegex = new RegExp(`^${escapedCopiedLabel} \\((\\d+)\\)$`);

    existingLabels.forEach((label) => {
        const matchingLabel = label.match(labelWithCounterRegex);

        if (matchingLabel) {
            const number = parseInt(matchingLabel[1], 10);

            if (number >= counter) {
                counter = number + 1;
            }
        }
    });

    return `${copiedLabel} (${counter})`;
};

function recursivelyStripEmptyValuesFromParameters(parameters: Record<string, unknown>): Record<string, unknown> {
    const result: Record<string, unknown> = {};

    for (const [key, value] of Object.entries(parameters)) {
        if (value === null || value === undefined || value === '') {
            continue;
        }

        if (Array.isArray(value)) {
            if (value.length > 0) {
                result[key] = value;
            }
        } else if (typeof value === 'object') {
            const stripped = recursivelyStripEmptyValuesFromParameters(value as Record<string, unknown>);

            if (Object.keys(stripped).length > 0) {
                result[key] = stripped;
            }
        } else {
            result[key] = value;
        }
    }

    return result;
}

function renameClusterElements(
    clusterElements: ClusterElementsType,
    reservedNames: Set<string>,
    renamedElementNames: Map<string, string>
): ClusterElementsType {
    const renameElement = (element: ClusterElementItemType): ClusterElementItemType => {
        const elementComponentName = element.type?.split('/')?.[0];

        if (!elementComponentName) {
            return element;
        }

        const newName = reservePastedName(element.name, elementComponentName, reservedNames);

        if (element.name && element.name !== newName) {
            renamedElementNames.set(element.name, newName);
        }

        const updatedElement: ClusterElementItemType = {
            ...element,
            metadata: element.metadata
                ? {...element.metadata, ui: {...element.metadata.ui, nodePosition: undefined}}
                : undefined,
            name: newName,
        };

        if (updatedElement.clusterElements) {
            updatedElement.clusterElements = renameClusterElements(
                updatedElement.clusterElements as ClusterElementsType,
                reservedNames,
                renamedElementNames
            );
        }

        return updatedElement;
    };

    const result: ClusterElementsType = {};

    for (const [elementType, elementValue] of Object.entries(clusterElements)) {
        if (elementValue === null) {
            result[elementType] = null;
        } else if (Array.isArray(elementValue)) {
            result[elementType] = elementValue.map(renameElement);
        } else {
            result[elementType] = renameElement(elementValue);
        }
    }

    return result;
}

const EXPRESSION_PLACEHOLDER_PATTERN = /\$\{[^}]*}/g;
const EXPRESSION_TOKEN_PATTERN = /'(?:[^']|'')*'|"[^"]*"|(?<![\w.$])[A-Za-z_]\w*/g;
const LITERAL_PREFIX = '=literal:';

function renameInExpression(expression: string, renamedElementNames: Map<string, string>): string {
    return expression.replace(EXPRESSION_TOKEN_PATTERN, (token) => renamedElementNames.get(token) ?? token);
}

/**
 * The agents of a Spring Agent refer to each other: in expressions, and by name in the routes of a graph or a
 * conditional.
 */
function renameElementReferences(value: unknown, renamedElementNames: Map<string, string>, key?: string): unknown {
    if (typeof value === 'string') {
        if (value.startsWith(LITERAL_PREFIX)) {
            return value;
        }

        if (value.startsWith('=')) {
            return `=${renameInExpression(value.slice(1), renamedElementNames)}`;
        }

        if (key === 'from' || key === 'to' || key === 'startNode') {
            return renamedElementNames.get(value) ?? value;
        }

        return value.replace(EXPRESSION_PLACEHOLDER_PATTERN, (placeholder) =>
            renameInExpression(placeholder, renamedElementNames)
        );
    }

    if (Array.isArray(value)) {
        return value.map((item) => renameElementReferences(item, renamedElementNames));
    }

    if (value !== null && typeof value === 'object') {
        return Object.fromEntries(
            Object.entries(value).map(([entryKey, entryValue]) => [
                entryKey,
                renameElementReferences(entryValue, renamedElementNames, entryKey),
            ])
        );
    }

    return value;
}

function renameAgentReferences(
    clusterElements: ClusterElementsType,
    renamedElementNames: Map<string, string>
): ClusterElementsType {
    const renameReferences = (element: ClusterElementItemType): ClusterElementItemType => ({
        ...element,
        ...(element.clusterElements
            ? {
                  clusterElements: renameAgentReferences(
                      element.clusterElements as ClusterElementsType,
                      renamedElementNames
                  ),
              }
            : {}),
        ...(element.parameters
            ? {
                  parameters: renameElementReferences(
                      element.parameters,
                      renamedElementNames
                  ) as ClusterElementItemType['parameters'],
              }
            : {}),
    });

    return Object.fromEntries(
        Object.entries(clusterElements).map(([elementType, elementValue]) => {
            if (!elementValue) {
                return [elementType, elementValue];
            }

            return [
                elementType,
                Array.isArray(elementValue) ? elementValue.map(renameReferences) : renameReferences(elementValue),
            ];
        })
    ) as ClusterElementsType;
}

function renameNestedTasks({
    componentName,
    parameters,
    reservedNames,
}: {
    parameters: TaskParametersType;
    componentName: string;
    reservedNames: Set<string>;
}): TaskParametersType {
    const renamedTaskNames = new Map<string, string>();

    const renameTask = (task: WorkflowTask) => {
        const subtaskComponentName = task.type?.split('/')?.[0];

        if (!subtaskComponentName) {
            return;
        }

        if (task.metadata?.ui) {
            task.metadata.ui = {...task.metadata.ui, nodePosition: undefined};
        }

        const newName = reservePastedName(task.name, subtaskComponentName, reservedNames);

        renamedTaskNames.set(task.name, newName);

        task.name = newName;

        if (isTaskDispatcher(subtaskComponentName) && task.parameters) {
            task.parameters = renameNestedTasks({
                componentName: subtaskComponentName,
                parameters: task.parameters,
                reservedNames,
            });
        }
    };

    switch (componentName) {
        case 'condition':
            if (Array.isArray(parameters.caseTrue)) {
                (parameters.caseTrue as WorkflowTask[]).forEach(renameTask);
            }

            if (Array.isArray(parameters.caseFalse)) {
                (parameters.caseFalse as WorkflowTask[]).forEach(renameTask);
            }

            break;
        case 'branch':
            if (Array.isArray(parameters.cases)) {
                (parameters.cases as BranchCaseType[]).forEach((caseItem) => caseItem.tasks?.forEach(renameTask));
            }

            if (Array.isArray(parameters.default)) {
                (parameters.default as WorkflowTask[]).forEach(renameTask);
            }

            break;
        case 'loop':
        case 'map':
            if (Array.isArray(parameters.iteratee)) {
                (parameters.iteratee as WorkflowTask[]).forEach(renameTask);
            }

            break;
        case 'each':
            if (parameters.iteratee && typeof parameters.iteratee === 'object' && !Array.isArray(parameters.iteratee)) {
                renameTask(parameters.iteratee as WorkflowTask);
            }

            break;
        case 'parallel':
            if (Array.isArray(parameters.tasks)) {
                (parameters.tasks as WorkflowTask[]).forEach(renameTask);
            }

            break;
        case 'fork-join':
            if (Array.isArray(parameters.branches)) {
                (parameters.branches as WorkflowTask[][]).forEach((branch) => branch.forEach(renameTask));
            }

            break;
        case 'graph':
            if (Array.isArray(parameters.nodes)) {
                (parameters.nodes as WorkflowTask[]).forEach(renameTask);
            }

            if (Array.isArray(parameters.transitions)) {
                parameters.transitions = (parameters.transitions as GraphTransitionType[]).map((transition) => ({
                    ...transition,
                    from: renamedTaskNames.get(transition.from) ?? transition.from,
                    to: isDynamicTransitionTarget(transition.to)
                        ? transition.to
                        : (renamedTaskNames.get(transition.to) ?? transition.to),
                }));
            }

            if (typeof parameters.startNode === 'string') {
                parameters.startNode = renamedTaskNames.get(parameters.startNode) ?? parameters.startNode;
            }

            break;
        case 'on-error':
            if (Array.isArray(parameters['main-branch'])) {
                (parameters['main-branch'] as WorkflowTask[]).forEach(renameTask);
            }

            if (Array.isArray(parameters['on-error-branch'])) {
                (parameters['on-error-branch'] as WorkflowTask[]).forEach(renameTask);
            }

            break;
        default:
            break;
    }

    return parameters;
}

export default function pasteNode({
    cancelWorkflowQueries,
    nodeIndex: directNodeIndex,
    sourceNodeName,
    taskDispatcherContext,
    updateWorkflowMutation,
}: PasteNodeI) {
    const {copiedNode, copiedWorkflowId} = useWorkflowEditorStore.getState();

    if (!copiedNode) {
        return;
    }

    const {nodes, workflow} = useWorkflowDataStore.getState();

    if (copiedWorkflowId !== workflow.id) {
        return;
    }

    if (!workflow.definition) {
        return;
    }

    let definitionTasks: Array<WorkflowTask>;
    let definitionTriggers: Array<{name: string}>;

    try {
        const workflowDefinition = JSON.parse(workflow.definition);

        definitionTasks = workflowDefinition.tasks ?? [];
        definitionTriggers = workflowDefinition.triggers ?? [];
    } catch {
        return;
    }

    let resolvedNodeIndex: number | undefined = directNodeIndex;

    if (resolvedNodeIndex === undefined && sourceNodeName) {
        if (!taskDispatcherContext?.taskDispatcherId) {
            let sourceIndex = definitionTasks.findIndex((task) => task.name === sourceNodeName);

            if (sourceIndex === -1) {
                const sourceNode = nodes.find((node) => node.id === sourceNodeName);

                const resolvedName = sourceNode?.data?.taskDispatcherId as string | undefined;

                if (resolvedName) {
                    sourceIndex = definitionTasks.findIndex((task) => task.name === resolvedName);
                } else if (sourceNode?.data?.trigger) {
                    resolvedNodeIndex = 0;
                }
            }

            if (resolvedNodeIndex === undefined) {
                resolvedNodeIndex = sourceIndex !== -1 ? sourceIndex + 1 : undefined;
            }
        }
    }

    const copiedTaskName = copiedNode.workflowNodeName ?? copiedNode.name;

    const reservedNames = collectWorkflowNames(definitionTasks, definitionTriggers, nodes);

    const newName = reservePastedName(copiedTaskName, copiedNode.componentName, reservedNames);

    const clonedParameters = structuredClone(copiedNode.parameters ?? {});
    const workflowDefinitionTask = definitionTasks.find((task) => task.name === copiedTaskName) as
        {clusterElements?: ClusterElementsType} | undefined;

    const clonedClusterElements = workflowDefinitionTask?.clusterElements
        ? structuredClone(workflowDefinitionTask.clusterElements)
        : copiedNode.clusterElements && !Array.isArray(copiedNode.clusterElements)
          ? structuredClone(copiedNode.clusterElements)
          : undefined;

    const shouldResetLayout = nodes.some(
        (node) => (node.data as NodeDataType)?.metadata?.ui?.nodePosition !== undefined
    );

    if (isTaskDispatcher(copiedNode.componentName)) {
        renameNestedTasks({
            componentName: copiedNode.componentName,
            parameters: clonedParameters,
            reservedNames,
        });
    }

    const renamedElementNames = new Map<string, string>();

    const renamedClusterElements = clonedClusterElements
        ? renameAgentReferences(
              renameClusterElements(clonedClusterElements, reservedNames, renamedElementNames),
              renamedElementNames
          )
        : undefined;

    const cleanedParameters = recursivelyStripEmptyValuesFromParameters(clonedParameters);

    const existingLabels = nodes.map((node) => node.data?.label).filter((label): label is string => !!label);

    const finalLabel = existingLabels.includes(copiedNode.label ?? '')
        ? getNextAvailableName(copiedNode.label ?? '', existingLabels)
        : (copiedNode.label ?? '');

    let cleanedMetadata = undefined;

    if (copiedNode.metadata) {
        const {ui, ...restMetadata} = copiedNode.metadata;

        const restUi = Object.fromEntries(Object.entries(ui || {}).filter(([key]) => key !== 'nodePosition'));

        const cleanedUi = Object.keys(restUi).length > 0 ? restUi : undefined;

        if (Object.keys(restMetadata).length > 0 || cleanedUi) {
            cleanedMetadata = {
                ...restMetadata,
                ...(cleanedUi ? {ui: cleanedUi} : {}),
            };
        }
    }

    const newNodeData = {
        ...copiedNode,
        clusterElements: renamedClusterElements ?? copiedNode.clusterElements,
        label: finalLabel,
        metadata: cleanedMetadata,
        name: newName,
        parameters: cleanedParameters,
        workflowNodeName: finalLabel,
    };

    if (shouldResetLayout) {
        useWorkflowEditorStore.getState().setResetWorkflowLayout(true);
    }

    if (cancelWorkflowQueries) {
        cancelWorkflowQueries();
    }

    void saveWorkflowDefinition({
        nodeData: newNodeData,
        nodeIndex: resolvedNodeIndex,
        taskDispatcherContext,
        updateWorkflowMutation,
    });
}
