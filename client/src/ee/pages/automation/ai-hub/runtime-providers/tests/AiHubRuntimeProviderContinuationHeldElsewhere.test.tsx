import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    aiHubRunStateStore,
    isChatRunning,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {MODE, aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {
    type ApprovalResolutionContextI,
    useApprovalResolution,
} from '@/shared/components/ai-chat/approvalResolutionContext';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {EventType} from '@ag-ui/core';
import {ThreadMessageLike} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';
import {RUN_HELD_ELSEWHERE_EVENT_NAME} from '../inFlightRunClient';

const hoisted = vi.hoisted(() => ({
    approvalResolutionRef: {current: null as ApprovalResolutionContextI | null},
    resolveMutateAsync: vi.fn(),
    showChat: vi.fn(),
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useSwitchChat', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/ee/pages/automation/ai-hub/chats/hooks/useSwitchChat')>()),
    showChat: hoisted.showChat,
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

const ApprovalResolutionCapture = () => {
    hoisted.approvalResolutionRef.current = useApprovalResolution();

    return null;
};

const HELD_ELSEWHERE_EVENT = {name: RUN_HELD_ELSEWHERE_EVENT_NAME, type: EventType.CUSTOM, value: {}};

async function resolveApproval() {
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiHubRuntimeProvider>
                <ApprovalResolutionCapture />
            </AiHubRuntimeProvider>
        </QueryClientProvider>
    );

    await act(async () => {
        await hoisted.approvalResolutionRef.current!.resolveToolApproval!(APPROVAL_ID, true);
    });
}

describe('AiHubRuntimeProvider attaching to a continuation held by another server', () => {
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

        hoisted.approvalResolutionRef.current = null;
        hoisted.resolveMutateAsync.mockResolvedValue({
            resolveAiHubToolApproval: {
                approval: {executionError: null, status: 'APPROVED'},
                runId: 'run-1',
            },
        });
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.unstubAllGlobals();
        vi.clearAllMocks();
    });

    it('retries the attach for the same run while the other server holds it', async () => {
        await resolveApproval();

        vi.useFakeTimers();

        const [firstEventSource] = FakeEventSource.instances;

        act(() => {
            firstEventSource.emit(HELD_ELSEWHERE_EVENT);
        });

        expect(firstEventSource.closed).toBe(true);
        expect(FakeEventSource.instances).toHaveLength(1);
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-1')).toBe(true);

        act(() => {
            vi.advanceTimersByTime(1500);
        });

        expect(FakeEventSource.instances).toHaveLength(2);
        expect(FakeEventSource.instances[1].url).toBe(
            '/api/platform/internal/ai/chat/ai_hub/thread-1/attach?runId=run-1'
        );
        expect(hoisted.showChat).not.toHaveBeenCalled();
    });

    it('reloads the transcript when the run ends on the other server before a retry reaches it', async () => {
        await resolveApproval();

        vi.useFakeTimers();

        act(() => {
            FakeEventSource.instances[0].emit(HELD_ELSEWHERE_EVENT);
        });

        act(() => {
            vi.advanceTimersByTime(1500);
        });

        act(() => {
            FakeEventSource.instances[1].onerror?.(new Event('error'));
        });

        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-1')).toBe(false);
        expect(hoisted.showChat).toHaveBeenCalledWith({id: 5, threadId: 'thread-1'}, 1, expect.any(QueryClient));
    });

    it('does not reload the transcript when a run that was never held elsewhere ends without events', async () => {
        await resolveApproval();

        act(() => {
            FakeEventSource.instances[0].onerror?.(new Event('error'));
        });

        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-1')).toBe(false);
        expect(hoisted.showChat).not.toHaveBeenCalled();
    });
});
