import WorkflowNodeContextMenu from '@/pages/platform/workflow-editor/components/WorkflowNodeContextMenu';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {NodeDataType} from '@/shared/types';
import {fireEvent, render, resetAll, screen, windowResizeObserver} from '@/shared/util/test-utils';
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

const copiedNode = {
    componentName: 'slack',
    label: 'Slack',
    name: 'slack_1',
    workflowNodeName: 'slack_1',
} as NodeDataType;

const renderContextMenu = (props: Partial<Parameters<typeof WorkflowNodeContextMenu>[0]> = {}) =>
    render(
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
    );

describe('WorkflowNodeContextMenu', () => {
    beforeEach(() => {
        windowResizeObserver();

        useWorkflowEditorStore.setState({copiedNode: undefined, nodeShortcutsEnabled: false});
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

    it('shows the key of each action that has one while node shortcuts work', async () => {
        useWorkflowEditorStore.setState({copiedNode, nodeShortcutsEnabled: true});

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

    it('shows no keys while node shortcuts do not work', async () => {
        renderContextMenu({data: actionNodeData});

        fireEvent.contextMenu(screen.getByText('trigger_2 node'));

        expect(await screen.findByRole('menuitem', {name: 'Delete'})).toHaveTextContent(/^Delete$/);
    });

    it('shows no keys for a cluster element, where they do not work', async () => {
        useWorkflowEditorStore.setState({nodeShortcutsEnabled: true});

        renderContextMenu({data: {...actionNodeData, clusterElementType: 'tools'}});

        fireEvent.contextMenu(screen.getByText('trigger_2 node'));

        expect(await screen.findByRole('menuitem', {name: 'Delete'})).toHaveTextContent(/^Delete$/);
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
