import {useWorkflowEditor} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {getNodeLabel} from '@/pages/platform/workflow-editor/utils/getNodeLabel';
import {findSelectedGraphTransition} from '@/pages/platform/workflow-editor/utils/graph/graphTransitionDeleteKey';
import {
    type NodeActionAvailabilityI,
    type NodeActionDependenciesI,
    copyNodeToClipboard,
    deleteWorkflowNode,
    getNodeActionAvailability,
    getWorkflowNodeData,
    pasteNodeAfter,
    requestNodeDelete,
} from '@/pages/platform/workflow-editor/utils/nodeActions';
import {toggleNodeDisabled} from '@/pages/platform/workflow-editor/utils/toggleNodeDisabled';
import {COMMAND_SHORTCUTS} from '@/shared/command-bar/commandShortcuts';
import {type CommandType} from '@/shared/command-bar/types';
import {useRegisterCommands} from '@/shared/command-bar/useRegisterCommands';
import {type Workflow} from '@/shared/middleware/platform/configuration';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {type NodeDataType} from '@/shared/types';
import {useQueryClient} from '@tanstack/react-query';
import {ClipboardPasteIcon, CopyIcon, PowerIcon, PowerOffIcon, ScissorsIcon, Trash2Icon} from 'lucide-react';
import {useEffect, useMemo, useRef} from 'react';
import {useShallow} from 'zustand/react/shallow';

const GROUP = 'Node';

function getNodeMenuLabel(nodeData: NodeDataType, workflow: Workflow): string | undefined {
    return getNodeLabel({
        fallbackLabel: nodeData.title || nodeData.label,
        workflow,
        workflowNodeName: nodeData.workflowNodeName,
    });
}

function hasSelectedGraphTransition(): boolean {
    return !!findSelectedGraphTransition(useWorkflowDataStore.getState().edges);
}

const isNodeCommandAvailable = (): boolean => !hasSelectedGraphTransition();

function findActionableNodeData(
    workflowNodeName: string,
    action: keyof NodeActionAvailabilityI
): NodeDataType | undefined {
    const {isBorrowedByReadOnlyCanvas, workflow} = useWorkflowDataStore.getState();

    if (isBorrowedByReadOnlyCanvas || hasSelectedGraphTransition()) {
        return undefined;
    }

    const nodeData = getWorkflowNodeData(workflowNodeName);

    if (!nodeData) {
        return undefined;
    }

    const {copiedNode, copiedWorkflowId} = useWorkflowEditorStore.getState();

    const availability = getNodeActionAvailability(nodeData, workflow, copiedWorkflowId, copiedNode);

    return availability[action] ? nodeData : undefined;
}

function copyNode(nodeData: NodeDataType): void {
    const {workflow} = useWorkflowDataStore.getState();

    copyNodeToClipboard(nodeData, getNodeMenuLabel(nodeData, workflow), workflow.id!);
}

export function useRegisterWorkflowNodeCommands(enabled: boolean): void {
    const dependenciesRef = useRef<NodeActionDependenciesI | undefined>(undefined);

    const {aiAgentNodeDetailsPanelOpen, workflowNodeDetailsPanelOpen, workflowNodeName} =
        useWorkflowNodeDetailsPanelStore(
            useShallow((state) => ({
                aiAgentNodeDetailsPanelOpen: state.aiAgentNodeDetailsPanelOpen,
                workflowNodeDetailsPanelOpen: state.workflowNodeDetailsPanelOpen,
                workflowNodeName: state.currentNode?.workflowNodeName,
            }))
        );
    const {clusterElementsCanvasOpen, copiedNode, copiedWorkflowId, setNodeShortcutsEnabled} = useWorkflowEditorStore(
        useShallow((state) => ({
            clusterElementsCanvasOpen: state.clusterElementsCanvasOpen,
            copiedNode: state.copiedNode,
            copiedWorkflowId: state.copiedWorkflowId,
            setNodeShortcutsEnabled: state.setNodeShortcutsEnabled,
        }))
    );
    const {isBorrowedByReadOnlyCanvas, nodeData, workflow} = useWorkflowDataStore(
        useShallow((state) => ({
            isBorrowedByReadOnlyCanvas: state.isBorrowedByReadOnlyCanvas,
            nodeData: state.nodes.find((node) => node.id === workflowNodeName)?.data as NodeDataType | undefined,
            workflow: state.workflow,
        }))
    );

    const ff_2396 = useFeatureFlagsStore()('ff-2396');
    const {cancelWorkflowQueries, invalidateWorkflowQueries, updateWorkflowMutation} = useWorkflowEditor();
    const queryClient = useQueryClient();

    dependenciesRef.current = {cancelWorkflowQueries, invalidateWorkflowQueries, queryClient, updateWorkflowMutation};

    const availability = nodeData && getNodeActionAvailability(nodeData, workflow, copiedWorkflowId, copiedNode);

    const canCopy = !!availability?.copy;
    const canCut = !!availability?.cut;
    const canDelete = !!availability?.delete;
    const canPaste = !!availability?.paste;
    const canToggleDisabled = !!availability?.disable;

    const copiedNodeLabel = copiedNode?.label ?? copiedNode?.componentName;
    const disabled = !!nodeData?.disabled;
    const nodeLabel = nodeData && getNodeMenuLabel(nodeData, workflow);

    const nodeShortcutsActive = enabled && ff_2396;

    const commands = useMemo<CommandType[]>(() => {
        if (
            !enabled ||
            !workflowNodeDetailsPanelOpen ||
            aiAgentNodeDetailsPanelOpen ||
            clusterElementsCanvasOpen ||
            isBorrowedByReadOnlyCanvas ||
            !workflowNodeName
        ) {
            return [];
        }

        const nodeCommands: CommandType[] = [];

        if (canCopy) {
            nodeCommands.push({
                actions: [
                    {
                        run: () => {
                            const liveNodeData = findActionableNodeData(workflowNodeName, 'copy');

                            if (liveNodeData) {
                                copyNode(liveNodeData);
                            }
                        },
                        type: 'callback',
                    },
                ],
                group: GROUP,
                icon: CopyIcon,
                id: 'workflowEditor.node.copy',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.node.copy'],
                subtitle: nodeLabel,
                title: 'Copy node',
                when: isNodeCommandAvailable,
            });
        }

        if (canCut) {
            nodeCommands.push({
                actions: [
                    {
                        run: () => {
                            const liveNodeData = findActionableNodeData(workflowNodeName, 'cut');

                            if (liveNodeData) {
                                copyNode(liveNodeData);
                                deleteWorkflowNode(liveNodeData, dependenciesRef.current!);
                            }
                        },
                        type: 'callback',
                    },
                ],
                group: GROUP,
                icon: ScissorsIcon,
                id: 'workflowEditor.node.cut',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.node.cut'],
                subtitle: nodeLabel,
                title: 'Cut node',
                when: isNodeCommandAvailable,
            });
        }

        if (canPaste) {
            nodeCommands.push({
                actions: [
                    {
                        run: () => {
                            const liveNodeData = findActionableNodeData(workflowNodeName, 'paste');

                            if (liveNodeData) {
                                pasteNodeAfter(liveNodeData, dependenciesRef.current!);
                            }
                        },
                        type: 'callback',
                    },
                ],
                group: GROUP,
                icon: ClipboardPasteIcon,
                id: 'workflowEditor.node.paste',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.node.paste'],
                subtitle: copiedNodeLabel,
                title: 'Paste after node',
                when: isNodeCommandAvailable,
            });
        }

        if (canToggleDisabled) {
            nodeCommands.push({
                actions: [
                    {
                        run: () => {
                            if (findActionableNodeData(workflowNodeName, 'disable')) {
                                const {queryClient, updateWorkflowMutation} = dependenciesRef.current!;

                                toggleNodeDisabled({queryClient, updateWorkflowMutation, workflowNodeName});
                            }
                        },
                        type: 'callback',
                    },
                ],
                group: GROUP,
                icon: disabled ? PowerIcon : PowerOffIcon,
                id: 'workflowEditor.node.toggleDisabled',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.node.toggleDisabled'],
                subtitle: nodeLabel,
                title: disabled ? 'Enable node' : 'Disable node',
                when: isNodeCommandAvailable,
            });
        }

        if (canDelete) {
            nodeCommands.push({
                actions: [
                    {
                        run: () => {
                            const liveNodeData = findActionableNodeData(workflowNodeName, 'delete');

                            if (liveNodeData) {
                                requestNodeDelete(liveNodeData, liveNodeData.label);
                            }
                        },
                        type: 'callback',
                    },
                ],
                group: GROUP,
                icon: Trash2Icon,
                id: 'workflowEditor.node.delete',
                shortcut: COMMAND_SHORTCUTS['workflowEditor.node.delete'],
                subtitle: nodeLabel,
                title: 'Delete node',
                when: isNodeCommandAvailable,
            });
        }

        return nodeCommands;
    }, [
        aiAgentNodeDetailsPanelOpen,
        canCopy,
        canCut,
        canDelete,
        canPaste,
        canToggleDisabled,
        clusterElementsCanvasOpen,
        copiedNodeLabel,
        disabled,
        enabled,
        isBorrowedByReadOnlyCanvas,
        nodeLabel,
        workflowNodeDetailsPanelOpen,
        workflowNodeName,
    ]);

    useRegisterCommands(commands);

    useEffect(() => {
        if (!nodeShortcutsActive) {
            return;
        }

        setNodeShortcutsEnabled(true);

        return () => setNodeShortcutsEnabled(false);
    }, [nodeShortcutsActive, setNodeShortcutsEnabled]);
}
