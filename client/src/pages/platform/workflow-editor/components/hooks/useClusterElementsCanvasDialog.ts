import {useAiAgentTestingChatStore} from '@/pages/platform/cluster-element-editor/ai-agent-editor/stores';
import {useTestingModeStore} from '@/pages/platform/cluster-element-editor/ai-agent-editor/stores/useTestingModeStore';
import {useAiAgentEvalsStore} from '@/pages/platform/cluster-element-editor/ai-agent-evals/stores/useAiAgentEvalsStore';
import useClusterElementsDataStore from '@/pages/platform/cluster-element-editor/stores/useClusterElementsDataStore';
import {SPRING_AGENT_COMPONENT_NAME} from '@/pages/platform/cluster-element-editor/utils/agentGraph';
import isTestableAgent from '@/pages/platform/cluster-element-editor/utils/isTestableAgent';
import {useClusterElementsCanvasDialogStore} from '@/pages/platform/workflow-editor/components/stores/useClusterElementsCanvasDialogStore';
import useClusterElementsViewMode from '@/pages/platform/workflow-editor/hooks/useClusterElementsViewMode';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {isDataStreamSimpleModeAvailable as computeIsDataStreamSimpleModeAvailable} from '@/pages/platform/workflow-editor/utils/isDataStreamSimpleModeAvailable';
import {
    MODE,
    Source,
    isWorkflowEditorSource,
    useCopilotStore,
} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useCallback, useEffect, useMemo} from 'react';

const CLOSING_DIALOG_SELECTOR =
    '[data-slot="dialog-content"][data-state="closed"], [data-slot="dialog-overlay"][data-state="closed"]';

interface UseClusterElementsCanvasDialogProps {
    onOpenChange: (open: boolean) => void;
}

export default function useClusterElementsCanvasDialog({onOpenChange}: UseClusterElementsCanvasDialogProps) {
    const aiAgentSimpleEditorPreferred = useClusterElementsCanvasDialogStore(
        (state) => state.aiAgentSimpleEditorPreferred
    );
    const dataStreamSimpleEditorPreferred = useClusterElementsCanvasDialogStore(
        (state) => state.dataStreamSimpleEditorPreferred
    );
    const setAiAgentSimpleEditorPreferred = useClusterElementsCanvasDialogStore(
        (state) => state.setAiAgentSimpleEditorPreferred
    );
    const setSpringAgentSimpleEditorPreferred = useClusterElementsCanvasDialogStore(
        (state) => state.setSpringAgentSimpleEditorPreferred
    );
    const springAgentSimpleEditorPreferred = useClusterElementsCanvasDialogStore(
        (state) => state.springAgentSimpleEditorPreferred
    );
    const setCopilotPanelOpen = useClusterElementsCanvasDialogStore((state) => state.setCopilotPanelOpen);
    const setShowAiAgentEditor = useClusterElementsCanvasDialogStore((state) => state.setShowAiAgentEditor);
    const setShowDataStreamEditor = useClusterElementsCanvasDialogStore((state) => state.setShowDataStreamEditor);
    const setDataStreamSimpleEditorPreferred = useClusterElementsCanvasDialogStore(
        (state) => state.setDataStreamSimpleEditorPreferred
    );
    const setTestingPanelOpen = useClusterElementsCanvasDialogStore((state) => state.setTestingPanelOpen);
    const clusterElementsViewMode = useClusterElementsViewMode();

    const rootClusterElementNodeData = useWorkflowEditorStore((state) => state.rootClusterElementNodeData);
    const setClusterElementsCanvasOpen = useWorkflowEditorStore((state) => state.setClusterElementsCanvasOpen);
    const resetNodeDetailsPanel = useWorkflowNodeDetailsPanelStore((state) => state.reset);

    const isAiAgentClusterRoot = rootClusterElementNodeData?.componentName === 'aiAgent';
    const isSpringAgentClusterRoot = rootClusterElementNodeData?.componentName === SPRING_AGENT_COMPONENT_NAME;
    const isDataStreamClusterRoot = rootClusterElementNodeData?.componentName === 'dataStream';
    const isTestableAgentClusterRoot = isTestableAgent(rootClusterElementNodeData?.componentName);
    const workflowNodeName = rootClusterElementNodeData?.workflowNodeName;

    const ai = useApplicationInfoStore((state) => state.ai);
    const setContext = useCopilotStore((state) => state.setContext);

    const copilotEnabled = ai.copilot.enabled;

    const workflow = useWorkflowDataStore((state) => state.workflow);

    const isDataStreamSimpleModeAvailable = useMemo(() => {
        if (!isDataStreamClusterRoot) {
            return true;
        }

        return computeIsDataStreamSimpleModeAvailable(workflow.definition, workflowNodeName);
    }, [isDataStreamClusterRoot, workflowNodeName, workflow.definition]);

    const handleToggleEditor = useCallback(
        (showSimpleEditor: boolean) => {
            if (!showSimpleEditor && clusterElementsViewMode === 'box') {
                setClusterElementsCanvasOpen(false);

                useTestingModeStore.getState().resetTestingMode();

                useWorkflowNodeDetailsPanelStore.getState().setAiAgentNodeDetailsPanelOpen(false);

                if (isAiAgentClusterRoot) {
                    setAiAgentSimpleEditorPreferred(showSimpleEditor);
                } else if (isSpringAgentClusterRoot) {
                    setSpringAgentSimpleEditorPreferred(showSimpleEditor);
                } else if (isDataStreamClusterRoot) {
                    setDataStreamSimpleEditorPreferred(showSimpleEditor);
                }

                return;
            }

            if (isAiAgentClusterRoot || isSpringAgentClusterRoot) {
                setShowAiAgentEditor(showSimpleEditor);

                if (isAiAgentClusterRoot) {
                    setAiAgentSimpleEditorPreferred(showSimpleEditor);
                } else {
                    setSpringAgentSimpleEditorPreferred(showSimpleEditor);
                }

                useTestingModeStore.getState().resetTestingMode();

                setTestingPanelOpen(false);

                useWorkflowNodeDetailsPanelStore.getState().setAiAgentNodeDetailsPanelOpen(false);
            } else if (isDataStreamClusterRoot) {
                setShowDataStreamEditor(showSimpleEditor);
                setDataStreamSimpleEditorPreferred(showSimpleEditor);

                if (showSimpleEditor) {
                    useWorkflowNodeDetailsPanelStore.getState().reset();
                } else {
                    const panelStore = useWorkflowNodeDetailsPanelStore.getState();

                    if (rootClusterElementNodeData) {
                        panelStore.setCurrentNode((previousCurrentNode) => ({
                            ...rootClusterElementNodeData,
                            description: '',
                            displayConditions: previousCurrentNode?.displayConditions,
                        }));

                        panelStore.setWorkflowNodeDetailsPanelOpen(true);
                    }
                }
            }
        },
        [
            clusterElementsViewMode,
            isAiAgentClusterRoot,
            isDataStreamClusterRoot,
            isSpringAgentClusterRoot,
            rootClusterElementNodeData,
            setClusterElementsCanvasOpen,
            setAiAgentSimpleEditorPreferred,
            setDataStreamSimpleEditorPreferred,
            setShowAiAgentEditor,
            setShowDataStreamEditor,
            setSpringAgentSimpleEditorPreferred,
            setTestingPanelOpen,
        ]
    );

    const handleCopilotClick = useCallback(() => {
        if (useAiAgentEvalsStore.getState().evalsPanelOpen) {
            setCopilotPanelOpen(true);

            return;
        }

        const {context: currentContext} = useCopilotStore.getState();

        setContext({
            ...currentContext,
            mode: isWorkflowEditorSource(currentContext.source) ? currentContext.mode : MODE.ASK,
            parameters: {},
            source: Source.WORKFLOW_EDITOR,
        });

        setCopilotPanelOpen(true);
    }, [setCopilotPanelOpen, setContext]);

    const handleCopilotClose = useCallback(() => {
        setCopilotPanelOpen(false);
    }, [setCopilotPanelOpen]);

    const handleTestClick = useCallback(() => {
        const {generateConversationId, resetMessages} = useAiAgentTestingChatStore.getState();

        resetMessages();
        generateConversationId();
        useTestingModeStore.getState().setIsTestingAgent(true);
        setTestingPanelOpen(true);
    }, [setTestingPanelOpen]);

    const handleCloseTestingPanel = useCallback(() => {
        useTestingModeStore.getState().resetTestingMode();
        setTestingPanelOpen(false);
    }, [setTestingPanelOpen]);

    const handleOpenChange = useCallback(
        (isOpen: boolean) => {
            onOpenChange(isOpen);

            if (!isOpen) {
                useClusterElementsCanvasDialogStore.getState().reset();
                useClusterElementsDataStore.getState().reset();
                useTestingModeStore.getState().resetTestingMode();
                useAiAgentEvalsStore.getState().setEvalsPanelOpen(false);
                resetNodeDetailsPanel();
            }
        },
        [onOpenChange, resetNodeDetailsPanel]
    );

    const handleClose = useCallback(() => {
        handleOpenChange(false);
    }, [handleOpenChange]);

    useEffect(() => {
        if (clusterElementsViewMode !== 'dialog') {
            return;
        }

        setShowAiAgentEditor(
            (isAiAgentClusterRoot && aiAgentSimpleEditorPreferred) ||
                (isSpringAgentClusterRoot && springAgentSimpleEditorPreferred)
        );
    }, [
        aiAgentSimpleEditorPreferred,
        clusterElementsViewMode,
        isAiAgentClusterRoot,
        isSpringAgentClusterRoot,
        setShowAiAgentEditor,
        springAgentSimpleEditorPreferred,
    ]);

    useEffect(() => {
        if (clusterElementsViewMode !== 'dialog') {
            return;
        }

        setShowDataStreamEditor(
            isDataStreamClusterRoot && isDataStreamSimpleModeAvailable && dataStreamSimpleEditorPreferred
        );
    }, [
        clusterElementsViewMode,
        dataStreamSimpleEditorPreferred,
        isDataStreamClusterRoot,
        isDataStreamSimpleModeAvailable,
        setShowDataStreamEditor,
    ]);

    const handlePointerDownOutside = useCallback((event: CustomEvent<{originalEvent: PointerEvent}>) => {
        const target = event.detail.originalEvent.target;

        if (
            target instanceof Element &&
            (target.closest('[data-sonner-toast]') ||
                target.closest('[data-sonner-toaster]') ||
                target.closest(CLOSING_DIALOG_SELECTOR))
        ) {
            event.preventDefault();
        }
    }, []);

    return {
        copilotEnabled,
        handleClose,
        handleCloseTestingPanel,
        handleCopilotClick,
        handleCopilotClose,
        handleOpenChange,
        handlePointerDownOutside,
        handleTestClick,
        handleToggleEditor,
        isAiAgentClusterRoot,
        isDataStreamClusterRoot,
        isDataStreamSimpleModeAvailable,
        isSpringAgentClusterRoot,
        isTestableAgentClusterRoot,
    };
}
