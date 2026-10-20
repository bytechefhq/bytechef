import {AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {AiHubChatKind, AiHubChatStatus} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {ReactNode, createElement} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {cancelAiHubRunMock, currentWorkspaceIdRef, deleteChatMock, navigateMock, updateChatMock} = vi.hoisted(() => ({
    cancelAiHubRunMock: vi.fn(),
    currentWorkspaceIdRef: {current: 3 as number | undefined},
    deleteChatMock: vi.fn(),
    navigateMock: vi.fn(),
    updateChatMock: vi.fn(),
}));

vi.mock('react-router-dom', () => ({
    useNavigate: () => navigateMock,
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number | undefined}) => unknown) =>
        selector({currentWorkspaceId: currentWorkspaceIdRef.current}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useCancelAiHubRunMutation: () => ({mutate: cancelAiHubRunMock}),
    useDeleteAiHubChatMutation: () => ({mutate: deleteChatMock}),
    useUpdateAiHubChatMutation: () => ({mutate: updateChatMock}),
}));

const {useAiHubChatActions} = await import('../useAiHubChatActions');

const CHAT: AiHubChatI = {
    id: 7,
    isOwner: true,
    kind: AiHubChatKind.Standard,
    lastPreview: null,
    status: AiHubChatStatus.Active,
    threadId: 'thread-7',
    title: 'Old title',
};

const wrapper = ({children}: {children: ReactNode}) =>
    createElement(QueryClientProvider, {client: new QueryClient()}, children);

const renderActions = () => renderHook(() => useAiHubChatActions(), {wrapper});

describe('useAiHubChatActions', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        currentWorkspaceIdRef.current = 3;

        aiHubChatsStore.setState({chatActivity: {}, currentChatId: 7});
        aiHubRunStateStore.setState({runIdByChat: {}, runningByChat: {}});
        aiHubStore.setState({chatId: 'thread-7', messages: [{content: 'hi', role: 'user'}]});
    });

    it('archives a chat and leaves it when it is the current one', () => {
        const {result} = renderActions();

        act(() => {
            result.current.archiveChat(CHAT);
        });

        expect(updateChatMock).toHaveBeenCalledWith({
            input: {id: '7', status: AiHubChatStatus.Archived, workspaceId: '3'},
        });
        expect(aiHubChatsStore.getState().currentChatId).toBeUndefined();
        expect(aiHubStore.getState().messages).toEqual([]);
        expect(aiHubStore.getState().chatId).not.toBe('thread-7');
        expect(navigateMock).toHaveBeenCalledWith('/automation/ai-hub');
    });

    it('archives another chat without leaving the current one', () => {
        aiHubChatsStore.setState({currentChatId: 9});

        const {result} = renderActions();

        act(() => {
            result.current.archiveChat(CHAT);
        });

        expect(updateChatMock).toHaveBeenCalledWith({
            input: {id: '7', status: AiHubChatStatus.Archived, workspaceId: '3'},
        });
        expect(aiHubChatsStore.getState().currentChatId).toBe(9);
        expect(aiHubStore.getState().messages).toEqual([{content: 'hi', role: 'user'}]);
        expect(aiHubStore.getState().chatId).toBe('thread-7');
        expect(navigateMock).not.toHaveBeenCalled();
    });

    it('sends no chat mutation while the workspace id is unset', () => {
        currentWorkspaceIdRef.current = undefined;

        const {result} = renderActions();

        act(() => {
            result.current.archiveChat(CHAT);
            result.current.unarchiveChat(CHAT);
            result.current.requestRename(CHAT);
        });

        act(() => {
            result.current.submitRename('New title');
            result.current.requestDelete(CHAT);
        });

        act(() => {
            result.current.confirmDelete();
        });

        expect(updateChatMock).not.toHaveBeenCalled();
        expect(deleteChatMock).not.toHaveBeenCalled();
    });

    it('unarchives a chat', () => {
        const {result} = renderActions();

        act(() => {
            result.current.unarchiveChat({...CHAT, status: AiHubChatStatus.Archived});
        });

        expect(updateChatMock).toHaveBeenCalledWith({
            input: {id: '7', status: AiHubChatStatus.Active, workspaceId: '3'},
        });
    });

    it('renames with the trimmed title and skips an unchanged one', () => {
        const {result} = renderActions();

        act(() => {
            result.current.requestRename(CHAT);
        });

        act(() => {
            result.current.submitRename('  Old title  ');
        });

        expect(updateChatMock).not.toHaveBeenCalled();
        expect(result.current.renameTarget).toBeNull();

        act(() => {
            result.current.requestRename(CHAT);
        });

        act(() => {
            result.current.submitRename('  New title ');
        });

        expect(updateChatMock).toHaveBeenCalledWith({input: {id: '7', title: 'New title', workspaceId: '3'}});
    });

    it('cancels a running turn, deletes the chat and returns home when the current chat is deleted', () => {
        aiHubRunStateStore.setState({runIdByChat: {'thread-7': 'run-1'}, runningByChat: {'thread-7': true}});

        const {result} = renderActions();

        act(() => {
            result.current.requestDelete(CHAT);
        });

        act(() => {
            result.current.confirmDelete();
        });

        expect(cancelAiHubRunMock).toHaveBeenCalledWith({id: '7', runId: 'run-1', workspaceId: '3'});
        expect(aiHubRunStateStore.getState().runningByChat['thread-7']).toBeFalsy();
        expect(deleteChatMock).toHaveBeenCalledWith({id: '7', workspaceId: '3'});
        expect(aiHubChatsStore.getState().currentChatId).toBeUndefined();
        expect(aiHubStore.getState().messages).toEqual([]);
        expect(aiHubStore.getState().chatId).not.toBe('thread-7');
        expect(navigateMock).toHaveBeenCalledWith('/automation/ai-hub');
        expect(result.current.deleteTarget).toBeNull();
    });

    it('does not cancel anything when the deleted chat is idle', () => {
        aiHubChatsStore.setState({currentChatId: 9});

        const {result} = renderActions();

        act(() => {
            result.current.requestDelete(CHAT);
        });

        act(() => {
            result.current.confirmDelete();
        });

        expect(cancelAiHubRunMock).not.toHaveBeenCalled();
        expect(deleteChatMock).toHaveBeenCalled();
        expect(navigateMock).not.toHaveBeenCalled();
        expect(aiHubChatsStore.getState().currentChatId).toBe(9);
    });
});
