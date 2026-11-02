import WorkflowNodeDropdownMenu from '@/pages/platform/workflow-editor/components/WorkflowNodeDropdownMenu';
import {WorkflowEditorReadOnlyContext} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {GRAPH_TRANSITION_EDGE_TYPE} from '@/shared/constants';
import {NodeDataType} from '@/shared/types';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {type Edge} from '@xyflow/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    onCopy: vi.fn(),
    onCut: vi.fn(),
    onDelete: vi.fn(),
    onInfo: vi.fn(),
    onOpenChange: vi.fn(),
    onPaste: vi.fn(),
    onRename: vi.fn(),
    onResetPosition: vi.fn(),
    onSwitch: vi.fn(),
}));

const actionNode = {
    componentName: 'httpClient',
    label: 'HTTP Client',
    name: 'httpClient_1',
    workflowNodeName: 'httpClient_1',
} as NodeDataType;

const triggerNode = {...actionNode, trigger: true} as NodeDataType;

const toolNode = {...actionNode, clusterElementType: 'tools'} as NodeDataType;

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

const renderWorkflowNodeDropdownMenu = (
    props: Partial<Parameters<typeof WorkflowNodeDropdownMenu>[0]> = {},
    data: NodeDataType = actionNode
) =>
    render(
        <WorkflowNodeDropdownMenu
            canPaste={false}
            data={data}
            hasSavedPosition={true}
            onCopy={hoisted.onCopy}
            onCut={hoisted.onCut}
            onDelete={hoisted.onDelete}
            onInfo={hoisted.onInfo}
            onOpenChange={hoisted.onOpenChange}
            onPaste={hoisted.onPaste}
            onRename={hoisted.onRename}
            onResetPosition={hoisted.onResetPosition}
            onSwitch={hoisted.onSwitch}
            showCopyAction={true}
            showCutAction={true}
            showDeleteAction={true}
            showInfoAction={true}
            showRenameAction={true}
            showReplaceAction={true}
            trigger={<button type="button">Node menu</button>}
            {...props}
        />
    );

const nodeData = {
    componentName: 'slack',
    label: 'Slack',
    name: 'slack_1',
    workflowNodeName: 'slack_1',
} as NodeDataType;

const triggerNodeData = {
    componentName: 'manual',
    label: 'Manual',
    name: 'trigger_2',
    trigger: true,
    workflowNodeName: 'trigger_2',
} as NodeDataType;

const renderReadOnlyAwareMenu = (readOnly: boolean, data: NodeDataType = nodeData, onDelete = vi.fn()) =>
    render(
        <WorkflowEditorReadOnlyContext.Provider value={readOnly}>
            <WorkflowNodeDropdownMenu
                data={data}
                hasSavedPosition
                onCopy={vi.fn()}
                onCut={vi.fn()}
                onDelete={onDelete}
                onInfo={vi.fn()}
                onRename={vi.fn()}
                onResetPosition={vi.fn()}
                onSwitch={vi.fn()}
                showCopyAction
                showCutAction
                showDeleteAction
                showInfoAction
                showRenameAction
                trigger={
                    <button aria-label="slack_1 node actions" type="button">
                        Actions
                    </button>
                }
            />
        </WorkflowEditorReadOnlyContext.Provider>
    );

const getMenuItemLabels = () => screen.getAllByRole('menuitem').map((menuItem) => menuItem.textContent?.trim());

const openMenu = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'Node menu'}));
};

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
    vi.clearAllMocks();
});

describe('WorkflowNodeDropdownMenu', () => {
    it('should render with the design-system DropdownMenu', async () => {
        renderWorkflowNodeDropdownMenu();

        await openMenu();

        expect(screen.getByRole('menu')).toHaveClass('bg-surface-neutral-primary');
        expect(screen.getByRole('menuitem', {name: 'Cut'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toHaveClass('text-content-destructive-primary');
    });

    it('should offer every action of an action node in order', async () => {
        renderWorkflowNodeDropdownMenu();

        await openMenu();

        expect(screen.getAllByRole('menuitem').map((menuItem) => menuItem.textContent)).toEqual([
            'Cut',
            'Replace',
            'Copy',
            'Rename',
            'Reset position',
            'Info',
            'Delete',
        ]);
        expect(screen.getAllByRole('separator')).toHaveLength(2);
    });

    it('should offer only the trigger actions for a trigger node', async () => {
        renderWorkflowNodeDropdownMenu({}, triggerNode);

        await openMenu();

        expect(screen.getAllByRole('menuitem').map((menuItem) => menuItem.textContent)).toEqual([
            'Replace',
            'Rename',
            'Info',
            'Delete',
        ]);
    });

    it('should call onOpenChange when the menu opens', async () => {
        renderWorkflowNodeDropdownMenu();

        await openMenu();

        expect(hoisted.onOpenChange).toHaveBeenCalledWith(true);
    });

    it.each([
        ['Cut', 'onCut'],
        ['Replace', 'onSwitch'],
        ['Copy', 'onCopy'],
        ['Rename', 'onRename'],
        ['Reset position', 'onResetPosition'],
        ['Info', 'onInfo'],
    ] as const)('should call the handler of the %s row', async (rowName, handlerName) => {
        renderWorkflowNodeDropdownMenu();

        await openMenu();

        await userEvent.click(screen.getByRole('menuitem', {name: rowName}));

        expect(hoisted[handlerName]).toHaveBeenCalledTimes(1);
    });

    it('should paste after the node, showing the copied node, when clicking Paste After', async () => {
        useWorkflowEditorStore.setState({copiedNode});

        renderWorkflowNodeDropdownMenu({canPaste: true});

        await openMenu();

        const pasteMenuItem = screen.getByRole('menuitem', {name: /Paste After/});

        expect(pasteMenuItem).toHaveTextContent('Slack (slack_1)');

        await userEvent.click(pasteMenuItem);

        expect(hoisted.onPaste).toHaveBeenCalledTimes(1);
    });

    it('should not offer Paste After when nothing is copied', async () => {
        renderWorkflowNodeDropdownMenu({canPaste: true});

        await openMenu();

        expect(screen.queryByRole('menuitem', {name: /Paste After/})).not.toBeInTheDocument();
    });

    it('should hand Delete over without rendering a dialog of its own', async () => {
        renderWorkflowNodeDropdownMenu();

        await openMenu();

        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(hoisted.onDelete).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });

    it('should show the key of each action that has one on the node with the open panel', async () => {
        useWorkflowEditorStore.setState({copiedNode, nodeShortcutsEnabled: true});

        openNodePanel(actionNode);

        renderWorkflowNodeDropdownMenu({canPaste: true, onToggleDisabled: vi.fn(), showDisableAction: true});

        await openMenu();

        const menuItems = screen.getAllByRole('menuitem');

        expect(menuItems.map((menuItem) => menuItem.textContent)).toEqual([
            'CutCtrl+X',
            'Replace',
            'CopyCtrl+C',
            'Paste AfterSlack (slack_1)Ctrl+V',
            'Rename',
            'DisableD',
            'Reset position',
            'Info',
            'DeleteDelete',
        ]);
        expect(screen.getByRole('menuitem', {name: 'Cut'})).toBe(menuItems[0]);
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toBe(menuItems[8]);
    });

    it('should keep the key of Paste After outside the part that a long node name shortens', async () => {
        useWorkflowEditorStore.setState({copiedNode, nodeShortcutsEnabled: true});

        openNodePanel(actionNode);

        renderWorkflowNodeDropdownMenu({canPaste: true});

        await openMenu();

        const shortcut = screen.getByText('Ctrl+V');

        expect(shortcut).toHaveClass('shrink-0');
        expect(shortcut.parentElement).toBe(screen.getByRole('menuitem', {name: /Paste After/}));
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
    ])('should show no keys while %s', async (_reason, deactivateNodeCommands) => {
        useWorkflowEditorStore.setState({nodeShortcutsEnabled: true});

        openNodePanel(actionNode);
        deactivateNodeCommands();

        renderWorkflowNodeDropdownMenu();

        await openMenu();

        expect(screen.getByRole('menuitem', {name: 'Delete'})).toHaveTextContent(/^Delete$/);
        expect(screen.getByRole('menuitem', {name: 'Copy'})).toHaveTextContent(/^Copy$/);
    });

    it('should show only the Delete key on an inline tool with the open panel', async () => {
        useWorkflowEditorStore.setState({copiedNode, nodeShortcutsEnabled: true});

        openNodePanel(toolNode);

        renderWorkflowNodeDropdownMenu({canPaste: true, onToggleDisabled: vi.fn(), showDisableAction: true}, toolNode);

        await openMenu();

        expect(screen.getAllByRole('menuitem').map((menuItem) => menuItem.textContent)).toEqual([
            'Cut',
            'Replace',
            'Copy',
            'Paste AfterSlack (slack_1)',
            'Rename',
            'Disable',
            'Reset position',
            'Info',
            'DeleteDelete',
        ]);
    });

    it('should not offer Delete when deleting is not allowed', async () => {
        renderWorkflowNodeDropdownMenu({showDeleteAction: false});

        await openMenu();

        expect(screen.queryByRole('menuitem', {name: 'Delete'})).not.toBeInTheDocument();
    });
});

describe('WorkflowNodeDropdownMenu read-only mode', () => {
    it('offers every editing action when the editor is editable', async () => {
        renderReadOnlyAwareMenu(false);

        await userEvent.click(screen.getByRole('button', {name: 'slack_1 node actions'}));

        expect(getMenuItemLabels()).toEqual(['Cut', 'Copy', 'Rename', 'Reset position', 'Info', 'Delete']);
    });

    it('offers only Info in read-only mode', async () => {
        renderReadOnlyAwareMenu(true);

        await userEvent.click(screen.getByRole('button', {name: 'slack_1 node actions'}));

        expect(getMenuItemLabels()).toEqual(['Info']);
        expect(screen.queryByRole('menuitem', {name: 'Delete'})).not.toBeInTheDocument();
    });

    it('lets an editor delete a trigger', async () => {
        const onDelete = vi.fn();

        renderReadOnlyAwareMenu(false, triggerNodeData, onDelete);

        await userEvent.click(screen.getByRole('button', {name: 'slack_1 node actions'}));

        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(onDelete).toHaveBeenCalledTimes(1);
    });
});
