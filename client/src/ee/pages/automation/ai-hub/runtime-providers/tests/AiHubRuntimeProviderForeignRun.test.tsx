import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {openSharedChat} from '@/ee/pages/automation/ai-hub/chats/tests/sharedChatFixture';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {EventType} from '@ag-ui/core';
import {ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

const {resolveToolApprovalMock, showChatMock} = vi.hoisted(() => ({
    resolveToolApprovalMock: vi.fn(),
    showChatMock: vi.fn(),
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: vi.fn()}}})),
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useSwitchChat', () => ({showChat: showChatMock}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useResolveAiHubToolApprovalMutation: () => ({mutateAsync: resolveToolApprovalMock}),
}));

vi.mock('sonner', () => ({toast: {error: vi.fn(), info: vi.fn()}}));

class FakeEventSource {
    static instances: FakeEventSource[] = [];

    onerror: ((event: Event) => void) | null = null;
    onmessage: ((event: MessageEvent) => void) | null = null;

    constructor(public url: string) {
        FakeEventSource.instances.push(this);
    }

    close() {}
}

const RUN_ID = 'run-1';

const OPEN_WORKFLOW_CHAT_RESULT = {chatId: 77, opened: true, threadId: 'thread-77', title: 'Support'};

const OPEN_WORKFLOW_RESULT = {
    name: 'Lead scoring',
    opened: true,
    projectId: '3',
    projectWorkflowId: 5,
    workflowId: 'workflow-5',
};

const buildUserMessage = (authorId: string): ThreadMessageLike => ({
    content: 'Score the leads',
    id: 'event-1',
    metadata: {custom: {author: {displayName: 'Author', id: authorId}}},
    role: 'user',
});

const emit = async (...events: object[]) => {
    const eventSource = FakeEventSource.instances.at(-1)!;

    for (const event of events) {
        await act(async () => eventSource.onmessage?.({data: JSON.stringify(event)} as MessageEvent));
    }
};

const emitToolResult = (toolCallName: string, result: object) =>
    emit(
        {toolCallId: 'call-1', toolCallName, type: EventType.TOOL_CALL_START},
        {content: JSON.stringify(result), messageId: 'm-1', toolCallId: 'call-1', type: EventType.TOOL_CALL_RESULT}
    );

const finishRun = () => emit({runId: RUN_ID, threadId: 'thread-9', type: EventType.RUN_FINISHED});

const renderProvider = () => {
    const queryClient = new QueryClient();

    render(
        <QueryClientProvider client={queryClient}>
            <AiHubRuntimeProvider>child</AiHubRuntimeProvider>
        </QueryClientProvider>
    );

    return queryClient;
};

const attachToRun = () => {
    aiHubRunStateStore.getState().setChatRunId('thread-9', RUN_ID);
    aiHubRunStateStore.getState().setChatRunning('thread-9', true);

    return renderProvider();
};

const openOwnChat = () => aiHubChatsStore.setState({currentChatId: 9, ownChatId: 9, sharedChat: undefined});

describe('AiHubRuntimeProvider attached to a run', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        vi.stubGlobal('EventSource', FakeEventSource);

        FakeEventSource.instances = [];

        authenticationStore.setState({account: {id: 1} as never});
        useWorkspaceStore.setState({currentWorkspaceId: 1});
        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubTabsStore.getState().reset();
        aiChatRetryableErrorStore.getState().clearError();
        aiHubStore.setState({chatId: 'thread-9', messages: [buildUserMessage('2')], messagesLoading: false});
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it.each([
        ['a participant', () => openSharedChat()],
        ['the owner', openOwnChat],
    ])('keeps %s in the chat when the run of another person opens a workflow chat', async (_name, openChat) => {
        openChat();
        attachToRun();

        await emitToolResult('openWorkflowChatTab', OPEN_WORKFLOW_CHAT_RESULT);

        expect(showChatMock).not.toHaveBeenCalled();
        expect(aiHubStore.getState().chatId).toBe('thread-9');
        expect(aiHubStore.getState().messages[0].id).toBe('event-1');
        expect(aiHubChatsStore.getState().currentChatId).toBe(9);
    });

    it.each([
        ['openWorkflowTab', OPEN_WORKFLOW_RESULT],
        ['openAiAgentTab', {aiAgentId: '4', name: 'Agent', opened: true}],
        ['openCodeWorkflowTab', {language: 'JAVASCRIPT', name: 'Code', opened: true, projectId: '3'}],
        ['openCustomComponentTab', {customComponentId: '6', name: 'Component', opened: true}],
        ['openDataSyncTab', {dataSyncId: '8', name: 'Leads', opened: true}],
    ])('opens no tab for %s in the run of another person', async (toolName, result) => {
        openSharedChat();
        attachToRun();

        await emitToolResult(toolName, result);

        expect(aiHubTabsStore.getState().openTabs).toEqual([]);
        expect(aiHubTabsStore.getState().rightPanelOpen).toBe(false);

        aiHubRunStateStore.getState().setOwnChatRunId('thread-9', RUN_ID);

        await emitToolResult(toolName, result);

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(1);
    });

    it('still refreshes the workflow queries after the run of another person changed a workflow', async () => {
        openSharedChat();

        const invalidateQueriesSpy = vi.spyOn(attachToRun(), 'invalidateQueries');

        await emitToolResult('updateWorkflow', {updated: true});

        expect(invalidateQueriesSpy).toHaveBeenCalled();
    });

    it('offers no retry after a tool failed in the run of another person', async () => {
        openSharedChat();
        attachToRun();

        await emitToolResult('buildWorkflow', {error: 'No model'});
        await finishRun();

        expect(aiChatRetryableErrorStore.getState().currentError).toBeUndefined();
    });

    it('opens a workflow chat, a tab and the retry banner for an own run', async () => {
        aiHubStore.setState({messages: [buildUserMessage('1')]});

        openSharedChat();
        attachToRun();

        aiHubRunStateStore.getState().setOwnChatRunId('thread-9', RUN_ID);

        await emitToolResult('openWorkflowTab', OPEN_WORKFLOW_RESULT);

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(1);

        await emitToolResult('openWorkflowChatTab', OPEN_WORKFLOW_CHAT_RESULT);

        expect(showChatMock).toHaveBeenCalledWith({id: 77, threadId: 'thread-77'}, 1, expect.any(QueryClient));
        expect(aiHubChatsStore.getState()).toMatchObject({ownChatId: 77, sharedChat: undefined});

        await emitToolResult('buildWorkflow', {error: 'No model'});
        await finishRun();

        expect(aiChatRetryableErrorStore.getState().currentError).toMatchObject({lastUserMessage: 'Score the leads'});
    });

    it.each([
        ['the own call', '1', 1],
        ['the call of a participant', '2', 0],
    ])('after the owner approves %s, the continuation opens %s', async (_name, authorId, tabCount) => {
        aiHubStore.setState({messages: [buildUserMessage(authorId)]});
        resolveToolApprovalMock.mockResolvedValue({
            resolveAiHubToolApproval: {approval: {executionError: null, status: 'APPROVED'}, runId: 'run-2'},
        });

        openOwnChat();
        renderProvider();

        const {onRespondToToolApproval} = vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            onRespondToToolApproval: (options: {approvalId: string; approved: boolean}) => Promise<void>;
        };

        await act(() => onRespondToToolApproval({approvalId: '4', approved: true}));

        await emitToolResult('openWorkflowTab', OPEN_WORKFLOW_RESULT);

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(tabCount);
    });
});
