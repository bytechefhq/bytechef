import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {MODE, aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

const hoisted = vi.hoisted(() => ({
    resolveMutateAsync: vi.fn(),
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: vi.fn()}}})),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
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

function renderProvider() {
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiHubRuntimeProvider>
                <div />
            </AiHubRuntimeProvider>
        </QueryClientProvider>
    );
}

function switchTo(threadId: string) {
    act(() => {
        aiHubStore.setState((state) => ({
            chatId: threadId,
            messages: [],
            messagesLoading: true,
            transcriptGeneration: state.transcriptGeneration + 1,
        }));
    });

    act(() => {
        aiHubStore.setState({messages: [{content: 'build a workflow', role: 'user'}], messagesLoading: false});
    });
}

function attachSources(threadId: string) {
    return FakeEventSource.instances.filter((instance) => instance.url.includes(`/${threadId}/attach`));
}

describe('AiHubRuntimeProvider switching back to a running chat', () => {
    beforeEach(() => {
        FakeEventSource.instances = [];

        vi.stubGlobal('EventSource', FakeEventSource);

        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubStore.setState({
            chatId: 'thread-2',
            messages: [],
            messagesLoading: false,
            mode: MODE.BUILD,
            transcriptGeneration: 0,
        });
        aiChatRetryableErrorStore.setState({currentError: undefined});
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.clearAllMocks();
    });

    it('reattaches to the live run and streams its reply into a new assistant message', () => {
        aiHubRunStateStore.getState().setChatRunId('thread-1', 'run-1');
        aiHubRunStateStore.getState().setChatRunning('thread-1', true);

        renderProvider();

        switchTo('thread-1');

        const [attachSource] = attachSources('thread-1');

        expect(attachSource).toBeDefined();
        expect(attachSource!.url).toContain('?runId=run-1');
        expect(aiHubStore.getState().messages).toHaveLength(2);
        expect(aiHubStore.getState().messages[1]).toMatchObject({content: '', role: 'assistant'});
    });

    it('removes the placeholder when the run ended before the reattach', () => {
        aiHubRunStateStore.getState().setChatRunId('thread-1', 'run-1');
        aiHubRunStateStore.getState().setChatRunning('thread-1', true);

        renderProvider();

        switchTo('thread-1');

        const [attachSource] = attachSources('thread-1');

        act(() => {
            attachSource.onerror?.(new Event('error'));
        });

        expect(aiHubStore.getState().messages).toEqual([{content: 'build a workflow', role: 'user'}]);
    });

    it('keeps the chat running when it reattaches after a visit to another chat', () => {
        aiHubRunStateStore.getState().setChatRunId('thread-1', 'run-1');
        aiHubRunStateStore.getState().setChatRunning('thread-1', true);

        renderProvider();

        switchTo('thread-1');
        switchTo('thread-2');
        switchTo('thread-1');

        const [firstSource, secondSource] = attachSources('thread-1');

        expect(firstSource.closed).toBe(true);
        expect(secondSource.closed).toBe(false);
        expect(aiHubRunStateStore.getState().runningByChat['thread-1']).toBe(true);
    });

    it('does not attach when the chat switched to is not running', () => {
        renderProvider();

        switchTo('thread-1');

        expect(attachSources('thread-1')).toHaveLength(0);
        expect(aiHubStore.getState().messages).toHaveLength(1);
    });
});
