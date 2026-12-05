import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export type AiHubChatStatusType = 'ACTIVE' | 'ARCHIVED' | 'DELETED';

export type ChatActivityStateType = 'running' | 'paused';

interface LlmSelectionI {
    model: string | null;
    provider: string | null;
}

interface AiHubChatsStateI {
    activeFilter: AiHubChatStatusType;
    chatActivity: Record<string, ChatActivityStateType>;
    chatLlmSelections: Record<number, LlmSelectionI>;
    clearActivityState: (threadId: string) => void;
    clearTitleGenerationFailure: (chatId: number) => void;
    consumeDraftLlmSelection: (chatId: number) => void;
    currentChatId: number | undefined;
    draftLlmSelection: LlmSelectionI | null;
    markTitleGenerationFailed: (chatId: number, errorMessage: string) => void;
    reset: () => void;
    searchTerm: string;
    setActiveFilter: (filter: AiHubChatStatusType) => void;
    setActivityState: (threadId: string, state: ChatActivityStateType) => void;
    setChatLlmSelection: (chatId: number, provider: string | null, model: string | null) => void;
    setCurrentChatId: (id: number | undefined) => void;
    setDraftLlmSelection: (provider: string | null, model: string | null) => void;
    setSearchTerm: (term: string) => void;
    titleGenerationFailures: Record<number, string>;
}

export const aiHubChatsStore = create<AiHubChatsStateI>()(
    devtools((set) => ({
        activeFilter: 'ACTIVE',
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
        reset: () =>
            set({
                activeFilter: 'ACTIVE',
                chatActivity: {},
                chatLlmSelections: {},
                currentChatId: undefined,
                draftLlmSelection: null,
                searchTerm: '',
                titleGenerationFailures: {},
            }),
        searchTerm: '',
        setActiveFilter: (filter) => set({activeFilter: filter}),
        setActivityState: (threadId, activityState) =>
            set((state) => {
                if (state.chatActivity[threadId] === 'paused' && activityState === 'running') {
                    return state;
                }

                return {chatActivity: {...state.chatActivity, [threadId]: activityState}};
            }),
        setChatLlmSelection: (chatId, provider, model) =>
            set((state) => ({
                chatLlmSelections: {...state.chatLlmSelections, [chatId]: {model, provider}},
            })),
        setCurrentChatId: (id) => set({currentChatId: id}),
        setDraftLlmSelection: (provider, model) =>
            set({draftLlmSelection: provider == null && model == null ? null : {model, provider}}),
        setSearchTerm: (term) => set({searchTerm: term}),
        titleGenerationFailures: {},
    }))
);

export const useAiHubChatsStore = aiHubChatsStore;
