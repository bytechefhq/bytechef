import {AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    aiHubRunStateStore,
    isChatRunning,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {MODE, aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useApprovalResolution} from '@/shared/components/ai-chat/approvalResolutionContext';
import ApprovalRequestMessage from '@/shared/components/ai-chat/messages/ApprovalRequestMessage';
import {aiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {EventType} from '@ag-ui/core';
import {ThreadMessageLike} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, fireEvent, render, screen} from '@testing-library/react';
import {ComponentProps, ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

const hoisted = vi.hoisted(() => ({
    decideMutateAsync: vi.fn(),
    fetcherMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphqlFetcher', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphqlFetcher')>()),
    fetcher: (document: unknown) => () => hoisted.fetcherMock(String(document)),
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: vi.fn()}}})),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useDecideAiHubWorkflowChatApprovalMutation: () => ({mutateAsync: hoisted.decideMutateAsync}),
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
        this.onmessage?.({data: JSON.stringify(payload)} as MessageEvent);
    }
}

const RUN = {runId: 'run-2', threadId: 'thread-1'};

const approvalData = {formTitle: 'Send the report?', kind: 'approval-request' as const, resumeId: 'token'};

const cardProps = {data: approvalData} as unknown as ComponentProps<typeof ApprovalRequestMessage>;

const approvalMessage = {
    content: [{data: approvalData, type: 'data-approval-request'}],
    role: 'assistant',
} as ThreadMessageLike;

const approvalParts = () =>
    aiHubStore
        .getState()
        .messages.flatMap((message) =>
            Array.isArray(message.content)
                ? (message.content as unknown as Array<{data: Record<string, unknown>; type: string}>)
                : []
        )
        .filter((part) => part.type === 'data-approval-request');

const renderCard = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiHubRuntimeProvider>
                {}

                <ApprovalRequestMessage {...cardProps} />
            </AiHubRuntimeProvider>
        </QueryClientProvider>
    );

const advance = (milliseconds: number) => act(() => vi.advanceTimersByTimeAsync(milliseconds));

const toolEvents = [
    ['requestWorkflowApproval', approvalData],
    ['decideWorkflowApproval', {closed: true, kind: 'approval-decision', resumeId: 'token'}],
].flatMap(([name, response], index) => [
    {arguments: '{}', id: `call-${index}`, kind: 'call', name},
    {id: `call-${index}`, kind: 'result', name, response: JSON.stringify(response)},
]);

const loadedMessages = {
    aiHubChatMessages: [
        {
            content: 'Send the report',
            id: 'm-1',
            role: 'USER',
            timestamp: 1,
            toolEventsJson: JSON.stringify(toolEvents),
        },
        {content: 'The report is sent.', id: 'm-2', role: 'ASSISTANT', timestamp: 2},
    ],
};

const answerOperations = (answers: Record<string, () => unknown> = {}) => {
    const answersByOperation: Record<string, () => unknown> = {
        aiHubChatActiveRunId: () => ({aiHubChatActiveRunId: null}),
        aiHubChatArtifactsByAiHubChat: () => ({aiHubChatArtifactsByAiHubChat: []}),
        aiHubChatMessages: () => loadedMessages,
        aiHubChats: () => ({
            aiHubChats: [{id: '5', isOwner: true, kind: 'WORKFLOW_CHAT', status: 'ACTIVE', threadId: 'thread-1'}],
        }),
        aiHubToolApprovals: () => ({aiHubToolApprovals: []}),
        followAiHubWorkflowChatRequests: () => ({
            followAiHubWorkflowChatRequests: {closedResumeIds: ['token'], openResumeIds: [], workingResumeIds: []},
        }),
        ...answers,
    };

    hoisted.fetcherMock.mockImplementation(async (document: string) => {
        const operation = /(?:query|mutation) (\w+)/.exec(document)?.[1] ?? '';

        if (!(operation in answersByOperation)) {
            throw new Error(`Not mocked: ${operation}`);
        }

        return answersByOperation[operation]();
    });
};

const clickButton = async (name: string) => {
    await act(async () => {
        fireEvent.click(screen.getByRole('button', {name}));
    });
};

describe('AiHubRuntimeProvider deciding a workflow approval', () => {
    beforeEach(() => {
        FakeEventSource.instances = [];

        vi.stubGlobal('EventSource', FakeEventSource);

        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubChatsStore.getState().setActivityState('thread-1', 'paused');
        aiHubStore.setState({
            chatId: 'thread-1',
            messages: [{content: 'Send the report', role: 'user'}, approvalMessage],
            mode: MODE.BUILD,
        });

        hoisted.fetcherMock.mockRejectedValue(new Error('Not mocked'));
        hoisted.decideMutateAsync.mockResolvedValue({decideAiHubWorkflowChatApproval: 'run-2'});
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.unstubAllGlobals();
        vi.clearAllMocks();
    });

    it('sends the decision with its comment and streams the answer into the same chat', async () => {
        renderCard();

        fireEvent.change(screen.getByLabelText('Comment (optional)'), {target: {value: 'Go ahead'}});

        await clickButton('Approve');

        expect(hoisted.decideMutateAsync).toHaveBeenCalledExactlyOnceWith({
            approved: true,
            data: {comment: 'Go ahead'},
            id: '5',
            resumeId: 'token',
            workspaceId: '1',
        });
        expect(approvalParts()[0].data.approved).toBe(true);
        expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBeUndefined();
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-1')).toBe(true);
        expect(FakeEventSource.instances).toHaveLength(1);
        expect(FakeEventSource.instances[0].url).toContain('thread-1/attach?runId=run-2');

        act(() => {
            const [eventSource] = FakeEventSource.instances;

            eventSource.emit({...RUN, type: EventType.RUN_STARTED});
            eventSource.emit({messageId: 'm-1', role: 'assistant', type: EventType.TEXT_MESSAGE_START});
            eventSource.emit({delta: 'The report is sent.', messageId: 'm-1', type: EventType.TEXT_MESSAGE_CONTENT});
            eventSource.emit({messageId: 'm-1', type: EventType.TEXT_MESSAGE_END});
            eventSource.emit({...RUN, type: EventType.RUN_FINISHED});
        });

        expect(aiHubStore.getState().messages.at(-1)?.content).toBe('The report is sent.');
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-1')).toBe(false);
    });

    it('sends the answer of a form without a decision and follows the run', async () => {
        let resolveApproval: ReturnType<typeof useApprovalResolution> = null;

        const ResolutionProbe = () => {
            resolveApproval = useApprovalResolution();

            return null;
        };

        render(
            <QueryClientProvider client={new QueryClient()}>
                <AiHubRuntimeProvider>
                    {}

                    <ResolutionProbe />
                </AiHubRuntimeProvider>
            </QueryClientProvider>
        );

        await act(async () => {
            await resolveApproval!.resolveApproval!('token', {reason: 'Snow'});
        });

        expect(hoisted.decideMutateAsync).toHaveBeenCalledExactlyOnceWith({
            data: {reason: 'Snow'},
            id: '5',
            resumeId: 'token',
            workspaceId: '1',
        });
        expect(approvalParts()[0].data.answered).toBe(true);
        expect(approvalParts()[0].data.approved).toBeUndefined();
        expect(FakeEventSource.instances).toHaveLength(1);
    });

    it('marks a discarded approval and still follows the run', async () => {
        renderCard();

        await clickButton('Discard');

        expect(hoisted.decideMutateAsync).toHaveBeenCalledWith(expect.objectContaining({approved: false, data: {}}));
        expect(approvalParts()[0].data.approved).toBe(false);
        expect(FakeEventSource.instances).toHaveLength(1);
    });

    it('shows a further approval the continued run asks for and pauses the chat again', async () => {
        renderCard();

        await clickButton('Approve');

        act(() => {
            const [eventSource] = FakeEventSource.instances;

            eventSource.emit({...RUN, type: EventType.RUN_STARTED});
            eventSource.emit({
                name: 'approval_request',
                type: EventType.CUSTOM,
                value: {formTitle: 'Second step?', resumeId: 'token-2'},
            });
            eventSource.emit({...RUN, type: EventType.RUN_FINISHED});
        });

        expect(approvalParts().map((part) => part.data.resumeId)).toEqual(['token', 'token-2']);
        expect(approvalParts()[1].data.approved).toBeUndefined();
        expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBe('paused');
    });

    it('pauses the chat when the continued run asks somewhere else', async () => {
        renderCard();

        await clickButton('Approve');

        act(() => {
            const [eventSource] = FakeEventSource.instances;

            eventSource.emit({...RUN, type: EventType.RUN_STARTED});
            eventSource.emit({
                name: 'approval_request',
                type: EventType.CUSTOM,
                value: {askedIn: 'APPROVAL_TASKS', askedJobId: 78, resumeId: 'notice-1'},
            });
            eventSource.emit({...RUN, type: EventType.RUN_FINISHED});
        });

        expect(approvalParts()[1].data).toMatchObject({askedIn: 'APPROVAL_TASKS', resumeId: 'notice-1'});
        expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBe('paused');
    });

    it('shows one card when the same request arrives again', async () => {
        renderCard();

        await clickButton('Approve');

        act(() => {
            const [eventSource] = FakeEventSource.instances;

            const event = {
                name: 'approval_request',
                type: EventType.CUSTOM,
                value: {formTitle: 'Second step?', resumeId: 'token-2'},
            };

            eventSource.emit({...RUN, type: EventType.RUN_STARTED});
            eventSource.emit(event);
            eventSource.emit(event);
            eventSource.emit({...RUN, type: EventType.RUN_FINISHED});
        });

        expect(approvalParts().map((part) => part.data.resumeId)).toEqual(['token', 'token-2']);
        expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBe('paused');
    });

    it('keeps a decided card when its request arrives again', async () => {
        renderCard();

        await clickButton('Approve');

        act(() => {
            const [eventSource] = FakeEventSource.instances;

            eventSource.emit({...RUN, type: EventType.RUN_STARTED});
            eventSource.emit({name: 'approval_request', type: EventType.CUSTOM, value: approvalData});
        });

        expect(approvalParts()).toHaveLength(1);
        expect(approvalParts()[0].data.approved).toBe(true);
        expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBeUndefined();
    });

    it('keeps the approval open and shows why when the server refuses the decision', async () => {
        hoisted.decideMutateAsync.mockRejectedValue(
            new GraphQLResponseError('This approval has expired.', {classification: 'CONFLICT'})
        );

        renderCard();

        await clickButton('Approve');

        expect(screen.getByRole('alert')).toHaveTextContent('This approval has expired.');
        expect(approvalParts()[0].data.approved).toBeUndefined();
        expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBe('paused');
        expect(FakeEventSource.instances).toHaveLength(0);
    });

    it('submits the decision again while the turn that asked for it is still ending', async () => {
        vi.useFakeTimers();

        hoisted.decideMutateAsync
            .mockRejectedValueOnce(new GraphQLResponseError('TURN_IN_FLIGHT', {classification: 'CONFLICT'}))
            .mockRejectedValueOnce(new GraphQLResponseError('TURN_IN_FLIGHT', {classification: 'CONFLICT'}));

        renderCard();

        await clickButton('Approve');

        await act(() => vi.advanceTimersByTimeAsync(2000));

        expect(hoisted.decideMutateAsync).toHaveBeenCalledTimes(3);
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        expect(approvalParts()[0].data.approved).toBe(true);
    });

    it('explains that another turn is running when it does not end', async () => {
        vi.useFakeTimers();

        hoisted.decideMutateAsync.mockRejectedValue(
            new GraphQLResponseError('TURN_IN_FLIGHT', {classification: 'CONFLICT'})
        );

        renderCard();

        await clickButton('Approve');

        await act(() => vi.advanceTimersByTimeAsync(10000));

        expect(screen.getByRole('alert')).toHaveTextContent('A turn is already running in this chat.');
    });

    describe('when the request was answered elsewhere', () => {
        beforeEach(() => vi.useFakeTimers());

        it('closes the card and shows the answer', async () => {
            aiChatToolCallStore.getState().startToolCall('call', 'aTool', 1, 'thread-1');

            answerOperations();

            renderCard();

            await advance(1);

            expect(aiHubStore.getState().messages.at(-1)?.content).toBe('The report is sent.');
            expect(approvalParts()).toHaveLength(1);
            expect(approvalParts()[0].data.closed).toBe(true);
            expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBeUndefined();
            expect(aiChatToolCallStore.getState().order).toEqual([]);
            expect(FakeEventSource.instances).toHaveLength(0);
        });

        it('keeps the messages when they cannot be loaded and loads them at the next look', async () => {
            const {messages} = aiHubStore.getState();
            const shownMessageCounts = new Set<number>();

            const unsubscribe = aiHubStore.subscribe((state) => shownMessageCounts.add(state.messages.length));

            answerOperations({
                aiHubChatMessages: vi
                    .fn()
                    .mockRejectedValueOnce(new Error('Not reachable'))
                    .mockResolvedValue(loadedMessages),
            });

            renderCard();

            await advance(1);

            expect(aiHubStore.getState().messages).toEqual(messages);
            expect(aiHubStore.getState().messagesLoading).toBe(false);
            expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBe('paused');

            await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL + 1);

            unsubscribe();

            expect(aiHubStore.getState().messages.at(-1)?.content).toBe('The report is sent.');
            expect(approvalParts()[0].data.closed).toBe(true);
            expect(shownMessageCounts).not.toContain(0);
        });

        it('looks again and shows the answer after a refused decision', async () => {
            const follow = vi
                .fn()
                .mockReturnValueOnce({
                    followAiHubWorkflowChatRequests: {
                        closedResumeIds: [],
                        openResumeIds: ['token'],
                        workingResumeIds: [],
                    },
                })
                .mockReturnValue({
                    followAiHubWorkflowChatRequests: {
                        closedResumeIds: ['token'],
                        openResumeIds: [],
                        workingResumeIds: [],
                    },
                });

            answerOperations({followAiHubWorkflowChatRequests: follow});

            hoisted.decideMutateAsync.mockRejectedValue(
                new GraphQLResponseError('This approval has expired or was already resolved.', {
                    classification: 'CONFLICT',
                })
            );

            renderCard();

            await advance(1);

            expect(follow).toHaveBeenCalledTimes(1);

            await clickButton('Approve');
            await advance(1);

            expect(follow).toHaveBeenCalledTimes(2);
            expect(aiHubStore.getState().messages.at(-1)?.content).toBe('The report is sent.');
            expect(approvalParts()[0].data.closed).toBe(true);
        });

        it.each([
            ['a message was sent', () => aiHubStore.getState().addMessage({content: 'Something else', role: 'user'})],
            ['a turn was started', () => aiHubRunStateStore.getState().setChatRunning('thread-1', true)],
            ['another chat was opened', () => aiHubStore.setState({chatId: 'thread-2'})],
        ])('leaves the messages alone when %s while they load', async (_name, change) => {
            let resolveMessages: (messages: unknown) => void = () => undefined;

            answerOperations({
                aiHubChatMessages: () =>
                    new Promise((resolve) => {
                        resolveMessages = resolve;
                    }),
            });

            renderCard();

            await advance(1);

            act(() => change());

            const {messages} = aiHubStore.getState();

            await act(async () => resolveMessages(loadedMessages));
            await advance(1);

            expect(aiHubStore.getState().messages).toBe(messages);
        });
    });

    it('does not attach to the run when another chat was opened meanwhile', async () => {
        hoisted.decideMutateAsync.mockImplementation(async () => {
            aiHubStore.setState({chatId: 'thread-2', messages: []});

            return {decideAiHubWorkflowChatApproval: 'run-2'};
        });

        renderCard();

        await clickButton('Approve');

        expect(FakeEventSource.instances).toHaveLength(0);
        expect(aiHubStore.getState().messages).toEqual([]);
        expect(aiHubChatsStore.getState().chatActivity['thread-1']).toBeUndefined();
    });
});
