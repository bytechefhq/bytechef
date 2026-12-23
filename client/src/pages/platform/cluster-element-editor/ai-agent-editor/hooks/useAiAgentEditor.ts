import {SPRING_AGENT_COMPONENT_NAME} from '@/pages/platform/cluster-element-editor/utils/agentGraph';
import {useWorkflowEditor} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {ComponentDefinitionBasic, WorkflowNodeOutput} from '@/shared/middleware/platform/configuration';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {useCallback, useEffect} from 'react';
import {useShallow} from 'zustand/shallow';

const CONFIGURABLE_CLUSTER_ELEMENT_TYPES = new Set(['agents', 'guardrails', 'model', 'tools']);

interface UseAiAgentEditorPropsI {
    previousComponentDefinitions?: ComponentDefinitionBasic[];
    workflowNodeOutputs?: WorkflowNodeOutput[];
}

interface UseAiAgentEditorI {
    handleNodeDetailsPanelClose: () => void;
    isSpringAgent: boolean;
    showNodeDetailsPanel: boolean;
    updateWorkflowMutation: ReturnType<typeof useWorkflowEditor>['updateWorkflowMutation'];
}

export default function useAiAgentEditor({
    previousComponentDefinitions,
    workflowNodeOutputs,
}: UseAiAgentEditorPropsI): UseAiAgentEditorI {
    const aiAgentNodeDetailsPanelOpen = useWorkflowNodeDetailsPanelStore((state) => state.aiAgentNodeDetailsPanelOpen);
    const currentNodeClusterElementType = useWorkflowNodeDetailsPanelStore(
        (state) => state.currentNode?.clusterElementType
    );

    const {rootClusterElementNodeData, setClusterRootComponentDefinition} = useWorkflowEditorStore(
        useShallow((state) => ({
            rootClusterElementNodeData: state.rootClusterElementNodeData,
            setClusterRootComponentDefinition: state.setClusterRootComponentDefinition,
        }))
    );

    // not early-return when a tool or model is added from the simple AI Agent
    // editor, where useClusterElementsLayout (the canvas hook that otherwise sets
    // this) does not run.
    const rootComponentVersion =
        Number(rootClusterElementNodeData?.type?.split('/')[1]?.replace(/^v/, '')) ||
        (rootClusterElementNodeData?.version as number | undefined) ||
        1;

    const {data: rootClusterElementDefinition} = useGetComponentDefinitionQuery(
        {
            componentName: rootClusterElementNodeData?.componentName || '',
            componentVersion: rootComponentVersion,
        },
        !!rootClusterElementNodeData?.componentName
    );

    useEffect(() => {
        if (rootClusterElementDefinition && rootClusterElementNodeData?.workflowNodeName) {
            setClusterRootComponentDefinition(
                rootClusterElementNodeData.workflowNodeName,
                rootClusterElementDefinition
            );
        }
    }, [rootClusterElementDefinition, rootClusterElementNodeData?.workflowNodeName, setClusterRootComponentDefinition]);

    const {updateWorkflowMutation} = useWorkflowEditor();

    const handleNodeDetailsPanelClose = useCallback(() => {
        useWorkflowNodeDetailsPanelStore.getState().setAiAgentNodeDetailsPanelOpen(false);
    }, []);

    const showNodeDetailsPanel =
        aiAgentNodeDetailsPanelOpen &&
        !!currentNodeClusterElementType &&
        CONFIGURABLE_CLUSTER_ELEMENT_TYPES.has(currentNodeClusterElementType) &&
        !!previousComponentDefinitions &&
        !!workflowNodeOutputs;

    return {
        handleNodeDetailsPanelClose,
        isSpringAgent: rootClusterElementNodeData?.componentName === SPRING_AGENT_COMPONENT_NAME,
        showNodeDetailsPanel,
        updateWorkflowMutation,
    };
}
