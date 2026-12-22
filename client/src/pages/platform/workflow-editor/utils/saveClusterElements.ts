import {ClusterElementsType, UpdateWorkflowMutationType} from '@/shared/types';

import useWorkflowDataStore from '../stores/useWorkflowDataStore';
import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import {getTask} from './getTask';
import saveWorkflowDefinition from './saveWorkflowDefinition';
import {enqueuePendingSave, isWorkflowMutating} from './workflowMutationGuard';

interface SaveClusterElementsProps {
    clusterRootName: string;
    onError?: () => void;
    onSuccess?: () => void;
    updateClusterElements: (clusterElements: ClusterElementsType) => ClusterElementsType;
    updateWorkflowMutation: UpdateWorkflowMutationType;
}

export function getStoredClusterElements(
    definition?: string,
    clusterRootName?: string
): ClusterElementsType | undefined {
    if (!definition || !clusterRootName) {
        return undefined;
    }

    return getTask({tasks: JSON.parse(definition).tasks ?? [], workflowNodeName: clusterRootName})?.clusterElements;
}

export default function saveClusterElements(props: SaveClusterElementsProps): void {
    const {clusterRootName, onError, onSuccess, updateClusterElements, updateWorkflowMutation} = props;

    const {workflow} = useWorkflowDataStore.getState();

    if (workflow.id && isWorkflowMutating(workflow.id)) {
        enqueuePendingSave(workflow.id, () => saveClusterElements(props));

        return;
    }

    const clusterRootTask = workflow.definition
        ? getTask({tasks: JSON.parse(workflow.definition).tasks ?? [], workflowNodeName: clusterRootName})
        : undefined;

    if (!clusterRootTask?.clusterElements) {
        onError?.();

        return;
    }

    const clusterElements = updateClusterElements(clusterRootTask.clusterElements);

    if (clusterElements === clusterRootTask.clusterElements) {
        onSuccess?.();

        return;
    }

    void saveWorkflowDefinition({
        decorative: true,
        nodeData: {
            ...clusterRootTask,
            clusterElements,
            componentName: clusterRootTask.type.split('/')[0],
            workflowNodeName: clusterRootName,
        },
        onError,
        onSuccess: () => {
            const {rootClusterElementNodeData, setRootClusterElementNodeData} = useWorkflowEditorStore.getState();

            if (rootClusterElementNodeData?.workflowNodeName === clusterRootName) {
                setRootClusterElementNodeData({...rootClusterElementNodeData, clusterElements});
            }

            onSuccess?.();
        },
        updateWorkflowMutation,
    });
}
