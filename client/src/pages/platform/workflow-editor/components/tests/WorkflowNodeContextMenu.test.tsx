import WorkflowNodeContextMenu from '@/pages/platform/workflow-editor/components/WorkflowNodeContextMenu';
import {WorkflowEditorReadOnlyContext} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {GRAPH_TRANSITION_EDGE_TYPE} from '@/shared/constants';
import {NodeDataType} from '@/shared/types';
import {fireEvent, render, resetAll, screen, windowResizeObserver} from '@/shared/util/test-utils';
import {type Edge} from '@xyflow/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const triggerNodeData = {
    componentName: 'manual',
    label: 'Manual',
    name: 'trigger_2',
    trigger: true,
    workflowNodeName: 'trigger_2',
} as NodeDataType;

const actionNodeData = {
    componentName: 'httpClient',
    label: 'HTTP Client',
    name: 'httpClient_1',
    workflowNodeName: 'httpClient_1',
} as NodeDataType;

const toolNodeData = {...actionNodeData, clusterElementType: 'tools'} as NodeDataType;

const copiedNode = {
    componentName: 'slack',
    label: 'Slack',
    name: 'slack_1',
    workflowNodeName: 'slack_1',
} as NodeDataType;

const selectedTransitionEdge: Edge = {
    data: {graphId: 'graph_1', index: 0, to: 'task_2'},
    id: 'graph_1-transition-0',
    selected: true,
    source: 'task_1',
    target: 'task_2',
    type: GRAPH_TRANSITION_EDGE_TYPE,
};

const openNodePanel = (currentNode: NodeDataType) =>
    useWorkflowNodeDetailsPanelStore.setState({currentNode, workflowNodeDetailsPanelOpen: true});

const renderContextMenu = (props: Partial<Parameters<typeof WorkflowNodeContextMenu>[0]> = {}, readOnly = false) =>
    render(
        <WorkflowEditorReadOnlyContext.Provider value={readOnly}>
            <WorkflowNodeContextMenu
                data={triggerNodeData}
                hasSavedPosition
                onDelete={vi.fn()}
                onInfo={vi.fn()}
                onRename={vi.fn()}
                onResetPosition={vi.fn()}
                onSwitch={vi.fn()}
                showDeleteAction
                showInfoAction
                showRenameAction
                {...props}
            >
                <div>trigger_2 node</div>
            </WorkflowNodeContextMenu>
        </WorkflowEditorReadOnlyContext.Provider>
    );

describe('WorkflowNodeContextMenu', () => {
    beforeEach(() => {
        windowResizeObserver();

        useWorkflowDataStore.setState({edges: [], isBorrowedByReadOnlyCanvas: false});
        useWorkflowEditorStore.setState({
            clusterElementsCanvasOpen: false,
            copiedNode: undefined,
            nodeShortcutsEnabled: false,
        });
        useWorkflowNodeDetailsPanelStore.getState().reset();
    });

    afterEach(() => {
        resetAll();
        vi.restoreAllMocks();
    });

    it('hands Delete over without rendering a dialog of its own', async () => {
        const onDelete = vi.fn();

        renderContextMenu({onDelete});

        fireEvent.contextMenu(screen.getByText('trigger_2 node'));

        fireEvent.click(await screen.findByRole('menuitem', {name: 'Delete'}));

        expect(onDelete).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });

    it('shows the key of each action that has one on the node with the open panel', async () => {
        useWorkflowEditorStore.setState({copiedNode, nodeShortcutsEnabled: true});

        openNodePanel(actionNodeData);

        renderContextMenu({
            canPaste: true,
            data: actionNodeData,
            onCopy: vi.fn(),
            onCut: vi.fn(),
            onPaste: vi.fn(),
            onToggleDisabled: vi.fn(),
            showCopyAction: true,
            showCutAction: true,
            showDisableAction: true,
        });

        fireEvent.contextMenu(screen.getByText('trigger_2 node'));

        const menuItems = await screen.findAllByRole('menuitem');

        expect(menuItems.map((menuItem) => menuItem.textContent)).toEqual([
            'CutCtrl+X',
            'CopyCtrl+C',
            'Paste AfterSlack (slack_1)Ctrl+V',
            'Rename',
            'DisableD',
            'Reset position',
            'Info',
            'DeleteDelete',
        ]);
        expect(screen.getByText('Ctrl+V')).toHaveClass('shrink-0');
        expect(screen.getByText('Ctrl+V').parentElement).toBe(menuItems[2]);
        expect(screen.getByRole('menuitem', {name: 'Cut'})).toBe(menuItems[0]);
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toBe(menuItems[7]);
    });

    it.each<[string, () => void]>([
        ['another node has the open panel', () => openNodePanel(copiedNode)],
        ['no panel is open', () => useWorkflowNodeDetailsPanelStore.setState({workflowNodeDetailsPanelOpen: false})],
        [
            'the agent panel is open',
            () => useWorkflowNodeDetailsPanelStore.setState({aiAgentNodeDetailsPanelOpen: true}),
        ],
        ['the cluster canvas is open', () => useWorkflowEditorStore.setState({clusterElementsCanvasOpen: true})],
        [
            'a read-only sheet covers the editor',
            () => useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: true}),
        ],
        ['a transition is selected', () => useWorkflowDataStore.setState({edges: [selectedTransitionEdge]})],
        ['the editor registers no commands', () => useWorkflowEditorStore.setState({nodeShortcutsEnabled: false})],
    ])('shows no keys while %s', async (_reason, deactivateNodeCommands) => {
        useWorkflowEditorStore.setState({nodeShortcutsEnabled: true});

        openNodePanel(actionNodeData);
        deactivateNodeCommands();

        renderContextMenu({data: actionNodeData});

        fireEvent.contextMenu(screen.getByText('trigger_2 node'));

        expect(await screen.findByRole('menuitem', {name: 'Delete'})).toHaveTextContent(/^Delete$/);
    });

    it('shows only the Delete key on an inline tool with the open panel', async () => {
        useWorkflowEditorStore.setState({copiedNode, nodeShortcutsEnabled: true});

        openNodePanel(toolNodeData);

        renderContextMenu({
            canPaste: true,
            data: toolNodeData,
            onCopy: vi.fn(),
            onCut: vi.fn(),
            onPaste: vi.fn(),
            onToggleDisabled: vi.fn(),
            showCopyAction: true,
            showCutAction: true,
            showDisableAction: true,
        });

        fireEvent.contextMenu(screen.getByText('trigger_2 node'));

        const menuItems = await screen.findAllByRole('menuitem');

        expect(menuItems.map((menuItem) => menuItem.textContent)).toEqual([
            'Cut',
            'Copy',
            'Paste AfterSlack (slack_1)',
            'Rename',
            'Disable',
            'Reset position',
            'Info',
            'DeleteDelete',
        ]);
    });

    it('offers only Info on a trigger in read-only mode', async () => {
        renderContextMenu({}, true);

        fireEvent.contextMenu(screen.getByText('trigger_2 node'));

        await screen.findByRole('menuitem', {name: 'Info'});

        expect(screen.queryByRole('menuitem', {name: 'Delete'})).not.toBeInTheDocument();
    });

    it('clears the menu-ready timer on unmount', () => {
        const setTimeoutSpy = vi.spyOn(globalThis, 'setTimeout');
        const clearTimeoutSpy = vi.spyOn(globalThis, 'clearTimeout');

        const {unmount} = renderContextMenu();

        fireEvent.contextMenu(screen.getByText('trigger_2 node'));

        const menuReadyTimeoutIndex = setTimeoutSpy.mock.calls.findIndex((call) => call[1] === 200);

        expect(menuReadyTimeoutIndex).toBeGreaterThanOrEqual(0);

        const menuReadyTimeoutId = setTimeoutSpy.mock.results[menuReadyTimeoutIndex].value;

        unmount();

        expect(clearTimeoutSpy).toHaveBeenCalledWith(menuReadyTimeoutId);
    });
});
