import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ClusterElementsCanvasDialog from '@/pages/platform/workflow-editor/components/ClusterElementsCanvasDialog';
import WorkflowNode from '@/pages/platform/workflow-editor/nodes/WorkflowNode';
import {
    WorkflowEditorProvider,
    WorkflowEditorStateI,
} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {clearAllWorkflowMutations} from '@/pages/platform/workflow-editor/utils/workflowMutationGuard';
import {NodeDataType, WorkflowDefinitionType} from '@/shared/types';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {ReactFlowProvider} from '@xyflow/react';
import {afterEach, beforeEach, describe, expect, it, onTestFinished, vi} from 'vitest';

import WorkflowNodeDeleteDialog from '../WorkflowNodeDeleteDialog';

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    onClusterDialogOpenChange: vi.fn(),
}));

const toolNodeData: NodeDataType = {
    clusterElementName: 'get',
    clusterElementType: 'tools',
    componentName: 'httpClient',
    label: 'Fetch order',
    name: 'httpClient_1',
    parentClusterRootId: 'aiAgent_1',
    topLevelClusterRootId: 'aiAgent_1',
    workflowNodeName: 'httpClient_1',
};

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useParams: () => ({projectId: '1', projectWorkflowId: '1'}),
}));

vi.mock('@/pages/platform/cluster-element-editor/components/ClusterElementsWorkflowEditor', () => ({
    default: () => <WorkflowNode data={toolNodeData} id="httpClient_1" />,
}));

vi.mock('@/pages/platform/cluster-element-editor/components/ClusterElementsWorkflowEditorHeader', () => ({
    default: () => null,
}));

vi.mock('@/pages/platform/cluster-element-editor/ai-agent-editor/AiAgentEditor', () => ({default: () => null}));

vi.mock('@/pages/platform/cluster-element-editor/ai-agent-evals/AiAgentEvals', () => ({default: () => null}));

vi.mock('@/pages/platform/cluster-element-editor/ai-agent-evals/hooks/useAiAgentEvals', () => ({
    default: () => ({handleClose: vi.fn()}),
}));

vi.mock('@/pages/platform/cluster-element-editor/data-stream-editor/DataStreamEditor', () => ({default: () => null}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodeDetailsPanel', () => ({default: () => null}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowNodesPopoverMenu', () => ({default: () => null}));

vi.mock('@/pages/platform/workflow-editor/hooks/useClusterElementsViewMode', () => ({default: () => 'dialog'}));

vi.mock('@/pages/platform/workflow-editor/hooks/useNodeClick', () => ({default: () => vi.fn()}));

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({default: () => null}));

const workflowDefinition = {
    tasks: [
        {
            clusterElements: {
                model: {name: 'openAi_1', type: 'openAi/v1/model'},
                tools: [
                    {label: 'Fetch order', name: 'httpClient_1', type: 'httpClient/v1/get'},
                    {label: 'Notify team', name: 'slack_1', type: 'slack/v1/sendMessage'},
                ],
            },
            label: 'Support agent',
            name: 'aiAgent_1',
            type: 'aiAgent/v1/chat',
        },
        {label: 'Last', name: 'logger_1', type: 'logger/v1/info'},
    ],
};

const workflowEditorState = {
    cancelWorkflowQueries: vi.fn(),
    invalidateWorkflowQueries: vi.fn(),
    updateWorkflowMutation: {mutate: hoisted.mutate},
} as unknown as WorkflowEditorStateI;

const FADE_OUT_STYLES = '[data-state=open]{animation-name: enter} [data-state=closed]{animation-name: exit}';

const renderClusterElementsCanvas = () =>
    render(
        <TooltipProvider>
            <WorkflowEditorProvider value={workflowEditorState}>
                <ReactFlowProvider>
                    <ClusterElementsCanvasDialog
                        onOpenChange={hoisted.onClusterDialogOpenChange}
                        open
                        previousComponentDefinitions={[]}
                        updateWorkflowMutation={workflowEditorState.updateWorkflowMutation}
                        workflowNodeOutputs={[]}
                    />

                    <WorkflowNodeDeleteDialog />
                </ReactFlowProvider>
            </WorkflowEditorProvider>
        </TooltipProvider>
    );

const getClusterDialog = () => screen.getByRole('dialog', {name: 'Cluster elements canvas'});

const openConfirmation = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'httpClient_1 node actions'}));
    await userEvent.click(await screen.findByRole('menuitem', {name: 'Delete'}));

    return screen.findByRole('alertdialog', {name: 'Delete node Fetch order?'});
};

beforeEach(() => {
    windowResizeObserver();
    clearAllWorkflowMutations();

    useWorkflowDataStore.setState({
        workflow: {
            definition: JSON.stringify(workflowDefinition),
            id: 'workflow-1',
            nodeNames: ['aiAgent_1', 'logger_1'],
            tasks: workflowDefinition.tasks,
            version: 1,
        },
    });
    useWorkflowEditorStore.setState({pendingNodeDelete: undefined, rootClusterElementNodeData: undefined});
    useWorkflowNodeDetailsPanelStore.setState({currentNode: undefined, workflowNodeDetailsPanelOpen: false});
});

afterEach(() => {
    resetAll();
    clearAllWorkflowMutations();
});

describe('WorkflowNodeDeleteDialog over the cluster elements dialog', () => {
    it('should remove only the confirmed tool from the saved agent and keep the cluster dialog open', async () => {
        renderClusterElementsCanvas();

        await openConfirmation();

        await userEvent.click(screen.getByRole('button', {name: 'Delete node'}));

        expect(hoisted.mutate).toHaveBeenCalledTimes(1);

        const {tasks}: WorkflowDefinitionType = JSON.parse(hoisted.mutate.mock.calls[0][0].workflow.definition);

        expect(tasks).toEqual([
            {
                ...workflowDefinition.tasks[0],
                clusterElements: {
                    model: {name: 'openAi_1', type: 'openAi/v1/model'},
                    tools: [{label: 'Notify team', name: 'slack_1', type: 'slack/v1/sendMessage'}],
                },
            },
            workflowDefinition.tasks[1],
        ]);
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        expect(getClusterDialog()).toHaveAttribute('data-state', 'open');
        expect(hoisted.onClusterDialogOpenChange).not.toHaveBeenCalled();
    });

    it('should take the focus on opening without closing the cluster dialog', async () => {
        renderClusterElementsCanvas();

        const clusterDialog = getClusterDialog();

        await openConfirmation();

        expect(screen.getByRole('button', {name: 'Delete node'})).toHaveFocus();
        expect(clusterDialog).toHaveAttribute('data-state', 'open');
        expect(hoisted.onClusterDialogOpenChange).not.toHaveBeenCalled();
    });

    it('should leave the cluster dialog open and reachable when the node is kept', async () => {
        renderClusterElementsCanvas();

        await openConfirmation();

        await userEvent.click(screen.getByRole('button', {name: 'Keep node'}));

        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        expect(hoisted.onClusterDialogOpenChange).not.toHaveBeenCalled();
        expect(hoisted.mutate).not.toHaveBeenCalled();

        await userEvent.tab();

        expect(getClusterDialog()).toContainElement(document.activeElement as HTMLElement);
    });

    it('should close only the confirmation on Escape, and the cluster dialog on the next one', async () => {
        renderClusterElementsCanvas();

        await openConfirmation();

        await userEvent.keyboard('{Escape}');

        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        expect(hoisted.onClusterDialogOpenChange).not.toHaveBeenCalled();

        await userEvent.keyboard('{Escape}');

        expect(hoisted.onClusterDialogOpenChange).toHaveBeenCalledExactlyOnceWith(false);
    });

    it('should ignore clicks on the confirmation while it fades out', async () => {
        const styleElement = document.createElement('style');

        styleElement.textContent = FADE_OUT_STYLES;

        document.head.append(styleElement);

        onTestFinished(() => styleElement.remove());

        renderClusterElementsCanvas();

        const confirmation = await openConfirmation();
        const confirmButton = screen.getByRole('button', {name: 'Delete node'});
        const confirmationOverlay = confirmation.previousElementSibling as HTMLElement;

        await userEvent.click(confirmButton);

        expect(confirmation).toHaveAttribute('data-state', 'closed');
        expect(confirmationOverlay).toHaveAttribute('data-state', 'closed');

        await userEvent.click(confirmButton);
        await userEvent.click(confirmationOverlay);

        expect(hoisted.onClusterDialogOpenChange).not.toHaveBeenCalled();
        expect(hoisted.mutate).toHaveBeenCalledTimes(1);
    });
});
