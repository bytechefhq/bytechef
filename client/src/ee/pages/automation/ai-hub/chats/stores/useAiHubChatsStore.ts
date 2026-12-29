import {type AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {AiHubChatStatus, ReasoningEffort} from '@/shared/middleware/graphql';
import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export type ChatActivityStateType = 'paused';

interface LlmSelectionI {
    model: string | null;
    provider: string | null;
    reasoningEffort?: ReasoningEffort | null;
}

interface AiHubChatsStateI {
    activeFilter: AiHubChatStatus;
    chatActivity: Record<string, ChatActivityStateType>;
    chatLlmSelections: Record<number, LlmSelectionI>;
    clearActivityState: (threadId: string) => void;
    clearTitleGenerationFailure: (chatId: number) => void;
    consumeDraftLlmSelection: (chatId: number) => void;
    currentChatId: number | undefined;
    draftLlmSelection: LlmSelectionI | null;
    markTitleGenerationFailed: (chatId: number, errorMessage: string) => void;
    ownChatId: number | undefined;
    reset: () => void;
    searchTerm: string;
    setActiveFilter: (filter: AiHubChatStatus) => void;
    setActivityState: (threadId: string, state: ChatActivityStateType) => void;
    setChatLlmSelection: (
        chatId: number,
        provider: string | null,
        model: string | null,
        reasoningEffort?: ReasoningEffort | null
    ) => void;
    setChatReasoningEffort: (chatId: number, reasoningEffort: ReasoningEffort | null) => void;
    setCurrentChatId: (id: number | undefined) => void;
    setDraftLlmSelection: (
        provider: string | null,
        model: string | null,
        reasoningEffort?: ReasoningEffort | null
    ) => void;
    setDraftReasoningEffort: (reasoningEffort: ReasoningEffort | null) => void;
    setOwnChatId: (id: number) => void;
    setSearchTerm: (term: string) => void;
    setSharedChat: (chat: AiHubChatI) => void;
    sharedChat: AiHubChatI | undefined;
    titleGenerationFailures: Record<number, string>;
}

export const aiHubChatsStore = create<AiHubChatsStateI>()(
    devtools((set) => ({
        activeFilter: AiHubChatStatus.Active,
        chatActivity: {},
        chatLlmSelections: {},
        clearActivityState: (threadId) =>
            set((state) => {
                if (!(threadId in state.chatActivity)) {
                    return state;
                }

                const nextChatActivity = {...state.chatActivity};

                delete nextChatActivity[threadId];

                return {chatActivity: nextChatActivity};
            }),
        clearTitleGenerationFailure: (chatId) =>
            set((state) => {
                if (!(chatId in state.titleGenerationFailures)) {
                    return state;
                }

                const nextTitleGenerationFailures = {...state.titleGenerationFailures};

                delete nextTitleGenerationFailures[chatId];

                return {titleGenerationFailures: nextTitleGenerationFailures};
            }),
        consumeDraftLlmSelection: (chatId) =>
            set((state) => {
                if (state.draftLlmSelection == null) {
                    return state;
                }

                return {
                    chatLlmSelections: {...state.chatLlmSelections, [chatId]: state.draftLlmSelection},
                    draftLlmSelection: null,
                };
            }),
        currentChatId: undefined,
        draftLlmSelection: null,
        markTitleGenerationFailed: (chatId, errorMessage) =>
            set((state) => ({
                titleGenerationFailures: {...state.titleGenerationFailures, [chatId]: errorMessage},
            })),
        ownChatId: undefined,
        reset: () =>
            set({
                activeFilter: AiHubChatStatus.Active,
                chatActivity: {},
                chatLlmSelections: {},
                currentChatId: undefined,
                draftLlmSelection: null,
                ownChatId: undefined,
                searchTerm: '',
                sharedChat: undefined,
                titleGenerationFailures: {},
            }),
        searchTerm: '',
        setActiveFilter: (filter) => set({activeFilter: filter}),
        setActivityState: (threadId, activityState) =>
            set((state) => ({chatActivity: {...state.chatActivity, [threadId]: activityState}})),
        setChatLlmSelection: (chatId, provider, model, reasoningEffort) =>
            set((state) => {
                const chatLlmSelection = {...state.chatLlmSelections[chatId], model, provider};

                if (reasoningEffort !== undefined) {
                    chatLlmSelection.reasoningEffort = reasoningEffort;
                }

                return {chatLlmSelections: {...state.chatLlmSelections, [chatId]: chatLlmSelection}};
            }),
        setChatReasoningEffort: (chatId, reasoningEffort) =>
            set((state) => {
                const chatLlmSelection = state.chatLlmSelections[chatId];

                return {
                    chatLlmSelections: {
                        ...state.chatLlmSelections,
                        [chatId]: {
                            model: chatLlmSelection?.model ?? null,
                            provider: chatLlmSelection?.provider ?? null,
                            reasoningEffort,
                        },
                    },
                };
            }),
        setCurrentChatId: (id) => set({currentChatId: id}),
        setDraftLlmSelection: (provider, model, reasoningEffort) =>
            set((state) => {
                const draftReasoningEffort =
                    reasoningEffort !== undefined ? reasoningEffort : state.draftLlmSelection?.reasoningEffort;

                if (provider == null && model == null && draftReasoningEffort === undefined) {
                    return {draftLlmSelection: null};
                }

                return {draftLlmSelection: {model, provider, reasoningEffort: draftReasoningEffort}};
            }),
        setDraftReasoningEffort: (reasoningEffort) =>
            set((state) => ({
                draftLlmSelection: {
                    model: state.draftLlmSelection?.model ?? null,
                    provider: state.draftLlmSelection?.provider ?? null,
                    reasoningEffort,
                },
            })),
        setOwnChatId: (id) => set({ownChatId: id, sharedChat: undefined}),
        setSearchTerm: (term) => set({searchTerm: term}),
        setSharedChat: (chat) => set({ownChatId: undefined, sharedChat: chat}),
        sharedChat: undefined,
        titleGenerationFailures: {},
    }))
);

export const useAiHubChatsStore = aiHubChatsStore;
