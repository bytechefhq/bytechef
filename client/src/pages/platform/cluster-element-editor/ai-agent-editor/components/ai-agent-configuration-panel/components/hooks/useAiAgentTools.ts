import {getNestedClusterElements} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {useGetWorkflowTestConfigurationConnectionsQuery} from '@/shared/queries/platform/workflowTestConfigurations.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {NodeDataType} from '@/shared/types';
import {useMemo} from 'react';

const APPROVAL_TOOL_GATE = 'approvalToolGate';

export interface ToolItemI {
    clusterElementType: string;
    componentName: string;
    componentVersion: number;
    icon?: string;
    label: string;
    name: string;
    operationName: string;
    title: string;
    type: string;
}

export interface ToolGroupI {
    channels: ToolItemI[];
    label: string;
    name: string;
    tool: ToolItemI;
    tools: ToolItemI[];
}

interface UseAiAgentToolsI {
    configuredConnectionKeys: Set<string>;
    rootWorkflowNodeName?: string;
    toolGroups: ToolGroupI[];
    tools: ToolItemI[];
}

export type ToolElementType = NodeDataType & {
    clusterElements?: Record<string, unknown>;
    name?: string;
};

export type ComponentDefinitionMapType = Map<string, {icon?: string; title?: string}>;

export function mapToolElement(
    toolElement: ToolElementType,
    definitionsMap: ComponentDefinitionMapType,
    clusterElementType = 'tools'
): ToolItemI {
    const typeSegments = toolElement.type?.split('/') || [];
    const componentName = toolElement.componentName || typeSegments[0] || '';
    const componentVersion = parseInt(typeSegments[1]?.replace(/^v/, '')) || 1;
    const operationName = toolElement.operationName || typeSegments[2] || '';
    const componentDefinition = definitionsMap.get(componentName);
    const toolName = toolElement.workflowNodeName || toolElement.name || '';

    return {
        clusterElementType,
        componentName,
        componentVersion,
        icon: componentDefinition?.icon,
        label: toolElement.label || toolName,
        name: toolName,
        operationName,
        title: componentDefinition?.title || componentName,
        type: toolElement.type || '',
    };
}

/**
 * Splits the tools of an agent into the ones it calls directly and the ones behind an approval gate.
 */
export function groupToolElements(
    toolElements: ToolElementType[],
    definitionsMap: ComponentDefinitionMapType
): {toolGroups: ToolGroupI[]; tools: ToolItemI[]} {
    const groupedTools: ToolGroupI[] = [];
    const ungatedTools: ToolItemI[] = [];

    toolElements.forEach((element) => {
        const operationName = element.operationName || element.type?.split('/')[2] || '';

        if (operationName !== APPROVAL_TOOL_GATE) {
            ungatedTools.push(mapToolElement(element, definitionsMap));

            return;
        }

        const gateClusterElements = getNestedClusterElements(element);
        const gatedToolElements = gateClusterElements?.['tools'];
        const channelElements = gateClusterElements?.['approvalChannels'];
        const gateParameters = element.parameters as {name?: string} | undefined;
        const gateName = element.workflowNodeName || element.name || '';

        groupedTools.push({
            channels: Array.isArray(channelElements)
                ? channelElements.map((channelElement) =>
                      mapToolElement(channelElement as ToolElementType, definitionsMap, 'approvalChannels')
                  )
                : [],
            label: gateParameters?.name || gateName,
            name: gateName,
            tool: mapToolElement(element, definitionsMap),
            tools: Array.isArray(gatedToolElements)
                ? gatedToolElements.map((gatedToolElement) =>
                      mapToolElement(gatedToolElement as ToolElementType, definitionsMap)
                  )
                : [],
        });
    });

    return {toolGroups: groupedTools, tools: ungatedTools};
}

export default function useAiAgentTools(): UseAiAgentToolsI {
    const rootClusterElementNodeData = useWorkflowEditorStore((state) => state.rootClusterElementNodeData);
    const componentDefinitions = useWorkflowDataStore((state) => state.componentDefinitions);
    const workflow = useWorkflowDataStore((state) => state.workflow);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {toolGroups, tools} = useMemo<{toolGroups: ToolGroupI[]; tools: ToolItemI[]}>(() => {
        const clusterElements = rootClusterElementNodeData?.clusterElements;

        if (!clusterElements || Array.isArray(clusterElements)) {
            return {toolGroups: [], tools: []};
        }

        const toolElements = clusterElements['tools'];

        if (!Array.isArray(toolElements)) {
            return {toolGroups: [], tools: []};
        }

        const definitionsMap: ComponentDefinitionMapType = new Map(
            componentDefinitions.map((definition) => [definition.name, definition])
        );

        return groupToolElements(toolElements as unknown as ToolElementType[], definitionsMap);
    }, [rootClusterElementNodeData?.clusterElements, componentDefinitions]);

    const {data: testConnections} = useGetWorkflowTestConfigurationConnectionsQuery(
        {
            environmentId: currentEnvironmentId,
            workflowId: workflow.id!,
            workflowNodeName: rootClusterElementNodeData?.workflowNodeName || '',
        },
        !!workflow.id && !!rootClusterElementNodeData?.workflowNodeName
    );

    const configuredConnectionKeys = useMemo(
        () =>
            new Set(
                testConnections
                    ?.map((connection) => connection.workflowConnectionKey)
                    .filter((key): key is string => key !== undefined)
            ),
        [testConnections]
    );

    return {
        configuredConnectionKeys,
        rootWorkflowNodeName: rootClusterElementNodeData?.workflowNodeName,
        toolGroups,
        tools,
    };
}
