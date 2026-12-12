import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {requestNodeDelete} from '@/pages/platform/workflow-editor/utils/nodeActions';
import {NodeDataType} from '@/shared/types';
import {act, fireEvent, render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, onTestFinished, vi} from 'vitest';

import WorkflowNodeDeleteDialog from '../WorkflowNodeDeleteDialog';

const hoisted = vi.hoisted(() => ({
    deleteWorkflowNode: vi.fn(),
    workflowEditor: {
        cancelWorkflowQueries: vi.fn(),
        invalidateWorkflowQueries: vi.fn(),
        updateWorkflowMutation: {mutate: vi.fn()},
    },
}));

vi.mock('@/pages/platform/workflow-editor/utils/nodeActions', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/pages/platform/workflow-editor/utils/nodeActions')>()),
    deleteWorkflowNode: hoisted.deleteWorkflowNode,
}));

vi.mock('@/pages/platform/workflow-editor/providers/workflowEditorProvider', () => ({
    useWorkflowEditor: () => hoisted.workflowEditor,
}));

const nodeData: NodeDataType = {
    componentName: 'httpClient',
    label: 'HTTP Client',
    name: 'httpClient_1',
    workflowNodeName: 'httpClient_1',
};

const FADE_OUT_STYLES = '[data-state=open]{animation-name: enter} [data-state=closed]{animation-name: exit}';

const setWorkflowId = (id: string) => useWorkflowDataStore.setState({workflow: {id, nodeNames: []}});

const keepClosingDialogsMounted = () => {
    const styleElement = document.createElement('style');

    styleElement.textContent = FADE_OUT_STYLES;

    document.head.append(styleElement);

    onTestFinished(() => styleElement.remove());
};

beforeEach(() => {
    windowResizeObserver();

    setWorkflowId('workflow-1');

    useWorkflowEditorStore.setState({pendingNodeDelete: undefined});
});

afterEach(() => {
    resetAll();
});

describe('WorkflowNodeDeleteDialog', () => {
    it('should stay closed while no node is waiting to be deleted', () => {
        render(<WorkflowNodeDeleteDialog />);

        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });

    it('should name the node that is waiting to be deleted', async () => {
        render(<WorkflowNodeDeleteDialog />);

        act(() => requestNodeDelete(nodeData, 'HTTP Client'));

        expect(await screen.findByRole('heading', {name: 'Delete node HTTP Client?'})).toBeInTheDocument();
    });

    it('should ask about a node that has no label', async () => {
        render(<WorkflowNodeDeleteDialog />);

        act(() => requestNodeDelete(nodeData));

        expect(await screen.findByRole('heading', {name: 'Delete node?'})).toBeInTheDocument();
    });

    it('should delete the waiting node and close when confirmed', async () => {
        render(<WorkflowNodeDeleteDialog />);

        act(() => requestNodeDelete(nodeData, 'HTTP Client'));

        await userEvent.click(await screen.findByRole('button', {name: 'Delete node'}));

        expect(hoisted.deleteWorkflowNode).toHaveBeenCalledExactlyOnceWith(nodeData, {
            ...hoisted.workflowEditor,
            queryClient: expect.any(QueryClient),
        });
        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toBeUndefined();
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });

    it.each([
        ['Keep node', () => userEvent.click(screen.getByRole('button', {name: 'Keep node'}))],
        ['Escape', () => userEvent.keyboard('{Escape}')],
    ])('should close without deleting the node on %s', async (_name, dismiss) => {
        render(<WorkflowNodeDeleteDialog />);

        act(() => requestNodeDelete(nodeData, 'HTTP Client'));

        await screen.findByRole('alertdialog');
        await dismiss();

        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toBeUndefined();
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        expect(hoisted.deleteWorkflowNode).not.toHaveBeenCalled();
    });

    it('should delete the node once and keep its name while the dialog fades out', async () => {
        keepClosingDialogsMounted();

        render(<WorkflowNodeDeleteDialog />);

        act(() => requestNodeDelete(nodeData, 'HTTP Client'));

        const confirmButton = await screen.findByRole('button', {name: 'Delete node'});

        fireEvent.click(confirmButton);

        expect(screen.getByRole('alertdialog')).toHaveAttribute('data-state', 'closed');
        expect(screen.getByRole('heading', {name: 'Delete node HTTP Client?'})).toBeInTheDocument();

        fireEvent.click(confirmButton);

        expect(hoisted.deleteWorkflowNode).toHaveBeenCalledTimes(1);
    });

    it('should delete nothing when the request was cleared before the confirmation', async () => {
        keepClosingDialogsMounted();

        render(<WorkflowNodeDeleteDialog />);

        act(() => requestNodeDelete(nodeData, 'HTTP Client'));

        const confirmButton = await screen.findByRole('button', {name: 'Delete node'});

        act(() => useWorkflowEditorStore.getState().setPendingNodeDelete(undefined));

        fireEvent.click(confirmButton);

        expect(hoisted.deleteWorkflowNode).not.toHaveBeenCalled();
    });

    it('should drop the request when the editor unmounts', async () => {
        const {unmount} = render(<WorkflowNodeDeleteDialog />);

        act(() => requestNodeDelete(nodeData, 'HTTP Client'));

        await screen.findByRole('alertdialog');

        unmount();

        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toBeUndefined();
    });

    it('should drop the request when another workflow opens, not when the same workflow is saved', async () => {
        render(<WorkflowNodeDeleteDialog />);

        act(() => requestNodeDelete(nodeData, 'HTTP Client'));

        act(() => setWorkflowId('workflow-1'));

        expect(await screen.findByRole('alertdialog')).toBeInTheDocument();

        act(() => setWorkflowId('workflow-2'));

        expect(useWorkflowEditorStore.getState().pendingNodeDelete).toBeUndefined();
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });
});
