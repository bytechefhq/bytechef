import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useCallback, useRef, useState} from 'react';

interface UseMcpServerSheetPropsI {
    copilotSource?: Source;
    mcpServerId: string;
    onOpenChange: (open: boolean) => void;
}

const useMcpServerSheet = ({copilotSource, mcpServerId, onOpenChange}: UseMcpServerSheetPropsI) => {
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
        if (copilotSource == null) {
            return;
        }

        const {generateConversationId, resetMessages, saveConversationState} = useCopilotStore.getState();

        conversationTokenRef.current = saveConversationState();

        resetMessages();
        generateConversationId();

        setContext({
            mode: MODE.BUILD,
            parameters: {mcpServerId},
            source: copilotSource,
        });

        setCopilotPanelOpen(true);
    }, [copilotSource, mcpServerId, setContext]);

    const handleOpenChange = useCallback(
        (open: boolean) => {
            if (!open && copilotPanelOpen) {
                closeCopilotPanel();
            }

            onOpenChange(open);
        },
        [closeCopilotPanel, copilotPanelOpen, onOpenChange]
    );

    return {
        copilotEnabled,
        copilotPanelOpen,
        handleCopilotClick,
        handleCopilotClose: closeCopilotPanel,
        handleOpenChange,
    };
};

export default useMcpServerSheet;
