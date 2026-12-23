import {
    ComponentDefinitionMapType,
    ToolElementType,
    ToolGroupI,
    ToolItemI,
    groupToolElements,
    mapToolElement,
} from '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/hooks/useAiAgentTools';
import {
    getNestedClusterElements,
    toClusterElementItems,
} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {useGetWorkflowTestConfigurationConnectionsQuery} from '@/shared/queries/platform/workflowTestConfigurations.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ClusterElementsType} from '@/shared/types';
import {useMemo} from 'react';

export interface MemberI {
    guardrails: ToolItemI[];
    item: ToolItemI;
    members: MemberI[];
    model?: ToolItemI;
    toolGroups: ToolGroupI[];
    tools: ToolItemI[];
}

interface UseSpringAgentMembersI {
    configuredConnectionKeys: Set<string>;
    members: MemberI[];
    rootWorkflowNodeName?: string;
}

export function mapMembers(
    clusterElements: ClusterElementsType | undefined,
    definitionsMap: ComponentDefinitionMapType
): MemberI[] {
    const toElements = (elements: ClusterElementsType | undefined, slot: string) =>
        toClusterElementItems(elements?.[slot]) as unknown as ToolElementType[];

    return toElements(clusterElements, 'agents').map((memberElement) => {
        const memberElements = getNestedClusterElements(memberElement) as ClusterElementsType | undefined;

        const [modelElement] = toElements(memberElements, 'model');

        return {
            guardrails: toElements(memberElements, 'guardrails').map((guardrailElement) =>
                mapToolElement(guardrailElement, definitionsMap, 'guardrails')
            ),
            item: mapToolElement(memberElement, definitionsMap, 'agents'),
            members: mapMembers(memberElements, definitionsMap),
            model: modelElement && mapToolElement(modelElement, definitionsMap, 'model'),
            ...groupToolElements(toElements(memberElements, 'tools'), definitionsMap),
        };
    });
}

export default function useSpringAgentMembers(): UseSpringAgentMembersI {
    const rootClusterElementNodeData = useWorkflowEditorStore((state) => state.rootClusterElementNodeData);
    const componentDefinitions = useWorkflowDataStore((state) => state.componentDefinitions);
    const workflow = useWorkflowDataStore((state) => state.workflow);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const members = useMemo(
        () =>
            mapMembers(
                rootClusterElementNodeData?.clusterElements as ClusterElementsType | undefined,
                new Map(componentDefinitions.map((definition) => [definition.name, definition]))
            ),
        [componentDefinitions, rootClusterElementNodeData?.clusterElements]
    );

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
        members,
        rootWorkflowNodeName: rootClusterElementNodeData?.workflowNodeName,
    };
}
