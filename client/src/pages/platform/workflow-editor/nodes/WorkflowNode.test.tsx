import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {NodeDataType} from '@/shared/types';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen} from '@testing-library/react';
import {ReactFlowProvider} from '@xyflow/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkflowIssuesStore from '../stores/useWorkflowIssuesStore';
import {CANVAS_DRAG_DATA_TYPE, TRIGGER_DRAG_DATA_TYPE} from '../utils/canvasDragData';
import styles from './NodeTypes.module.css';
import WorkflowNode from './WorkflowNode';

// Mutable slice of the editor store so each test can toggle which node is being renamed.
const {
    dataStoreState,
    directionStoreState,
    editorStoreState,
    popoverMenuMock,
    recordedContextMenuProps,
    testNodeStatesState,
} = vi.hoisted(() => ({
    dataStoreState: {
        definition: '{}',
        triggers: [] as {disabled?: boolean; name: string; type: string}[],
    },
    directionStoreState: {layoutDirection: 'TB'},
    editorStoreState: {renamingNodeName: undefined as string | undefined},
    popoverMenuMock: vi.fn(),
    recordedContextMenuProps: {value: undefined as Record<string, unknown> | undefined},
    testNodeStatesState: {
        value: {} as Record<string, {durationMillis?: number; status: 'RUNNING' | 'COMPLETED' | 'FAILED'}>,
    },
}));

// Render the context menu as a passthrough so the node content (and its rename input) is asserted directly.
vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodeContextMenu', () => ({
    default: ({children, ...contextMenuProps}: {children: ReactNode}) => {
        recordedContextMenuProps.value = contextMenuProps;

        return <div>{children}</div>;
    },
}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodeDropdownMenu', () => ({
    default: () => null,
}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodesPopoverMenu', () => ({
    default: (props: Record<string, unknown>) => {
        popoverMenuMock(props);

        return null;
    },
}));

vi.mock('@/pages/platform/workflow-editor/providers/workflowEditorProvider', () => ({
    useWorkflowEditor: () => ({
        cancelWorkflowQueries: vi.fn(),
        invalidateWorkflowQueries: vi.fn(),
        updateWorkflowMutation: {mutate: vi.fn()},
    }),
}));

vi.mock('@/pages/platform/workflow-editor/utils/getNodeLabel', () => ({
    getNodeLabel: () => 'Approval',
}));

vi.mock('@/shared/queries/platform/workflowNodeDescriptions.queries', () => ({
    useGetWorkflowNodeDescriptionQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/queries/platform/clusterElementDefinitions.queries', () => ({
    useGetClusterElementDefinitionQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 1}),
}));

vi.mock('../hooks/useWorkflowTestNodeStates', () => ({
    default: () => testNodeStatesState.value,
}));

vi.mock('../hooks/useNodeClick', () => ({
    default: () => vi.fn(),
}));

vi.mock('../../cluster-element-editor/utils/clusterElementsUtils', () => ({
    calculateNodeWidth: () => 200,
    convertNameToCamelCase: (value: string) => value,
    getFilteredClusterElementTypes: () => [],
    getHandlePosition: () => 0,
}));

vi.mock('../stores/useLayoutDirectionStore', () => ({
    default: (selector: (state: {layoutDirection: string}) => unknown) => selector(directionStoreState),
}));

vi.mock('../stores/useWorkflowNodeDetailsPanelStore', () => ({
    default: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({currentNode: undefined, setCurrentNode: vi.fn(), workflowNodeDetailsPanelOpen: false}),
}));

vi.mock('../stores/useWorkflowDataStore', () => ({
    default: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({
            incrementLayoutResetCounter: vi.fn(),
            workflow: {
                definition: dataStoreState.definition,
                id: 'workflow-1',
                tasks: [],
                triggers: dataStoreState.triggers,
            },
        }),
}));

vi.mock('../stores/useWorkflowEditorStore', () => ({
    default: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({
            clusterElementsCanvasOpen: true,
            clusterRootComponentDefinitions: {},
            copiedNode: undefined,
            copiedWorkflowId: undefined,
            nestedClusterRootsComponentDefinitions: {},
            renamingNodeName: editorStoreState.renamingNodeName,
            rootClusterElementNodeData: undefined,
            setCopiedNode: vi.fn(),
            setCopiedWorkflowId: vi.fn(),
            setRenamingNodeName: vi.fn(),
            setRootClusterElementNodeData: vi.fn(),
            workflowTestNodeStates: {},
        }),
}));

const NESTED_CLUSTER_ROOT_DATA = {
    clusterElementName: 'approval',
    clusterElementType: 'approval',
    componentName: 'approval',
    isNestedClusterRoot: true,
    label: 'Approval',
    name: 'approval_1',
    operationName: 'requestApproval',
    version: 1,
    workflowNodeName: 'approval_1',
} as unknown as NodeDataType;

const MANUAL_TRIGGER_DATA = {
    componentName: 'manual',
    label: 'Manual',
    name: 'trigger_3',
    operationName: 'manual',
    trigger: true,
    type: 'manual/v1/manual',
    workflowNodeName: 'trigger_3',
} as unknown as NodeDataType;

const HTTP_CLIENT_TOOL_DATA = {
    clusterElementName: 'get',
    clusterElementType: 'tools',
    componentName: 'httpClient',
    label: 'get',
    name: 'httpClient_1',
    operationName: 'get',
    version: 1,
    workflowNodeName: 'httpClient_1',
} as unknown as NodeDataType;

function renderNode(data: NodeDataType = NESTED_CLUSTER_ROOT_DATA, id = 'approval_1') {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    return render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <ReactFlowProvider>
                    <WorkflowNode data={data} id={id} />
                </ReactFlowProvider>
            </TooltipProvider>
        </QueryClientProvider>
    );
}

describe('WorkflowNode', () => {
    beforeEach(() => {
        dataStoreState.definition = '{}';
        dataStoreState.triggers = [];
        directionStoreState.layoutDirection = 'TB';
        editorStoreState.renamingNodeName = undefined;

        popoverMenuMock.mockClear();

        testNodeStatesState.value = {};
    });

    it('makes the incoming cap of a cluster element as wide as its edge', () => {
        const {container} = renderNode(HTTP_CLIENT_TOOL_DATA, 'httpClient_1');

        expect(container.querySelector('.react-flow__handle-top')).toHaveClass(styles.handleEdgeWidth);
    });

    it('keeps the wider incoming cap of a nested cluster root and a regular step', () => {
        const {container: nestedClusterRootContainer} = renderNode();
        const {container: regularStepContainer} = renderNode(
            {...HTTP_CLIENT_TOOL_DATA, clusterElementType: undefined} as unknown as NodeDataType,
            'httpClient_1'
        );

        for (const container of [nestedClusterRootContainer, regularStepContainer]) {
            const incomingCap = container.querySelector('.react-flow__handle-top');

            expect(incomingCap).toHaveClass(styles.handleVisible);
            expect(incomingCap).not.toHaveClass(styles.handleEdgeWidth);
        }
    });

    it('shows the test status of a called cluster element', () => {
        testNodeStatesState.value = {httpClient_1: {status: 'FAILED'}};

        renderNode(
            {
                clusterElementName: 'get',
                clusterElementType: 'tools',
                componentName: 'httpClient',
                label: 'get',
                name: 'httpClient_1',
                operationName: 'get',
                version: 1,
                workflowNodeName: 'httpClient_1',
            } as unknown as NodeDataType,
            'httpClient_1'
        );

        expect(screen.getByRole('button', {name: 'httpClient_1 node'})).toHaveClass('border-red-500');
    });

    it('keeps the label of a called cluster element clear of its duration', () => {
        testNodeStatesState.value = {httpClient_1: {durationMillis: 704, status: 'COMPLETED'}};

        renderNode(HTTP_CLIENT_TOOL_DATA, 'httpClient_1');

        expect(screen.getByText('httpClient_1').closest('.top-full')).toHaveClass('mt-3');
    });

    it('leaves the label of a cluster element that was not called in place', () => {
        renderNode(HTTP_CLIENT_TOOL_DATA, 'httpClient_1');

        expect(screen.getByText('httpClient_1').closest('.top-full')).not.toHaveClass('mt-3');
    });

    it('keeps the label under a task of a horizontal layout clear of its duration', () => {
        directionStoreState.layoutDirection = 'LR';
        testNodeStatesState.value = {var_1: {durationMillis: 0, status: 'COMPLETED'}};

        renderNode(
            {
                componentName: 'var',
                label: 'Start',
                name: 'var_1',
                operationName: 'set',
                workflowNodeName: 'var_1',
            } as unknown as NodeDataType,
            'var_1'
        );

        expect(screen.getByText('var_1').closest('.top-full')).toHaveClass('mt-3');
    });

    it('keeps the node actions of a cluster element clear of its status badge', () => {
        const {container} = renderNode(HTTP_CLIENT_TOOL_DATA, 'httpClient_1');

        const nodeMenu = container.querySelector('[data-open]');

        expect(nodeMenu).toHaveClass('left-0');
        expect(nodeMenu).not.toHaveClass('left-12');
    });

    it('points the trigger replace popover at the trigger it replaces', () => {
        renderNode(MANUAL_TRIGGER_DATA, 'trigger_3');

        expect(popoverMenuMock).toHaveBeenCalledWith(
            expect.objectContaining({hideActionComponents: true, sourceNodeName: 'trigger_3'})
        );
    });

    it('highlights a trigger as a drop target while another trigger is dragged over it', () => {
        renderNode(MANUAL_TRIGGER_DATA, 'trigger_3');

        const nodeBox = screen.getByRole('button', {name: 'trigger_3 node'});

        fireEvent.dragEnter(nodeBox, {dataTransfer: {types: [CANVAS_DRAG_DATA_TYPE]}});

        expect(nodeBox).not.toHaveAttribute('data-dropzone-active');

        fireEvent.dragEnter(nodeBox, {dataTransfer: {types: [CANVAS_DRAG_DATA_TYPE, TRIGGER_DRAG_DATA_TYPE]}});

        expect(nodeBox).toHaveAttribute('data-dropzone-active');
        expect(nodeBox).toHaveClass('bg-surface-brand-secondary-hover');
    });

    it('does not highlight a task while a trigger is dragged over it', () => {
        renderNode(
            {...MANUAL_TRIGGER_DATA, name: 'logger_1', trigger: false, workflowNodeName: 'logger_1'},
            'logger_1'
        );

        const nodeBox = screen.getByRole('button', {name: 'logger_1 node'});

        fireEvent.dragEnter(nodeBox, {dataTransfer: {types: [CANVAS_DRAG_DATA_TYPE, TRIGGER_DRAG_DATA_TYPE]}});

        expect(nodeBox).not.toHaveAttribute('data-dropzone-active');
    });

    it('renders a rename input for a nested cluster root that is being renamed', () => {
        editorStoreState.renamingNodeName = 'approval_1';

        renderNode();

        expect(screen.getByRole('textbox')).toBeInTheDocument();
    });

    it('does not render a rename input for a nested cluster root that is not being renamed', () => {
        editorStoreState.renamingNodeName = undefined;

        renderNode();

        expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
    });

    it('shows an issue badge when the issues store has an issue for this node', () => {
        useWorkflowIssuesStore.getState().setValidatorIssues([
            {
                kind: 'MISSING_REQUIRED',
                message: 'Missing required property: model',
                nodeName: 'approval_1',
                severity: 'ERROR',
                source: 'VALIDATOR',
            },
        ]);

        renderNode();

        expect(screen.getByLabelText('1 issue')).toHaveAttribute('title', 'Missing required property: model');

        useWorkflowIssuesStore.getState().reset();
    });

    it('shows no badge for a node without issues', () => {
        renderNode();

        expect(screen.queryByLabelText(/issue/)).not.toBeInTheDocument();
    });

    it('warns that a single referenced disabled node will not resolve', () => {
        dataStoreState.definition = JSON.stringify({
            tasks: [{disabled: true, name: 'action_1', parameters: {}, type: 'test/v1/action'}],
        });

        renderNode(
            {
                componentName: 'test',
                name: 'action_2',
                parameters: {value: '${action_1.body}'},
                workflowNodeName: 'action_2',
            } as unknown as NodeDataType,
            'action_2'
        );

        expect(
            screen.getByTitle('References disabled node action_1 — it will not run, so this value will not resolve')
        ).toBeInTheDocument();
    });

    it('warns in the plural when several referenced nodes are disabled', () => {
        dataStoreState.definition = JSON.stringify({
            tasks: [
                {disabled: true, name: 'action_1', parameters: {}, type: 'test/v1/action'},
                {disabled: true, name: 'action_3', parameters: {}, type: 'test/v1/action'},
            ],
        });

        renderNode(
            {
                componentName: 'test',
                name: 'action_2',
                parameters: {value: '${action_1} and ${action_3}'},
                workflowNodeName: 'action_2',
            } as unknown as NodeDataType,
            'action_2'
        );

        expect(
            screen.getByTitle(
                'References disabled nodes action_1, action_3 — they will not run, so this value will not resolve'
            )
        ).toBeInTheDocument();
    });

    describe('trigger disable action', () => {
        const WEBHOOK_TRIGGER_DATA = {
            componentName: 'webhook',
            label: 'Webhook',
            name: 'trigger_1',
            operationName: 'webhook',
            trigger: true,
            type: 'webhook/v1/webhook',
            workflowNodeName: 'trigger_1',
        } as unknown as NodeDataType;

        it('shows Disable on a trigger when another trigger is enabled', () => {
            dataStoreState.triggers = [
                {name: 'trigger_1', type: 'webhook/v1/webhook'},
                {name: 'trigger_2', type: 'schedule/v1/schedule'},
            ];

            renderNode(WEBHOOK_TRIGGER_DATA, 'trigger_1');

            expect(recordedContextMenuProps.value?.showDisableAction).toBe(true);
        });

        it('hides Disable on the last enabled trigger', () => {
            dataStoreState.triggers = [
                {name: 'trigger_1', type: 'webhook/v1/webhook'},
                {disabled: true, name: 'trigger_2', type: 'schedule/v1/schedule'},
            ];

            renderNode(WEBHOOK_TRIGGER_DATA, 'trigger_1');

            expect(recordedContextMenuProps.value?.showDisableAction).toBe(false);
        });

        it('hides Disable on a manual trigger', () => {
            dataStoreState.triggers = [
                {name: 'trigger_3', type: 'manual/v1/manual'},
                {name: 'trigger_2', type: 'schedule/v1/schedule'},
            ];

            renderNode(MANUAL_TRIGGER_DATA, 'trigger_3');

            expect(recordedContextMenuProps.value?.showDisableAction).toBe(false);
        });

        it('counts a manual trigger as enabled even when it is marked disabled', () => {
            dataStoreState.triggers = [
                {disabled: true, name: 'trigger_3', type: 'manual/v1/manual'},
                {name: 'trigger_1', type: 'webhook/v1/webhook'},
            ];

            renderNode(WEBHOOK_TRIGGER_DATA, 'trigger_1');

            expect(recordedContextMenuProps.value?.showDisableAction).toBe(true);
        });

        it('shows Enable on a disabled trigger', () => {
            dataStoreState.triggers = [
                {name: 'trigger_2', type: 'schedule/v1/schedule'},
                {disabled: true, name: 'trigger_1', type: 'webhook/v1/webhook'},
            ];

            renderNode({...WEBHOOK_TRIGGER_DATA, disabled: true} as NodeDataType, 'trigger_1');

            expect(recordedContextMenuProps.value?.showDisableAction).toBe(true);
            expect((recordedContextMenuProps.value?.data as NodeDataType).disabled).toBe(true);
        });

        it('hides Delete on the last enabled trigger', () => {
            dataStoreState.triggers = [
                {name: 'trigger_1', type: 'webhook/v1/webhook'},
                {disabled: true, name: 'trigger_2', type: 'schedule/v1/schedule'},
            ];

            renderNode(WEBHOOK_TRIGGER_DATA, 'trigger_1');

            expect(recordedContextMenuProps.value?.showDeleteAction).toBe(false);
        });

        it('shows Delete on a disabled trigger next to an enabled one', () => {
            dataStoreState.triggers = [
                {name: 'trigger_2', type: 'schedule/v1/schedule'},
                {disabled: true, name: 'trigger_1', type: 'webhook/v1/webhook'},
            ];

            renderNode({...WEBHOOK_TRIGGER_DATA, disabled: true} as NodeDataType, 'trigger_1');

            expect(recordedContextMenuProps.value?.showDeleteAction).toBe(true);
        });

        it('shows Delete on a trigger when another trigger is enabled', () => {
            dataStoreState.triggers = [
                {name: 'trigger_1', type: 'webhook/v1/webhook'},
                {name: 'trigger_2', type: 'schedule/v1/schedule'},
            ];

            renderNode(WEBHOOK_TRIGGER_DATA, 'trigger_1');

            expect(recordedContextMenuProps.value?.showDeleteAction).toBe(true);
        });

        it('renders a disabled trigger muted with the Disabled badge', () => {
            renderNode({...WEBHOOK_TRIGGER_DATA, disabled: true} as NodeDataType, 'trigger_1');

            const nodeBox = screen.getByRole('button', {name: 'trigger_1 node'}).closest('[data-nodetype]');

            expect(nodeBox?.className).toContain('opacity-50');
            expect(nodeBox?.className).toContain('grayscale');
            expect(screen.getByTitle('Disabled: does not start runs')).toBeInTheDocument();
        });
    });

    it('renders a disabled task with the skipped during execution badge', () => {
        renderNode({...HTTP_CLIENT_TOOL_DATA, disabled: true} as NodeDataType, 'httpClient_1');

        expect(screen.getByTitle('Disabled: skipped during execution')).toBeInTheDocument();
    });

    it('keeps TB condition labels on the node, beside the stem', () => {
        renderNode({
            componentName: 'condition',
            name: 'condition_1',
            taskDispatcher: true,
            workflowNodeName: 'condition_1',
        } as unknown as NodeDataType);

        expect(screen.getByText('TRUE')).toBeInTheDocument();
        expect(screen.getByText('FALSE')).toBeInTheDocument();
    });

    it('keeps TB condition labels on a renamed condition node', () => {
        renderNode(
            {
                componentName: 'condition',
                name: 'deleteLiferayEntries',
                taskDispatcher: true,
                workflowNodeName: 'deleteLiferayEntries',
            } as unknown as NodeDataType,
            'deleteLiferayEntries'
        );

        expect(screen.getByText('TRUE')).toBeInTheDocument();
        expect(screen.getByText('FALSE')).toBeInTheDocument();
    });

    it('leaves TB condition labels off a non-condition node named like one', () => {
        renderNode({
            ...HTTP_CLIENT_TOOL_DATA,
            name: 'conditionCheck',
            workflowNodeName: 'conditionCheck',
        } as NodeDataType);

        expect(screen.queryByText('TRUE')).not.toBeInTheDocument();
        expect(screen.queryByText('FALSE')).not.toBeInTheDocument();
    });

    it('leaves LR condition labels to the arms past the split bar', () => {
        directionStoreState.layoutDirection = 'LR';

        renderNode({
            componentName: 'condition',
            name: 'condition_1',
            taskDispatcher: true,
            workflowNodeName: 'condition_1',
        } as unknown as NodeDataType);

        expect(screen.queryByText('TRUE')).not.toBeInTheDocument();
        expect(screen.queryByText('FALSE')).not.toBeInTheDocument();
    });
    describe('main root cluster element', () => {
        const MAIN_ROOT_DATA = {
            clusterRoot: true,
            componentName: 'aiAgent',
            label: 'AI Agent',
            name: 'aiAgent_1',
            operationName: 'chat',
            version: 1,
            workflowNodeName: 'aiAgent_1',
        } as unknown as NodeDataType;

        it('shows its workflow node name under the operation when drawn as a box on the main canvas', () => {
            renderNode(
                {
                    ...MAIN_ROOT_DATA,
                    clusterFrame: {clusterRootId: 'draft', contentOrigin: {x: 32, y: 40}, height: 320, width: 640},
                    name: 'draft',
                    workflowNodeName: 'draft',
                } as NodeDataType,
                'draft'
            );

            expect(screen.getByText('draft')).toBeInTheDocument();
        });

        it('carries the node menu when drawn as a box on the main canvas', () => {
            recordedContextMenuProps.value = undefined;

            renderNode(
                {
                    ...MAIN_ROOT_DATA,
                    clusterFrame: {clusterRootId: 'aiAgent_1', contentOrigin: {x: 32, y: 40}, height: 320, width: 640},
                } as NodeDataType,
                'aiAgent_1'
            );

            expect(recordedContextMenuProps.value).toBeDefined();
        });

        it('shows its duration beside the status badge, clear of the slot labels under the card', () => {
            testNodeStatesState.value = {aiAgent_1: {durationMillis: 2700, status: 'COMPLETED'}};

            renderNode(
                {
                    ...MAIN_ROOT_DATA,
                    clusterFrame: {clusterRootId: 'aiAgent_1', contentOrigin: {x: 32, y: 40}, height: 320, width: 640},
                } as NodeDataType,
                'aiAgent_1'
            );

            expect(screen.getByText('2.7s')).toHaveClass('-top-2.5');
        });

        it('carries no node menu inside the dialog, whose chrome owns those actions', () => {
            recordedContextMenuProps.value = undefined;

            renderNode(MAIN_ROOT_DATA, 'aiAgent_1');

            expect(recordedContextMenuProps.value).toBeUndefined();
        });
    });
});

describe('WorkflowNode reset position action', () => {
    it('offers the reset position action on a box-mode cluster root that carries a saved position', () => {
        renderNode(
            {
                clusterFrame: {contentOrigin: {x: 0, y: 0}, height: 300, width: 600},
                clusterRoot: true,
                componentName: 'aiAgent',
                metadata: {ui: {nodePosition: {x: 10, y: 20}}},
                name: 'aiAgent_1',
                workflowNodeName: 'aiAgent_1',
            } as unknown as NodeDataType,
            'aiAgent_1'
        );

        expect(recordedContextMenuProps.value?.hasSavedPosition).toBe(true);
    });

    it('hides the reset position action on a graph member that carries a saved position', () => {
        renderNode(
            {
                componentName: 'httpClient',
                graphData: {graphId: 'graph_1', index: 0},
                metadata: {ui: {nodePosition: {x: 10, y: 20}}},
                name: 'task_1',
                workflowNodeName: 'task_1',
            } as unknown as NodeDataType,
            'task_1'
        );

        expect(recordedContextMenuProps.value?.hasSavedPosition).toBe(false);
    });
});

describe('WorkflowNode graph transition handles', () => {
    beforeEach(() => {
        directionStoreState.layoutDirection = 'TB';
        editorStoreState.renamingNodeName = undefined;
    });

    function renderMember(overrides: Partial<NodeDataType> = {}, id: string = 'task_1') {
        return renderNode(
            {
                componentName: 'httpClient',
                graphData: {graphId: 'graph_1', index: 0},
                name: id,
                workflowNodeName: id,
                ...overrides,
            } as unknown as NodeDataType,
            id
        );
    }

    it('keeps the duration clear of the source handle so a transition can still be dragged after a test run', () => {
        testNodeStatesState.value = {task_1: {durationMillis: 4, status: 'COMPLETED'}};

        renderMember();

        const duration = screen.getByText('4ms');

        expect(duration).toHaveClass('ml-2.5');
        expect(duration).not.toHaveClass('-translate-x-1/2');

        testNodeStatesState.value = {};
    });

    it('renders no transition handles on a node that is not a graph member', () => {
        const {container} = renderNode(
            {
                componentName: 'httpClient',
                name: 'task_1',
                workflowNodeName: 'task_1',
            } as unknown as NodeDataType,
            'task_1'
        );

        expect(container.querySelector('[data-handleid*="graph-transition"]')).toBeNull();
    });

    it('puts graph member transition handles on the main axis in TB', () => {
        const {container} = renderMember();

        expect(container.querySelector('[data-handleid="task_1-graph-transition-target"]')?.className).toContain(
            'react-flow__handle-top'
        );
        expect(container.querySelector('[data-handleid="task_1-graph-transition-source"]')?.className).toContain(
            'react-flow__handle-bottom'
        );
    });

    it('centres graph member transition handles on the box rather than the label-widened element', () => {
        const {container} = renderMember();

        const sourceHandle = container.querySelector<HTMLElement>('[data-handleid="task_1-graph-transition-source"]');

        expect(sourceHandle!.style.left).toBe('36px');
    });

    it('moves graph member transition handles onto the horizontal axis in LR', () => {
        directionStoreState.layoutDirection = 'LR';

        const {container} = renderMember();

        expect(container.querySelector('[data-handleid="task_1-graph-transition-target"]')?.className).toContain(
            'react-flow__handle-left'
        );
        expect(container.querySelector('[data-handleid="task_1-graph-transition-source"]')?.className).toContain(
            'react-flow__handle-right'
        );
    });

    it('makes graph member transition handles connectable so transitions can be drawn', () => {
        const {container} = renderMember();

        const targetHandle = container.querySelector('[data-handleid="task_1-graph-transition-target"]');
        const sourceHandle = container.querySelector('[data-handleid="task_1-graph-transition-source"]');

        expect(targetHandle?.classList.contains('connectable')).toBe(true);
        expect(sourceHandle?.classList.contains('connectable')).toBe(true);
    });

    it('keeps the dynamic stub anchor on the source side and never connectable', () => {
        const {container} = renderMember();

        const dynamicHandle = container.querySelector('[data-handleid="task_1-graph-transition-dynamic"]');

        expect(dynamicHandle?.className).toContain('react-flow__handle-bottom');
        expect(dynamicHandle?.classList.contains('connectable')).toBe(false);
    });

    it('anchors a task-dispatcher member transitions on the dispatcher node itself', () => {
        const {container} = renderMember(
            {componentName: 'loop', name: 'loop_1', taskDispatcher: true, workflowNodeName: 'loop_1'},
            'loop_1'
        );

        expect(container.querySelector('[data-handleid="loop_1-graph-transition-source"]')).not.toBeNull();
        expect(container.querySelector('[data-handleid="loop_1-graph-transition-target"]')).not.toBeNull();
    });

    it('labels a DataStream node as beta', () => {
        renderNode(
            {
                componentName: 'dataStream',
                label: 'Data Stream',
                name: 'dataStream_1',
                workflowNodeName: 'dataStream_1',
            } as unknown as NodeDataType,
            'dataStream_1'
        );

        expect(screen.getByText('Beta')).toBeInTheDocument();
    });

    it('does not label other nodes as beta', () => {
        renderNode();

        expect(screen.queryByText('Beta')).not.toBeInTheDocument();
    });
});

describe('WorkflowNode trigger cluster root', () => {
    const VOICE_SESSION_TRIGGER_DATA = {
        clusterFrame: {clusterRootId: 'trigger_1', contentOrigin: {x: 32, y: 40}, height: 320, width: 640},
        clusterRoot: true,
        componentName: 'browser',
        label: 'Browser Voice Session',
        name: 'trigger_1',
        operationName: 'voiceSession',
        trigger: true,
        version: 1,
        workflowNodeName: 'trigger_1',
    } as unknown as NodeDataType;

    beforeEach(() => {
        dataStoreState.definition = '{}';
        directionStoreState.layoutDirection = 'TB';
        editorStoreState.renamingNodeName = undefined;
        recordedContextMenuProps.value = undefined;
    });

    it('offers copy and cut but not delete or disable on a trigger drawn as a box', () => {
        renderNode(VOICE_SESSION_TRIGGER_DATA, 'trigger_1');

        expect(recordedContextMenuProps.value).toMatchObject({
            showCopyAction: true,
            showCutAction: true,
            showDeleteAction: false,
            showDisableAction: false,
        });
    });

    it('keeps the trigger own rename and info actions on a trigger drawn as a box', () => {
        renderNode(VOICE_SESSION_TRIGGER_DATA, 'trigger_1');

        expect(recordedContextMenuProps.value).toMatchObject({showInfoAction: true, showRenameAction: true});
    });
});
