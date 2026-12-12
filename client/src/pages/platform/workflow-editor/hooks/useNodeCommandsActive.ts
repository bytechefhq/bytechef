import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {findSelectedGraphTransition} from '@/pages/platform/workflow-editor/utils/graph/graphTransitionDeleteKey';

export function useNodeCommandsActive(workflowNodeName: string | undefined): boolean {
    const nodePanelOpen = useWorkflowNodeDetailsPanelStore(
        (state) =>
            !!workflowNodeName &&
            state.workflowNodeDetailsPanelOpen &&
            !state.aiAgentNodeDetailsPanelOpen &&
            state.currentNode?.workflowNodeName === workflowNodeName
    );
    const clusterElementsCanvasOpen = useWorkflowEditorStore((state) => state.clusterElementsCanvasOpen);
    const canvasBlocked = useWorkflowDataStore(
        (state) => nodePanelOpen && (state.isBorrowedByReadOnlyCanvas || !!findSelectedGraphTransition(state.edges))
    );

    return nodePanelOpen && !clusterElementsCanvasOpen && !canvasBlocked;
}

export function useShowNodeShortcuts(workflowNodeName: string): boolean {
    const nodeShortcutsEnabled = useWorkflowEditorStore((state) => state.nodeShortcutsEnabled);

    const nodeCommandsActive = useNodeCommandsActive(workflowNodeName);

    return nodeShortcutsEnabled && nodeCommandsActive;
}
