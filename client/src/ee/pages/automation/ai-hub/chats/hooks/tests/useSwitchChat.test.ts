import {AiHubChatArtifactI, AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {canReplaceTurn} from '@/ee/pages/automation/ai-hub/chats/messageAuthor';
import {hasPendingToolApproval} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    aiHubRunStateStore,
    isChatRunning,
    isOwnRun,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {aiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {AiHubChatKind, AiHubChatStatus} from '@/shared/middleware/graphql';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {ReactNode, createElement} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

interface ChatMessageRowI {
    author?: {displayName: string; id: string} | null;
    content: string;
    id: string;
    referencedResourcesJson?: string | null;
    role: string;
    systemMessage?: boolean;
    timestamp: number;
    toolEventsJson: string | null;
}

interface ToolApprovalRowI {
    arguments: string;
    decidedByUserId: number | null;
    executionError: string | null;
    expiresAt: number | null;
    id: string;
    status: string;
    toolName: string;
}

const {mockGetActiveRunId, mockGetChatArtifacts, mockGetChatMessages, mockGetToolApprovals, navigateMock} = vi.hoisted(
    () => ({
        mockGetActiveRunId: vi.fn<() => Promise<string | null>>(),
        mockGetChatArtifacts: vi.fn<() => Promise<unknown[]>>(),
        mockGetChatMessages: vi.fn<() => Promise<unknown[]>>(),
        mockGetToolApprovals: vi.fn<() => Promise<unknown[]>>(),
        navigateMock: vi.fn(),
    })
);

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 99})
    ),
}));

vi.mock('react-router-dom', () => ({
    useNavigate: () => navigateMock,
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (document: {toString(): string}) => async () => {
        const query = document.toString();

        if (query.includes('aiHubChatActiveRunId(')) {
            return {aiHubChatActiveRunId: await mockGetActiveRunId()};
        }

        if (query.includes('aiHubChatMessages(')) {
            return {aiHubChatMessages: await mockGetChatMessages()};
        }

        if (query.includes('aiHubChatArtifactsByAiHubChat(')) {
            return {aiHubChatArtifactsByAiHubChat: await mockGetChatArtifacts()};
        }

        if (query.includes('aiHubToolApprovals(')) {
            return {aiHubToolApprovals: await mockGetToolApprovals()};
        }

        throw new Error(`Unexpected query: ${query}`);
    },
}));

const {refreshChat, useSwitchChat} = await import('../useSwitchChat');

const buildChat = (overrides: Partial<AiHubChatI> = {}): AiHubChatI => ({
    id: 7,
    isOwner: true,
    kind: AiHubChatKind.Standard,
    lastPreview: null,
    status: AiHubChatStatus.Active,
    threadId: 'thread-target',
    title: 'Target',
    ...overrides,
});

const SENT_AT = new Date('2026-04-01T00:00:00Z');

let builtMessageCount = 0;

const buildMessage = (overrides: Partial<ChatMessageRowI>): ChatMessageRowI => ({
    content: 'hi',
    id: `event-${++builtMessageCount}`,
    role: 'user',
    timestamp: SENT_AT.getTime(),
    toolEventsJson: null,
    ...overrides,
});

const buildArtifact = (overrides: Partial<AiHubChatArtifactI> = {}): AiHubChatArtifactI => ({
    action: 'CREATED',
    artifactId: 'wf-1',
    artifactName: 'Lead Scoring',
    createdAt: Date.parse('2026-04-01T00:00:00Z'),
    id: '1',
    metadataJson: JSON.stringify({projectId: '5', projectWorkflowId: 12}),
    type: 'WORKFLOW',
    ...overrides,
});

const switchTo = async (chat: AiHubChatI): Promise<boolean | undefined> => {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    const {result} = renderHook(() => useSwitchChat(), {
        wrapper: ({children}: {children: ReactNode}) =>
            createElement(QueryClientProvider, {client: queryClient}, children),
    });

    let returned: boolean | undefined;

    await act(async () => {
        returned = await result.current(chat);
    });

    return returned;
};

describe('useSwitchChat', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        mockGetActiveRunId.mockResolvedValue(null);
        mockGetChatArtifacts.mockResolvedValue([]);
        mockGetToolApprovals.mockResolvedValue([]);

        aiHubRunStateStore.getState().reset();

        aiHubStore.setState({chatId: 'thread-source', messages: []});
        aiHubChatsStore.setState({chatActivity: {}, currentChatId: 1});
        aiChatToolCallStore.setState({order: [], toolCalls: {}});
    });

    it('updates the hub store before the chats store and navigates to the chat', async () => {
        const observedThreadIdAtChatsFlip: Array<string | undefined> = [];

        const originalSetId = aiHubChatsStore.getState().setCurrentChatId;

        aiHubChatsStore.setState({
            setCurrentChatId: (id) => {
                observedThreadIdAtChatsFlip.push(aiHubStore.getState().chatId);

                originalSetId(id);
            },
        });

        mockGetChatMessages.mockResolvedValue([buildMessage({})]);

        await switchTo(buildChat());

        expect(observedThreadIdAtChatsFlip).toEqual(['thread-target']);
        expect(aiHubChatsStore.getState().currentChatId).toBe(7);
        expect(navigateMock).toHaveBeenCalledWith('/automation/ai-hub/chats/7');

        aiHubChatsStore.setState({setCurrentChatId: originalSetId});
    });

    it('restores the resources a user message was sent with', async () => {
        mockGetChatMessages.mockResolvedValue([
            buildMessage({
                id: 'event-with-resources',
                referencedResourcesJson: JSON.stringify([{id: 'wf-1', kind: 'workflow', name: 'Lead Scoring'}]),
            }),
            buildMessage({id: 'event-without-resources'}),
        ]);

        await switchTo(buildChat());

        const messages = aiHubStore.getState().messages;

        expect(messages.find((message) => message.id === 'event-with-resources')?.metadata?.custom).toEqual({
            referencedResources: [{id: 'wf-1', kind: 'workflow', name: 'Lead Scoring'}],
        });
        expect(messages.find((message) => message.id === 'event-without-resources')?.metadata).toBeUndefined();
    });

    it('restores who sent a user message', async () => {
        mockGetChatMessages.mockResolvedValue([
            buildMessage({author: {displayName: 'Ana Horvat', id: '2'}, id: 'event-ana', systemMessage: false}),
            buildMessage({author: null, id: 'event-former', systemMessage: false}),
            buildMessage({author: null, id: 'event-system', systemMessage: true}),
            buildMessage({author: null, id: 'event-reply', role: 'assistant', systemMessage: false}),
        ]);

        await switchTo(buildChat());

        const getCustomMetadata = (id: string) =>
            aiHubStore.getState().messages.find((message) => message.id === id)?.metadata?.custom;

        expect(getCustomMetadata('event-ana')).toEqual({author: {displayName: 'Ana Horvat', id: '2'}});
        expect(getCustomMetadata('event-former')).toEqual({author: {displayName: 'Former member', id: ''}});
        expect(getCustomMetadata('event-system')).toEqual({systemMessage: true});
        expect(getCustomMetadata('event-reply')).toBeUndefined();
    });

    it('remembers an open chat as shared only when somebody else owns it', async () => {
        const sharedChat = buildChat({canParticipate: false, isOwner: false});

        mockGetChatMessages.mockResolvedValue([]);

        await switchTo(sharedChat);

        expect(aiHubChatsStore.getState().sharedChat).toBe(sharedChat);

        await switchTo(buildChat({id: 8, threadId: 'thread-own'}));

        expect(aiHubChatsStore.getState().sharedChat).toBeUndefined();
    });

    it('marks the chat running with the run id the server reports in flight, so the provider reattaches', async () => {
        mockGetActiveRunId.mockResolvedValue('run-9');
        mockGetChatMessages.mockResolvedValue([buildMessage({})]);

        await switchTo(buildChat());

        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-target')).toBe(true);
        expect(aiHubRunStateStore.getState().runIdByChat['thread-target']).toBe('run-9');
    });

    it('leaves the chat idle when no turn is in flight or the lookup fails', async () => {
        mockGetChatMessages.mockResolvedValue([buildMessage({})]);

        await switchTo(buildChat());

        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-target')).toBe(false);

        mockGetActiveRunId.mockRejectedValue(new Error('lookup failed'));

        aiHubStore.setState({chatId: 'thread-source', messages: []});

        expect(await switchTo(buildChat())).toBe(true);
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-target')).toBe(false);
    });

    it('keeps a turn started while the history was loading after the loaded history', async () => {
        let resolveMessages: (messages: ChatMessageRowI[]) => void = () => undefined;

        mockGetChatMessages.mockReturnValue(
            new Promise<ChatMessageRowI[]>((resolve) => {
                resolveMessages = resolve;
            })
        );

        const {result} = renderHook(() => useSwitchChat(), {
            wrapper: ({children}: {children: ReactNode}) =>
                createElement(QueryClientProvider, {client: new QueryClient()}, children),
        });

        let switchPromise: Promise<boolean> | undefined;

        act(() => {
            switchPromise = result.current(buildChat());
        });

        const newTurn = {content: 'sent while loading', id: 'new-turn', role: 'user' as const};

        act(() => {
            aiHubStore.setState({messages: [newTurn]});
        });

        await act(async () => {
            resolveMessages([buildMessage({content: 'earlier question'})]);

            await switchPromise;
        });

        const messages = aiHubStore.getState().messages;

        expect(messages).toHaveLength(2);
        expect(messages.at(-1)).toEqual(newTurn);
        expect(aiHubStore.getState().messagesLoading).toBe(false);
    });

    it('keeps a tool call started while the history was loading on its assistant message', async () => {
        let resolveMessages: (messages: ChatMessageRowI[]) => void = () => undefined;

        mockGetChatMessages.mockReturnValue(
            new Promise<ChatMessageRowI[]>((resolve) => {
                resolveMessages = resolve;
            })
        );

        const {result} = renderHook(() => useSwitchChat(), {
            wrapper: ({children}: {children: ReactNode}) =>
                createElement(QueryClientProvider, {client: new QueryClient()}, children),
        });

        let switchPromise: Promise<boolean> | undefined;

        act(() => {
            switchPromise = result.current(buildChat());
        });

        act(() => {
            aiHubStore.setState({
                messages: [
                    {content: 'sent while loading', id: 'user-new', role: 'user'},
                    {content: '', id: 'assistant-new', role: 'assistant'},
                ],
            });

            aiChatToolCallStore.getState().startToolCall('call-1', 'listProjects', 1, 'thread-target');
        });

        await act(async () => {
            resolveMessages([
                buildMessage({content: 'earlier question'}),
                buildMessage({content: 'earlier answer', role: 'ASSISTANT'}),
            ]);

            await switchPromise;
        });

        const toolCallMessageIndex = aiChatToolCallStore.getState().toolCalls['call-1']?.messageIndex;

        expect(aiHubStore.getState().messages[toolCallMessageIndex!]?.id).toBe('assistant-new');
    });

    it('maps user/assistant/system roles and filters tool', async () => {
        mockGetChatMessages.mockResolvedValue([
            buildMessage({content: 'hi', id: 'event-user', role: 'user'}),
            buildMessage({content: 'hello', id: 'event-assistant', role: 'assistant'}),
            buildMessage({content: 'sys', id: 'event-system', role: 'system'}),
            buildMessage({content: 'tool-payload', id: 'event-tool', role: 'tool'}),
        ]);

        await switchTo(buildChat());

        expect(aiHubStore.getState().chatId).toBe('thread-target');
        expect(aiHubStore.getState().messages).toEqual([
            {content: 'hi', createdAt: SENT_AT, id: 'event-user', role: 'user'},
            {content: 'hello', createdAt: SENT_AT, id: 'event-assistant', role: 'assistant'},
            {content: 'sys', createdAt: SENT_AT, id: 'event-system', role: 'system'},
        ]);
        expect(aiHubStore.getState().messagesLoading).toBe(false);
    });

    it('drops messages with unknown server roles instead of routing them', async () => {
        const consoleSpy = vi.spyOn(console, 'warn').mockImplementation(() => {});

        mockGetChatMessages.mockResolvedValue([
            buildMessage({content: 'kept', role: 'user'}),
            buildMessage({content: 'dropped', role: 'TOOL_USE'}),
        ]);

        await switchTo(buildChat());

        const stored = aiHubStore.getState().messages;

        expect(stored).toHaveLength(1);
        expect(stored[0]).toMatchObject({content: 'kept', role: 'user'});
        expect(consoleSpy).toHaveBeenCalledWith(expect.stringContaining('Unknown message role'));

        consoleSpy.mockRestore();
    });

    it('restores persisted tool calls as tool-call parts on the assistant row', async () => {
        mockGetChatMessages.mockResolvedValue([
            buildMessage({content: 'build it', role: 'user'}),
            buildMessage({
                content: 'Done.',
                id: 'event-done',
                role: 'assistant',
                toolEventsJson: JSON.stringify([
                    {arguments: '{"projectId":5}', id: 'call-1', kind: 'call', name: 'listWorkflows'},
                    {id: 'call-1', kind: 'result', name: 'listWorkflows', response: '[]'},
                ]),
            }),
        ]);

        await switchTo(buildChat());

        expect(aiHubStore.getState().messages[1]).toEqual({
            content: [
                {text: 'Done.', type: 'text'},
                {
                    args: {projectId: 5},
                    argsText: '{"projectId":5}',
                    result: [],
                    toolCallId: 'call-1',
                    toolName: 'listWorkflows',
                    type: 'tool-call',
                },
            ],
            createdAt: SENT_AT,
            id: 'event-done',
            role: 'assistant',
        });
    });

    it.each([
        ['"done"', 'done'],
        ['42', '42'],
        ['true', 'true'],
        ['null', 'null'],
    ])('restores the scalar tool result %s as text', async (response, expected) => {
        mockGetChatMessages.mockResolvedValue([
            buildMessage({content: 'count them', role: 'user'}),
            buildMessage({
                content: 'Counted.',
                role: 'assistant',
                toolEventsJson: JSON.stringify([
                    {arguments: '{}', id: 'call-1', kind: 'call', name: 'countWorkflows'},
                    {id: 'call-1', kind: 'result', name: 'countWorkflows', response},
                ]),
            }),
        ]);

        await switchTo(buildChat());

        const content = aiHubStore.getState().messages[1].content as unknown as Array<{result?: unknown; type: string}>;

        expect(content.find((part) => part.type === 'tool-call')?.result).toBe(expected);
    });

    it('restores the problem report card after the user has written again', async () => {
        const problemReport = {
            additionalContext: 'Edition: EE',
            description: 'The wrong column was used',
            expectedResult: 'Column B',
            kind: 'problem-report',
            operatingSystem: 'Linux amd64',
            stepsToReproduce: '1. Create an empty workflow',
            title: 'Wrong column',
            version: '1.0.0',
        };

        mockGetChatMessages.mockResolvedValue([
            buildMessage({content: 'report it', role: 'user'}),
            buildMessage({
                content: 'Please review it.',
                role: 'assistant',
                toolEventsJson: JSON.stringify([
                    {arguments: '{}', id: 'call-1', kind: 'call', name: 'reportProblem'},
                    {id: 'call-1', kind: 'result', name: 'reportProblem', response: JSON.stringify(problemReport)},
                ]),
            }),
            buildMessage({content: 'thanks', id: 'event-thanks', role: 'user'}),
        ]);

        await switchTo(buildChat());

        const content = aiHubStore.getState().messages[1].content as unknown as Array<{data?: unknown; type: string}>;

        expect(content.find((part) => part.type === 'data-problem-report')?.data).toEqual(problemReport);
    });

    it('stitches a settled approval status onto its restored approval card', async () => {
        mockGetChatMessages.mockResolvedValue([
            buildMessage({
                content: '',
                role: 'assistant',
                toolEventsJson: JSON.stringify([
                    {arguments: '{}', id: 'call-1', kind: 'call', name: 'deleteWorkflow'},
                    {
                        id: 'call-1',
                        kind: 'result',
                        name: 'deleteWorkflow',
                        response: JSON.stringify({
                            approvalId: 4,
                            awaitingApproval: true,
                            kind: 'tool-approval-request',
                            toolName: 'deleteWorkflow',
                        }),
                    },
                ]),
            }),
        ]);

        mockGetToolApprovals.mockResolvedValue([
            {
                arguments: '{}',
                decidedByUserId: 1,
                executionError: null,
                expiresAt: null,
                id: '4',
                status: 'APPROVED',
                toolName: 'deleteWorkflow',
            },
        ]);

        await switchTo(buildChat());

        const content = aiHubStore.getState().messages[0]!.content as unknown as Array<{
            data?: Record<string, unknown>;
        }>;

        const approvalPart = content.find((part) => part.data?.approvalId === 4);

        expect(approvalPart?.data).toMatchObject({resolvedBy: '1', resolvedStatus: 'APPROVED'});
    });

    describe('picker cards restored from persisted turn-ending results', () => {
        const pickerRow = (toolName: string, response: Record<string, unknown>) =>
            buildMessage({
                content: 'Please pick one:',
                role: 'ASSISTANT',
                toolEventsJson: JSON.stringify([
                    {arguments: '{}', id: `call-${toolName}`, kind: 'call', name: toolName},
                    {id: `call-${toolName}`, kind: 'result', name: toolName, response: JSON.stringify(response)},
                ]),
            });

        const findDataPart = (type: string) =>
            aiHubStore
                .getState()
                .messages.flatMap((message) =>
                    Array.isArray(message.content)
                        ? (message.content as unknown as Array<{data?: Record<string, unknown>; type?: string}>)
                        : []
                )
                .find((part) => part.type === type);

        it('restores an answered connection picker as picked, using the user pick that followed it', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Bind a Slack connection', role: 'USER'}),
                pickerRow('selectConnection', {
                    awaitingAnswer: true,
                    componentLabel: 'Slack',
                    componentName: 'slack',
                    kind: 'select-connection',
                }),
                buildMessage({content: 'User picked: Slack Engineering (ID: 1051)', role: 'USER'}),
                buildMessage({content: 'Bound.', role: 'ASSISTANT'}),
            ]);

            await switchTo(buildChat());

            expect(findDataPart('data-select-connection')?.data).toMatchObject({
                componentName: 'slack',
                pickedLabel: 'Slack Engineering',
            });
        });

        it('restores an answered property option picker as picked', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Pick the channel', role: 'USER'}),
                pickerRow('selectPropertyOption', {
                    awaitingAnswer: true,
                    componentName: 'slack',
                    kind: 'select-property-option',
                    options: [{label: 'general', value: 'C1'}],
                    propertyName: 'channel',
                }),
                buildMessage({content: 'User picked: general (value: C1)', role: 'USER'}),
            ]);

            await switchTo(buildChat());

            expect(findDataPart('data-select-property-option')?.data).toMatchObject({pickedLabel: 'general'});
        });

        it('keeps the latest unanswered picker interactive', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Bind a Slack connection', role: 'USER'}),
                pickerRow('selectConnection', {
                    awaitingAnswer: true,
                    componentLabel: 'Slack',
                    componentName: 'slack',
                    kind: 'select-connection',
                }),
            ]);

            await switchTo(buildChat());

            const pickerData = findDataPart('data-select-connection')?.data;

            expect(pickerData).toMatchObject({componentName: 'slack'});
            expect(pickerData?.pickedLabel).toBeUndefined();
        });

        it('restores an unanswered workflow question as an answerable card that sends the bare answer', async () => {
            const questionResult = {
                answerFormat: 'plain',
                awaitingAnswer: true,
                kind: 'ask-user-question',
                questions: [{multiSelect: false, options: [{label: 'Blue'}, {label: 'Red'}], question: 'Which room?'}],
            };

            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Book a room',
                    role: 'USER',
                    toolEventsJson: JSON.stringify([
                        {arguments: '{}', id: 'workflow-question-1', kind: 'call', name: 'askWorkflowQuestion'},
                        {
                            id: 'workflow-question-1',
                            kind: 'result',
                            name: 'askWorkflowQuestion',
                            response: JSON.stringify(questionResult),
                        },
                    ]),
                }),
            ]);

            await switchTo(buildChat({kind: AiHubChatKind.WorkflowChat}));

            expect(findDataPart('data-ask-user-question')?.data).toEqual(questionResult);
        });

        const toToolEvents = (id: string, name: string, response: Record<string, unknown>) => [
            {arguments: '{}', id, kind: 'call', name},
            {id, kind: 'result', name, response: JSON.stringify(response)},
        ];

        const approvalRequestEvents = toToolEvents('workflow-chat-1', 'requestWorkflowApproval', {
            formTitle: 'Send the report?',
            hasInputs: false,
            jobId: 77,
            kind: 'approval-request',
            resumeId: 'token',
            resumeUrl: 'http://localhost/job/resume/token',
        });

        it('restores an open workflow approval as a card to decide, even after another message', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Send the report',
                    role: 'USER',
                    toolEventsJson: JSON.stringify(approvalRequestEvents),
                }),
                buildMessage({content: 'Hello?', role: 'USER'}),
            ]);

            await switchTo(buildChat({kind: AiHubChatKind.WorkflowChat}));

            expect(findDataPart('data-approval-request')?.data).toEqual({
                formTitle: 'Send the report?',
                hasInputs: false,
                kind: 'approval-request',
                resumeId: 'token',
            });
            expect(aiHubChatsStore.getState().chatActivity['thread-target']).toBe('paused');
        });

        it('does not show a chat as waiting for an approval that has expired', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Send the report',
                    role: 'USER',
                    toolEventsJson: JSON.stringify(
                        toToolEvents('workflow-chat-1', 'requestWorkflowApproval', {
                            expiresAt: '2026-04-01T00:00:00Z',
                            kind: 'approval-request',
                            resumeId: 'token',
                        })
                    ),
                }),
            ]);

            await switchTo(buildChat({kind: AiHubChatKind.WorkflowChat}));

            expect(findDataPart('data-approval-request')).toBeDefined();
            expect(aiHubChatsStore.getState().chatActivity['thread-target']).toBeUndefined();
        });

        it('does not show a chat as waiting while its turn is still running', async () => {
            mockGetActiveRunId.mockResolvedValue('run-9');
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Send the report',
                    role: 'USER',
                    toolEventsJson: JSON.stringify(approvalRequestEvents),
                }),
            ]);

            await switchTo(buildChat({kind: AiHubChatKind.WorkflowChat}));

            expect(aiHubChatsStore.getState().chatActivity['thread-target']).toBeUndefined();
        });

        it.each([true, false])('restores a workflow approval decided with approved %s as decided', async (approved) => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Send the report',
                    role: 'USER',
                    toolEventsJson: JSON.stringify([
                        ...approvalRequestEvents,
                        ...toToolEvents('workflow-chat-2', 'decideWorkflowApproval', {
                            approved,
                            kind: 'approval-decision',
                            resumeId: 'token',
                        }),
                    ]),
                }),
                buildMessage({content: 'Done.', role: 'ASSISTANT'}),
            ]);

            await switchTo(buildChat({kind: AiHubChatKind.WorkflowChat}));

            expect(findDataPart('data-approval-request')?.data).toMatchObject({approved, resumeId: 'token'});
            expect(aiHubChatsStore.getState().chatActivity['thread-target']).toBeUndefined();
            expect(findDataPart('tool-call')).toBeUndefined();
        });

        const SLACK_PICKER = {
            awaitingAnswer: true,
            componentLabel: 'Slack',
            componentName: 'slack',
            kind: 'select-connection',
        };

        const CHANNEL_PICKER = {
            awaitingAnswer: true,
            componentName: 'slack',
            kind: 'select-property-option',
            options: [{label: 'general', value: 'C1'}],
            propertyName: 'channel',
        };

        const findDataParts = (type: string) =>
            aiHubStore
                .getState()
                .messages.flatMap((message) =>
                    Array.isArray(message.content)
                        ? (message.content as unknown as Array<{data?: Record<string, unknown>; type?: string}>)
                        : []
                )
                .filter((part) => part.type === type);

        it('restores a property option picker whose value contains a closing parenthesis', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Pick the channel', role: 'USER'}),
                pickerRow('selectPropertyOption', CHANNEL_PICKER),
                buildMessage({content: 'User picked: general (value: f(x))', role: 'USER'}),
            ]);

            await switchTo(buildChat());

            expect(findDataPart('data-select-property-option')?.data).toMatchObject({pickedLabel: 'general'});
        });

        it('drops an answered picker when the user replied with free text instead of a pick', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Bind a Slack connection', role: 'USER'}),
                pickerRow('selectConnection', SLACK_PICKER),
                buildMessage({content: 'Actually, use Gmail instead.', role: 'USER'}),
            ]);

            await switchTo(buildChat());

            expect(findDataParts('data-select-connection')).toEqual([]);
        });

        it('does not label a stale picker from a following row that is not its kind of pick', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Bind a Slack connection', role: 'USER'}),
                pickerRow('selectConnection', SLACK_PICKER),
                buildMessage({content: 'User picked: general (value: C1)', role: 'USER'}),
            ]);

            await switchTo(buildChat());

            expect(findDataParts('data-select-connection')).toEqual([]);
        });

        it('does not copy one pick onto two pickers of the same kind in one row', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Bind Slack and Gmail', role: 'USER'}),
                buildMessage({
                    content: 'Pick both:',
                    role: 'ASSISTANT',
                    toolEventsJson: JSON.stringify([
                        {arguments: '{}', id: 'call-slack', kind: 'call', name: 'selectConnection'},
                        {arguments: '{}', id: 'call-gmail', kind: 'call', name: 'selectConnection'},
                        {
                            id: 'call-slack',
                            kind: 'result',
                            name: 'selectConnection',
                            response: JSON.stringify(SLACK_PICKER),
                        },
                        {
                            id: 'call-gmail',
                            kind: 'result',
                            name: 'selectConnection',
                            response: JSON.stringify({
                                ...SLACK_PICKER,
                                componentLabel: 'Gmail',
                                componentName: 'gmail',
                            }),
                        },
                    ]),
                }),
                buildMessage({content: 'User picked: Slack Engineering (ID: 1)', role: 'USER'}),
            ]);

            await switchTo(buildChat());

            expect(findDataParts('data-select-connection').filter((part) => part.data?.pickedLabel != null)).toEqual(
                []
            );
        });

        it('labels only the picker whose kind matches the pick when a row holds one of each', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Bind Slack and pick the channel', role: 'USER'}),
                buildMessage({
                    content: 'Pick both:',
                    role: 'ASSISTANT',
                    toolEventsJson: JSON.stringify([
                        {arguments: '{}', id: 'call-connection', kind: 'call', name: 'selectConnection'},
                        {arguments: '{}', id: 'call-channel', kind: 'call', name: 'selectPropertyOption'},
                        {
                            id: 'call-connection',
                            kind: 'result',
                            name: 'selectConnection',
                            response: JSON.stringify(SLACK_PICKER),
                        },
                        {
                            id: 'call-channel',
                            kind: 'result',
                            name: 'selectPropertyOption',
                            response: JSON.stringify(CHANNEL_PICKER),
                        },
                    ]),
                }),
                buildMessage({content: 'User picked: Slack Engineering (ID: 1)', role: 'USER'}),
            ]);

            await switchTo(buildChat());

            expect(findDataParts('data-select-connection')).toEqual([
                expect.objectContaining({data: expect.objectContaining({pickedLabel: 'Slack Engineering'})}),
            ]);
            expect(findDataParts('data-select-property-option')).toEqual([]);
        });

        it('does not label a stale picker from an approval continuation row', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Bind a Slack connection', role: 'USER'}),
                pickerRow('selectConnection', SLACK_PICKER),
                buildMessage({content: '[tool-approval #3 rejected]\nTool: deleteWorkflow', role: 'USER'}),
            ]);

            await switchTo(buildChat());

            expect(findDataParts('data-select-connection')).toEqual([]);
        });
    });

    describe('tool approval cards whose gated tool result was never persisted', () => {
        const DELETE_ARGUMENTS = '{"workflowId": "a5667d0f"}';

        const gatedCallToolEventsJson = JSON.stringify([
            {arguments: DELETE_ARGUMENTS, id: 'call-delete', kind: 'call', name: 'deleteWorkflow'},
        ]);

        const gatedCallRow = buildMessage({
            content: 'Deleting the workflow "H6 Check".',
            role: 'ASSISTANT',
            toolEventsJson: gatedCallToolEventsJson,
        });

        const gatedCallOnUserRow = buildMessage({
            content: 'Delete the workflow "H6 Check".',
            role: 'USER',
            toolEventsJson: gatedCallToolEventsJson,
        });

        const persistedEnvelopeRow = buildMessage({
            content: 'Delete the workflow "H6 Check".',
            role: 'USER',
            toolEventsJson: JSON.stringify([
                {arguments: DELETE_ARGUMENTS, id: 'call-delete', kind: 'call', name: 'deleteWorkflow'},
                {
                    id: 'call-delete',
                    kind: 'result',
                    name: 'deleteWorkflow',
                    response: JSON.stringify({
                        approvalId: 3,
                        arguments: {workflowId: 'a5667d0f'},
                        awaitingApproval: true,
                        kind: 'tool-approval-request',
                        toolName: 'deleteWorkflow',
                    }),
                },
            ]),
        });

        const buildApproval = (overrides: Partial<ToolApprovalRowI> = {}): ToolApprovalRowI => ({
            arguments: DELETE_ARGUMENTS,
            decidedByUserId: 1,
            executionError: null,
            expiresAt: null,
            id: '3',
            status: 'REJECTED',
            toolName: 'deleteWorkflow',
            ...overrides,
        });

        const findApprovalCards = () =>
            aiHubStore
                .getState()
                .messages.flatMap((message) =>
                    Array.isArray(message.content)
                        ? (message.content as Array<{data?: Record<string, unknown>; type?: string}>)
                        : []
                )
                .filter((part) => part.type === 'data-tool-approval-request');

        const findContinuationRows = () =>
            aiHubStore.getState().messages.filter((message) => {
                const text =
                    typeof message.content === 'string'
                        ? message.content
                        : (message.content as unknown as Array<{text?: string}>)
                              .map((part) => part.text ?? '')
                              .join('');

                return text.startsWith('[tool-approval #');
            });

        it.each([
            ['an assistant row', gatedCallRow],
            ['the user row it was attached to', gatedCallOnUserRow],
        ])(
            'rebuilds the resolved card in place of the continuation status row (call on %s)',
            async (_label, callRow) => {
                mockGetChatMessages.mockResolvedValue([
                    callRow,
                    buildMessage({content: '[tool-approval #3 rejected]\nTool: deleteWorkflow', role: 'USER'}),
                    buildMessage({content: 'The deletion was rejected.', role: 'ASSISTANT'}),
                ]);
                mockGetToolApprovals.mockResolvedValue([buildApproval()]);

                await switchTo(buildChat());

                expect(findContinuationRows()).toEqual([]);

                const cards = findApprovalCards();

                expect(cards).toHaveLength(1);
                expect(cards[0]!.data).toMatchObject({
                    approvalId: 3,
                    arguments: {workflowId: 'a5667d0f'},
                    kind: 'tool-approval-request',
                    resolvedBy: '1',
                    resolvedStatus: 'REJECTED',
                    toolName: 'deleteWorkflow',
                });

                const messages = aiHubStore.getState().messages;
                const cardMessageIndex = messages.findIndex(
                    (message) =>
                        Array.isArray(message.content) &&
                        (message.content as Array<{type?: string}>).some(
                            (part) => part.type === 'data-tool-approval-request'
                        )
                );

                expect(messages[cardMessageIndex]!.role).toBe('assistant');
                expect(messages[cardMessageIndex + 1]!.content).toBe('The deletion was rejected.');
            }
        );

        it('drops the continuation status row when the card was restored from the persisted tool result', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: '',
                    role: 'ASSISTANT',
                    toolEventsJson: JSON.stringify([
                        {arguments: DELETE_ARGUMENTS, id: 'call-delete', kind: 'call', name: 'deleteWorkflow'},
                        {
                            id: 'call-delete',
                            kind: 'result',
                            name: 'deleteWorkflow',
                            response: JSON.stringify({
                                approvalId: 3,
                                arguments: {workflowId: 'a5667d0f'},
                                awaitingApproval: true,
                                kind: 'tool-approval-request',
                                toolName: 'deleteWorkflow',
                            }),
                        },
                    ]),
                }),
                buildMessage({content: '[tool-approval #3 rejected]\nTool: deleteWorkflow', role: 'USER'}),
            ]);
            mockGetToolApprovals.mockResolvedValue([buildApproval()]);

            await switchTo(buildChat());

            expect(findContinuationRows()).toEqual([]);
            expect(findApprovalCards()).toHaveLength(1);
            expect(findApprovalCards()[0]!.data).toMatchObject({approvalId: 3, resolvedStatus: 'REJECTED'});
        });

        it.each(['SUPERSEDED', 'EXPIRED'] as const)(
            'renders a %s approval with no continuation row from the persisted request',
            async (status) => {
                mockGetChatMessages.mockResolvedValue([
                    persistedEnvelopeRow,
                    buildMessage({content: 'Never mind, keep it.', role: 'USER'}),
                ]);
                mockGetToolApprovals.mockResolvedValue([buildApproval({decidedByUserId: null, status})]);

                await switchTo(buildChat());

                const cards = findApprovalCards();

                expect(cards).toHaveLength(1);
                expect(cards[0]!.data).toMatchObject({approvalId: 3, resolvedStatus: status});
                expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(false);
            }
        );

        it('treats a pending approval past its expiry as expired, not actionable', async () => {
            mockGetChatMessages.mockResolvedValue([persistedEnvelopeRow]);
            mockGetToolApprovals.mockResolvedValue([
                buildApproval({
                    decidedByUserId: null,
                    expiresAt: Date.parse('2026-01-01T00:00:00.000Z'),
                    status: 'PENDING',
                }),
            ]);

            await switchTo(buildChat());

            expect(findApprovalCards()[0]!.data).toMatchObject({approvalId: 3, resolvedStatus: 'EXPIRED'});
            expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(false);
        });

        it('does not append an actionable card for an expired pending approval with no persisted request', async () => {
            mockGetChatMessages.mockResolvedValue([gatedCallRow]);
            mockGetToolApprovals.mockResolvedValue([
                buildApproval({
                    decidedByUserId: null,
                    expiresAt: Date.parse('2026-01-01T00:00:00.000Z'),
                    status: 'PENDING',
                }),
            ]);

            await switchTo(buildChat());

            expect(hasPendingToolApproval(aiHubStore.getState().messages)).toBe(false);
        });

        it('rebuilds a still-pending card at the end of the transcript so it stays answerable', async () => {
            mockGetChatMessages.mockResolvedValue([gatedCallRow]);
            mockGetToolApprovals.mockResolvedValue([buildApproval({decidedByUserId: null, status: 'PENDING'})]);

            await switchTo(buildChat());

            const messages = aiHubStore.getState().messages;
            const lastMessage = messages[messages.length - 1]!;
            const lastParts = lastMessage.content as Array<{data?: Record<string, unknown>; type?: string}>;

            expect(lastMessage.role).toBe('assistant');
            expect(lastParts[0]!.type).toBe('data-tool-approval-request');
            expect(aiHubChatsStore.getState().chatActivity['thread-target']).toBe('paused');
            expect(lastParts[0]!.data).toMatchObject({approvalId: 3, awaitingApproval: true});
            expect(lastParts[0]!.data!.resolvedStatus).toBeUndefined();
        });

        it('reports failure instead of dropping the approval cards when the approvals lookup fails', async () => {
            mockGetChatMessages.mockResolvedValue([
                gatedCallRow,
                buildMessage({content: '[tool-approval #3 rejected]\nTool: deleteWorkflow', role: 'USER'}),
            ]);
            mockGetToolApprovals.mockRejectedValue(new Error('unavailable'));

            const returned = await switchTo(buildChat());

            expect(returned).toBe(false);
            expect(findApprovalCards()).toEqual([]);
        });
    });

    it('switches optimistically and returns false when the messages request rejects', async () => {
        const failure = new Error('network down');

        mockGetChatMessages.mockRejectedValue(failure);

        const returned = await switchTo(buildChat());

        expect(returned).toBe(false);
        expect(aiHubStore.getState().chatId).toBe('thread-target');
        expect(aiHubStore.getState().messages).toEqual([]);
        expect(aiHubStore.getState().messagesLoading).toBe(false);
        expect(aiHubChatsStore.getState().currentChatId).toBe(7);
    });

    it('loads nothing and reports failure while the workspace id is unset', async () => {
        vi.mocked(useWorkspaceStore).mockImplementation(((
            selector: (state: {currentWorkspaceId: number | undefined}) => unknown
        ) => selector({currentWorkspaceId: undefined})) as typeof useWorkspaceStore);

        const returned = await switchTo(buildChat());

        vi.mocked(useWorkspaceStore).mockImplementation(((
            selector: (state: {currentWorkspaceId: number | undefined}) => unknown
        ) => selector({currentWorkspaceId: 99})) as typeof useWorkspaceStore);

        expect(returned).toBe(false);
        expect(mockGetChatMessages).not.toHaveBeenCalled();
        expect(mockGetToolApprovals).not.toHaveBeenCalled();
    });

    it('keys each row by its server id and each synthetic message by a stable id of its own', async () => {
        mockGetChatMessages.mockResolvedValue([
            buildMessage({
                content: 'Bind a Slack connection',
                id: 'event-bind',
                role: 'USER',
                toolEventsJson: JSON.stringify([
                    {arguments: '{}', id: 'call-list', kind: 'call', name: 'listConnections'},
                    {id: 'call-list', kind: 'result', name: 'listConnections', response: '[]'},
                ]),
            }),
            buildMessage({content: 'Pick one:', id: 'event-pick', role: 'ASSISTANT'}),
            buildMessage({content: '[tool-approval #4] approved', id: 'event-continuation', role: 'USER'}),
            buildMessage({content: 'Bound.', id: 'event-bound', role: 'ASSISTANT'}),
        ]);
        mockGetToolApprovals.mockResolvedValue([
            {
                arguments: '{}',
                decidedByUserId: 1,
                executionError: null,
                expiresAt: null,
                id: '4',
                status: 'APPROVED',
                toolName: 'bindConnection',
            },
        ]);
        mockGetChatArtifacts.mockResolvedValue([buildArtifact()]);

        await switchTo(buildChat());

        expect(aiHubStore.getState().messages.map((message) => message.id)).toEqual([
            'event-bind',
            'event-bind-tools',
            'event-pick',
            'tool-approval-4',
            'event-bound',
        ]);
    });

    it('starts a new transcript as soon as the switch begins', async () => {
        const transcriptGeneration = aiHubStore.getState().transcriptGeneration;
        const observedGenerations: number[] = [];

        mockGetChatMessages.mockImplementation(async () => {
            observedGenerations.push(aiHubStore.getState().transcriptGeneration);

            return [];
        });

        await switchTo(buildChat());

        expect(observedGenerations).toEqual([transcriptGeneration + 1]);
    });

    it('leaves the focused chat and its streaming reply alone when that chat is selected again', async () => {
        const streamingReply = {content: 'partial answer', id: 'streaming-reply', role: 'assistant' as const};

        aiHubStore.setState({chatId: 'thread-target', messages: [streamingReply], messagesLoading: false});
        aiHubChatsStore.setState({currentChatId: 7, ownChatId: 7});

        const transcriptGeneration = aiHubStore.getState().transcriptGeneration;

        expect(await switchTo(buildChat())).toBe(true);

        expect(aiHubStore.getState().messages).toEqual([streamingReply]);
        expect(aiHubStore.getState().transcriptGeneration).toBe(transcriptGeneration);
        expect(mockGetChatMessages).not.toHaveBeenCalled();
    });

    it('returns true on success', async () => {
        mockGetChatMessages.mockResolvedValue([buildMessage({})]);

        expect(await switchTo(buildChat())).toBe(true);
    });

    describe('artifact link card rehydration', () => {
        beforeEach(() => {
            mockGetChatMessages.mockResolvedValue([]);
        });

        it.each(['CREATED', 'UPDATED', 'REFERENCED'] as const)(
            'rehydrates a %s workflow artifact as an openWorkflowTab tool-call card',
            async (action) => {
                mockGetChatArtifacts.mockResolvedValue([buildArtifact({action})]);

                await switchTo(buildChat());

                const messages = aiHubStore.getState().messages;

                expect(messages).toHaveLength(1);
                expect(messages[0]!.content).toEqual([
                    expect.objectContaining({
                        args: {name: 'Lead Scoring', projectId: '5', projectWorkflowId: 12, workflowId: 'wf-1'},
                        toolCallId: 'rehydrated-artifact-1',
                        toolName: 'openWorkflowTab',
                        type: 'tool-call',
                    }),
                ]);
            }
        );

        it.each([
            ['A2A_SERVER', 'openA2aServerTab', 'a2aServerId'],
            ['API_COLLECTION', 'openApiCollectionTab', 'apiCollectionId'],
            ['BINARY_FILE', 'openFileTab', 'assetFileId'],
            ['DATA_SYNC', 'openDataSyncTab', 'dataSyncId'],
            ['FILE', 'openFileTab', 'assetFileId'],
            ['KNOWLEDGE_BASE', 'openKnowledgeBaseTab', 'knowledgeBaseId'],
            ['MCP_SERVER', 'openMcpServerTab', 'mcpServerId'],
            ['PROJECT_DEPLOYMENT', 'openProjectDeploymentTab', 'projectDeploymentId'],
            ['WORKFLOW_EXECUTION', 'openWorkflowExecutionTab', 'workflowExecutionId'],
        ])('rebuilds the card of a %s artifact', async (type, toolName, idArgument) => {
            mockGetChatArtifacts.mockResolvedValue([
                buildArtifact({action: 'CREATED', artifactId: '9', artifactName: 'Orders', type}),
            ]);

            await switchTo(buildChat());

            expect(aiHubStore.getState().messages[0]!.content).toEqual([
                expect.objectContaining({args: {[idArgument]: '9', name: 'Orders'}, toolName}),
            ]);
        });

        it('rebuilds one card per workflow even when it was recorded twice', async () => {
            mockGetChatArtifacts.mockResolvedValue([
                buildArtifact({action: 'CREATED', id: '1', type: 'WORKFLOW'}),
                buildArtifact({action: 'REFERENCED', id: '2', type: 'WORKFLOW'}),
            ]);

            await switchTo(buildChat());

            expect(aiHubStore.getState().messages[0]!.content).toHaveLength(1);
        });

        it('restores a persisted openWorkflowTab call where it was made, under the current workflow name', async () => {
            const openArguments = JSON.stringify({
                name: 'Old Name',
                projectId: '5',
                projectWorkflowId: 12,
                workflowId: 'wf-1',
            });

            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Build it',
                    id: 'event-ask',
                    role: 'USER',
                    toolEventsJson: JSON.stringify([
                        {arguments: openArguments, id: 'call-1', kind: 'call', name: 'openWorkflowTab'},
                        {id: 'call-1', kind: 'result', name: 'openWorkflowTab', response: '{"opened":true}'},
                    ]),
                }),
                buildMessage({content: 'Built.', id: 'event-built', role: 'ASSISTANT'}),
                buildMessage({content: 'thanks', id: 'event-thanks', role: 'USER'}),
            ]);
            mockGetChatArtifacts.mockResolvedValue([buildArtifact()]);

            await switchTo(buildChat());

            const messages = aiHubStore.getState().messages;

            expect(messages.map((message) => message.id)).toEqual([
                'event-ask',
                'event-ask-tools',
                'event-built',
                'event-thanks',
            ]);
            expect(messages[1]!.content).toEqual([
                expect.objectContaining({
                    args: {name: 'Lead Scoring', projectId: '5', projectWorkflowId: 12, workflowId: 'wf-1'},
                    toolCallId: 'call-1',
                    toolName: 'openWorkflowTab',
                    type: 'tool-call',
                }),
            ]);
        });

        it('still adds the card of an artifact whose restored open call had failed', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Show the file',
                    id: 'event-ask',
                    role: 'USER',
                    toolEventsJson: JSON.stringify([
                        {
                            arguments: JSON.stringify({assetFileId: '3', name: 'report.md'}),
                            id: 'call-1',
                            kind: 'call',
                            name: 'openFileTab',
                        },
                        {id: 'call-1', kind: 'result', name: 'openFileTab', response: '{"error":"not found"}'},
                    ]),
                }),
                buildMessage({content: 'Here it is.', id: 'event-shown', role: 'ASSISTANT'}),
            ]);
            mockGetChatArtifacts.mockResolvedValue([
                buildArtifact({artifactId: '3', artifactName: 'report.md', metadataJson: null, type: 'FILE'}),
            ]);

            await switchTo(buildChat());

            const openParts = aiHubStore
                .getState()
                .messages.flatMap((message) => (Array.isArray(message.content) ? message.content : []))
                .filter((part) => part.type === 'tool-call' && part.toolName === 'openFileTab');

            expect(openParts).toEqual([
                expect.objectContaining({result: {error: 'not found'}}),
                expect.objectContaining({result: {opened: true}}),
            ]);
        });

        it('restores a persisted openAiAgentTab call where it was made instead of after the last reply', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Show the agent',
                    id: 'event-ask',
                    role: 'USER',
                    toolEventsJson: JSON.stringify([
                        {
                            arguments: JSON.stringify({aiAgentId: 'agent-1', name: 'Support Agent'}),
                            id: 'call-1',
                            kind: 'call',
                            name: 'openAiAgentTab',
                        },
                    ]),
                }),
                buildMessage({content: 'Here it is.', id: 'event-shown', role: 'ASSISTANT'}),
            ]);
            mockGetChatArtifacts.mockResolvedValue([
                buildArtifact({
                    action: 'REFERENCED',
                    artifactId: 'agent-1',
                    artifactName: 'Support Agent',
                    metadataJson: null,
                    type: 'AI_AGENT',
                }),
            ]);

            await switchTo(buildChat());

            expect(aiHubStore.getState().messages.map((message) => message.id)).toEqual([
                'event-ask',
                'event-ask-tools',
                'event-shown',
            ]);
        });

        it.each([
            {
                arguments: {customComponentId: 'component-1', name: 'Invoice Parser'},
                artifactId: 'component-1',
                toolName: 'openCustomComponentTab',
                type: 'CUSTOM_COMPONENT' as const,
            },
            {
                arguments: {name: 'Nightly Sync', projectId: 'project-1'},
                artifactId: 'project-1',
                toolName: 'openCodeWorkflowTab',
                type: 'CODE_WORKFLOW' as const,
            },
        ])(
            'restores a persisted $toolName call where it was made',
            async ({arguments: openArguments, artifactId, toolName, type}) => {
                mockGetChatMessages.mockResolvedValue([
                    buildMessage({
                        content: 'Show it',
                        id: 'event-ask',
                        role: 'USER',
                        toolEventsJson: JSON.stringify([
                            {arguments: JSON.stringify(openArguments), id: 'call-1', kind: 'call', name: toolName},
                        ]),
                    }),
                    buildMessage({content: 'Here it is.', id: 'event-shown', role: 'ASSISTANT'}),
                ]);
                mockGetChatArtifacts.mockResolvedValue([
                    buildArtifact({
                        action: 'REFERENCED',
                        artifactId,
                        artifactName: openArguments.name,
                        metadataJson: null,
                        type,
                    }),
                ]);

                await switchTo(buildChat());

                expect(aiHubStore.getState().messages.map((message) => message.id)).toEqual([
                    'event-ask',
                    'event-ask-tools',
                    'event-shown',
                ]);
            }
        );

        it('adds the card of a workflow whose persisted open call cannot identify it to the last reply', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Opened.',
                    id: 'event-opened',
                    role: 'assistant',
                    toolEventsJson: JSON.stringify([
                        {arguments: '{}', id: 'call-1', kind: 'call', name: 'openWorkflowTab'},
                    ]),
                }),
            ]);
            mockGetChatArtifacts.mockResolvedValue([buildArtifact()]);

            await switchTo(buildChat());

            const messages = aiHubStore.getState().messages;

            expect(messages.map((message) => message.id)).toEqual(['event-opened']);
            expect(messages[0].content).toEqual([
                {text: 'Opened.', type: 'text'},
                expect.objectContaining({toolCallId: 'rehydrated-artifact-1', toolName: 'openWorkflowTab'}),
            ]);
        });

        it('adds a card to the reply of the turn that made the artifact', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Build it',
                    id: 'event-build',
                    role: 'USER',
                    timestamp: Date.parse('2026-04-01T00:00:00Z'),
                }),
                buildMessage({
                    content: 'Built.',
                    id: 'event-built',
                    role: 'ASSISTANT',
                    timestamp: Date.parse('2026-04-01T00:01:00Z'),
                }),
                buildMessage({
                    content: 'Thanks',
                    id: 'event-thanks',
                    role: 'USER',
                    timestamp: Date.parse('2026-04-01T00:02:00Z'),
                }),
                buildMessage({
                    content: 'You are welcome.',
                    id: 'event-welcome',
                    role: 'ASSISTANT',
                    timestamp: Date.parse('2026-04-01T00:03:00Z'),
                }),
            ]);
            mockGetChatArtifacts.mockResolvedValue([buildArtifact({createdAt: Date.parse('2026-04-01T00:00:30Z')})]);

            await switchTo(buildChat());

            const messages = aiHubStore.getState().messages;

            expect(messages.map((message) => message.id)).toEqual([
                'event-build',
                'event-built',
                'event-thanks',
                'event-welcome',
            ]);
            expect(messages[1].content).toEqual([
                {text: 'Built.', type: 'text'},
                expect.objectContaining({toolName: 'openWorkflowTab'}),
            ]);
            expect(messages[3].content).toBe('You are welcome.');
        });

        it('does not restore a persisted openWorkflowTab call twice', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({
                    content: 'Opened.',
                    id: 'event-opened',
                    role: 'assistant',
                    toolEventsJson: JSON.stringify([
                        {arguments: '{}', id: 'call-1', kind: 'call', name: 'openWorkflowTab'},
                    ]),
                }),
            ]);

            await switchTo(buildChat());

            expect(aiHubStore.getState().messages).toEqual([
                {content: 'Opened.', createdAt: SENT_AT, id: 'event-opened', role: 'assistant'},
            ]);
        });
    });
});

describe('the user of an active run', () => {
    const switchToRunningChat = async (activeRunUserId: number | null) => {
        mockGetActiveRunId.mockResolvedValue('run-1');
        mockGetChatMessages.mockResolvedValue([]);
        mockGetChatArtifacts.mockResolvedValue([]);
        mockGetToolApprovals.mockResolvedValue([]);

        vi.stubGlobal(
            'fetch',
            vi.fn(async () =>
                activeRunUserId === null
                    ? new Response(null, {status: 503})
                    : new Response(
                          JSON.stringify([
                              {
                                  activeRunId: 'run-1',
                                  activeRunUserId,
                                  eventVersion: 1,
                                  pendingApproval: false,
                                  threadId: 'thread-target',
                              },
                          ])
                      )
            )
        );

        authenticationStore.setState({account: {id: 1} as never});
        aiHubChatsStore.getState().reset();
        aiHubRunStateStore.getState().reset();
        aiHubStore.setState({chatId: 'thread-other', messages: []});

        const {result} = renderHook(() => useSwitchChat(), {
            wrapper: ({children}: {children: ReactNode}) =>
                createElement(QueryClientProvider, {client: new QueryClient()}, children),
        });

        await act(() => result.current(buildChat()));

        vi.unstubAllGlobals();

        return isOwnRun(aiHubRunStateStore.getState(), 'thread-target');
    };

    it.each([
        ['the current user', 1, true],
        ['another person', 2, false],
        ['nobody it can name', null, false],
    ])('is %s', async (_name, activeRunUserId, own) => {
        await expect(switchToRunningChat(activeRunUserId)).resolves.toBe(own);

        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-target')).toBe(true);
    });
});

describe('refreshChat', () => {
    const refresh = (activeRunId: string | null = null, ownRunEnded = false) =>
        refreshChat({
            activeRunId,
            chat: {id: 7, threadId: 'thread-target'},
            ownRunEnded,
            queryClient: new QueryClient({defaultOptions: {queries: {retry: false}}}),
            workspaceId: 99,
        });

    beforeEach(() => {
        mockGetChatArtifacts.mockResolvedValue([]);
        mockGetToolApprovals.mockResolvedValue([]);
        mockGetChatMessages.mockResolvedValue([buildMessage({id: 'event-new'})]);

        aiHubChatsStore.getState().reset();
        aiHubRunStateStore.getState().reset();
        aiHubStore.setState({
            chatId: 'thread-target',
            messages: [{content: 'hi', id: 'event-old', role: 'user'}],
            messagesLoading: false,
            transcriptGeneration: 1,
        });
    });

    const messageIds = () => aiHubStore.getState().messages.map((message) => message.id);

    it('replaces the transcript without showing the loading state', async () => {
        const loadingStates: boolean[] = [];

        const unsubscribe = aiHubStore.subscribe((state) => loadingStates.push(state.messagesLoading));

        await expect(refresh()).resolves.toBe('refreshed');

        unsubscribe();

        expect(messageIds()).toEqual(['event-new']);
        expect(loadingStates).not.toContain(true);
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-target')).toBe(false);
    });

    it('marks the run of another person as running, so the provider attaches to it', async () => {
        await refresh('run-ana');

        expect(aiHubRunStateStore.getState().runIdByChat['thread-target']).toBe('run-ana');
        expect(isChatRunning(aiHubRunStateStore.getState(), 'thread-target')).toBe(true);
        expect(aiHubStore.getState().transcriptGeneration).toBe(2);
    });

    it('drops the result when a local turn started while it loaded', async () => {
        const refreshing = refresh();

        aiHubRunStateStore.getState().setChatRunning('thread-target', true);

        await expect(refreshing).resolves.toBe('failed');

        expect(messageIds()).toEqual(['event-old']);
    });

    it('keeps the transcript when the load fails', async () => {
        mockGetChatMessages.mockRejectedValue(new Error('offline'));

        await expect(refresh()).resolves.toBe('failed');

        expect(messageIds()).toEqual(['event-old']);
    });

    it('keeps the error of the last turn', async () => {
        const runError = {
            content: [{data: {message: 'The model is unavailable'}, type: 'data-run-error' as const}],
            id: 'run-error',
            role: 'assistant' as const,
        };

        aiHubStore.setState({messages: [{content: 'hi', id: 'event-new', role: 'user'}, runError]});

        await refresh();

        expect(messageIds()).toEqual(['event-new', 'run-error']);
    });

    it('clears the retry banner, which belongs to the replaced transcript', async () => {
        aiChatRetryableErrorStore
            .getState()
            .setError({errorMessage: 'No model', lastUserMessage: 'hi', toolName: 'buildWorkflow'});

        await refresh();

        expect(aiChatRetryableErrorStore.getState().currentError).toBeUndefined();
    });

    describe('after an own run or with an open card', () => {
        const questions = [{header: 'Source', options: [], question: 'Which source?'}];

        const questionResult = JSON.stringify({awaitingAnswer: true, kind: 'ask-user-question', questions});

        const questionCard = {
            content: [{data: {questions}, type: 'data-ask-user-question' as const}],
            id: 'local-card',
            role: 'assistant' as const,
        };

        const localTurn = [
            {content: 'Score the leads', id: 'event-mine', role: 'user' as const},
            {content: 'One question.', id: 'local-reply', role: 'assistant' as const},
            questionCard,
        ];

        const savedTurn = (reply = 'One question.') => [
            buildMessage({content: 'Score the leads', id: 'event-mine'}),
            buildMessage({
                content: reply,
                id: 'event-reply',
                role: 'assistant',
                toolEventsJson: JSON.stringify([
                    {arguments: '{}', id: 'call-1', kind: 'call', name: 'askUserQuestion'},
                    {id: 'call-1', kind: 'result', name: 'askUserQuestion', response: questionResult},
                ]),
            }),
        ];

        beforeEach(() => {
            aiHubStore.setState({messages: localTurn});
        });

        it('keeps the transcript when only the own run changed the chat', async () => {
            mockGetChatMessages.mockResolvedValue(savedTurn());

            await expect(refresh(null, true)).resolves.toBe('unchanged');

            expect(aiHubStore.getState().messages).toBe(localTurn);
        });

        it('postpones the reload while the open card is still the one to answer', async () => {
            mockGetChatMessages.mockResolvedValue(savedTurn('One more question.'));

            await expect(refresh(null, true)).resolves.toBe('postponed');
            await expect(refresh()).resolves.toBe('postponed');

            expect(aiHubStore.getState().messages).toBe(localTurn);
        });

        it('does not postpone for a viewer, who cannot fill in the card', async () => {
            aiHubChatsStore.getState().setSharedChat(buildChat({canParticipate: false, isOwner: false}));
            aiHubChatsStore.getState().setCurrentChatId(7);
            mockGetChatMessages.mockResolvedValue(savedTurn('One more question.'));

            await expect(refresh()).resolves.toBe('refreshed');
        });

        it('shows a message that another person sent after the own run', async () => {
            mockGetChatMessages.mockResolvedValue([
                ...savedTurn(),
                buildMessage({
                    author: {displayName: 'Ana Horvat', id: '2'},
                    content: 'The CRM',
                    id: 'event-ana',
                }),
            ]);

            await expect(refresh(null, true)).resolves.toBe('refreshed');

            expect(messageIds()).toContain('event-ana');
        });

        it('replaces the card when the saved reply no longer asks', async () => {
            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Score the leads', id: 'event-mine'}),
                buildMessage({content: 'Scored.', id: 'event-reply', role: 'assistant'}),
            ]);

            await expect(refresh()).resolves.toBe('refreshed');
        });

        it('shows the decision on a tool approval that the own run left pending', async () => {
            const approvalCard = {
                content: [
                    {
                        data: {approvalId: 4, awaitingApproval: true, toolName: 'deleteWorkflow'},
                        type: 'data-tool-approval-request' as const,
                    },
                ],
                id: 'local-approval',
                role: 'assistant' as const,
            };

            const pendingApproval = {
                arguments: '{}',
                decidedByUserId: null,
                executionError: null,
                expiresAt: null,
                id: '4',
                status: 'PENDING',
                toolName: 'deleteWorkflow',
            };

            aiHubStore.setState({messages: [localTurn[0], approvalCard]});
            mockGetChatMessages.mockResolvedValue([buildMessage({content: 'Score the leads', id: 'event-mine'})]);
            mockGetToolApprovals.mockResolvedValue([pendingApproval]);

            await expect(refresh(null, true)).resolves.toBe('unchanged');

            mockGetChatMessages.mockResolvedValue([
                buildMessage({content: 'Score the leads', id: 'event-mine'}),
                buildMessage({
                    content: '[tool-approval #4] rejected',
                    id: 'event-decision',
                    systemMessage: true,
                }),
            ]);
            mockGetToolApprovals.mockResolvedValue([{...pendingApproval, decidedByUserId: 2, status: 'REJECTED'}]);

            await expect(refresh(null, true)).resolves.toBe('refreshed');

            expect(
                canReplaceTurn({
                    access: {canParticipate: true, isOwner: false},
                    currentUserId: 1,
                    messageIndex: 0,
                    messages: aiHubStore.getState().messages,
                })
            ).toBe(true);
        });
    });
});
