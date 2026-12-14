import {ContextType, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {useEffect, useState} from 'react';

interface UseCopilotComposerProps {
    composerPlaceholder: string;
    context: ContextType;
}

export default function useCopilotComposer({composerPlaceholder, context}: UseCopilotComposerProps) {
    const [conversationReady, setConversationReady] = useState(false);

    useEffect(() => {
        let conversationToken: string | null = null;

        const timeoutId = setTimeout(() => {
            const {generateConversationId, resetMessages, saveConversationState, setComposerPlaceholder, setContext} =
                useCopilotStore.getState();

            conversationToken = saveConversationState();

            resetMessages();
            generateConversationId();
            setContext(context);
            setComposerPlaceholder(composerPlaceholder);

            setConversationReady(true);
        }, 0);

        return () => {
            clearTimeout(timeoutId);

            if (conversationToken !== null) {
                useCopilotStore.getState().restoreConversationState(conversationToken);
            }
        };
    }, [composerPlaceholder, context]);

    return {conversationReady};
}
