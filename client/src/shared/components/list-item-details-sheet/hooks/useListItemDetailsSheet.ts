import {
    CopilotContextParametersType,
    MODE,
    Source,
    useCopilotStore,
} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useCallback, useEffect, useRef, useState} from 'react';

interface UseListItemDetailsSheetPropsI {
    copilotEnvironmentId?: number;
    copilotParameters?: CopilotContextParametersType;
    copilotSource?: Source;
    onOpenChange: (open: boolean) => void;
}

const useListItemDetailsSheet = ({
    copilotEnvironmentId,
    copilotParameters,
    copilotSource,
    onOpenChange,
}: UseListItemDetailsSheetPropsI) => {
    const [copilotPanelOpen, setCopilotPanelOpen] = useState(false);

    const conversationTokenRef = useRef<string | null>(null);

    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled) && copilotSource != null;
    const setContext = useCopilotStore((state) => state.setContext);

    const closeCopilotPanel = useCallback(() => {
        useCopilotStore.getState().restoreConversationState(conversationTokenRef.current);

        conversationTokenRef.current = null;

        setCopilotPanelOpen(false);
    }, []);

    const handleCopilotClick = useCallback(() => {
        if (copilotSource == null || conversationTokenRef.current !== null) {
            return;
        }

        const {generateConversationId, resetMessages, saveConversationState} = useCopilotStore.getState();

        conversationTokenRef.current = saveConversationState();

        resetMessages();
        generateConversationId();

        setContext({
            environmentId: copilotEnvironmentId,
            mode: MODE.BUILD,
            parameters: copilotParameters ?? {},
            source: copilotSource,
        });

        setCopilotPanelOpen(true);
    }, [copilotEnvironmentId, copilotParameters, copilotSource, setContext]);

    const handleOpenChange = useCallback(
        (open: boolean) => {
            if (!open && copilotPanelOpen) {
                closeCopilotPanel();
            }

            onOpenChange(open);
        },
        [closeCopilotPanel, copilotPanelOpen, onOpenChange]
    );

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
        handleCopilotClose: closeCopilotPanel,
        handleOpenChange,
    };
};

export default useListItemDetailsSheet;
