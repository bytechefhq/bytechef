import {getCodeWorkflowDraftKey, getCustomComponentDraftKey} from '@/shared/stores/useSourceDraftStore';
import {getRandomId} from '@/shared/util/random-utils';
import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

export interface AiHubAiAgentTabI {
    aiAgentId: string;
    excludedFromContext?: boolean;
    id: string;
    kind: 'aiAgent';
    name: string;
}

export interface AiHubCodeWorkflowTabI {
    excludedFromContext?: boolean;
    id: string;
    kind: 'codeWorkflow';
    language: string;
    name: string;
    projectId: string;
}

export interface AiHubCustomComponentTabI {
    customComponentId: string;
    excludedFromContext?: boolean;
    id: string;
    kind: 'customComponent';
    name: string;
}

export interface AiHubDataTableTabI {
    dataTableId: string;
    environmentId: number;
    excludedFromContext?: boolean;
    id: string;
    kind: 'dataTable';
    name: string;
}

export interface AiHubWorkflowTabI {
    excludedFromContext?: boolean;
    id: string;
    kind: 'workflow';
    name: string;
    projectId: string;
    projectWorkflowId: number;
    workflowId: string;
}

export type AiHubTabType =
    AiHubAiAgentTabI | AiHubCodeWorkflowTabI | AiHubCustomComponentTabI | AiHubDataTableTabI | AiHubWorkflowTabI;

export type AiHubTabKindType = AiHubTabType['kind'];

export interface OpenAiAgentTabArgsI {
    aiAgentId: string;
    name: string;
}

export interface OpenCodeWorkflowTabArgsI {
    language: string;
    name: string;
    projectId: string;
}

export interface OpenCustomComponentTabArgsI {
    customComponentId: string;
    name: string;
}

export interface OpenDataTableTabArgsI {
    dataTableId: string;
    environmentId: number;
    name: string;
}

export interface OpenWorkflowTabArgsI {
    name: string;
    projectId: string;
    projectWorkflowId: number;
    workflowId: string;
}

export interface OpenTabOptionsI {
    addToContext?: boolean;
}

export function isTabInContext(tab: AiHubTabType): boolean {
    return tab.excludedFromContext !== true;
}

export function getTabDraftKey(tab: AiHubTabType): string | undefined {
    if (tab.kind === 'codeWorkflow') {
        return getCodeWorkflowDraftKey(tab.projectId);
    }

    if (tab.kind === 'customComponent') {
        return getCustomComponentDraftKey(tab.customComponentId);
    }

    return undefined;
}

export function getTabResourceId(tab: AiHubTabType): string {
    switch (tab.kind) {
        case 'aiAgent':
            return tab.aiAgentId;
        case 'codeWorkflow':
            return tab.projectId;
        case 'customComponent':
            return tab.customComponentId;
        case 'dataTable':
            return tab.dataTableId;
        case 'workflow':
            return tab.workflowId;
    }
}

interface ChatTabsSnapshotI {
    activeTabId: string | undefined;
    openTabs: AiHubTabType[];
    rightPanelOpen: boolean;
}

interface AiHubTabsStateI {
    activeChatId: number | undefined;
    activeTabId: string | undefined;
    chatsSidebarCollapsed: boolean;
    chatsSidebarPeeking: boolean;
    closeTab: (tabId: string) => void;
    openAiAgentTab: (aiAgent: OpenAiAgentTabArgsI, options?: OpenTabOptionsI) => string;
    openCodeWorkflowTab: (codeWorkflow: OpenCodeWorkflowTabArgsI, options?: OpenTabOptionsI) => string;
    openCustomComponentTab: (customComponent: OpenCustomComponentTabArgsI, options?: OpenTabOptionsI) => string;
    openDataTableTab: (dataTable: OpenDataTableTabArgsI, options?: OpenTabOptionsI) => string;
    openTabs: AiHubTabType[];
    openWorkflowTab: (workflow: OpenWorkflowTabArgsI, options?: OpenTabOptionsI) => string;
    removeTabFromContext: (tabId: string) => void;
    reset: () => void;
    rightPanelOpen: boolean;
    setActiveChatId: (chatId: number | undefined) => void;
    setActiveTab: (tabId: string) => void;
    setChatsSidebarCollapsed: (collapsed: boolean) => void;
    setChatsSidebarPeeking: (peeking: boolean) => void;
    setRightPanelOpen: (open: boolean) => void;
    snapshotsByChatId: Record<number, ChatTabsSnapshotI>;
    updateCustomComponentTabId: (tabId: string, customComponentId: string) => void;
}

export const aiHubTabsStore = create<AiHubTabsStateI>()(
    devtools(
        persist(
            (set) => ({
                activeChatId: undefined,
                activeTabId: undefined,
                chatsSidebarCollapsed: false,
                chatsSidebarPeeking: false,
                closeTab: (tabId) =>
                    set((state) => {
                        const closingIndex = state.openTabs.findIndex((tab) => tab.id === tabId);

                        if (closingIndex < 0) {
                            return state;
                        }

                        const openTabs = state.openTabs.filter((tab) => tab.id !== tabId);

                        let activeTabId = state.activeTabId;

                        if (state.activeTabId === tabId) {
                            if (openTabs.length === 0) {
                                activeTabId = undefined;
                            } else if (closingIndex >= openTabs.length) {
                                activeTabId = openTabs[openTabs.length - 1]!.id;
                            } else {
                                activeTabId = openTabs[closingIndex]!.id;
                            }
                        }

                        return {
                            ...state,
                            activeTabId,
                            openTabs,
                        };
                    }),
                openAiAgentTab: ({aiAgentId, name}, {addToContext = true} = {}) => {
                    let tabIdToReturn = '';

                    set((state) => {
                        const existing = state.openTabs.find(
                            (tab) => tab.kind === 'aiAgent' && tab.aiAgentId === aiAgentId
                        );

                        if (existing) {
                            tabIdToReturn = existing.id;

                            return {
                                ...state,
                                activeTabId: existing.id,
                                openTabs: state.openTabs.map((tab) =>
                                    tab.id === existing.id
                                        ? {
                                              ...tab,
                                              excludedFromContext: addToContext ? false : tab.excludedFromContext,
                                              name,
                                          }
                                        : tab
                                ),
                                rightPanelOpen: true,
                            };
                        }

                        const newTab: AiHubAiAgentTabI = {
                            ...(addToContext ? {} : {excludedFromContext: true}),
                            aiAgentId,
                            id: getRandomId(),
                            kind: 'aiAgent',
                            name,
                        };

                        tabIdToReturn = newTab.id;

                        return {
                            ...state,
                            activeTabId: newTab.id,
                            openTabs: [...state.openTabs, newTab],
                            rightPanelOpen: true,
                        };
                    });

                    return tabIdToReturn;
                },
                openCodeWorkflowTab: ({language, name, projectId}, {addToContext = true} = {}) => {
                    let tabIdToReturn = '';

                    set((state) => {
                        const existing = state.openTabs.find(
                            (tab) => tab.kind === 'codeWorkflow' && tab.projectId === projectId
                        );

                        if (existing) {
                            tabIdToReturn = existing.id;

                            return {
                                ...state,
                                activeTabId: existing.id,
                                openTabs: state.openTabs.map((tab) =>
                                    tab.id === existing.id && tab.kind === 'codeWorkflow'
                                        ? {
                                              ...tab,
                                              excludedFromContext: addToContext ? false : tab.excludedFromContext,
                                              language,
                                              name,
                                          }
                                        : tab
                                ),
                                rightPanelOpen: true,
                            };
                        }

                        const newTab: AiHubCodeWorkflowTabI = {
                            ...(addToContext ? {} : {excludedFromContext: true}),
                            id: getRandomId(),
                            kind: 'codeWorkflow',
                            language,
                            name,
                            projectId,
                        };

                        tabIdToReturn = newTab.id;

                        return {
                            ...state,
                            activeTabId: newTab.id,
                            openTabs: [...state.openTabs, newTab],
                            rightPanelOpen: true,
                        };
                    });

                    return tabIdToReturn;
                },
                openCustomComponentTab: ({customComponentId, name}, {addToContext = true} = {}) => {
                    let tabIdToReturn = '';

                    set((state) => {
                        const existing = state.openTabs.find(
                            (tab) => tab.kind === 'customComponent' && tab.customComponentId === customComponentId
                        );

                        if (existing) {
                            tabIdToReturn = existing.id;

                            return {
                                ...state,
                                activeTabId: existing.id,
                                openTabs: state.openTabs.map((tab) =>
                                    tab.id === existing.id
                                        ? {
                                              ...tab,
                                              excludedFromContext: addToContext ? false : tab.excludedFromContext,
                                              name,
                                          }
                                        : tab
                                ),
                                rightPanelOpen: true,
                            };
                        }

                        const newTab: AiHubCustomComponentTabI = {
                            ...(addToContext ? {} : {excludedFromContext: true}),
                            customComponentId,
                            id: getRandomId(),
                            kind: 'customComponent',
                            name,
                        };

                        tabIdToReturn = newTab.id;

                        return {
                            ...state,
                            activeTabId: newTab.id,
                            openTabs: [...state.openTabs, newTab],
                            rightPanelOpen: true,
                        };
                    });

                    return tabIdToReturn;
                },
                openDataTableTab: ({dataTableId, environmentId, name}, {addToContext = true} = {}) => {
                    let tabIdToReturn = '';

                    set((state) => {
                        const existing = state.openTabs.find(
                            (tab) => tab.kind === 'dataTable' && tab.dataTableId === dataTableId
                        );

                        if (existing) {
                            tabIdToReturn = existing.id;

                            return {
                                ...state,
                                activeTabId: existing.id,
                                openTabs: state.openTabs.map((tab) =>
                                    tab.id === existing.id && tab.kind === 'dataTable'
                                        ? {
                                              ...tab,
                                              environmentId,
                                              excludedFromContext: addToContext ? false : tab.excludedFromContext,
                                              name,
                                          }
                                        : tab
                                ),
                                rightPanelOpen: true,
                            };
                        }

                        const newTab: AiHubDataTableTabI = {
                            ...(addToContext ? {} : {excludedFromContext: true}),
                            dataTableId,
                            environmentId,
                            id: getRandomId(),
                            kind: 'dataTable',
                            name,
                        };

                        tabIdToReturn = newTab.id;

                        return {
                            ...state,
                            activeTabId: newTab.id,
                            openTabs: [...state.openTabs, newTab],
                            rightPanelOpen: true,
                        };
                    });

                    return tabIdToReturn;
                },
                openTabs: [],
                openWorkflowTab: ({name, projectId, projectWorkflowId, workflowId}, {addToContext = true} = {}) => {
                    let tabIdToReturn = '';

                    set((state) => {
                        const existing = state.openTabs.find(
                            (tab) => tab.kind === 'workflow' && tab.projectId === projectId
                        );

                        if (existing) {
                            tabIdToReturn = existing.id;

                            return {
                                ...state,
                                activeTabId: existing.id,
                                openTabs: state.openTabs.map((tab) =>
                                    tab.id === existing.id && tab.kind === 'workflow'
                                        ? {
                                              ...tab,
                                              excludedFromContext: addToContext ? false : tab.excludedFromContext,
                                              name,
                                              projectWorkflowId,
                                              workflowId,
                                          }
                                        : tab
                                ),
                                rightPanelOpen: true,
                            };
                        }

                        const newTab: AiHubWorkflowTabI = {
                            ...(addToContext ? {} : {excludedFromContext: true}),
                            id: getRandomId(),
                            kind: 'workflow',
                            name,
                            projectId,
                            projectWorkflowId,
                            workflowId,
                        };

                        tabIdToReturn = newTab.id;

                        return {
                            ...state,
                            activeTabId: newTab.id,
                            openTabs: [...state.openTabs, newTab],
                            rightPanelOpen: true,
                        };
                    });

                    return tabIdToReturn;
                },
                removeTabFromContext: (tabId) =>
                    set((state) => ({
                        ...state,
                        openTabs: state.openTabs.map((tab) =>
                            tab.id === tabId ? {...tab, excludedFromContext: true} : tab
                        ),
                    })),
                reset: () =>
                    set({
                        activeChatId: undefined,
                        activeTabId: undefined,
                        chatsSidebarPeeking: false,
                        openTabs: [],
                        rightPanelOpen: false,
                        snapshotsByChatId: {},
                    }),
                rightPanelOpen: false,
                setActiveChatId: (chatId) =>
                    set((state) => {
                        if (state.activeChatId === chatId) {
                            return state;
                        }

                        const nextSnapshots = {...state.snapshotsByChatId};

                        if (state.activeChatId != null) {
                            nextSnapshots[state.activeChatId] = {
                                activeTabId: state.activeTabId,
                                openTabs: state.openTabs,
                                rightPanelOpen: state.rightPanelOpen,
                            };
                        }

                        const restored = chatId != null ? nextSnapshots[chatId] : undefined;

                        const isHomeToChat = state.activeChatId == null && chatId != null;

                        if (restored == null && isHomeToChat) {
                            return {
                                ...state,
                                activeChatId: chatId,
                                rightPanelOpen: state.openTabs.length > 0 && state.rightPanelOpen,
                                snapshotsByChatId: nextSnapshots,
                            };
                        }

                        return {
                            ...state,
                            activeChatId: chatId,
                            activeTabId: restored?.activeTabId,
                            openTabs: restored?.openTabs ?? [],
                            rightPanelOpen: restored?.rightPanelOpen ?? false,
                            snapshotsByChatId: nextSnapshots,
                        };
                    }),
                setActiveTab: (tabId) =>
                    set((state) => {
                        if (!state.openTabs.some((tab) => tab.id === tabId)) {
                            return state;
                        }

                        return {...state, activeTabId: tabId};
                    }),
                setChatsSidebarCollapsed: (collapsed) =>
                    set((state) => ({...state, chatsSidebarCollapsed: collapsed, chatsSidebarPeeking: false})),
                setChatsSidebarPeeking: (peeking) => set((state) => ({...state, chatsSidebarPeeking: peeking})),
                setRightPanelOpen: (open) => set((state) => ({...state, rightPanelOpen: open})),
                snapshotsByChatId: {},
                updateCustomComponentTabId: (tabId, customComponentId) =>
                    set((state) => ({
                        ...state,
                        openTabs: state.openTabs.map((tab) =>
                            tab.id === tabId && tab.kind === 'customComponent' ? {...tab, customComponentId} : tab
                        ),
                    })),
            }),
            {
                name: 'bytechef.ai-hub.tabs',
                partialize: (state) => ({
                    activeChatId: state.activeChatId,
                    activeTabId: state.activeTabId,
                    chatsSidebarCollapsed: state.chatsSidebarCollapsed,
                    openTabs: state.openTabs,
                    rightPanelOpen: state.rightPanelOpen,
                    snapshotsByChatId: state.snapshotsByChatId,
                }),
            }
        )
    )
);

export const useAiHubTabsStore = aiHubTabsStore;
