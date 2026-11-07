import {ComponentDefinition} from '@/shared/middleware/platform/configuration';
import {ClusterElementsType, NodeDataType, PropertyAllType, UpdateWorkflowMutationType} from '@/shared/types';

import useWorkflowDataStore from '../stores/useWorkflowDataStore';
import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../stores/useWorkflowNodeDetailsPanelStore';
import {updateClusterRootElementField, updateNestedClusterElementField} from './clusterElementsFieldChangeUtils';
import {getClusterRootTask} from './getClusterRootTask';
import getParametersWithDefaultValues from './getParametersWithDefaultValues';
import {resolveMainClusterRootName} from './resolveClusterRootId';
import saveWorkflowDefinition from './saveWorkflowDefinition';

type FieldUpdateType = {
    field: 'operation' | 'label' | 'description';
    value: string;
};

interface SaveClusterElementFieldChangeProps {
    currentComponentDefinition: ComponentDefinition;
    currentOperationProperties?: Array<PropertyAllType>;
    fieldUpdate: FieldUpdateType;
    onError?: () => void;
    parameters?: NonNullable<NodeDataType['parameters']>;
    updateWorkflowMutation: UpdateWorkflowMutationType;
}

export default function saveClusterElementFieldChange({
    currentComponentDefinition,
    currentOperationProperties,
    fieldUpdate,
    onError,
    parameters,
    updateWorkflowMutation,
}: SaveClusterElementFieldChangeProps): void {
    const {currentNode, setCurrentNode} = useWorkflowNodeDetailsPanelStore.getState();
    const {rootClusterElementNodeData, setRootClusterElementNodeData} = useWorkflowEditorStore.getState();
    const {workflow} = useWorkflowDataStore.getState();

    if (!currentNode || !workflow.definition) {
        onError?.();

        return;
    }

    const {componentName, name, workflowNodeName} = currentNode;

    const mainClusterRootName = resolveMainClusterRootName(currentNode, rootClusterElementNodeData);

    if (!mainClusterRootName) {
        console.error('Cluster root could not be resolved for the current node');

        onError?.();

        return;
    }

    const workflowDefinition = JSON.parse(workflow.definition);

    const mainClusterRootTask = getClusterRootTask({
        tasks: workflowDefinition.tasks,
        triggers: workflowDefinition.triggers,
        workflowNodeName: mainClusterRootName,
    });

    if (!mainClusterRootTask) {
        onError?.();

        return;
    }

    const mainClusterRootComponentName =
        mainClusterRootTask.type?.split('/')[0] || rootClusterElementNodeData?.componentName;

    if (!mainClusterRootComponentName) {
        onError?.();

        return;
    }

    let updatedMainRootData: NodeDataType;
    let updatedClusterElements: ClusterElementsType;

    if (
        currentNode.clusterRoot &&
        currentNode.workflowNodeName === mainClusterRootName &&
        !currentNode.isNestedClusterRoot
    ) {
        updatedMainRootData = updateClusterRootElementField({
            currentComponentDefinition,
            currentOperationProperties,
            fieldUpdate,
            mainRootElement: {
                ...mainClusterRootTask,
                componentName: mainClusterRootComponentName,
                workflowNodeName: mainClusterRootName,
            },
            parameters,
        });
    } else if (currentNode.clusterElementType && currentNode.workflowNodeName !== mainClusterRootName) {
        const clusterElements = mainClusterRootTask.clusterElements;

        if (!clusterElements || Object.keys(clusterElements).length === 0) {
            onError?.();

            return;
        }

        updatedClusterElements = updateNestedClusterElementField({
            clusterElements,
            currentComponentDefinition,
            currentOperationProperties,
            elementName: workflowNodeName,
            fieldUpdate,
            parameters,
        });

        updatedMainRootData = {
            ...mainClusterRootTask,
            clusterElements: updatedClusterElements,
            componentName: mainClusterRootComponentName,
            workflowNodeName: mainClusterRootName,
        };
    } else {
        console.error('Unknown cluster element type or root element mismatch');

        onError?.();

        return;
    }

    void saveWorkflowDefinition({
        decorative: true,
        nodeData: updatedMainRootData,
        onError,
        onSuccess: () => {
            let commonUpdates: NodeDataType = {
                componentName,
                name,
                workflowNodeName,
            };

            if (fieldUpdate.field === 'operation') {
                commonUpdates = {
                    ...commonUpdates,
                    clusterElementName: fieldUpdate.value,
                    metadata: {
                        ui: {
                            nodePosition: currentNode.metadata?.ui?.nodePosition
                                ? currentNode.metadata?.ui?.nodePosition
                                : undefined,
                        },
                    },
                    operationName: fieldUpdate.value,
                    parameters:
                        parameters ??
                        getParametersWithDefaultValues({
                            properties: currentOperationProperties as Array<PropertyAllType>,
                        }),
                    type: `${currentComponentDefinition.name}/v${currentComponentDefinition.version}/${fieldUpdate.value}`,
                    version: currentComponentDefinition.version,
                };
            } else {
                commonUpdates[fieldUpdate.field] = fieldUpdate.value;
            }

            setCurrentNode({
                ...currentNode,
                ...commonUpdates,
            });

            if (rootClusterElementNodeData?.workflowNodeName === mainClusterRootName) {
                if (currentNode.clusterRoot && !currentNode.isNestedClusterRoot) {
                    setRootClusterElementNodeData({
                        ...rootClusterElementNodeData,
                        ...commonUpdates,
                    });
                } else {
                    setRootClusterElementNodeData({
                        ...rootClusterElementNodeData,
                        clusterElements: updatedClusterElements,
                    });
                }
            }

            useWorkflowNodeDetailsPanelStore.getState().setOperationChangeInProgress(false);
        },
        updateWorkflowMutation,
    });
}
