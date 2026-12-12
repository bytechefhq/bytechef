import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {useRegisterWorkflowNodeCommands} from '@/pages/platform/workflow-editor/hooks/useRegisterWorkflowNodeCommands';
import {
    WorkflowEditorProvider,
    type WorkflowEditorStateI,
} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import * as nodeActions from '@/pages/platform/workflow-editor/utils/nodeActions';
import {toggleNodeDisabled} from '@/pages/platform/workflow-editor/utils/toggleNodeDisabled';
import {COMMAND_SHORTCUTS, type CommandShortcutIdType} from '@/shared/command-bar/commandShortcuts';
import {type CommandContextI, type CommandType} from '@/shared/command-bar/types';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandBarWiring} from '@/shared/command-bar/useCommandBarWiring';
import {collectCommands, useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {GRAPH_TRANSITION_EDGE_TYPE} from '@/shared/constants';
import {type WorkflowTrigger} from '@/shared/middleware/platform/configuration';
import {type NavigationType} from '@/shared/navigation/automationNavigation';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {featureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {type NodeDataType} from '@/shared/types';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, fireEvent, render, renderHook} from '@testing-library/react';
import {type Edge} from '@xyflow/react';
import {PowerIcon, PowerOffIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/pages/platform/workflow-editor/utils/nodeActions', {spy: true});
vi.mock('@/pages/platform/workflow-editor/utils/toggleNodeDisabled', () => ({toggleNodeDisabled: vi.fn()}));

const NO_NAVIGATION: NavigationType[] = [];

const context: CommandContextI = {
    edition: EditionType.EE,
    isFeatureEnabled: () => true,
    knowledgeBaseEnabled: true,
    pathname: '/automation/projects/1/project-workflows/2',
    platformMode: PlatformType.AUTOMATION,
};

const TASK_DATA: NodeDataType = {
    componentName: 'slack',
    label: 'Slack',
    name: 'slack_1',
    workflowNodeName: 'slack_1',
};

const TRIGGER_DATA: NodeDataType = {
    componentName: 'webhook',
    label: 'Webhook',
    name: 'trigger_1',
    trigger: true,
    workflowNodeName: 'trigger_1',
};

const CLUSTER_ELEMENT_DATA: NodeDataType = {
    clusterElementType: 'tools',
    componentName: 'httpClient',
    label: 'HTTP Client',
    name: 'httpClient_1',
    workflowNodeName: 'httpClient_1',
};

const COPIED_NODE: NodeDataType = {
    componentName: 'gmail',
    label: 'Send mail',
    name: 'gmail_1',
    workflowNodeName: 'gmail_1',
};

const WEBHOOK_TRIGGER: WorkflowTrigger = {name: 'trigger_1', type: 'webhook/v1/webhook'};
const SCHEDULE_TRIGGER: WorkflowTrigger = {name: 'trigger_2', type: 'schedule/v1/schedule'};

const SELECTED_TRANSITION_EDGE: Edge = {
    data: {graphId: 'graph_1', index: 0, to: 'task_2'},
    id: 'graph_1-transition-0',
    selected: true,
    source: 'task_1',
    target: 'task_2',
    type: GRAPH_TRANSITION_EDGE_TYPE,
};

const queryClient = new QueryClient();

const editorState = {
    cancelWorkflowQueries: vi.fn(),
    invalidateWorkflowQueries: vi.fn(),
    updateWorkflowMutation: {mutate: vi.fn()},
};

const expectedDependencies = {...editorState, queryClient};

const wrapper = ({children}: {children: ReactNode}) => (
    <MemoryRouter initialEntries={[context.pathname]}>
        <QueryClientProvider client={queryClient}>
            <WorkflowEditorProvider value={editorState as unknown as WorkflowEditorStateI}>
                {children}
            </WorkflowEditorProvider>
        </QueryClientProvider>
    </MemoryRouter>
);

function renderNodeCommands(enabled = true) {
    return renderHook((initialEnabled: boolean) => useRegisterWorkflowNodeCommands(initialEnabled), {
        initialProps: enabled,
        wrapper,
    });
}

function openNode(nodeData: NodeDataType): void {
    useWorkflowDataStore.setState({nodes: [{data: nodeData, id: nodeData.name, position: {x: 0, y: 0}}]});

    useWorkflowNodeDetailsPanelStore.setState({currentNode: nodeData, workflowNodeDetailsPanelOpen: true});
}

function setWorkflow(overrides: {
    tasks?: Array<{label?: string; name: string; type: string}>;
    triggers?: WorkflowTrigger[];
}): void {
    useWorkflowDataStore.setState({workflow: {id: 'workflow-1', nodeNames: [], ...overrides}});
}

function getCommands(): CommandType[] {
    return collectCommands(useCommandSourceRegistry.getState().sources, context);
}

function getCommandIds(): string[] {
    return getCommands()
        .map((command) => command.id)
        .sort();
}

function getCommand(id: string): CommandType {
    const command = getCommands().find((registeredCommand) => registeredCommand.id === id);

    if (!command) {
        throw new Error(`Command "${id}" is not available.`);
    }

    return command;
}

function runCommand(command: CommandType): void {
    const action = command.actions?.[0];

    if (action?.type !== 'callback') {
        throw new Error(`Command "${command.id}" has no callback action.`);
    }

    void action.run({} as never);
}

function resetStores(): void {
    vi.clearAllMocks();

    vi.mocked(nodeActions.deleteWorkflowNode).mockImplementation(() => {});
    vi.mocked(nodeActions.pasteNodeAfter).mockImplementation(() => {});

    useCommandBarStore.getState().setOpen(false);
    useCommandSourceRegistry.getState().reset();
    usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});

    featureFlagsStore.setState({featureFlags: {'ff-2396': true}, loadingFlags: {}});

    useWorkflowDataStore.setState({edges: [], isBorrowedByReadOnlyCanvas: false, nodes: []});
    useWorkflowEditorStore.setState({
        clusterElementsCanvasOpen: false,
        copiedNode: undefined,
        copiedWorkflowId: undefined,
        nodeShortcutsEnabled: false,
        pendingNodeDelete: undefined,
    });
    useWorkflowNodeDetailsPanelStore.getState().reset();

    setWorkflow({});
}

describe('useRegisterWorkflowNodeCommands availability', () => {
    beforeEach(resetStores);

    it('registers the commands of the open task with their titles and shortcuts', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(TASK_DATA);

        const {unmount} = renderNodeCommands();

        const commands = getCommands();

        expect(Object.fromEntries(commands.map((command) => [command.id, [command.title, command.subtitle]]))).toEqual({
            'workflowEditor.node.copy': ['Copy node', 'Slack'],
            'workflowEditor.node.cut': ['Cut node', 'Slack'],
            'workflowEditor.node.delete': ['Delete node', 'Slack'],
            'workflowEditor.node.paste': ['Paste after node', 'Send mail'],
            'workflowEditor.node.toggleDisabled': ['Disable node', 'Slack'],
        });
        expect(commands.every((command) => command.group === 'Node')).toBe(true);

        for (const command of commands) {
            expect(command).toHaveProperty('shortcut', COMMAND_SHORTCUTS[command.id as CommandShortcutIdType]);
        }

        unmount();

        expect(getCommands()).toEqual([]);
    });

    it('registers nothing when the editor did not opt in', () => {
        openNode(TASK_DATA);

        renderNodeCommands(false);

        expect(getCommands()).toEqual([]);
    });

    it('follows the node panel as it opens and closes', () => {
        openNode(TASK_DATA);

        useWorkflowNodeDetailsPanelStore.setState({workflowNodeDetailsPanelOpen: false});

        renderNodeCommands();

        expect(getCommands()).toEqual([]);

        act(() => useWorkflowNodeDetailsPanelStore.getState().setWorkflowNodeDetailsPanelOpen(true));

        expect(getCommandIds()).toEqual([
            'workflowEditor.node.copy',
            'workflowEditor.node.cut',
            'workflowEditor.node.delete',
            'workflowEditor.node.toggleDisabled',
        ]);

        act(() => useWorkflowNodeDetailsPanelStore.getState().reset());

        expect(getCommands()).toEqual([]);
    });

    it('registers nothing while the AI agent node panel is open', () => {
        openNode(TASK_DATA);

        renderNodeCommands();

        expect(getCommands()).toHaveLength(4);

        act(() => useWorkflowNodeDetailsPanelStore.getState().setAiAgentNodeDetailsPanelOpen(true));

        expect(getCommands()).toEqual([]);
    });

    it('registers nothing while the cluster elements dialog is open', () => {
        openNode(TASK_DATA);

        renderNodeCommands();

        expect(getCommands()).toHaveLength(4);

        act(() => useWorkflowEditorStore.getState().setClusterElementsCanvasOpen(true));

        expect(getCommands()).toEqual([]);
    });

    it('registers nothing while a read-only sheet borrows the canvas', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(TASK_DATA);

        renderNodeCommands();

        expect(getCommands()).toHaveLength(5);

        act(() => useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: true}));

        expect(getCommands()).toEqual([]);

        act(() => useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: false}));

        expect(getCommands()).toHaveLength(5);
    });

    it('registers nothing when the open node is not on the canvas', () => {
        openNode(TASK_DATA);

        useWorkflowDataStore.setState({nodes: []});

        renderNodeCommands();

        expect(getCommands()).toEqual([]);
    });

    it('offers only disable and delete on a trigger that is not the last enabled one', () => {
        setWorkflow({triggers: [WEBHOOK_TRIGGER, SCHEDULE_TRIGGER]});

        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(TRIGGER_DATA);

        renderNodeCommands();

        expect(getCommandIds()).toEqual(['workflowEditor.node.delete', 'workflowEditor.node.toggleDisabled']);

        act(() => setWorkflow({triggers: [WEBHOOK_TRIGGER]}));

        expect(getCommands()).toEqual([]);
    });

    it('offers only delete on a cluster element', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(CLUSTER_ELEMENT_DATA);

        renderNodeCommands();

        expect(getCommandIds()).toEqual(['workflowEditor.node.delete']);
    });

    it('offers paste only for a node copied from this workflow', () => {
        openNode(TASK_DATA);

        renderNodeCommands();

        expect(getCommandIds()).not.toContain('workflowEditor.node.paste');

        act(() => useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-2'}));

        expect(getCommandIds()).not.toContain('workflowEditor.node.paste');

        act(() => useWorkflowEditorStore.setState({copiedWorkflowId: 'workflow-1'}));

        expect(getCommandIds()).toContain('workflowEditor.node.paste');
    });

    it('names an unlabelled copied node after its component', () => {
        useWorkflowEditorStore.setState({
            copiedNode: {...COPIED_NODE, label: undefined},
            copiedWorkflowId: 'workflow-1',
        });

        openNode(TASK_DATA);

        renderNodeCommands();

        expect(getCommand('workflowEditor.node.paste').subtitle).toBe('gmail');
    });

    it('titles the toggle after the state of the node', () => {
        openNode({...TASK_DATA, disabled: true});

        renderNodeCommands();

        expect(getCommand('workflowEditor.node.toggleDisabled').title).toBe('Enable node');

        act(() => openNode(TASK_DATA));

        expect(getCommand('workflowEditor.node.toggleDisabled').title).toBe('Disable node');
    });

    it.each([
        ['Disable node', false, PowerOffIcon],
        ['Enable node', true, PowerIcon],
    ])('titles the toggle "%s" after the live node when the panel node is stale', (title, disabled, icon) => {
        openNode({...TASK_DATA, disabled});

        useWorkflowNodeDetailsPanelStore.setState({currentNode: {...TASK_DATA, disabled: !disabled}});

        renderNodeCommands();

        expect(getCommand('workflowEditor.node.toggleDisabled')).toMatchObject({icon, title});
    });

    it('names the node by its label in the workflow', () => {
        setWorkflow({tasks: [{label: 'Notify sales', name: 'slack_1', type: 'slack/v1/sendMessage'}]});

        openNode(TASK_DATA);

        renderNodeCommands();

        expect(getCommand('workflowEditor.node.copy').subtitle).toBe('Notify sales');
    });

    it('does not register again when a property save replaces the node objects', () => {
        openNode(TASK_DATA);

        renderNodeCommands();

        const {sources} = useCommandSourceRegistry.getState();

        act(() => {
            openNode({...TASK_DATA, parameters: {channel: 'sales'}});

            setWorkflow({});
        });

        expect(useCommandSourceRegistry.getState().sources).toBe(sources);
    });

    it('hides every node command while a graph transition is selected', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(TASK_DATA);

        renderNodeCommands();

        expect(getCommandIds()).toHaveLength(5);

        useWorkflowDataStore.setState({edges: [SELECTED_TRANSITION_EDGE]});

        expect(getCommandIds()).toEqual([]);

        useWorkflowDataStore.setState({edges: [{...SELECTED_TRANSITION_EDGE, selected: false}]});

        expect(getCommandIds()).toHaveLength(5);
    });
});

describe('useRegisterWorkflowNodeCommands actions', () => {
    beforeEach(resetStores);

    it('copies the live node at once, with the label its menu uses', () => {
        setWorkflow({tasks: [{label: 'Notify sales', name: 'slack_1', type: 'slack/v1/sendMessage'}]});

        openNode(TASK_DATA);

        renderNodeCommands();

        const liveNodeData = {...TASK_DATA, parameters: {channel: 'sales'}};

        act(() =>
            useWorkflowDataStore.setState({nodes: [{data: liveNodeData, id: 'slack_1', position: {x: 0, y: 0}}]})
        );

        act(() => runCommand(getCommand('workflowEditor.node.copy')));

        expect(useWorkflowEditorStore.getState().copiedNode).toEqual({...liveNodeData, label: 'Notify sales'});
        expect(useWorkflowEditorStore.getState().copiedWorkflowId).toBe('workflow-1');
        expect(nodeActions.deleteWorkflowNode).not.toHaveBeenCalled();
    });

    it('cuts by copying and deleting the same node data without asking', () => {
        openNode(TASK_DATA);

        renderNodeCommands();

        const liveNodeData = nodeActions.getWorkflowNodeData('slack_1');

        act(() => runCommand(getCommand('workflowEditor.node.cut')));

        expect(nodeActions.copyNodeToClipboard).toHaveBeenCalledTimes(1);
        expect(vi.mocked(nodeActions.copyNodeToClipboard).mock.calls[0][0]).toBe(liveNodeData);
        expect(nodeActions.deleteWorkflowNode).toHaveBeenCalledTimes(1);
        expect(vi.mocked(nodeActions.deleteWorkflowNode).mock.calls[0][0]).toBe(liveNodeData);
        expect(vi.mocked(nodeActions.deleteWorkflowNode).mock.calls[0][1]).toEqual(expectedDependencies);
        expect(useWorkflowEditorStore.getState().copiedNode).toEqual(TASK_DATA);
        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toBeUndefined();
    });

    it('pastes after the live node', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(TASK_DATA);

        renderNodeCommands();

        act(() => runCommand(getCommand('workflowEditor.node.paste')));

        expect(nodeActions.pasteNodeAfter).toHaveBeenCalledExactlyOnceWith(TASK_DATA, expectedDependencies);
    });

    it('toggles the disabled state of the open node', () => {
        openNode(TASK_DATA);

        renderNodeCommands();

        act(() => runCommand(getCommand('workflowEditor.node.toggleDisabled')));

        expect(toggleNodeDisabled).toHaveBeenCalledExactlyOnceWith({
            queryClient,
            updateWorkflowMutation: editorState.updateWorkflowMutation,
            workflowNodeName: 'slack_1',
        });
    });

    it('asks for confirmation before deleting', () => {
        openNode(TASK_DATA);

        renderNodeCommands();

        act(() => runCommand(getCommand('workflowEditor.node.delete')));

        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toEqual({label: 'Slack', nodeData: TASK_DATA});
        expect(nodeActions.deleteWorkflowNode).not.toHaveBeenCalled();
    });

    it('does nothing when the node is gone by the time a command runs', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(TASK_DATA);

        renderNodeCommands();

        const commands = getCommands();

        expect(commands).toHaveLength(5);

        act(() => useWorkflowDataStore.setState({nodes: []}));

        commands.forEach(runCommand);

        expect(nodeActions.copyNodeToClipboard).not.toHaveBeenCalled();
        expect(nodeActions.deleteWorkflowNode).not.toHaveBeenCalled();
        expect(nodeActions.pasteNodeAfter).not.toHaveBeenCalled();
        expect(nodeActions.requestNodeDelete).not.toHaveBeenCalled();
        expect(toggleNodeDisabled).not.toHaveBeenCalled();
    });

    it('does nothing when a graph transition is selected by the time a command runs', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(TASK_DATA);

        renderNodeCommands();

        const commands = getCommands();

        expect(commands).toHaveLength(5);

        act(() => useWorkflowDataStore.setState({edges: [SELECTED_TRANSITION_EDGE]}));

        commands.forEach(runCommand);

        expect(nodeActions.copyNodeToClipboard).not.toHaveBeenCalled();
        expect(nodeActions.deleteWorkflowNode).not.toHaveBeenCalled();
        expect(nodeActions.pasteNodeAfter).not.toHaveBeenCalled();
        expect(nodeActions.requestNodeDelete).not.toHaveBeenCalled();
        expect(toggleNodeDisabled).not.toHaveBeenCalled();
    });

    it('does nothing when a read-only sheet has borrowed the canvas by the time a command runs', () => {
        useWorkflowEditorStore.setState({copiedNode: COPIED_NODE, copiedWorkflowId: 'workflow-1'});

        openNode(TASK_DATA);

        renderNodeCommands();

        const commands = getCommands();

        expect(commands).toHaveLength(5);

        act(() => useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: true}));

        commands.forEach(runCommand);

        expect(nodeActions.copyNodeToClipboard).not.toHaveBeenCalled();
        expect(nodeActions.deleteWorkflowNode).not.toHaveBeenCalled();
        expect(nodeActions.pasteNodeAfter).not.toHaveBeenCalled();
        expect(nodeActions.requestNodeDelete).not.toHaveBeenCalled();
        expect(toggleNodeDisabled).not.toHaveBeenCalled();
    });

    it('leaves a trigger alone that became the last enabled one after its commands were registered', () => {
        setWorkflow({triggers: [WEBHOOK_TRIGGER, SCHEDULE_TRIGGER]});

        openNode(TRIGGER_DATA);

        renderNodeCommands();

        const commands = getCommands();

        expect(commands).toHaveLength(2);

        act(() => setWorkflow({triggers: [WEBHOOK_TRIGGER]}));

        commands.forEach(runCommand);

        expect(nodeActions.requestNodeDelete).not.toHaveBeenCalled();
        expect(toggleNodeDisabled).not.toHaveBeenCalled();
    });

    it('leaves a node alone that turned into a cluster element before the cut ran', () => {
        openNode(TASK_DATA);

        renderNodeCommands();

        const cutCommand = getCommand('workflowEditor.node.cut');

        act(() =>
            useWorkflowDataStore.setState({
                nodes: [{data: {...TASK_DATA, clusterElementType: 'tools'}, id: 'slack_1', position: {x: 0, y: 0}}],
            })
        );

        runCommand(cutCommand);

        expect(nodeActions.copyNodeToClipboard).not.toHaveBeenCalled();
        expect(nodeActions.deleteWorkflowNode).not.toHaveBeenCalled();
    });
});

describe('useRegisterWorkflowNodeCommands menu shortcuts', () => {
    beforeEach(resetStores);

    it('shows the menu shortcuts until the editor unmounts', () => {
        const {unmount} = renderNodeCommands();

        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(true);

        unmount();

        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(false);
    });

    it('keeps the menu shortcuts hidden while the feature flag is off', () => {
        featureFlagsStore.setState({featureFlags: {'ff-2396': false}});

        renderNodeCommands();

        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(false);
    });

    it('keeps the menu shortcuts of the main editor while a read-only canvas comes and goes', () => {
        renderNodeCommands();

        const {unmount: unmountReadOnlyCanvas} = renderNodeCommands(false);

        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(true);

        unmountReadOnlyCanvas();

        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(true);
    });

    it.each([
        ['hides', 'did not opt in', false],
        ['shows', 'opted in', true],
    ])('%s the menu shortcuts when an editor that %s replaces the main one', (_outcome, _optIn, nextEnabled) => {
        const Editor = ({enabled}: {enabled: boolean}) => {
            useRegisterWorkflowNodeCommands(enabled);

            return null;
        };

        const {rerender} = render(<Editor enabled key="first" />, {wrapper});

        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(true);

        rerender(<Editor enabled={nextEnabled} key="second" />);

        expect(useWorkflowEditorStore.getState().nodeShortcutsEnabled).toBe(nextEnabled);
    });
});

describe('useRegisterWorkflowNodeCommands from the keyboard', () => {
    beforeEach(resetStores);

    afterEach(() => {
        document.body.innerHTML = '';
    });

    function renderEditorWithWiring(): void {
        renderHook(
            () => {
                useCommandBarWiring({
                    automationNavigation: NO_NAVIGATION,
                    embeddedNavigation: NO_NAVIGATION,
                    enabled: true,
                });
                useRegisterWorkflowNodeCommands(true);
            },
            {wrapper}
        );
    }

    it('opens the pending delete of the open node on Delete with focus on the body', () => {
        openNode(TASK_DATA);

        renderEditorWithWiring();

        expect(document.activeElement).toBe(document.body);

        fireEvent.keyDown(document.body, {key: 'Delete'});

        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toEqual({label: 'Slack', nodeData: TASK_DATA});
    });

    it('ignores the cut key while a graph transition is selected', () => {
        openNode(TASK_DATA);

        renderEditorWithWiring();

        act(() => useWorkflowDataStore.setState({edges: [SELECTED_TRANSITION_EDGE]}));

        const notPrevented = fireEvent.keyDown(document.body, {ctrlKey: true, key: 'x'});

        expect(notPrevented).toBe(true);
        expect(nodeActions.copyNodeToClipboard).not.toHaveBeenCalled();
        expect(nodeActions.deleteWorkflowNode).not.toHaveBeenCalled();
    });

    it('leaves Delete to a focused text input', () => {
        openNode(TASK_DATA);

        renderEditorWithWiring();

        const input = document.createElement('input');

        document.body.appendChild(input);

        input.focus();

        const notPrevented = fireEvent.keyDown(input, {key: 'Delete'});

        expect(notPrevented).toBe(true);
        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toBeUndefined();
    });
});
