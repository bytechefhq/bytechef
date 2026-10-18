import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {aiHubChatsStore} from '../../chats/stores/useAiHubChatsStore';
import {aiHubStore} from '../../stores/useAiHubStore';
import {aiHubTabsStore} from '../../stores/useAiHubTabsStore';
import {useResetAiHubOnScopeChange} from '../useResetAiHubOnScopeChange';

const hoisted = vi.hoisted(() => ({
    navigate: vi.fn(),
}));

vi.mock('react-router-dom', () => ({
    useNavigate: () => hoisted.navigate,
}));

const WORKFLOW = {name: 'Workflow', projectId: '1', projectWorkflowId: 2, workflowId: 'wf-1'};

describe('useResetAiHubOnScopeChange', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        useWorkspaceStore.setState({currentWorkspaceId: 1});
        environmentStore.setState({currentEnvironmentId: 1});

        aiHubTabsStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubStore.setState({messages: []});
    });

    it('does not reset on the initial mount', () => {
        aiHubTabsStore.getState().openWorkflowTab(WORKFLOW);
        aiHubChatsStore.getState().setCurrentChatId(5);

        renderHook(() => useResetAiHubOnScopeChange());

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(1);
        expect(aiHubChatsStore.getState().currentChatId).toBe(5);
        expect(hoisted.navigate).not.toHaveBeenCalled();
    });

    it('does not reset when a rerender leaves the scope unchanged', () => {
        const {rerender} = renderHook(() => useResetAiHubOnScopeChange());

        aiHubChatsStore.getState().setCurrentChatId(5);

        rerender();

        expect(aiHubChatsStore.getState().currentChatId).toBe(5);
        expect(hoisted.navigate).not.toHaveBeenCalled();
    });

    it('clears the active chat but keeps the tabs and routes home when the environment changes', () => {
        renderHook(() => useResetAiHubOnScopeChange());

        aiHubTabsStore.getState().openWorkflowTab(WORKFLOW);
        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubStore.setState({messages: [{content: 'hi', role: 'user'}]});

        const previousChatId = aiHubStore.getState().chatId;

        act(() => {
            environmentStore.setState({currentEnvironmentId: 2});
        });

        expect(aiHubChatsStore.getState().currentChatId).toBeUndefined();
        expect(aiHubTabsStore.getState().openTabs).toHaveLength(1);
        expect(aiHubStore.getState().messages).toEqual([]);
        expect(aiHubStore.getState().chatId).not.toBe(previousChatId);
        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/ai-hub');
    });

    it('resets the hub stores and routes home when the workspace changes', () => {
        renderHook(() => useResetAiHubOnScopeChange());

        aiHubTabsStore.getState().openWorkflowTab(WORKFLOW);
        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubStore.setState({messages: [{content: 'hi', role: 'user'}]});
        aiChatRetryableErrorStore.getState().setError({errorMessage: 'x', lastUserMessage: 'y', toolName: 'z'});

        const previousChatId = aiHubStore.getState().chatId;

        act(() => {
            useWorkspaceStore.setState({currentWorkspaceId: 2});
        });

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
        expect(aiHubChatsStore.getState().currentChatId).toBeUndefined();
        expect(aiHubStore.getState().messages).toEqual([]);
        expect(aiHubStore.getState().chatId).not.toBe(previousChatId);
        expect(aiChatRetryableErrorStore.getState().currentError).toBeUndefined();
        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/ai-hub');
    });
});
