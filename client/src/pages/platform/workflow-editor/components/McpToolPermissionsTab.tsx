import Button from '@/components/Button/Button';
import {getClusterElementByName} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import McpToolPermissionsField from '@/shared/components/mcp-server/McpToolPermissionsField';
import {McpToolParametersType, canAskForApproval} from '@/shared/components/mcp-server/utils/mcpToolPermissions';
import {useWorkflowNodeMcpClientToolsQuery} from '@/shared/middleware/graphql';
import {ClusterElementDefinitionApi} from '@/shared/middleware/platform/configuration';
import {ClusterElementDefinitionKeys} from '@/shared/queries/platform/clusterElementDefinitions.queries';
import {DEFINITION_STALE_TIME} from '@/shared/queries/queryConstants';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {PropertyAllType, UpdateWorkflowMutationType} from '@/shared/types';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useMemo, useState} from 'react';

import {
    APPROVAL_TOOL_GATE_COMPONENT_NAME,
    APPROVAL_TOOL_GATE_COMPONENT_VERSION,
    APPROVAL_TOOL_GATE_ELEMENT_NAME,
    getApprovalGatePlacement,
    updateClusterElementParameters,
    wrapInApprovalGate,
} from '../utils/clusterElementApprovalGate';
import getFormattedName from '../utils/getFormattedName';
import getParametersWithDefaultValues from '../utils/getParametersWithDefaultValues';
import {isNewMcpElement, unmarkNewMcpElement} from '../utils/newMcpElements';
import {resolveMainClusterRootName} from '../utils/resolveClusterRootId';
import saveClusterElements, {getStoredClusterElements} from '../utils/saveClusterElements';

const APPROVAL_TOOL_GATE_LABEL = 'Approval gate';

const APPROVAL_TOOL_GATE_DEFINITION_REQUEST = {
    clusterElementName: APPROVAL_TOOL_GATE_ELEMENT_NAME,
    clusterElementType: 'TOOLS',
    componentName: APPROVAL_TOOL_GATE_COMPONENT_NAME,
    componentVersion: APPROVAL_TOOL_GATE_COMPONENT_VERSION,
};

const EMPTY_PARAMETERS: McpToolParametersType = {};

const setCurrentNodeParameters = (elementName: string, parameters: McpToolParametersType) => {
    const {currentNode, setCurrentNode} = useWorkflowNodeDetailsPanelStore.getState();

    if (currentNode?.workflowNodeName === elementName) {
        setCurrentNode({...currentNode, parameters});
    }
};

interface McpToolPermissionsTabProps {
    connectionId?: number;
    readOnly?: boolean;
    updateWorkflowMutation: UpdateWorkflowMutationType;
}

const McpToolPermissionsTab = ({
    connectionId,
    readOnly = false,
    updateWorkflowMutation,
}: McpToolPermissionsTabProps) => {
    const [addingGate, setAddingGate] = useState(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentNode = useWorkflowNodeDetailsPanelStore((state) => state.currentNode);
    const rootClusterElementNodeData = useWorkflowEditorStore((state) => state.rootClusterElementNodeData);
    const definition = useWorkflowDataStore((state) => state.workflow.definition);
    const workflowId = useWorkflowDataStore((state) => state.workflow.id);

    const queryClient = useQueryClient();

    const clusterRootName = resolveMainClusterRootName(currentNode, rootClusterElementNodeData) ?? '';
    const elementName = currentNode?.workflowNodeName ?? '';
    const parameters = currentNode?.parameters ?? EMPTY_PARAMETERS;

    const variables = {
        clusterElementWorkflowNodeName: elementName,
        environmentId: String(currentEnvironmentId),
        workflowId: workflowId ?? '',
        workflowNodeName: clusterRootName,
    };

    const {data, error, isLoading} = useWorkflowNodeMcpClientToolsQuery(variables, {
        enabled: !readOnly && connectionId != null && !!workflowId && !!clusterRootName && !!elementName,
        queryKey: ['workflowNodeMcpClientTools', variables, connectionId],
        retry: false,
    });

    const placement = useMemo(
        () => getApprovalGatePlacement(getStoredClusterElements(definition, clusterRootName), elementName),
        [clusterRootName, definition, elementName]
    );

    const handleChange = useCallback(
        (changedParameters: McpToolParametersType) => {
            unmarkNewMcpElement(workflowId ?? '', clusterRootName, elementName);

            setCurrentNodeParameters(elementName, changedParameters);

            saveClusterElements({
                clusterRootName,
                onError: () => {
                    const clusterElements = getStoredClusterElements(
                        useWorkflowDataStore.getState().workflow.definition,
                        clusterRootName
                    );

                    const storedElement = clusterElements && getClusterElementByName(clusterElements, elementName);

                    setCurrentNodeParameters(elementName, storedElement?.parameters ?? EMPTY_PARAMETERS);
                },
                updateClusterElements: (clusterElements) =>
                    updateClusterElementParameters(clusterElements, elementName, changedParameters),
                updateWorkflowMutation,
            });
        },
        [clusterRootName, elementName, updateWorkflowMutation, workflowId]
    );

    const handleAddGateClick = async () => {
        setAddingGate(true);

        try {
            const gateDefinition = await queryClient.query({
                queryFn: () =>
                    new ClusterElementDefinitionApi().getComponentClusterElementDefinition(
                        APPROVAL_TOOL_GATE_DEFINITION_REQUEST
                    ),
                queryKey: ClusterElementDefinitionKeys.clusterElementDefinition(APPROVAL_TOOL_GATE_DEFINITION_REQUEST),
                staleTime: DEFINITION_STALE_TIME,
            });

            saveClusterElements({
                clusterRootName,
                onError: () => setAddingGate(false),
                onSuccess: () => setAddingGate(false),
                updateClusterElements: (clusterElements) =>
                    getApprovalGatePlacement(clusterElements, elementName) === 'ungated'
                        ? wrapInApprovalGate(clusterElements, elementName, {
                              label: APPROVAL_TOOL_GATE_LABEL,
                              metadata: {},
                              name: getFormattedName(APPROVAL_TOOL_GATE_COMPONENT_NAME),
                              parameters: {
                                  ...getParametersWithDefaultValues({
                                      properties: gateDefinition.properties as Array<PropertyAllType>,
                                  }),
                                  name: APPROVAL_TOOL_GATE_LABEL,
                              },
                              type: `${APPROVAL_TOOL_GATE_COMPONENT_NAME}/v${APPROVAL_TOOL_GATE_COMPONENT_VERSION}/${APPROVAL_TOOL_GATE_ELEMENT_NAME}`,
                          })
                        : clusterElements,
                updateWorkflowMutation,
            });
        } catch {
            setAddingGate(false);
        }
    };

    const notice = placement !== 'gated' && canAskForApproval(parameters) && (
        <div className="space-y-2 text-sm text-content-warning-primary">
            <p>
                Tools set to Ask first are not available to the agent, because this element is not in an approval gate.
            </p>

            {placement === 'ungated' && (
                <Button
                    disabled={addingGate}
                    label="Add approval gate"
                    onClick={handleAddGateClick}
                    size="sm"
                    type="button"
                    variant="outline"
                />
            )}
        </div>
    );

    return (
        <div className="p-4">
            <McpToolPermissionsField
                askAvailable={placement !== 'subagent'}
                connectionId={connectionId}
                gated={placement === 'gated'}
                isNew={
                    parameters.knownReadOnlyTools === undefined &&
                    isNewMcpElement(workflowId ?? '', clusterRootName, elementName)
                }
                notice={notice}
                onChange={handleChange}
                parameters={parameters}
                query={{data: data?.workflowNodeMcpClientTools, error, isLoading}}
            />
        </div>
    );
};

export default McpToolPermissionsTab;
