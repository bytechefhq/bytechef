import WorkflowNodeDeleteAlertDialog from '@/pages/platform/workflow-editor/components/WorkflowNodeDeleteAlertDialog';
import {useWorkflowEditor} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {deleteWorkflowNode} from '@/pages/platform/workflow-editor/utils/nodeActions';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect, useState} from 'react';
import {useShallow} from 'zustand/react/shallow';

const WorkflowNodeDeleteDialog = () => {
    const [nodeLabel, setNodeLabel] = useState<string>();

    const workflowId = useWorkflowDataStore((state) => state.workflow.id);
    const {pendingNodeDelete, setPendingNodeDelete} = useWorkflowEditorStore(
        useShallow((state) => ({
            pendingNodeDelete: state.pendingNodeDelete,
            setPendingNodeDelete: state.setPendingNodeDelete,
        }))
    );

    const {cancelWorkflowQueries, invalidateWorkflowQueries, updateWorkflowMutation} = useWorkflowEditor();

    const queryClient = useQueryClient();

    const handleCancel = useCallback(() => setPendingNodeDelete(undefined), [setPendingNodeDelete]);

    const handleConfirm = useCallback(() => {
        const confirmedNodeDelete = useWorkflowEditorStore.getState().pendingNodeDelete;

        if (!confirmedNodeDelete) {
            return;
        }

        setPendingNodeDelete(undefined);

        deleteWorkflowNode(confirmedNodeDelete.nodeData, {
            cancelWorkflowQueries,
            invalidateWorkflowQueries,
            queryClient,
            updateWorkflowMutation,
        });
    }, [cancelWorkflowQueries, invalidateWorkflowQueries, queryClient, setPendingNodeDelete, updateWorkflowMutation]);

    if (pendingNodeDelete && pendingNodeDelete.label !== nodeLabel) {
        setNodeLabel(pendingNodeDelete.label);
    }

    useEffect(() => () => setPendingNodeDelete(undefined), [setPendingNodeDelete, workflowId]);

    return (
        <WorkflowNodeDeleteAlertDialog
            nodeLabel={nodeLabel}
            onCancel={handleCancel}
            onConfirm={handleConfirm}
            open={!!pendingNodeDelete}
        />
    );
};

export default WorkflowNodeDeleteDialog;
