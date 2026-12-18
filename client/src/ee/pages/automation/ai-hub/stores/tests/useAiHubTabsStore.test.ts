import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

import {
    aiHubTabsStore,
    getTabResourceId,
    isTabInContext,
    isTabVisibleToAgent,
    useAiHubTabsStore,
} from '../useAiHubTabsStore';

const AI_AGENT_ONE = {aiAgentId: '42', name: 'Support Agent'};

const DATA_TABLE_ONE = {dataTableId: '5', environmentId: 1, name: 'orders'};

const WORKFLOW_ONE = {name: 'My Workflow', projectId: 'proj-1', projectWorkflowId: 10, workflowId: 'wf-1'};
const WORKFLOW_TWO = {name: 'Other Workflow', projectId: 'proj-1', projectWorkflowId: 11, workflowId: 'wf-2'};
const WORKFLOW_THREE = {name: 'Third Workflow', projectId: 'proj-2', projectWorkflowId: 21, workflowId: 'wf-3'};

describe('useAiHubTabsStore', () => {
    beforeEach(() => {
        aiHubTabsStore.setState({
            activeChatId: undefined,
            activeTabId: undefined,
            chatsSidebarCollapsed: true,
            openTabs: [],
            rightPanelOpen: false,
            snapshotsByChatId: {},
        });
    });

    it('opens a workflow tab with the correct fields', () => {
        const {result} = renderHook(() => useAiHubTabsStore());

        let tabId = '';

        act(() => {
            tabId = result.current.openWorkflowTab(WORKFLOW_ONE);
        });

        expect(result.current.openTabs).toHaveLength(1);

        const tab = result.current.openTabs[0]!;

        expect(tab).toMatchObject({...WORKFLOW_ONE, id: tabId});
        expect(result.current.activeTabId).toBe(tabId);
        expect(result.current.rightPanelOpen).toBe(true);
    });

    it('focuses the existing tab when the same workflow is opened a second time', () => {
        const {result} = renderHook(() => useAiHubTabsStore());

        let firstTabId = '';
        let secondTabId = '';

        act(() => {
            firstTabId = result.current.openWorkflowTab(WORKFLOW_ONE);
            result.current.openWorkflowTab(WORKFLOW_THREE);
        });

        expect(result.current.activeTabId).not.toBe(firstTabId);

        act(() => {
            secondTabId = result.current.openWorkflowTab(WORKFLOW_ONE);
        });

        expect(secondTabId).toBe(firstTabId);
        expect(result.current.openTabs).toHaveLength(2);
        expect(result.current.activeTabId).toBe(firstTabId);
    });

    it('re-points the existing project-scoped workflow tab when another workflow of the same project opens', () => {
        const {result} = renderHook(() => useAiHubTabsStore());

        let firstTabId = '';

        act(() => {
            firstTabId = result.current.openWorkflowTab(WORKFLOW_ONE);
            result.current.openWorkflowTab(WORKFLOW_TWO);
        });

        expect(result.current.openTabs).toHaveLength(1);
        expect(result.current.activeTabId).toBe(firstTabId);
        expect(result.current.openTabs[0]).toMatchObject({...WORKFLOW_TWO, id: firstTabId});
    });

    it('opens separate tabs for workflows from different projects', () => {
        aiHubTabsStore.getState().openWorkflowTab(WORKFLOW_ONE);
        aiHubTabsStore.getState().openWorkflowTab(WORKFLOW_THREE);

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(2);
    });

    it('opens a workflow tab outside the chat context when asked not to add it', () => {
        act(() => {
            aiHubTabsStore.getState().openWorkflowTab(WORKFLOW_ONE, {addToContext: false});
        });

        expect(aiHubTabsStore.getState().openTabs[0]?.excludedFromContext).toBe(true);
    });

    it('keeps a reopened workflow tab in the context when it was already there', () => {
        act(() => {
            aiHubTabsStore.getState().openWorkflowTab(WORKFLOW_ONE);
            aiHubTabsStore.getState().openWorkflowTab(WORKFLOW_ONE, {addToContext: false});
        });

        expect(aiHubTabsStore.getState().openTabs[0]?.excludedFromContext).not.toBe(true);
    });

    it('removes a tab and picks the neighboring tab as active', () => {
        const {result} = renderHook(() => useAiHubTabsStore());

        let firstTabId = '';
        let secondTabId = '';
        let thirdTabId = '';

        act(() => {
            firstTabId = result.current.openWorkflowTab({...WORKFLOW_ONE, projectId: 'p-1'});
            secondTabId = result.current.openWorkflowTab({...WORKFLOW_ONE, projectId: 'p-2'});
            thirdTabId = result.current.openWorkflowTab({...WORKFLOW_ONE, projectId: 'p-3'});
            result.current.setActiveTab(secondTabId);
        });

        act(() => {
            result.current.closeTab(secondTabId);
        });

        expect(result.current.openTabs.map((tab) => tab.id)).toEqual([firstTabId, thirdTabId]);
        expect(result.current.activeTabId).toBe(thirdTabId);
    });

    it('clears activeTabId when the last tab is closed', () => {
        const {result} = renderHook(() => useAiHubTabsStore());

        let tabId = '';

        act(() => {
            tabId = result.current.openWorkflowTab(WORKFLOW_ONE);
        });

        act(() => {
            result.current.closeTab(tabId);
        });

        expect(result.current.openTabs).toHaveLength(0);
        expect(result.current.activeTabId).toBeUndefined();
        expect(result.current.rightPanelOpen).toBe(true);
    });

    it('ignores setActiveTab for an unknown tab id', () => {
        const {result} = renderHook(() => useAiHubTabsStore());

        let tabId = '';

        act(() => {
            tabId = result.current.openWorkflowTab(WORKFLOW_ONE);
            result.current.setActiveTab('missing');
        });

        expect(result.current.activeTabId).toBe(tabId);
    });

    it('opens an AI Agent tab beside a workflow tab', () => {
        let aiAgentTabId = '';

        act(() => {
            aiHubTabsStore.getState().openWorkflowTab(WORKFLOW_ONE);

            aiAgentTabId = aiHubTabsStore.getState().openAiAgentTab(AI_AGENT_ONE);
        });

        const {activeTabId, openTabs, rightPanelOpen} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(2);
        expect(openTabs.find((openTab) => openTab.id === aiAgentTabId)).toMatchObject({
            ...AI_AGENT_ONE,
            kind: 'aiAgent',
        });
        expect(activeTabId).toBe(aiAgentTabId);
        expect(rightPanelOpen).toBe(true);
    });

    it('focuses and renames the existing tab when the same AI Agent is opened again', () => {
        let firstTabId = '';
        let secondTabId = '';

        act(() => {
            firstTabId = aiHubTabsStore.getState().openAiAgentTab(AI_AGENT_ONE);

            aiHubTabsStore.getState().openWorkflowTab(WORKFLOW_ONE);

            secondTabId = aiHubTabsStore.getState().openAiAgentTab({...AI_AGENT_ONE, name: 'Renamed Agent'});
        });

        const {activeTabId, openTabs} = aiHubTabsStore.getState();

        expect(secondTabId).toBe(firstTabId);
        expect(openTabs).toHaveLength(2);
        expect(activeTabId).toBe(firstTabId);
        expect(openTabs.find((openTab) => openTab.id === firstTabId)?.name).toBe('Renamed Agent');
    });

    it('opens an AI Agent tab outside the chat context when asked not to add it', () => {
        act(() => {
            aiHubTabsStore.getState().openAiAgentTab(AI_AGENT_ONE, {addToContext: false});
        });

        expect(aiHubTabsStore.getState().openTabs[0]?.excludedFromContext).toBe(true);
    });

    it('keeps a reopened AI Agent tab in the context when it was already there', () => {
        act(() => {
            aiHubTabsStore.getState().openAiAgentTab(AI_AGENT_ONE);
            aiHubTabsStore.getState().openAiAgentTab(AI_AGENT_ONE, {addToContext: false});
        });

        expect(aiHubTabsStore.getState().openTabs[0]?.excludedFromContext).not.toBe(true);
    });

    it('opens a resource tab per kind and id, and renames it when opened again', () => {
        const {openResourceTab} = aiHubTabsStore.getState();

        const fileTabId = openResourceTab({kind: 'file', name: 'report.md', resourceId: '9'});
        const deploymentTabId = openResourceTab({kind: 'projectDeployment', name: 'Orders', resourceId: '9'});
        const reopenedFileTabId = openResourceTab({kind: 'file', name: 'renamed.md', resourceId: '9'});

        const {activeTabId, openTabs, rightPanelOpen} = aiHubTabsStore.getState();

        expect(deploymentTabId).not.toBe(fileTabId);
        expect(reopenedFileTabId).toBe(fileTabId);
        expect(openTabs).toHaveLength(2);
        expect(openTabs[0]).toMatchObject({kind: 'file', name: 'renamed.md', resourceId: '9'});
        expect(getTabResourceId(openTabs[0]!)).toBe('9');
        expect(activeTabId).toBe(fileTabId);
        expect(rightPanelOpen).toBe(true);
    });

    it('opens a resource tab outside the context, then adds it when it is picked', () => {
        const {openResourceTab} = aiHubTabsStore.getState();

        openResourceTab({kind: 'knowledgeBase', name: 'Handbook', resourceId: '7'}, {addToContext: false});

        expect(aiHubTabsStore.getState().openTabs[0]?.excludedFromContext).toBe(true);

        openResourceTab({kind: 'knowledgeBase', name: 'Handbook', resourceId: '7'});

        expect(aiHubTabsStore.getState().openTabs[0]?.excludedFromContext).toBe(false);
    });

    it('opens a custom component tab and dedups it by customComponentId', () => {
        let firstTabId = '';
        let secondTabId = '';

        act(() => {
            firstTabId = aiHubTabsStore
                .getState()
                .openCustomComponentTab({customComponentId: 'cc-1', name: 'My Component'});

            secondTabId = aiHubTabsStore
                .getState()
                .openCustomComponentTab({customComponentId: 'cc-1', name: 'Renamed Component'});
        });

        const {activeTabId, openTabs, rightPanelOpen} = aiHubTabsStore.getState();

        expect(secondTabId).toBe(firstTabId);
        expect(openTabs).toHaveLength(1);
        expect(openTabs[0]).toMatchObject({
            customComponentId: 'cc-1',
            kind: 'customComponent',
            name: 'Renamed Component',
        });
        expect(getTabResourceId(openTabs[0]!)).toBe('cc-1');
        expect(activeTabId).toBe(firstTabId);
        expect(rightPanelOpen).toBe(true);
    });

    it('points a custom component tab at a new component id and keeps the tab active', () => {
        let tabId = '';

        act(() => {
            tabId = aiHubTabsStore.getState().openCustomComponentTab({customComponentId: 'cc-1', name: 'My Component'});

            aiHubTabsStore.getState().updateCustomComponentTabId(tabId, 'cc-2');
        });

        const {activeTabId, openTabs} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(1);
        expect(openTabs[0]).toMatchObject({customComponentId: 'cc-2', id: tabId, kind: 'customComponent'});
        expect(activeTabId).toBe(tabId);
    });

    it('opens a code workflow tab and dedups it by projectId', () => {
        let firstTabId = '';
        let secondTabId = '';

        act(() => {
            firstTabId = aiHubTabsStore
                .getState()
                .openCodeWorkflowTab({language: 'PYTHON', name: 'My Code Workflow', projectId: '11'});

            secondTabId = aiHubTabsStore
                .getState()
                .openCodeWorkflowTab({language: 'JAVASCRIPT', name: 'My Code Workflow', projectId: '11'});
        });

        const {openTabs} = aiHubTabsStore.getState();

        expect(secondTabId).toBe(firstTabId);
        expect(openTabs).toHaveLength(1);
        expect(openTabs[0]).toMatchObject({kind: 'codeWorkflow', language: 'JAVASCRIPT', projectId: '11'});
        expect(getTabResourceId(openTabs[0]!)).toBe('11');
    });

    it('opens a data table tab and focuses it again when the same table is opened twice', () => {
        let firstTabId = '';
        let secondTabId = '';

        act(() => {
            firstTabId = aiHubTabsStore.getState().openDataTableTab(DATA_TABLE_ONE);

            aiHubTabsStore.getState().openWorkflowTab(WORKFLOW_ONE);

            secondTabId = aiHubTabsStore.getState().openDataTableTab({...DATA_TABLE_ONE, name: 'orders_renamed'});
        });

        const {activeTabId, openTabs, rightPanelOpen} = aiHubTabsStore.getState();

        expect(secondTabId).toBe(firstTabId);
        expect(openTabs).toHaveLength(2);
        expect(activeTabId).toBe(firstTabId);
        expect(rightPanelOpen).toBe(true);
        expect(openTabs.find((openTab) => openTab.id === firstTabId)).toMatchObject({
            dataTableId: '5',
            environmentId: 1,
            kind: 'dataTable',
            name: 'orders_renamed',
        });
        expect(getTabResourceId(openTabs[0]!)).toBe('5');
    });

    it('opens a data table tab outside the chat context when asked not to add it', () => {
        act(() => {
            aiHubTabsStore.getState().openDataTableTab(DATA_TABLE_ONE, {addToContext: false});
        });

        expect(aiHubTabsStore.getState().openTabs[0]?.excludedFromContext).toBe(true);
    });

    it('opens custom component and code workflow tabs outside the chat context when asked not to add them', () => {
        act(() => {
            aiHubTabsStore
                .getState()
                .openCustomComponentTab({customComponentId: 'cc-1', name: 'My Component'}, {addToContext: false});
            aiHubTabsStore
                .getState()
                .openCodeWorkflowTab({language: 'python', name: 'Script', projectId: 'p-1'}, {addToContext: false});
        });

        expect(aiHubTabsStore.getState().openTabs.map((tab) => tab.excludedFromContext)).toEqual([true, true]);
    });

    it('keeps a tab visible to the agent after the context is cleared, while the panel is open', () => {
        act(() => {
            aiHubTabsStore.getState().openDataTableTab(DATA_TABLE_ONE);
            aiHubTabsStore.getState().clearContext();
        });

        const tab = aiHubTabsStore.getState().openTabs[0]!;

        expect(isTabInContext(tab)).toBe(false);
        expect(isTabVisibleToAgent(tab, true)).toBe(true);
        expect(isTabVisibleToAgent(tab, false)).toBe(false);
    });

    it('hides a tab the user removed from the agent until it is added again', () => {
        act(() => {
            const tabId = aiHubTabsStore.getState().openDataTableTab(DATA_TABLE_ONE);

            aiHubTabsStore.getState().removeTabFromContext(tabId);
            aiHubTabsStore.getState().clearContext();
        });

        expect(isTabVisibleToAgent(aiHubTabsStore.getState().openTabs[0]!, true)).toBe(false);

        act(() => {
            aiHubTabsStore.getState().openDataTableTab(DATA_TABLE_ONE);
        });

        expect(isTabVisibleToAgent(aiHubTabsStore.getState().openTabs[0]!, true)).toBe(true);
    });

    describe('setActiveChatId home to chat hand-off', () => {
        it('inherits the open tabs and rightPanelOpen from home view when first chat is created', () => {
            const {result} = renderHook(() => useAiHubTabsStore());

            act(() => {
                result.current.openWorkflowTab(WORKFLOW_ONE);
            });

            expect(result.current.activeChatId).toBeUndefined();
            expect(result.current.rightPanelOpen).toBe(true);

            act(() => {
                result.current.setActiveChatId(1);
            });

            expect(result.current.activeChatId).toBe(1);
            expect(result.current.openTabs).toHaveLength(1);
            expect(result.current.rightPanelOpen).toBe(true);
        });

        it('keeps every tab opened on the home view, with the active tab unchanged', () => {
            const {result} = renderHook(() => useAiHubTabsStore());

            let firstTabId = '';

            act(() => {
                firstTabId = result.current.openWorkflowTab(WORKFLOW_ONE);

                result.current.openWorkflowTab(WORKFLOW_THREE);
                result.current.setActiveTab(firstTabId);
            });

            act(() => {
                result.current.setActiveChatId(1);
            });

            expect(result.current.openTabs.map((tab) => getTabResourceId(tab))).toEqual(['wf-1', 'wf-3']);
            expect(result.current.activeTabId).toBe(firstTabId);
            expect(result.current.rightPanelOpen).toBe(true);
        });

        it('carries a closed resource panel through the hand-off', () => {
            const {result} = renderHook(() => useAiHubTabsStore());

            act(() => {
                result.current.openWorkflowTab(WORKFLOW_ONE);
                result.current.setRightPanelOpen(false);
            });

            act(() => {
                result.current.setActiveChatId(1);
            });

            expect(result.current.openTabs).toHaveLength(1);
            expect(result.current.rightPanelOpen).toBe(false);
        });

        it('does not filter a restored snapshot on a chat to chat switch', () => {
            const {result} = renderHook(() => useAiHubTabsStore());

            act(() => {
                result.current.setActiveChatId(1);

                result.current.openWorkflowTab(WORKFLOW_ONE);
            });

            act(() => {
                result.current.setActiveChatId(2);
            });

            expect(result.current.openTabs).toHaveLength(0);

            act(() => {
                result.current.setActiveChatId(1);
            });

            expect(result.current.openTabs).toHaveLength(1);
        });

        it('restores the right panel per chat on switch (closed for chats with no snapshot)', () => {
            const {result} = renderHook(() => useAiHubTabsStore());

            act(() => {
                result.current.setActiveChatId(1);
                result.current.openWorkflowTab(WORKFLOW_ONE);
            });

            expect(result.current.rightPanelOpen).toBe(true);

            act(() => {
                result.current.setActiveChatId(2);
            });

            expect(result.current.openTabs).toHaveLength(0);
            expect(result.current.rightPanelOpen).toBe(false);

            act(() => {
                result.current.setActiveChatId(1);
            });

            expect(result.current.openTabs).toHaveLength(1);
            expect(result.current.rightPanelOpen).toBe(true);
        });
    });

    describe('chatsSidebarCollapsed', () => {
        it('starts open (not collapsed), like the sidebar on every other page', () => {
            expect(aiHubTabsStore.getInitialState().chatsSidebarCollapsed).toBe(false);
        });

        it('remembers the hidden flag across reloads', () => {
            act(() => {
                aiHubTabsStore.getState().setChatsSidebarCollapsed(true);
            });

            const persisted = JSON.parse(localStorage.getItem('bytechef.ai-hub.tabs') ?? '{}');

            expect(persisted.state.chatsSidebarCollapsed).toBe(true);
        });

        it('keeps the hidden flag when the hub resets on a workspace or environment change', () => {
            aiHubTabsStore.setState({chatsSidebarCollapsed: true, chatsSidebarPeeking: true});

            aiHubTabsStore.getState().reset();

            expect(aiHubTabsStore.getState().chatsSidebarCollapsed).toBe(true);
            expect(aiHubTabsStore.getState().chatsSidebarPeeking).toBe(false);
        });

        it('setChatsSidebarCollapsed toggles the hidden flag', () => {
            const {result} = renderHook(() => useAiHubTabsStore());

            act(() => {
                result.current.setChatsSidebarCollapsed(false);
            });

            expect(result.current.chatsSidebarCollapsed).toBe(false);

            act(() => {
                result.current.setChatsSidebarCollapsed(true);
            });

            expect(result.current.chatsSidebarCollapsed).toBe(true);
        });

        it('opening or closing the resource panel leaves the sidebar state alone', () => {
            const {result} = renderHook(() => useAiHubTabsStore());

            act(() => {
                result.current.setChatsSidebarCollapsed(false);
                result.current.setRightPanelOpen(true);
            });

            expect(result.current.chatsSidebarCollapsed).toBe(false);

            act(() => {
                result.current.setChatsSidebarCollapsed(true);
                result.current.setRightPanelOpen(false);
            });

            expect(result.current.chatsSidebarCollapsed).toBe(true);
        });

        it('switching chats leaves the sidebar state alone', () => {
            const {result} = renderHook(() => useAiHubTabsStore());

            act(() => {
                result.current.setActiveChatId(1);
                result.current.setChatsSidebarCollapsed(true);
            });

            act(() => {
                result.current.setActiveChatId(2);
            });

            expect(result.current.chatsSidebarCollapsed).toBe(true);
        });
    });
});
