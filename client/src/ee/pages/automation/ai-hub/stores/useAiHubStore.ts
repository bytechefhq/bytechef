/* eslint-disable sort-keys */
import {
    type ToolApprovalResolutionI,
    applyToolApprovalResolutions,
    supersedePendingToolApprovals,
} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import {
    type WorkflowApprovalDecisionI,
    applyWorkflowApprovalDecisions,
} from '@/ee/pages/automation/ai-hub/chats/workflowApproval';
import {generateMessageId} from '@/ee/pages/automation/ai-hub/stores/messageId';
import {generateRandomId} from '@/shared/util/random-utils';
import {ThreadMessageLike} from '@assistant-ui/react';
import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export enum MODE {
    ASK = 'ASK',
    BUILD = 'BUILD',
}

interface AiHubStateI {
    chatId: string | undefined;
    generateChatId: () => void;

    mode: MODE;
    setMode: (mode: MODE) => void;

    messages: ThreadMessageLike[];
    addMessage: (message: ThreadMessageLike) => void;
    appendToLastAssistantMessage: (text: string) => void;
    editUserMessage: (index: number, content: string, messageId: string) => void;
    markToolApprovalResolved: (approvalId: number, resolution: ToolApprovalResolutionI) => void;
    markPendingToolApprovalsSuperseded: () => void;
    markWorkflowApprovalDecided: (decision: WorkflowApprovalDecisionI) => void;
    reopenWorkflowApproval: (resumeId: string) => void;
    resetMessages: () => void;

    transcriptGeneration: number;

    messagesLoading: boolean;
}

export const aiHubStore = create<AiHubStateI>()(
    devtools((set) => ({
        chatId: generateRandomId(),
        generateChatId: () => {
            set({chatId: generateRandomId()});
        },

        mode: MODE.BUILD,
        setMode: (mode) => set({mode}),

        messages: [],
        addMessage: (message) =>
            set((state) => ({
                ...state,
                messages: [
                    ...state.messages,
                    {...message, createdAt: message.createdAt ?? new Date(), id: message.id ?? generateMessageId()},
                ],
            })),
        appendToLastAssistantMessage: (text: string) =>
            set((state) => {
                const messages = [...state.messages];

                for (let index = messages.length - 1; index >= 0; index--) {
                    const message = messages[index] as ThreadMessageLike;

                    if (message.role === 'user') {
                        break;
                    }

                    if (message.role === 'assistant' && typeof message.content === 'string') {
                        messages[index] = {...message, content: text} as ThreadMessageLike;

                        return {...state, messages};
                    }
                }

                messages.push({
                    content: text,
                    createdAt: new Date(),
                    id: generateMessageId(),
                    role: 'assistant',
                } as ThreadMessageLike);

                return {...state, messages};
            }),
        editUserMessage: (index, content, messageId) =>
            set((state) => {
                if (index < 0 || index >= state.messages.length) {
                    return state;
                }

                const target = state.messages[index];

                if (target?.role !== 'user') {
                    return state;
                }

                const truncated = state.messages.slice(0, index);

                truncated.push({...target, content, createdAt: new Date(), id: messageId} as ThreadMessageLike);

                return {...state, messages: truncated};
            }),
        markToolApprovalResolved: (approvalId, resolution) =>
            set((state) => ({
                ...state,
                messages: applyToolApprovalResolutions(state.messages, new Map([[approvalId, resolution]])),
            })),
        markPendingToolApprovalsSuperseded: () =>
            set((state) => ({
                ...state,
                messages: supersedePendingToolApprovals(state.messages),
            })),
        markWorkflowApprovalDecided: (decision) =>
            set((state) => ({
                ...state,
                messages: applyWorkflowApprovalDecisions(state.messages, [decision]),
            })),
        reopenWorkflowApproval: (resumeId) =>
            set((state) => ({
                ...state,
                messages: applyWorkflowApprovalDecisions(state.messages, [{approved: null, resumeId}]),
            })),
        resetMessages: () =>
            set((state) => ({
                messages: [],
                messagesLoading: false,
                transcriptGeneration: state.transcriptGeneration + 1,
            })),

        transcriptGeneration: 0,

        messagesLoading: false,
    }))
);

export const useAiHubStore = aiHubStore;
