import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {WorkflowTask} from '@/shared/middleware/platform/configuration';
import {NodeDataType, WorkflowDefinitionType} from '@/shared/types';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render} from '@testing-library/react';
import {ReactFlowProvider} from '@xyflow/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkflowDataStore from '../../stores/useWorkflowDataStore';
import useWorkflowEditorStore from '../../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../../stores/useWorkflowNodeDetailsPanelStore';
import {setWorkflowMutating} from '../../utils/workflowMutationGuard';
import AiAgentNode from '../AiAgentNode';
import WorkflowNode from '../WorkflowNode';

interface RecordedMenuProps {
    canPaste: boolean;
    onCopy: () => void;
    onCut: () => void;
    onDelete: () => void;
    onPaste: () => void;
    showCopyAction: boolean;
    showCutAction: boolean;
    showDeleteAction: boolean;
    showDisableAction: boolean;
}

const hoisted = vi.hoisted(() => ({
    contextMenuProps: {value: undefined as unknown},
    dropdownMenuProps: {value: undefined as unknown},
    mutate: vi.fn(),
}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodeContextMenu', () => ({
    default: ({children, ...menuProps}: {children: ReactNode}) => {
        hoisted.contextMenuProps.value = menuProps;

        return <div>{children}</div>;
    },
}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodeDropdownMenu', () => ({
    default: (menuProps: Record<string, unknown>) => {
        hoisted.dropdownMenuProps.value = menuProps;

        return null;
    },
}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodesPopoverMenu', () => ({default: () => null}));

vi.mock('@/pages/platform/workflow-editor/providers/workflowEditorProvider', () => ({
    useWorkflowEditor: () => ({
        cancelWorkflowQueries: vi.fn(),
        invalidateWorkflowQueries: vi.fn(),
        updateWorkflowMutation: {mutate: hoisted.mutate},
    }),
}));

vi.mock('@/shared/queries/platform/workflowNodeDescriptions.queries', () => ({
    useGetWorkflowNodeDescriptionQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/queries/platform/clusterElementDefinitions.queries', () => ({
    useGetClusterElementDefinitionQuery: () => ({data: undefined}),
}));

vi.mock('../../hooks/useNodeClick', () => ({default: () => vi.fn()}));

vi.mock('../ClusterFrameShell', () => ({
    default: ({children}: {children: ReactNode}) => <div>{children}</div>,
}));

const AI_AGENT_TASK: WorkflowTask = {
    clusterRoot: true,
    label: 'Support agent',
    name: 'aiAgent_1',
    type: 'aiAgent/v1/chat',
};

const SLACK_TASK: WorkflowTask = {label: 'Notify team', name: 'slack_1', type: 'slack/v1/send'};

const LAST_TASK: WorkflowTask = {label: 'Last', name: 'logger_1', type: 'logger/v1/info'};

const COPIED_NODE: NodeDataType = {
    componentName: 'httpClient',
    label: 'Fetch',
    name: 'httpClient_1',
    operationName: 'get',
    version: 1,
    workflowNodeName: 'httpClient_1',
};

const NODE_KINDS = [
    {Component: AiAgentNode, kind: 'AiAgentNode', task: AI_AGENT_TASK},
    {Component: WorkflowNode, kind: 'WorkflowNode', task: SLACK_TASK},
];

function makeNodeData(task: WorkflowTask, overrides: Partial<NodeDataType> = {}): NodeDataType {
    const [componentName, , operationName] = task.type.split('/');

    return {
        clusterRoot: task.clusterRoot,
        componentName,
        label: 'Stale canvas label',
        name: task.name,
        operationName,
        workflowNodeName: task.name,
        ...overrides,
    };
}

function setWorkflowTasks(definitionTasks: Array<WorkflowTask>, tasks = definitionTasks) {
    useWorkflowDataStore.setState({
        nodes: [],
        workflow: {
            definition: JSON.stringify({tasks: definitionTasks}),
            id: 'workflow-1',
            nodeNames: [],
            tasks,
            triggers: [],
            version: 1,
        },
    });
}

function renderNode(Component: typeof WorkflowNode, data: NodeDataType): RecordedMenuProps {
    render(
        <QueryClientProvider client={new QueryClient()}>
            <TooltipProvider>
                <ReactFlowProvider>
                    <Component data={data} id={data.name} />
                </ReactFlowProvider>
            </TooltipProvider>
        </QueryClientProvider>
    );

    return hoisted.contextMenuProps.value as RecordedMenuProps;
}

function getSavedTasks(): Array<WorkflowTask> {
    expect(hoisted.mutate).toHaveBeenCalledTimes(1);

    const {tasks}: WorkflowDefinitionType = JSON.parse(hoisted.mutate.mock.calls[0][0].workflow.definition);

    return tasks as Array<WorkflowTask>;
}

function getTaskNames(tasks: Array<WorkflowTask>) {
    return tasks.map((task) => task.name);
}

describe.each(NODE_KINDS)('$kind menu actions', ({Component, task}) => {
    beforeEach(() => {
        vi.useFakeTimers();
        vi.clearAllMocks();

        setWorkflowMutating('workflow-1', false);
        setWorkflowTasks([task, LAST_TASK]);

        useWorkflowEditorStore.setState({
            copiedNode: undefined,
            copiedWorkflowId: undefined,
            rootClusterElementNodeData: undefined,
        });
        useWorkflowNodeDetailsPanelStore.setState({currentNode: undefined, workflowNodeDetailsPanelOpen: false});
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('offers copy, cut, delete and disable in both menus', () => {
        renderNode(Component, makeNodeData(task));

        const expectedActions = {
            canPaste: false,
            showCopyAction: true,
            showCutAction: true,
            showDeleteAction: true,
            showDisableAction: true,
        };

        expect(hoisted.contextMenuProps.value).toMatchObject(expectedActions);
        expect(hoisted.dropdownMenuProps.value).toMatchObject(expectedActions);
    });

    it('copies the node under its current label 200 ms after the menu item is chosen', () => {
        const {onCopy} = renderNode(Component, makeNodeData(task));

        onCopy();

        act(() => vi.advanceTimersByTime(199));

        expect(useWorkflowEditorStore.getState().copiedNode).toBeUndefined();

        act(() => vi.advanceTimersByTime(1));

        expect(useWorkflowEditorStore.getState().copiedNode).toMatchObject({label: task.label, name: task.name});
        expect(useWorkflowEditorStore.getState().copiedWorkflowId).toBe('workflow-1');
        expect(hoisted.mutate).not.toHaveBeenCalled();
    });

    it('cuts the node by deleting it at once and keeping its label for the delayed copy', () => {
        const {onCut} = renderNode(Component, makeNodeData(task));

        act(() => onCut());

        expect(getTaskNames(getSavedTasks())).toEqual(['logger_1']);

        act(() => vi.advanceTimersByTime(200));

        expect(useWorkflowEditorStore.getState().copiedNode).toMatchObject({label: task.label, name: task.name});
    });

    it('deletes the node and closes the panel that shows it', () => {
        const nodeData = makeNodeData(task);

        useWorkflowNodeDetailsPanelStore.setState({currentNode: nodeData, workflowNodeDetailsPanelOpen: true});

        const {onDelete} = renderNode(Component, nodeData);

        act(() => onDelete());

        expect(getTaskNames(getSavedTasks())).toEqual(['logger_1']);
        expect(useWorkflowNodeDetailsPanelStore.getState().workflowNodeDetailsPanelOpen).toBe(false);
    });

    it('pastes after a top-level node', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        const {canPaste, onPaste} = renderNode(Component, makeNodeData(task));

        expect(canPaste).toBe(true);

        act(() => onPaste());

        expect(getTaskNames(getSavedTasks())).toEqual([task.name, 'httpClient_1', 'logger_1']);
    });

    it('pastes after a node nested in a loop, inside that loop', () => {
        const loopTask: WorkflowTask = {
            name: 'loop_1',
            parameters: {iteratee: [task, LAST_TASK]},
            type: 'loop/v1',
        };

        setWorkflowTasks([loopTask], [loopTask, task, LAST_TASK]);

        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        const {onPaste} = renderNode(Component, makeNodeData(task, {loopData: {index: 0, loopId: 'loop_1'}}));

        act(() => onPaste());

        const savedTasks = getSavedTasks();

        expect(getTaskNames(savedTasks)).toEqual(['loop_1']);
        expect(getTaskNames(savedTasks[0].parameters?.iteratee)).toEqual([task.name, 'httpClient_1', 'logger_1']);
    });

    it('pastes after the each that holds the node, keeping the node in it', () => {
        const eachTask: WorkflowTask = {name: 'each_1', parameters: {iteratee: task}, type: 'each/v1'};

        setWorkflowTasks([eachTask, LAST_TASK], [eachTask, task, LAST_TASK]);

        useWorkflowDataStore.setState({
            nodes: [
                {
                    data: makeNodeData(eachTask, {taskDispatcher: true, taskDispatcherId: 'each_1'}),
                    id: 'each_1',
                    position: {x: 0, y: 0},
                },
            ],
        });
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        const {onPaste} = renderNode(Component, makeNodeData(task, {eachData: {eachId: 'each_1', index: 0}}));

        act(() => onPaste());

        const savedTasks = getSavedTasks();

        expect(getTaskNames(savedTasks)).toEqual(['each_1', 'httpClient_1', 'logger_1']);
        expect(savedTasks[0].parameters?.iteratee).toMatchObject({name: task.name});
    });
});
