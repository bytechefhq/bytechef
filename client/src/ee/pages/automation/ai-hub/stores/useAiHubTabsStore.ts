import {
    getAssetFileDraftKey,
    getCodeWorkflowDraftKey,
    getCustomComponentDraftKey,
} from '@/shared/stores/useSourceDraftStore';
import {getRandomId} from '@/shared/util/random-utils';
import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

export interface AiHubAiAgentTabI {
    aiAgentId: string;
    excludedFromContext?: boolean;
    id: string;
    kind: 'aiAgent';
    name: string;
    removedFromContext?: boolean;
}

export interface AiHubCodeWorkflowTabI {
    excludedFromContext?: boolean;
    id: string;
    kind: 'codeWorkflow';
    language: string;
    name: string;
    projectId: string;
    removedFromContext?: boolean;
}

export interface AiHubCustomComponentTabI {
    customComponentId: string;
    excludedFromContext?: boolean;
    id: string;
    kind: 'customComponent';
    name: string;
    removedFromContext?: boolean;
}

export interface AiHubDataTableTabI {
    dataTableId: string;
    environmentId: number;
    excludedFromContext?: boolean;
    id: string;
    kind: 'dataTable';
    name: string;
    removedFromContext?: boolean;
}

export type AiHubResourceTabKindType =
    | 'a2aServer'
    | 'apiCollection'
    | 'apiConnector'
    | 'byteChefApp'
    | 'componentRule'
    | 'dataSync'
    | 'file'
    | 'knowledgeBase'
    | 'mcpServer'
    | 'project'
    | 'projectDeployment'
    | 'workflowExecution';

export interface AiHubResourceTabI {
    excludedFromContext?: boolean;
    id: string;
    kind: AiHubResourceTabKindType;
    name: string;
    removedFromContext?: boolean;
    resourceId: string;
}

export interface AiHubWorkflowTabI {
    excludedFromContext?: boolean;
    id: string;
    kind: 'workflow';
    name: string;
    projectId: string;
    projectWorkflowId: number;
    removedFromContext?: boolean;
    workflowId: string;
}

export type AiHubTabType =
    | AiHubAiAgentTabI
    | AiHubCodeWorkflowTabI
    | AiHubCustomComponentTabI
    | AiHubDataTableTabI
    | AiHubResourceTabI
    | AiHubWorkflowTabI;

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

export interface OpenResourceTabArgsI {
    kind: AiHubResourceTabKindType;
    name: string;
    resourceId: string;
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

export function isTabVisibleToAgent(tab: AiHubTabType, rightPanelOpen: boolean): boolean {
    return isTabInContext(tab) || (rightPanelOpen && tab.removedFromContext !== true);
}

export function getActiveAppId({
    activeTabId,
    openTabs,
    rightPanelOpen,
}: Pick<AiHubTabsStateI, 'activeTabId' | 'openTabs' | 'rightPanelOpen'>): string | undefined {
    const activeTab = openTabs.find((tab) => tab.id === activeTabId);

    return activeTab?.kind === 'byteChefApp' && isTabVisibleToAgent(activeTab, rightPanelOpen)
        ? activeTab.resourceId
        : undefined;
}

export function getTabDraftKey(tab: AiHubTabType): string | undefined {
    if (tab.kind === 'codeWorkflow') {
        return getCodeWorkflowDraftKey(tab.projectId);
    }

    if (tab.kind === 'customComponent') {
        return getCustomComponentDraftKey(tab.customComponentId);
    }

    if (tab.kind === 'file') {
        return getAssetFileDraftKey(tab.resourceId);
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
        default:
            return tab.resourceId;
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
    clearContext: () => void;
    closeTab: (tabId: string) => void;
    openAiAgentTab: (aiAgent: OpenAiAgentTabArgsI, options?: OpenTabOptionsI) => string;
    openCodeWorkflowTab: (codeWorkflow: OpenCodeWorkflowTabArgsI, options?: OpenTabOptionsI) => string;
    openCustomComponentTab: (customComponent: OpenCustomComponentTabArgsI, options?: OpenTabOptionsI) => string;
    openDataTableTab: (dataTable: OpenDataTableTabArgsI, options?: OpenTabOptionsI) => string;
    openResourceTab: (resource: OpenResourceTabArgsI, options?: OpenTabOptionsI) => string;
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

type AiHubTabValuesType<TabType extends AiHubTabType = AiHubTabType> = TabType extends AiHubTabType
    ? Omit<TabType, 'excludedFromContext' | 'id' | 'removedFromContext'>
    : never;

const openTab = (
    set: (update: (state: AiHubTabsStateI) => Partial<AiHubTabsStateI>) => void,
    isSameTab: (tab: AiHubTabType) => boolean,
    tabValues: AiHubTabValuesType,
    {addToContext = true}: OpenTabOptionsI = {}
): string => {
    let tabId = '';

    set((state) => {
        const existingTab = state.openTabs.find(isSameTab);

        if (existingTab) {
            tabId = existingTab.id;

            return {
                activeTabId: tabId,
                openTabs: state.openTabs.map((tab) =>
                    tab.id === tabId
                        ? ({
                              ...tab,
                              ...tabValues,
                              excludedFromContext: addToContext ? false : tab.excludedFromContext,
                              removedFromContext: addToContext ? false : tab.removedFromContext,
                          } as AiHubTabType)
                        : tab
                ),
                rightPanelOpen: true,
            };
        }

        tabId = getRandomId();

        return {
            activeTabId: tabId,
            openTabs: [
                ...state.openTabs,
                {...(addToContext ? {} : {excludedFromContext: true}), ...tabValues, id: tabId} as AiHubTabType,
            ],
            rightPanelOpen: true,
        };
    });

    return tabId;
};

export const aiHubTabsStore = create<AiHubTabsStateI>()(
    devtools(
        persist(
            (set) => ({
                activeChatId: undefined,
                activeTabId: undefined,
                chatsSidebarCollapsed: false,
                chatsSidebarPeeking: false,
                clearContext: () =>
                    set((state) => ({
                        ...state,
                        openTabs: state.openTabs.map((tab) => ({...tab, excludedFromContext: true})),
                    })),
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
                openAiAgentTab: ({aiAgentId, name}, options) =>
                    openTab(
                        set,
                        (tab) => tab.kind === 'aiAgent' && tab.aiAgentId === aiAgentId,
                        {aiAgentId, kind: 'aiAgent', name},
                        options
                    ),
                openCodeWorkflowTab: ({language, name, projectId}, options) =>
                    openTab(
                        set,
                        (tab) => tab.kind === 'codeWorkflow' && tab.projectId === projectId,
                        {kind: 'codeWorkflow', language, name, projectId},
                        options
                    ),
                openCustomComponentTab: ({customComponentId, name}, options) =>
                    openTab(
                        set,
                        (tab) => tab.kind === 'customComponent' && tab.customComponentId === customComponentId,
                        {customComponentId, kind: 'customComponent', name},
                        options
                    ),
                openDataTableTab: ({dataTableId, environmentId, name}, options) =>
                    openTab(
                        set,
                        (tab) => tab.kind === 'dataTable' && tab.dataTableId === dataTableId,
                        {dataTableId, environmentId, kind: 'dataTable', name},
                        options
                    ),
                openResourceTab: ({kind, name, resourceId}, options) =>
                    openTab(
                        set,
                        (tab) => tab.kind === kind && getTabResourceId(tab) === resourceId,
                        {kind, name, resourceId},
                        options
                    ),
                openTabs: [],
                openWorkflowTab: ({name, projectId, projectWorkflowId, workflowId}, options) =>
                    openTab(
                        set,
                        (tab) => tab.kind === 'workflow' && tab.projectId === projectId,
                        {kind: 'workflow', name, projectId, projectWorkflowId, workflowId},
                        options
                    ),
                removeTabFromContext: (tabId) =>
                    set((state) => ({
                        ...state,
                        openTabs: state.openTabs.map((tab) =>
                            tab.id === tabId ? {...tab, excludedFromContext: true, removedFromContext: true} : tab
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
