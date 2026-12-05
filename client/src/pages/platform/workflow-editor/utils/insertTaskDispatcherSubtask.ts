import {WorkflowTask} from '@/shared/middleware/platform/configuration';
import {TaskDispatcherContextType} from '@/shared/types';

import useLayoutDirectionStore from '../stores/useLayoutDirectionStore';
import useWorkflowDataStore from '../stores/useWorkflowDataStore';
import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import getRecursivelyUpdatedTasks from './getRecursivelyUpdatedTasks';
import getTaskDispatcherComponentName from './getTaskDispatcherComponentName';
import {applyGraphMemberInsertion} from './graph/graphMemberInsertion';
import {TASK_DISPATCHER_CONFIG} from './taskDispatcherConfig';

interface InsertTaskDispatcherSubtaskProps {
    newTask: WorkflowTask;
    placeholderId?: string;
    taskDispatcherContext: TaskDispatcherContextType;
    tasks: Array<WorkflowTask>;
}

/**
 * Insert a new task into the task dispatcher subtask list.
 */
export default function insertTaskDispatcherSubtask({
    newTask,
    placeholderId,
    taskDispatcherContext,
    tasks,
}: InsertTaskDispatcherSubtaskProps): Array<WorkflowTask> {
    const taskDispatcherId = taskDispatcherContext.taskDispatcherId;

    const componentName = getTaskDispatcherComponentName(
        taskDispatcherId ?? '',
        tasks
    ) as keyof typeof TASK_DISPATCHER_CONFIG;

    const config = TASK_DISPATCHER_CONFIG[componentName];

    if (!config) {
        console.error(`Unknown task dispatcher type: ${componentName}`);

        return tasks;
    }

    const {extractContextFromPlaceholder, getSubtasks, getTask, initializeParameters, updateTaskParameters} = config;

    let targetTaskDispatcher = tasks.find((task) => task.name === taskDispatcherId);

    if (!targetTaskDispatcher) {
        targetTaskDispatcher = getTask({taskDispatcherId, tasks});
    }

    if (!targetTaskDispatcher) {
        return tasks;
    }

    if (!targetTaskDispatcher.parameters) {
        targetTaskDispatcher.parameters = initializeParameters();
    }

    let context: TaskDispatcherContextType = {...taskDispatcherContext};

    if (placeholderId && context.index === 0) {
        if (componentName === 'parallel') {
            context = {
                ...context,
                index: targetTaskDispatcher.parameters?.tasks?.length,
            };
        } else if (componentName === 'each') {
            context = {
                ...context,
                index: 0,
            };
        } else {
            const placeholderContext = extractContextFromPlaceholder(placeholderId);

            context = {...context, ...placeholderContext};
        }
    }

    if (componentName === 'each') {
        const updatedTaskDispatcherTask = {
            ...targetTaskDispatcher,
            parameters: {
                ...targetTaskDispatcher.parameters,
                iteratee: newTask,
            },
        };

        return getRecursivelyUpdatedTasks(tasks, updatedTaskDispatcherTask);
    }

    const subtasks = getSubtasks({context, task: targetTaskDispatcher});

    let updatedSubtasks: Array<WorkflowTask>;

    if (context.index === undefined || context.index === -1 || typeof context.index !== 'number') {
        updatedSubtasks = [...subtasks, newTask];
    } else {
        updatedSubtasks = [...subtasks];

        updatedSubtasks.splice(context.index, 0, newTask);

        // Clear main-axis of saved positions for subtasks after the insertion
        // point so the layout can shift them, but preserve cross-axis customization.
        const direction = useLayoutDirectionStore.getState().layoutDirection;
        const mainAxis = direction === 'TB' ? 'y' : 'x';
        const crossAxis = direction === 'TB' ? 'x' : 'y';

        for (
            let subtaskIndex = context.index + 1;
            componentName !== 'graph' && subtaskIndex < updatedSubtasks.length;
            subtaskIndex++
        ) {
            const subtask = updatedSubtasks[subtaskIndex];

            if (subtask.metadata?.ui?.nodePosition) {
                const savedCrossValue = subtask.metadata.ui.nodePosition[crossAxis];

                updatedSubtasks[subtaskIndex] = {
                    ...subtask,
                    metadata: {
                        ...subtask.metadata,
                        ui: {
                            ...subtask.metadata.ui,
                            nodePosition: {
                                [crossAxis]: savedCrossValue,
                                [mainAxis]: undefined,
                            } as {x: number; y: number},
                        },
                    },
                };
            }
        }
    }

    let updatedTaskDispatcherTask = updateTaskParameters({context, task: targetTaskDispatcher, updatedSubtasks});

    if (componentName === 'graph') {
        updatedTaskDispatcherTask = applyGraphMemberInsertion({
            direction: useLayoutDirectionStore.getState().layoutDirection,
            nodes: useWorkflowDataStore.getState().nodes,
            pendingConnection: consumeGraphPendingConnection(targetTaskDispatcher.name),
            previousGraphTask: targetTaskDispatcher,
            updatedGraphTask: updatedTaskDispatcherTask,
        });
    }

    return getRecursivelyUpdatedTasks(tasks, updatedTaskDispatcherTask);
}

function consumeGraphPendingConnection(graphId: string) {
    const {graphPendingConnection, setGraphPendingConnection} = useWorkflowEditorStore.getState();

    if (graphPendingConnection?.graphId !== graphId) {
        return undefined;
    }

    setGraphPendingConnection(undefined);

    return graphPendingConnection;
}
