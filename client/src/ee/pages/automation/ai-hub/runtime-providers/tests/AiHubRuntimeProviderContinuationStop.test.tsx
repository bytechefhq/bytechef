import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    aiHubRunStateStore,
    isChatRunning,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {MODE, aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {aiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {EventType} from '@ag-ui/core';
import {type RespondToToolApprovalOptions, ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

const hoisted = vi.hoisted(() => ({
    cancelMutate: vi.fn(),
    resolveMutateAsync: vi.fn(),
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: vi.fn()}}})),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useCancelAiHubRunMutation: () => ({mutate: hoisted.cancelMutate}),
    useResolveAiHubToolApprovalMutation: () => ({mutateAsync: hoisted.resolveMutateAsync}),
}));

vi.mock('sonner', () => ({
    toast: {error: vi.fn(), info: vi.fn()},
}));

class FakeEventSource {
    static instances: FakeEventSource[] = [];

    closed = false;
    onerror: ((event: Event) => void) | null = null;
    onmessage: ((event: MessageEvent) => void) | null = null;
    url: string;

    constructor(url: string) {
        this.url = url;

        FakeEventSource.instances.push(this);
    }

    close() {
        this.closed = true;
    }

    emit(payload: unknown) {
        if (!this.closed) {
            this.onmessage?.({data: JSON.stringify(payload)} as MessageEvent);
        }
    }
}

const APPROVAL_ID = 4;

const pendingApprovalMessage = {
    content: [
        {
            data: {
                approvalId: APPROVAL_ID,
                arguments: {},
                awaitingApproval: true,
                kind: 'tool-approval-request',
                toolName: 'deleteWorkflow',
            },
            type: 'data-tool-approval-request',
        },
    ],
    role: 'assistant',
} as ThreadMessageLike;

const respondToToolApproval = (approved: boolean) =>
    (
        vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            onRespondToToolApproval: (options: RespondToToolApprovalOptions) => Promise<void>;
        }
    ).onRespondToToolApproval({approvalId: String(APPROVAL_ID), approved});

function getRuntimeOptions() {
    return vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {onCancel: () => Promise<void>};
}

async function flushHandlers() {
    await act(async () => {
        await new Promise((resolve) => setTimeout(resolve, 0));
    });
}

describe('AiHubRuntimeProvider stopping an approval continuation', () => {
    beforeEach(() => {
        FakeEventSource.instances = [];

        vi.stubGlobal('EventSource', FakeEventSource);

        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubStore.setState({
            chatId: 'thread-1',
            messages: [{content: 'delete the old workflow', role: 'user'}, pendingApprovalMessage],
            mode: MODE.BUILD,
        });
        aiChatRetryableErrorStore.setState({currentError: undefined});
        aiChatToolCallStore.getState().reset();

        hoisted.resolveMutateAsync.mockResolvedValue({
            resolveAiHubToolApproval: {
                approval: {executionError: null, status: 'APPROVED'},
                runId: 'run-1',
            },
        });
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.clearAllMocks();
    });

    it('closes the continuation stream, so a run end after Stop raises no retry banner', async () => {
        render(
            <QueryClientProvider client={new QueryClient()}>
                <AiHubRuntimeProvider>{null}</AiHubRuntimeProvider>
            </QueryClientProvider>
        );

        await act(async () => {
            await respondToToolApproval(true);
        });

        const continuationEventSource = FakeEventSource.instances[0]!;

        expect(continuationEventSource.url).toBe('/api/platform/internal/ai/chat/ai_hub/thread-1/attach?runId=run-1');
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-1')).toBe(true);

        continuationEventSource.emit({runId: 'run-2', threadId: 'thread-1', type: EventType.RUN_STARTED});
        continuationEventSource.emit({
            toolCallId: 'call-1',
            toolCallName: 'selectConnection',
            type: EventType.TOOL_CALL_START,
        });
        continuationEventSource.emit({
            content: JSON.stringify({error: 'Connection lookup failed'}),
            messageId: 'tool-message-1',
            role: 'tool',
            toolCallId: 'call-1',
            type: EventType.TOOL_CALL_RESULT,
        });

        await flushHandlers();

        await act(async () => {
            await getRuntimeOptions().onCancel();
        });

        expect(continuationEventSource.closed).toBe(true);
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-1')).toBe(false);

        continuationEventSource.emit({runId: 'run-2', threadId: 'thread-1', type: EventType.RUN_FINISHED});

        await flushHandlers();

        expect(aiChatRetryableErrorStore.getState().currentError).toBeUndefined();
    });

    it("records the continuation's run id, so Stop names the continuation rather than the previous turn", async () => {
        aiHubRunStateStore.getState().setChatRunId('thread-1', 'run-1');

        hoisted.resolveMutateAsync.mockResolvedValue({
            resolveAiHubToolApproval: {
                approval: {executionError: null, status: 'APPROVED'},
                runId: 'run-2',
            },
        });

        render(
            <QueryClientProvider client={new QueryClient()}>
                <AiHubRuntimeProvider>{null}</AiHubRuntimeProvider>
            </QueryClientProvider>
        );

        await act(async () => {
            await respondToToolApproval(true);
        });

        expect(aiHubRunStateStore.getState().runIdByChat['thread-1']).toBe('run-2');
    });

    it('asks the server to cancel the run Stop names', async () => {
        aiHubRunStateStore.getState().setChatRunId('thread-1', 'run-7');

        render(
            <QueryClientProvider client={new QueryClient()}>
                <AiHubRuntimeProvider>{null}</AiHubRuntimeProvider>
            </QueryClientProvider>
        );

        await act(async () => {
            await getRuntimeOptions().onCancel();
        });

        expect(hoisted.cancelMutate).toHaveBeenCalledWith(
            {id: '5', runId: 'run-7', workspaceId: '1'},
            expect.anything()
        );
    });

    const renderWithRunningTool = async (toolCallName: string) => {
        const queryClient = new QueryClient();
        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        render(
            <QueryClientProvider client={queryClient}>
                <AiHubRuntimeProvider>{null}</AiHubRuntimeProvider>
            </QueryClientProvider>
        );

        await act(async () => {
            await respondToToolApproval(true);
        });

        const eventSource = FakeEventSource.instances[0]!;

        eventSource.emit({runId: 'run-2', threadId: 'thread-1', type: EventType.RUN_STARTED});
        eventSource.emit({toolCallId: 'call-1', toolCallName, type: EventType.TOOL_CALL_START});

        await flushHandlers();

        expect(aiChatToolCallStore.getState().toolCalls['call-1']!.status).toBe('running');

        invalidateQueriesSpy.mockClear();

        return {eventSource, invalidateQueriesSpy};
    };

    const BUILDER_STATE_FILTERS = {queryKey: ['byteChefAppBuilderState']};

    it('ends the running tool calls and refreshes the app when the continuation stream drops', async () => {
        const {eventSource, invalidateQueriesSpy} = await renderWithRunningTool('buildByteChefAppUi');

        act(() => eventSource.onerror?.(new Event('error')));

        expect(aiChatToolCallStore.getState().toolCalls['call-1']!.status).toBe('aborted');
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-1')).toBe(false);
        expect(invalidateQueriesSpy).toHaveBeenCalledWith(BUILDER_STATE_FILTERS);
    });

    it('leaves the tool calls to the next stream when the chat is attached again', async () => {
        const {eventSource} = await renderWithRunningTool('buildByteChefAppUi');

        await act(async () => {
            await respondToToolApproval(true);
        });

        expect(eventSource.closed).toBe(true);
        expect(FakeEventSource.instances).toHaveLength(2);
        expect(aiChatToolCallStore.getState().toolCalls['call-1']!.status).toBe('running');
    });

    it('refreshes the app once the server answered the Stop of a build', async () => {
        const {invalidateQueriesSpy} = await renderWithRunningTool('buildByteChefAppUi');

        await act(async () => {
            await getRuntimeOptions().onCancel();
        });

        expect(aiChatToolCallStore.getState().toolCalls['call-1']!.status).toBe('aborted');
        expect(invalidateQueriesSpy).not.toHaveBeenCalledWith(BUILDER_STATE_FILTERS);

        hoisted.cancelMutate.mock.lastCall![1].onSettled();

        expect(invalidateQueriesSpy).toHaveBeenCalledWith(BUILDER_STATE_FILTERS);
    });

    it('refreshes the app at once when there is no chat for the server to stop', async () => {
        const {invalidateQueriesSpy} = await renderWithRunningTool('buildByteChefAppUi');

        aiHubChatsStore.getState().setCurrentChatId(undefined);

        await act(async () => {
            await getRuntimeOptions().onCancel();
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith(BUILDER_STATE_FILTERS);
    });

    it('refreshes no app when Stop ends another tool', async () => {
        const {invalidateQueriesSpy} = await renderWithRunningTool('createAssetFile');

        await act(async () => {
            await getRuntimeOptions().onCancel();
        });

        hoisted.cancelMutate.mock.lastCall![1].onSettled();

        expect(invalidateQueriesSpy).not.toHaveBeenCalledWith(BUILDER_STATE_FILTERS);
    });

    it('cancels only the client stream when no chat is open', async () => {
        aiHubChatsStore.getState().setCurrentChatId(undefined);

        render(
            <QueryClientProvider client={new QueryClient()}>
                <AiHubRuntimeProvider>{null}</AiHubRuntimeProvider>
            </QueryClientProvider>
        );

        await act(async () => {
            await getRuntimeOptions().onCancel();
        });

        expect(hoisted.cancelMutate).not.toHaveBeenCalled();
    });
});
