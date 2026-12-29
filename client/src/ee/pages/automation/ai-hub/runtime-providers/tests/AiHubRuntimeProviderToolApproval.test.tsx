import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {hasPendingToolApproval} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import AiHubChatComposer from '@/ee/pages/automation/ai-hub/composer/AiHubChatComposer';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {MODE, aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {ProjectDeploymentKeys} from '@/shared/queries/automation/projectDeployments.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {EventType} from '@ag-ui/core';
import {
    AppendMessage,
    type RespondToToolApprovalOptions,
    ThreadMessageLike,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

const hoisted = vi.hoisted(() => ({
    resolveMutateAsync: vi.fn(),
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    ComposerPrimitive: {
        Cancel: ({children}: {children: ReactNode}) => <>{children}</>,
        Input: (props: Record<string, unknown>) => <textarea {...props} />,
        Root: ({children}: {children: ReactNode}) => <form>{children}</form>,
        Send: ({children}: {children: ReactNode}) => <>{children}</>,
    },
    useAui: () => ({
        composer: {getState: () => ({text: ''}), setText: vi.fn()},
        thread: {cancelRun: vi.fn()},
    }),
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: vi.fn()}}})),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useCancelAiHubRunMutation: () => ({mutate: vi.fn()}),
    useResolveAiHubToolApprovalMutation: () => ({mutateAsync: hoisted.resolveMutateAsync}),
}));

vi.mock('sonner', () => ({
    toast: {error: vi.fn(), info: vi.fn()},
}));

const APPROVAL_ID = 4;

const toPendingApprovalMessage = (toolName: string) =>
    ({
        content: [
            {
                data: {
                    approvalId: APPROVAL_ID,
                    arguments: {},
                    awaitingApproval: true,
                    kind: 'tool-approval-request',
                    toolName,
                },
                type: 'data-tool-approval-request',
            },
        ],
        role: 'assistant',
    }) as ThreadMessageLike;

const pendingApprovalMessage = toPendingApprovalMessage('deleteWorkflow');

const respondToToolApproval = (approved: boolean) =>
    (
        vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            onRespondToToolApproval: (options: RespondToToolApprovalOptions) => Promise<void>;
        }
    ).onRespondToToolApproval({approvalId: String(APPROVAL_ID), approved});

const renderProviderWithComposer = (queryClient = new QueryClient()) =>
    render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <AiHubRuntimeProvider>
                    <AiHubChatComposer />
                </AiHubRuntimeProvider>
            </TooltipProvider>
        </QueryClientProvider>
    );

const approvalPartData = () => {
    const message = aiHubStore.getState().messages[1];
    const parts = message.content as unknown as Array<{data: Record<string, unknown>}>;

    return parts[0].data;
};

describe('AiHubRuntimeProvider resolving a tool approval live', () => {
    beforeEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubChatsStore.getState().setOwnChatId(5);
        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubStore.setState({
            chatId: 'thread-1',
            messages: [{content: 'delete the old workflow', role: 'user'}, pendingApprovalMessage],
            mode: MODE.BUILD,
        });
    });

    afterEach(() => {
        vi.clearAllMocks();
    });

    it.each([
        {approved: false, status: 'REJECTED'},
        {approved: true, status: 'APPROVED'},
    ])('stamps $status onto the approval part and clears the composer prompt', async ({approved, status}) => {
        hoisted.resolveMutateAsync.mockResolvedValue({
            resolveAiHubToolApproval: {
                approval: {executionError: null, status},
                runId: null,
            },
        });

        renderProviderWithComposer();

        expect(screen.getByRole('textbox', {name: 'Message input'})).toHaveAttribute(
            'placeholder',
            'Approve or reject the tool call above, or send a message...'
        );

        await act(async () => {
            await respondToToolApproval(approved);
        });

        expect(approvalPartData().resolvedStatus).toBe(status);
        expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(false);
        expect(screen.getByRole('textbox', {name: 'Message input'})).toHaveAttribute(
            'placeholder',
            'Send a message...'
        );
    });

    it.each([
        {approved: true, refreshed: true, status: 'APPROVED'},
        {approved: true, refreshed: true, status: 'FAILED'},
        {approved: false, refreshed: false, status: 'REJECTED'},
    ])(
        'refreshes the open deployments after a tool call ended $status: $refreshed',
        async ({approved, refreshed, status}) => {
            const queryClient = new QueryClient();
            const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

            aiHubStore.setState({
                messages: [{content: 'disable it', role: 'user'}, toPendingApprovalMessage('toggleProjectDeployment')],
            });
            hoisted.resolveMutateAsync.mockResolvedValue({
                resolveAiHubToolApproval: {approval: {executionError: null, status}, runId: null},
            });

            renderProviderWithComposer(queryClient);

            await act(async () => {
                await respondToToolApproval(approved);
            });

            for (const queryKey of [
                ProjectDeploymentKeys.projectDeployments,
                ['aiAgentDeployments'],
                ['dataSyncDeployments'],
            ]) {
                if (refreshed) {
                    expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey});
                } else {
                    expect(invalidateQueriesSpy).not.toHaveBeenCalledWith({queryKey});
                }
            }
        }
    );

    it('refreshes the workflows after an approved delete', async () => {
        const queryClient = new QueryClient();
        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        hoisted.resolveMutateAsync.mockResolvedValue({
            resolveAiHubToolApproval: {approval: {executionError: null, status: 'APPROVED'}, runId: null},
        });

        renderProviderWithComposer(queryClient);

        await act(async () => {
            await respondToToolApproval(true);
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ProjectKeys.projects});
    });

    it('refreshes the open data table after an approved drop', async () => {
        const queryClient = new QueryClient();
        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        aiHubStore.setState({
            messages: [{content: 'drop the orders table', role: 'user'}, toPendingApprovalMessage('dropDataTable')],
        });

        hoisted.resolveMutateAsync.mockResolvedValue({
            resolveAiHubToolApproval: {approval: {executionError: null, status: 'APPROVED'}, runId: null},
        });

        renderProviderWithComposer(queryClient);

        await act(async () => {
            await respondToToolApproval(true);
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['dataTables']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['dataTableRowsPage']});
    });

    it('keeps the approval pending when the resolve mutation fails', async () => {
        hoisted.resolveMutateAsync.mockRejectedValue(new Error('Approval already resolved'));

        renderProviderWithComposer();

        await act(async () => {
            await expect(respondToToolApproval(false)).rejects.toThrow('Approval already resolved');
        });

        expect(approvalPartData().resolvedStatus).toBeUndefined();
        expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(true);
        expect(screen.getByRole('textbox', {name: 'Message input'})).toHaveAttribute(
            'placeholder',
            'Approve or reject the tool call above, or send a message...'
        );
    });
});

describe('AiHubRuntimeProvider when an approval can no longer be decided', () => {
    const conflictMessage = `Approval ${APPROVAL_ID} no longer matches a tool call in this chat; it was edited or reloaded`;

    beforeEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubChatsStore.getState().setOwnChatId(5);
        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubStore.setState({
            chatId: 'thread-1',
            messages: [{content: 'delete the old workflow', role: 'user'}, pendingApprovalMessage],
            mode: MODE.BUILD,
        });
    });

    afterEach(() => {
        vi.clearAllMocks();
    });

    it('marks the approval superseded with why when the server answers CONFLICT for a dropped call', async () => {
        hoisted.resolveMutateAsync.mockRejectedValue(
            new GraphQLResponseError(conflictMessage, {classification: 'CONFLICT'})
        );

        renderProviderWithComposer();

        await act(async () => {
            await respondToToolApproval(true);
        });

        const expectedNote = 'This approval no longer applies: its message was edited or reloaded.';

        expect(approvalPartData()).toMatchObject({resolutionNote: expectedNote, resolvedStatus: 'SUPERSEDED'});
        expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(false);
        expect(screen.getByRole('textbox', {name: 'Message input'})).toHaveAttribute(
            'placeholder',
            'Send a message...'
        );
    });

    it('keeps the approval approved when the server answers CONFLICT because another tab approved it', async () => {
        hoisted.resolveMutateAsync.mockRejectedValue(
            new GraphQLResponseError(`Approval ${APPROVAL_ID} is already APPROVED`, {classification: 'CONFLICT'})
        );

        renderProviderWithComposer();

        await act(async () => {
            await respondToToolApproval(false);
        });

        expect(approvalPartData()).toMatchObject({
            resolutionNote: 'This approval was already approved elsewhere.',
            resolvedStatus: 'APPROVED',
        });
        expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(false);
    });

    it('marks the approval expired when the server answers CONFLICT because it expired', async () => {
        hoisted.resolveMutateAsync.mockRejectedValue(
            new GraphQLResponseError(`Approval ${APPROVAL_ID} has expired`, {classification: 'CONFLICT'})
        );

        renderProviderWithComposer();

        await act(async () => {
            await respondToToolApproval(true);
        });

        expect(approvalPartData()).toMatchObject({
            resolutionNote: 'This approval expired before it was decided.',
            resolvedStatus: 'EXPIRED',
        });
    });

    it('keeps the approval pending when the resolve mutation fails for another reason', async () => {
        hoisted.resolveMutateAsync.mockRejectedValue(
            new GraphQLResponseError('Access denied', {errorCode: 'ACCESS_DENIED'})
        );

        renderProviderWithComposer();

        await act(async () => {
            await expect(respondToToolApproval(true)).rejects.toThrow('Access denied');
        });

        expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(true);
    });
});

describe('AiHubRuntimeProvider sending a message while an approval is pending', () => {
    const toEventStream = (events: Array<Record<string, unknown>>) =>
        new Response(
            new ReadableStream<Uint8Array>({
                start(controller) {
                    controller.enqueue(
                        new TextEncoder().encode(events.map((event) => `data: ${JSON.stringify(event)}\n\n`).join(''))
                    );
                    controller.close();
                },
            }),
            {headers: {'Content-Type': 'text/event-stream'}, status: 200}
        );

    const respondToRuns = (respond: () => Response) =>
        vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
            if (!String(input).endsWith('/internal/ai/chat/ai_hub')) {
                throw new Error('offline');
            }

            return respond();
        });

    const sendMessage = async (text: string) => {
        const runtimeOptions = vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            onNew: (message: AppendMessage) => Promise<void>;
        };

        await act(async () => {
            await runtimeOptions.onNew({content: [{text, type: 'text'}]} as unknown as AppendMessage);
        });
    };

    beforeEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubChatsStore.getState().setOwnChatId(5);
        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubStore.setState({
            chatId: 'thread-1',
            messages: [{content: 'delete the old workflow', role: 'user'}, pendingApprovalMessage],
            mode: MODE.BUILD,
        });
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.clearAllMocks();
    });

    it('marks the pending approval superseded once the server accepts the new turn', async () => {
        respondToRuns(() =>
            toEventStream([
                {runId: 'run-1', threadId: 'thread-1', type: EventType.RUN_STARTED},
                {runId: 'run-1', threadId: 'thread-1', type: EventType.RUN_FINISHED},
            ])
        );

        renderProviderWithComposer();

        await sendMessage('Actually, keep it');

        expect(approvalPartData().resolvedStatus).toBe('SUPERSEDED');
        expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(false);
        expect(screen.getByRole('textbox', {name: 'Message input'})).toHaveAttribute(
            'placeholder',
            'Send a message...'
        );
    });

    it('keeps the approval pending when the server refuses the turn because another one is running', async () => {
        respondToRuns(
            () =>
                new Response(JSON.stringify({detail: 'TURN_IN_FLIGHT'}), {
                    headers: {'Content-Type': 'application/json'},
                    status: 409,
                })
        );

        renderProviderWithComposer();

        await sendMessage('Actually, keep it');

        expect(approvalPartData().resolvedStatus).toBeUndefined();
        expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(true);
    });
});
