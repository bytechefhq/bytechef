import {
    DeleteClusterElementParameter200Response,
    DeleteClusterElementParameterOperationRequest,
    DeleteWorkflowNodeParameterRequest,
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

export default function deleteProperty(
    workflowId: string,
    path: string,
    deleteWorkflowNodeParameterMutation: UseMutationResult<
        DeleteClusterElementParameter200Response,
        Error,
        DeleteWorkflowNodeParameterRequest,
        unknown
    >,
    deleteClusterElementParameterMutation?: UseMutationResult<
        DeleteClusterElementParameter200Response,
        Error,
        DeleteClusterElementParameterOperationRequest,
        unknown
    >,
    errorCallback?: () => void
) {
    if (isWorkflowEditorReadOnly()) {
        return;
    }

    const currentNode = useWorkflowNodeDetailsPanelStore.getState().currentNode;
    const rootClusterElementNodeData = useWorkflowEditorStore.getState().rootClusterElementNodeData;
    const mainClusterRootName = resolveMainClusterRootName(currentNode, rootClusterElementNodeData);

    const decodedPath = decodePath(path);

    if (!currentNode) {
        console.error('No current node found in the store');

        return;
    }

    const propertySaveOverride = currentNode.clusterElementType
        ? undefined
        : getPropertySaveOverride(currentNode.workflowNodeName, decodedPath);

    if (propertySaveOverride) {
        propertySaveOverride(undefined);

        return;
    }

    if (currentNode?.clusterElementType) {
        if (!deleteClusterElementParameterMutation) {
            return;
        }

        const clusterElementType = currentNode.clusterElementType;
        const clusterElementWorkflowNodeName = currentNode.workflowNodeName;

        enqueueWorkflowMutation(() =>
            deleteClusterElementParameterMutation.mutateAsync(
                {
                    clusterElementType,
                    clusterElementWorkflowNodeName,
                    deleteClusterElementParameterRequest: {
                        path: decodedPath,
                    },
                    environmentId: environmentStore.getState().currentEnvironmentId,
                    id: workflowId,
                    workflowNodeName: mainClusterRootName || '',
                },
                {
                    onError: (error) => {
                        console.error('Failed to delete cluster element parameter:', error);

                        errorCallback?.();
                    },
                    onSuccess: (response) => {
                        const {setCurrentNode} = useWorkflowNodeDetailsPanelStore.getState();

                        setCurrentNode({
                            ...currentNode,
                            displayConditions: response.displayConditions,
                            metadata: response.metadata,
                            parameters: response.parameters,
                        });

                        if (response.parameters) {
                            useWorkflowDataStore
                                .getState()
                                .updateWorkflowNodeParameters(
                                    clusterElementWorkflowNodeName,
                                    response.parameters,
                                    response.version,
                                    response.metadata as Record<string, unknown> | undefined
                                );
                        }
                    },
                }
            )
        );

        return;
    }

    const nodeWorkflowNodeName = mainClusterRootName || currentNode?.workflowNodeName || '';

    enqueueWorkflowMutation(() =>
        deleteWorkflowNodeParameterMutation.mutateAsync(
            {
                deleteClusterElementParameterRequest: {
                    path: decodedPath,
                },
                environmentId: environmentStore.getState().currentEnvironmentId,
                id: workflowId,
                workflowNodeName: nodeWorkflowNodeName,
            },
            {
                onError: (error) => {
                    console.error('Failed to delete workflow node parameter:', error);

                    errorCallback?.();
                },
                onSuccess: (response) => {
                    const {setCurrentNode} = useWorkflowNodeDetailsPanelStore.getState();

                    if (currentNode) {
                        setCurrentNode({
                            ...currentNode,
                            displayConditions: response.displayConditions,
                            metadata: response.metadata,
                            parameters: response.parameters,
                        });
                    }

                    if (response.parameters) {
                        useWorkflowDataStore
                            .getState()
                            .updateWorkflowNodeParameters(
                                nodeWorkflowNodeName,
                                response.parameters,
                                response.version,
                                response.metadata as Record<string, unknown> | undefined
                            );
                    }
                },
            }
        )
    );
}
