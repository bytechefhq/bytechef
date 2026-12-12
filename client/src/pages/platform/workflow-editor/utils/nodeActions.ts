import {Workflow} from '@/shared/middleware/platform/configuration';
import {NodeDataType, UpdateWorkflowMutationType} from '@/shared/types';
import {QueryClient} from '@tanstack/react-query';

import useWorkflowDataStore from '../stores/useWorkflowDataStore';
import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '../stores/useWorkflowNodeDetailsPanelStore';
import {getContextFromTaskNodeData} from './getTaskDispatcherContext';
import handleDeleteTask from './handleDeleteTask';
import handleDeleteTrigger from './handleDeleteTrigger';
import isTriggerEnabled from './isTriggerEnabled';
import pasteNode from './pasteNode';

export interface NodeActionAvailabilityI {
    copy: boolean;
    cut: boolean;
    delete: boolean;
    disable: boolean;
    paste: boolean;
}

export interface NodeActionDependenciesI {
    cancelWorkflowQueries: () => void;
    invalidateWorkflowQueries: () => void;
    queryClient: QueryClient;
    updateWorkflowMutation: UpdateWorkflowMutationType;
}

function getTriggerActionAvailability(nodeData: NodeDataType, workflow: Workflow): NodeActionAvailabilityI {
    const triggers = workflow.triggers ?? [];

    const enabledTriggerCount = triggers.filter((trigger) => isTriggerEnabled(trigger)).length;

    const isManualTrigger = nodeData.componentName === 'manual';

    const isLastEnabledTrigger = (isManualTrigger || !nodeData.disabled) && enabledTriggerCount <= 1;

    return {
        copy: false,
        cut: false,
        delete: triggers.length > 1 && !isLastEnabledTrigger,
        disable: !isManualTrigger && (!!nodeData.disabled || enabledTriggerCount > 1),
        paste: false,
    };
}

export function getNodeActionAvailability(
    nodeData: NodeDataType,
    workflow: Workflow,
    copiedWorkflowId: string | undefined,
    copiedNode: NodeDataType | undefined
): NodeActionAvailabilityI {
    if (nodeData.clusterElementType) {
        return {copy: false, cut: false, delete: true, disable: false, paste: false};
    }

    if (nodeData.trigger) {
        return getTriggerActionAvailability(nodeData, workflow);
    }

    return {
        copy: true,
        cut: true,
        delete: true,
        disable: true,
        paste: !!copiedNode && copiedWorkflowId === workflow.id,
    };
}

export function getWorkflowNodeData(workflowNodeName: string): NodeDataType | undefined {
    const {nodes} = useWorkflowDataStore.getState();

    const workflowNode = nodes.find((node) => node.id === workflowNodeName);

    return workflowNode?.data as NodeDataType | undefined;
}

export function copyNodeToClipboard(nodeData: NodeDataType, label: string | undefined, workflowId: string): void {
    const {setCopiedNode, setCopiedWorkflowId} = useWorkflowEditorStore.getState();

    setCopiedNode({...nodeData, label});
    setCopiedWorkflowId(workflowId);
}

export function pasteNodeAfter(nodeData: NodeDataType, dependencies: NodeActionDependenciesI): void {
    const {cancelWorkflowQueries, updateWorkflowMutation} = dependencies;

    if (nodeData.eachData) {
        const {eachId} = nodeData.eachData;

        const eachNodeData = getWorkflowNodeData(eachId);

        if (eachNodeData) {
            pasteNodeAfter(eachNodeData, dependencies);
        } else {
            pasteNode({cancelWorkflowQueries, sourceNodeName: eachId, updateWorkflowMutation});
        }

        return;
    }

    const taskDispatcherContext = getContextFromTaskNodeData(nodeData, 1);

    const isOwnContext = taskDispatcherContext?.taskDispatcherId === nodeData.name;

    pasteNode({
        cancelWorkflowQueries,
        sourceNodeName: nodeData.name,
        taskDispatcherContext: isOwnContext ? undefined : taskDispatcherContext,
        updateWorkflowMutation,
    });
}

export function requestNodeDelete(nodeData: NodeDataType, label?: string): void {
    useWorkflowEditorStore.getState().setPendingNodeDelete({label, nodeData});
}

export function deleteWorkflowNode(nodeData: NodeDataType, dependencies: NodeActionDependenciesI): void {
    const {cancelWorkflowQueries, invalidateWorkflowQueries, queryClient, updateWorkflowMutation} = dependencies;

    const {workflow} = useWorkflowDataStore.getState();

    if (nodeData.trigger) {
        handleDeleteTrigger({
            cancelWorkflowQueries,
            invalidateWorkflowQueries,
            triggerName: nodeData.name,
            updateWorkflowMutation,
            workflow,
        });

        return;
    }

    const {rootClusterElementNodeData, setRootClusterElementNodeData} = useWorkflowEditorStore.getState();
    const {currentNode, setCurrentNode} = useWorkflowNodeDetailsPanelStore.getState();

    handleDeleteTask({
        cancelWorkflowQueries,
        currentNode,
        data: nodeData,
        invalidateWorkflowQueries,
        queryClient,
        rootClusterElementNodeData,
        setCurrentNode,
        setRootClusterElementNodeData,
        updateWorkflowMutation,
        workflow,
    });
}
