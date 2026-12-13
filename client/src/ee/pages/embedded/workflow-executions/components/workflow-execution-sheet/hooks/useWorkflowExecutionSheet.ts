import {useGetIntegrationWorkflowExecutionQuery} from '@/ee/shared/queries/embedded/workflowExecutions.queries';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useCallback, useEffect, useRef, useState} from 'react';
import {useShallow} from 'zustand/react/shallow';

import useWorkflowExecutionSheetStore from '../../../stores/useWorkflowExecutionSheetStore';

const useWorkflowExecutionSheet = () => {
    const [copilotPanelOpen, setCopilotPanelOpen] = useState(false);

    const conversationTokenRef = useRef<string | null>(null);

    const {setWorkflowExecutionSheetOpen, workflowExecutionId, workflowExecutionSheetOpen} =
        useWorkflowExecutionSheetStore(
            useShallow((state) => ({
                setWorkflowExecutionSheetOpen: state.setWorkflowExecutionSheetOpen,
                workflowExecutionId: state.workflowExecutionId,
                workflowExecutionSheetOpen: state.workflowExecutionSheetOpen,
            }))
        );

    const ai = useApplicationInfoStore((state) => state.ai);
    const setContext = useCopilotStore((state) => state.setContext);

    const {data: workflowExecution, isLoading: workflowExecutionLoading} = useGetIntegrationWorkflowExecutionQuery(
        {
            id: workflowExecutionId,
        },
        workflowExecutionSheetOpen
    );

    const copilotEnabled = ai.copilot.enabled;

    const handleCopilotClick = useCallback(() => {
        if (conversationTokenRef.current !== null) {
            return;
        }

        const {
            context: currentContext,
            generateConversationId,
            resetMessages,
            saveConversationState,
        } = useCopilotStore.getState();

        conversationTokenRef.current = saveConversationState();
        resetMessages();
        generateConversationId();

        setContext({
            ...currentContext,
            mode: MODE.ASK,
            parameters: {
                environmentId: workflowExecution?.integrationInstanceConfiguration?.environmentId,
                workflowExecutionId,
                workflowId: workflowExecution?.job?.workflowId,
            },
            source: Source.WORKFLOW_EXECUTION_EMBEDDED,
        });

        setCopilotPanelOpen(true);
    }, [setContext, workflowExecution, workflowExecutionId]);

    const handleCopilotClose = useCallback(() => {
        if (conversationTokenRef.current === null) {
            return;
        }

        useCopilotStore.getState().restoreConversationState(conversationTokenRef.current);

        conversationTokenRef.current = null;

        setCopilotPanelOpen(false);
    }, []);

    const handleOpenChange = useCallback(() => {
        if (workflowExecutionSheetOpen) {
            handleCopilotClose();
        }

        setWorkflowExecutionSheetOpen(!workflowExecutionSheetOpen);
    }, [handleCopilotClose, workflowExecutionSheetOpen, setWorkflowExecutionSheetOpen]);

    useEffect(
        () => () => {
            useCopilotStore.getState().restoreConversationState(conversationTokenRef.current);

            conversationTokenRef.current = null;
        },
        []
    );

    return {
        copilotEnabled,
        copilotPanelOpen,
        handleCopilotClick,
        handleCopilotClose,
        handleOpenChange,
        workflowExecution,
        workflowExecutionId,
        workflowExecutionLoading,
        workflowExecutionSheetOpen,
    };
};

export default useWorkflowExecutionSheet;
