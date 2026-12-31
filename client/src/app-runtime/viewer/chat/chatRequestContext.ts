import {createContext} from 'react';

import type {ChatDecisionType} from '../../shared/chat/chatTypes';

interface ChatRequestContextI {
    isAnswering: boolean;
    onAnswer: (requestId: string, decision: ChatDecisionType) => void;
}

export const ChatRequestContext = createContext<ChatRequestContextI>({
    isAnswering: false,
    onAnswer: () => undefined,
});
