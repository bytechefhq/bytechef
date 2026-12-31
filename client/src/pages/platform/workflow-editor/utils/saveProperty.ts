import {
    DeleteClusterElementParameter200Response,
    UpdateClusterElementParameterOperationRequest,
    UpdateWorkflowNodeParameterOperationRequest,
} from '@/shared/middleware/platform/configuration';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {UseMutationResult} from '@tanstack/react-query';

import useWorkflowDataStore from '../stores/useWorkflowDataStore';
import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../stores/useWorkflowNodeDetailsPanelStore';
import {decodePath} from './encodingUtils';
import {getPropertySaveOverride} from './propertySaveOverrides';
import {resolveMainClusterRootName} from './resolveClusterRootId';
import {isWorkflowEditorReadOnly} from './workflowEditorReadOnlyGuard';
import {enqueueWorkflowMutation} from './workflowMutationQueue';

interface SavePropertyProps {
    errorCallback?: () => void;
    fromAi?: boolean;
    includeInMetadata?: boolean;
    path: string;
    successCallback?: () => void;
    type: string;
    updateClusterElementParameterMutation?: UseMutationResult<
        DeleteClusterElementParameter200Response & {workflowNodeName?: string},
        Error,
        UpdateClusterElementParameterOperationRequest,
        unknown
    >;
    updateWorkflowNodeParameterMutation: UseMutationResult<
        DeleteClusterElementParameter200Response & {workflowNodeName?: string},
        Error,
        UpdateWorkflowNodeParameterOperationRequest,
        unknown
    >;
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    value?: any;
    workflowId: string;
}

export default function saveProperty({
    errorCallback,
    fromAi = false,
    includeInMetadata = false,
    path,
    successCallback,
    type,
    updateClusterElementParameterMutation,
    updateWorkflowNodeParameterMutation,
    value,
    workflowId,
}: SavePropertyProps) {
    if (isWorkflowEditorReadOnly()) {
        return;
    }

    const {currentNode} = useWorkflowNodeDetailsPanelStore.getState();
    const {rootClusterElementNodeData} = useWorkflowEditorStore.getState();
    const mainClusterRootName = resolveMainClusterRootName(currentNode, rootClusterElementNodeData);

    if (!currentNode) {
        console.error('No current node found in the store');

        return;
    }

    const decodedPath = decodePath(path);

    const propertySaveOverride = currentNode.clusterElementType
        ? undefined
        : getPropertySaveOverride(currentNode.workflowNodeName, decodedPath);

    if (propertySaveOverride) {
        propertySaveOverride(value);

        if (successCallback) {
            successCallback();
        }

        return;
    }

    function handleSuccess(
        response: DeleteClusterElementParameter200Response & {workflowNodeName?: string},
        updatedWorkflowNodeName: string
    ) {
        if (successCallback) {
            successCallback();
        }

        if (currentNode) {
            useWorkflowNodeDetailsPanelStore.getState().setCurrentNode({
                ...currentNode,
                displayConditions: response.displayConditions,
                metadata: response.metadata,
                parameters: response.parameters,
            });
        }

        if (response.parameters && updatedWorkflowNodeName) {
            useWorkflowDataStore
                .getState()
                .updateWorkflowNodeParameters(
                    updatedWorkflowNodeName,
                    response.parameters,
                    response.version,
                    response.metadata as Record<string, unknown> | undefined
                );
        }
    }

    if (currentNode && currentNode.clusterElementType) {
        if (!updateClusterElementParameterMutation) {
            return;
        }

        const clusterElementType = currentNode.clusterElementType as string;
        const clusterElementWorkflowNodeName = currentNode.workflowNodeName;

        enqueueWorkflowMutation(() =>
            updateClusterElementParameterMutation.mutateAsync(
                {
                    clusterElementType,
                    clusterElementWorkflowNodeName,
                    environmentId: environmentStore.getState().currentEnvironmentId,
                    id: workflowId,
                    updateClusterElementParameterRequest: {
                        fromAiInMetadata: fromAi,
                        includeInMetadata,
                        path: decodedPath,
                        type,
                        value,
                    },
                    workflowNodeName: mainClusterRootName ?? '',
                },
                {
                    onError: (error) => {
                        console.error('Failed to save cluster element parameter:', error);

                        errorCallback?.();
                    },
                    onSuccess: (response) => handleSuccess(response, clusterElementWorkflowNodeName),
                }
            )
        );

        return;
    }

    const nodeWorkflowNodeName = mainClusterRootName || currentNode?.workflowNodeName || '';

    enqueueWorkflowMutation(() =>
        updateWorkflowNodeParameterMutation.mutateAsync(
            {
                environmentId: environmentStore.getState().currentEnvironmentId,
                id: workflowId,
                updateWorkflowNodeParameterRequest: {
                    includeInMetadata,
                    path: decodedPath,
                    type,
                    value,
                },
                workflowNodeName: nodeWorkflowNodeName,
            },
            {
                onError: (error) => {
                    console.error('Failed to save workflow node parameter:', error);

                    errorCallback?.();
                },
                onSuccess: (response) => handleSuccess(response, nodeWorkflowNodeName),
            }
        )
    );
}
