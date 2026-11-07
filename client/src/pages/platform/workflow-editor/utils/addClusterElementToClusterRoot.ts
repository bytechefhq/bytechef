import {isMcpServerTools} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {getNewMcpToolPermissions} from '@/shared/components/mcp-server/utils/mcpToolPermissions';
import {ClusterElementDefinitionApi, ComponentDefinition, Workflow} from '@/shared/middleware/platform/configuration';
import {ClusterElementDefinitionKeys} from '@/shared/queries/platform/clusterElementDefinitions.queries';
import {DEFINITION_STALE_TIME} from '@/shared/queries/queryConstants';
import {ClusterElementsType, PropertyAllType, UpdateWorkflowMutationType} from '@/shared/types';
import {QueryClient} from '@tanstack/react-query';

import {
    convertNameToSnakeCase,
    initializeClusterElementsObject,
} from '../../cluster-element-editor/utils/clusterElementsUtils';
import {getApprovalGatePlacement, updateClusterElementParameters} from './clusterElementApprovalGate';
import {getClusterRootTask} from './getClusterRootTask';
import getFormattedName from './getFormattedName';
import getParametersWithDefaultValues from './getParametersWithDefaultValues';
import handleComponentAddedSuccess from './handleComponentAddedSuccess';
import {markNewMcpElement} from './newMcpElements';
import processClusterElementsHierarchy from './processClusterElementsHierarchy';
import saveWorkflowDefinition from './saveWorkflowDefinition';

interface AddClusterElementToClusterRootProps {
    clusterElementName: string;
    clusterElementType: string;
    clusterRootComponentDefinition: ComponentDefinition;
    clusterRootId: string;
    componentDefinition: Pick<ComponentDefinition, 'clusterRoot' | 'name' | 'version'>;
    isMultipleElements: boolean;
    label?: string;
    queryClient: QueryClient;
    sourceNodeId: string;
    updateWorkflowMutation: UpdateWorkflowMutationType;
    workflow: Workflow;
}

export default async function addClusterElementToClusterRoot({
    clusterElementName,
    clusterElementType,
    clusterRootComponentDefinition,
    clusterRootId,
    componentDefinition,
    isMultipleElements,
    label,
    queryClient,
    sourceNodeId,
    updateWorkflowMutation,
    workflow,
}: AddClusterElementToClusterRootProps): Promise<ClusterElementsType | undefined> {
    if (!workflow.definition) {
        return undefined;
    }

    const workflowDefinition = JSON.parse(workflow.definition);

    const clusterRootTask = getClusterRootTask({
        tasks: workflowDefinition.tasks,
        triggers: workflowDefinition.triggers,
        workflowNodeName: clusterRootId,
    });

    if (!clusterRootTask) {
        console.error(`Cannot find the cluster root task ${clusterRootId}`);

        return undefined;
    }

    const getClusterElementDefinitionRequest = {
        clusterElementName,
        clusterElementType: convertNameToSnakeCase(clusterElementType),
        componentName: componentDefinition.name,
        componentVersion: componentDefinition.version,
    };

    const clusterElementDefinition = await queryClient.query({
        queryFn: () =>
            new ClusterElementDefinitionApi().getComponentClusterElementDefinition(getClusterElementDefinitionRequest),
        queryKey: ClusterElementDefinitionKeys.clusterElementDefinition(getClusterElementDefinitionRequest),
        staleTime: DEFINITION_STALE_TIME,
    });

    const clusterElements = initializeClusterElementsObject({
        clusterElementsData: clusterRootTask.clusterElements || {},
        mainClusterRootComponentDefinition: clusterRootComponentDefinition,
        mainClusterRootTask: clusterRootTask,
    });

    const elementName = getFormattedName(componentDefinition.name);

    const {nestedClusterElements: addedClusterElements} = processClusterElementsHierarchy({
        clusterElementData: {
            clusterElements: componentDefinition.clusterRoot ? {} : undefined,
            label,
            metadata: {},
            name: elementName,
            parameters:
                getParametersWithDefaultValues({
                    properties: clusterElementDefinition?.properties as Array<PropertyAllType>,
                }) || {},
            type: `${componentDefinition.name}/v${componentDefinition.version}/${clusterElementName}`,
        },
        clusterElements,
        elementType: clusterElementType,
        isMultipleElements,
        mainRootId: clusterRootId,
        sourceNodeId,
    });

    const mcpServerTools = isMcpServerTools(componentDefinition.name, clusterElementName);

    const nestedClusterElements = mcpServerTools
        ? updateClusterElementParameters(
              addedClusterElements,
              elementName,
              getNewMcpToolPermissions(getApprovalGatePlacement(addedClusterElements, elementName) === 'gated')
          )
        : addedClusterElements;

    const clusterRootNodeData = {
        ...clusterRootTask,
        clusterElements: nestedClusterElements,
        componentName: clusterRootTask.type.split('/')[0],
        workflowNodeName: clusterRootId,
    };

    if (mcpServerTools && workflow.id) {
        markNewMcpElement(workflow.id, clusterRootId, elementName);
    }

    void saveWorkflowDefinition({
        nodeData: clusterRootNodeData,
        onSuccess: () => handleComponentAddedSuccess({nodeData: clusterRootNodeData, queryClient, workflow}),
        updateWorkflowMutation,
    });

    return nestedClusterElements;
}
