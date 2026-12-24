import {
    appendToLastAssistantMessage as appendHelper,
    placeAssistantContent as placeContentHelper,
    removeLastAssistantMessage as removeMessageHelper,
    setApprovalRequestDecision as setDecisionHelper,
    setLastAssistantMessageContent as setContentHelper,
} from '@/shared/util/assistant-message-utils';
import {generateRandomId} from '@/shared/util/random-utils';
import {ThreadMessageLike} from '@assistant-ui/react';

/* eslint-disable sort-keys */
import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

interface WorkflowTestChatStateI {
    chatTriggerName: string | undefined;
    endChatTestSession: () => void;
    startChatTestSession: (chatTriggerName: string) => void;

    conversationId: string | undefined;
    generateConversationId: () => void;

    messages: ThreadMessageLike[];
    setMessage: (message: ThreadMessageLike) => void;
    appendToLastAssistantMessage: (delta: string) => void;
    placeAssistantContent: (content: ThreadMessageLike['content']) => void;
    removeLastAssistantMessage: () => void;
    setApprovalRequestDecision: (resumeId: string, approved: boolean | undefined) => void;
    setLastAssistantMessageContent: (content: ThreadMessageLike['content']) => void;
    resetMessages: () => void;

    workflowTestChatPanelOpen: boolean;
    setWorkflowTestChatPanelOpen: (workflowTestChatPanelOpen: boolean) => void;
}

const useWorkflowTestChatStore = create<WorkflowTestChatStateI>()(
    devtools(
        (set) => ({
            chatTriggerName: undefined,
            endChatTestSession: () => set({chatTriggerName: undefined, workflowTestChatPanelOpen: false}),
            startChatTestSession: (chatTriggerName) =>
                set({chatTriggerName, messages: [], workflowTestChatPanelOpen: true}),

            conversationId: undefined,
            generateConversationId: () => {
                set({conversationId: generateRandomId()});
            },

            messages: [],
            setMessage: (message) =>
                set((state) => {
                    return {
                        ...state,
                        messages: [...state.messages, message],
                    };
                }),
            appendToLastAssistantMessage: (delta: string) =>
                set((state) => ({
                    ...state,
                    messages: appendHelper(state.messages, delta),
                })),
            placeAssistantContent: (content) =>
                set((state) => ({
                    ...state,
                    messages: placeContentHelper(state.messages, content),
                })),
            removeLastAssistantMessage: () =>
                set((state) => ({
                    ...state,
                    messages: removeMessageHelper(state.messages),
                })),
            setApprovalRequestDecision: (resumeId, approved) =>
                set((state) => ({
                    ...state,
                    messages: setDecisionHelper(state.messages, resumeId, approved),
                })),
            setLastAssistantMessageContent: (content) =>
                set((state) => ({
                    ...state,
                    messages: setContentHelper(state.messages, content),
                })),
            resetMessages: () => set({messages: []}),

            workflowTestChatPanelOpen: false,
            setWorkflowTestChatPanelOpen: (workflowTestChatPanelOpen) =>
                set((state) => ({
                    ...state,
                    workflowTestChatPanelOpen,
                })),
        }),
        {
            name: 'workflow-node-details-panel',
        }
    )
);

export default useWorkflowTestChatStore;
