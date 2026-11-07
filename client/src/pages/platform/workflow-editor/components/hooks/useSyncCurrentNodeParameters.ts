import {getClusterElementByName} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import {WorkflowDefinitionType} from '@/shared/types';
import {useEffect} from 'react';
import isEqual from 'react-fast-compare';

import useWorkflowDataStore from '../../stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '../../stores/useWorkflowNodeDetailsPanelStore';
import {getClusterRootTask} from '../../utils/getClusterRootTask';
import {getTask} from '../../utils/getTask';

const useSyncCurrentNodeParameters = (mainClusterRootName?: string) => {
    const clusterElement = useWorkflowNodeDetailsPanelStore((state) => !!state.currentNode?.clusterElementType);
    const type = useWorkflowNodeDetailsPanelStore((state) => state.currentNode?.type);
    const workflowNodeName = useWorkflowNodeDetailsPanelStore((state) => state.currentNode?.workflowNodeName);
    const definition = useWorkflowDataStore((state) => state.workflow.definition);

    useEffect(() => {
        if (!definition || !workflowNodeName) {
            return;
        }

        const {tasks = [], triggers = []} = JSON.parse(definition) as WorkflowDefinitionType;

        const findDefinitionNode = () => {
            if (clusterElement) {
                const clusterRootTask = mainClusterRootName
                    ? getClusterRootTask({tasks, triggers, workflowNodeName: mainClusterRootName})
                    : undefined;

                return (
                    clusterRootTask?.clusterElements &&
                    getClusterElementByName(clusterRootTask.clusterElements, workflowNodeName)
                );
            }

            return triggers.find((trigger) => trigger.name === workflowNodeName) ?? getTask({tasks, workflowNodeName});
        };

        const definitionNode = findDefinitionNode();

        if (!definitionNode) {
            return;
        }

        const {currentNode, setCurrentNode} = useWorkflowNodeDetailsPanelStore.getState();

        if (!currentNode || (type && type !== definitionNode.type)) {
            return;
        }

        const {metadata, parameters = {}} = definitionNode;

        const metadataChanged = !isEqual(metadata ?? {}, currentNode.metadata ?? {});
        const parametersChanged = !isEqual(parameters, currentNode.parameters ?? {});

        if (!metadataChanged && !parametersChanged) {
            return;
        }

        setCurrentNode({
            ...currentNode,
            metadata: metadataChanged ? metadata : currentNode.metadata,
            parameters: parametersChanged ? parameters : currentNode.parameters,
        });
    }, [clusterElement, definition, mainClusterRootName, type, workflowNodeName]);
};

export default useSyncCurrentNodeParameters;
