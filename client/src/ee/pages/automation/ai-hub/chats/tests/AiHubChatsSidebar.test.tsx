import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {AI_HUB_RUNNING_CHATS_POLL_INTERVAL, AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {AiHubChatKind, AiHubChatStatus} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubChatsSidebar from '../AiHubChatsSidebar';
import {CHATS_PAGE_SIZE, getChatsPage} from '../chatsPage';

const {
    aiHubRunningChatIdsMock,
    generateAiHubChatTitleMock,
    liveWorkflowLabelRef,
    mockChatsDataRef,
    mockChatsLoadingRef,
    mockSharedChatsDataRef,
    switchChatMock,
    updateChatMock,
    useAiHubChatsQueryMock,
} = vi.hoisted(() => ({
    aiHubRunningChatIdsMock: vi.fn(),
    generateAiHubChatTitleMock: vi.fn(),
    liveWorkflowLabelRef: {current: null as string | null},
    mockChatsDataRef: {current: [] as AiHubChatI[]},
    mockChatsLoadingRef: {current: false},
    mockSharedChatsDataRef: {current: [] as AiHubChatI[]},
    switchChatMock: vi.fn(),
    updateChatMock: vi.fn(),
    useAiHubChatsQueryMock: vi.fn(),
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useLiveWorkflowLabel', () => ({
    useLiveWorkflowLabel: () => liveWorkflowLabelRef.current,
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useSwitchChat', () => ({
    useSwitchChat: () => switchChatMock,
}));
vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));
vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 2}),
}));
vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const {useMutation, useQuery} = await import('@tanstack/react-query');

    return {
        ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
        useAiHubChatGrantsQuery: () => ({data: undefined, isLoading: false}),
        useAiHubChatsQuery: (variables: unknown) => {
            useAiHubChatsQueryMock(variables);

            return {data: mockChatsDataRef.current, isLoading: mockChatsLoadingRef.current};
        },
        useAiHubRunningChatIdsQuery: (variables: unknown, options: object) =>
            useQuery({
                queryFn: () => aiHubRunningChatIdsMock(variables),
                queryKey: ['aiHubRunningChatIds', variables],
                ...options,
            }),
        useAiHubSharedChatsQuery: () => ({data: mockSharedChatsDataRef.current, isLoading: false}),
        useCancelAiHubRunMutation: () => ({mutate: vi.fn()}),
        useDeleteAiHubChatMutation: () => ({mutate: vi.fn()}),
        useGenerateAiHubChatTitleMutation: (options: object) =>
            useMutation({mutationFn: generateAiHubChatTitleMock, ...options}),
        useUpdateAiHubChatMutation: () => ({mutate: updateChatMock}),
        useWorkspaceUsersQuery: () => ({data: undefined}),
    };
});

function buildChat(overrides: Partial<AiHubChatI> = {}): AiHubChatI {
    return {
        id: 1,
        isOwner: true,
        kind: AiHubChatKind.Standard,
        lastPreview: null,
        status: AiHubChatStatus.Active,
        threadId: 'thread-1',
        title: 'Chat',
        ...overrides,
    };
}

function renderSidebar(path = '/automation/ai-hub') {
    return render(
        <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
            <MemoryRouter initialEntries={[path]}>
                <TooltipProvider>
                    <AiHubChatsSidebar />
                </TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );
}

beforeEach(() => {
    aiHubChatsStore.getState().reset();
    aiHubRunStateStore.setState({runIdByChat: {}, runningByChat: {}});
    aiHubRunningChatIdsMock.mockResolvedValue({aiHubRunningChatIds: []});
});

afterEach(() => {
    liveWorkflowLabelRef.current = null;
    mockChatsDataRef.current = [];
    mockChatsLoadingRef.current = false;
    mockSharedChatsDataRef.current = [];
    vi.clearAllMocks();
});

describe('getChatsPage', () => {
    const chats = Array.from({length: 30}, (_, index) => index);

    it('returns all chats with no hidden count when the list fits within the visible window', () => {
        expect(getChatsPage(chats.slice(0, 5), CHATS_PAGE_SIZE)).toEqual({
            hiddenCount: 0,
            visibleChats: [0, 1, 2, 3, 4],
        });
    });

    it('caps the visible chats at the window size and reports the remainder as hidden', () => {
        const page = getChatsPage(chats, CHATS_PAGE_SIZE);

        expect(page.visibleChats).toHaveLength(CHATS_PAGE_SIZE);
        expect(page.hiddenCount).toBe(30 - CHATS_PAGE_SIZE);
    });

    it('handles an empty list', () => {
        expect(getChatsPage([], CHATS_PAGE_SIZE)).toEqual({hiddenCount: 0, visibleChats: []});
    });
});

describe('AiHubChatsSidebar', () => {
    it('renders a workflow icon for a workflow chat and the live workflow label in its tooltip', async () => {
        liveWorkflowLabelRef.current = 'Acme - Support v2';
        mockChatsDataRef.current = [
            buildChat({
                id: 5,
                kind: AiHubChatKind.WorkflowChat,
                title: 'Acme - Support',
                workflowExecutionId: 'exec-1',
            }),
        ];

        renderSidebar();

        const workflowIcon = screen.getByRole('img', {name: 'Workflow chat'});

        await userEvent.hover(workflowIcon);

        expect(await screen.findByRole('tooltip')).toHaveTextContent('Current workflow label: Acme - Support v2');
    });

    it('renders no workflow icon for a standard chat', () => {
        mockChatsDataRef.current = [buildChat({id: 5, title: 'Plain'})];

        renderSidebar();

        expect(screen.queryByRole('img', {name: 'Workflow chat'})).toBeNull();
    });

    it('shows the full chat title in a tooltip only when the title is cut off', async () => {
        mockChatsDataRef.current = [
            buildChat({id: 1, threadId: 'thread-1', title: 'A very long chat title that does not fit'}),
            buildChat({id: 2, threadId: 'thread-2', title: 'Short'}),
        ];

        renderSidebar();

        const longTitle = screen.getByText('A very long chat title that does not fit');

        Object.defineProperty(longTitle, 'scrollWidth', {configurable: true, value: 400});
        Object.defineProperty(longTitle, 'clientWidth', {configurable: true, value: 200});

        await userEvent.hover(screen.getByText('Short'));
        await userEvent.hover(longTitle);

        expect(await screen.findByRole('tooltip')).toHaveTextContent('A very long chat title that does not fit');
        expect(screen.getAllByRole('tooltip')).toHaveLength(1);
    });

    it('renders New Chat and nothing from the dropped menus', () => {
        renderSidebar();

        expect(screen.getByRole('link', {name: 'New Chat'})).toHaveAttribute('href', '/automation/ai-hub');
        expect(screen.queryByText('Scheduled')).toBeNull();
        expect(screen.queryByText('More')).toBeNull();
        expect(screen.queryByText('Shared with me')).toBeNull();
    });

    it('lists the active chats of the current workspace and environment', () => {
        mockChatsDataRef.current = [buildChat({id: 1, title: 'First'}), buildChat({id: 2, title: 'Second'})];

        renderSidebar();

        expect(useAiHubChatsQueryMock).toHaveBeenCalledWith({
            environment: 2,
            status: AiHubChatStatus.Active,
            workspaceId: '1',
        });
        expect(screen.getByText('First')).toBeInTheDocument();
        expect(screen.getByText('Second')).toBeInTheDocument();
    });

    it('shows the empty state', () => {
        renderSidebar();

        expect(screen.getByText('No chats yet.')).toBeInTheDocument();
    });

    it('switches to a chat when its row is clicked', () => {
        const chat = buildChat({id: 3, title: 'Pick me'});

        mockChatsDataRef.current = [chat];

        renderSidebar();

        fireEvent.click(screen.getByText('Pick me'));

        expect(switchChatMock).toHaveBeenCalledWith(chat);
    });

    it('filters by title and preview', async () => {
        const user = userEvent.setup();

        mockChatsDataRef.current = [
            buildChat({id: 1, title: 'Invoices'}),
            buildChat({id: 2, lastPreview: 'about invoices', title: 'Other'}),
            buildChat({id: 3, title: 'Leads'}),
        ];

        renderSidebar();

        await user.type(screen.getByPlaceholderText('Search chats...'), 'invoice');

        expect(screen.getByText('Invoices')).toBeInTheDocument();
        expect(screen.getByText('Other')).toBeInTheDocument();
        expect(screen.queryByText('Leads')).toBeNull();
    });

    it('switches to the archived list and back', async () => {
        const user = userEvent.setup();

        renderSidebar();

        await user.click(screen.getByRole('button', {name: 'Archive'}));

        expect(aiHubChatsStore.getState().activeFilter).toBe(AiHubChatStatus.Archived);
        expect(useAiHubChatsQueryMock).toHaveBeenLastCalledWith({
            environment: 2,
            status: AiHubChatStatus.Archived,
            workspaceId: '1',
        });
        expect(screen.getByText('No archived chats yet.')).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Back to active chats'}));

        expect(aiHubChatsStore.getState().activeFilter).toBe(AiHubChatStatus.Active);
    });

    it('titles the list Archived chats in the archive view and Chats otherwise', async () => {
        const user = userEvent.setup();

        renderSidebar();

        expect(screen.getByRole('heading', {level: 4})).toHaveTextContent(/^Chats$/);

        await user.click(screen.getByRole('button', {name: 'Archive'}));

        expect(screen.getByRole('heading', {level: 4})).toHaveTextContent(/^Archived chats$/);

        await user.click(screen.getByRole('button', {name: 'Back to active chats'}));

        expect(screen.getByRole('heading', {level: 4})).toHaveTextContent(/^Chats$/);
    });

    it('pages the list', async () => {
        const user = userEvent.setup();

        mockChatsDataRef.current = Array.from({length: CHATS_PAGE_SIZE + 3}, (_, index) =>
            buildChat({id: index + 1, threadId: `thread-${index + 1}`, title: `Chat ${index + 1}`})
        );

        renderSidebar();

        expect(screen.queryByText(`Chat ${CHATS_PAGE_SIZE + 1}`)).toBeNull();

        await user.click(screen.getByRole('button', {name: 'Show 3 more'}));

        expect(screen.getByText(`Chat ${CHATS_PAGE_SIZE + 3}`)).toBeInTheDocument();
    });

    it('marks running and paused chats', () => {
        mockChatsDataRef.current = [
            buildChat({id: 1, threadId: 'thread-1', title: 'Busy'}),
            buildChat({id: 2, threadId: 'thread-2', title: 'Waiting'}),
        ];

        aiHubChatsStore.setState({chatActivity: {'thread-2': 'paused'}});
        aiHubRunStateStore.setState({runningByChat: {'thread-1': true}});

        renderSidebar();

        expect(screen.getByLabelText('Chat is running')).toBeInTheDocument();
        expect(screen.getByLabelText('Chat is waiting for your answer or approval')).toBeInTheDocument();
    });

    it('marks every chat the server is running, and asks again when a turn of this page ends', async () => {
        mockChatsDataRef.current = [
            buildChat({id: 1, threadId: 'thread-1', title: 'Here'}),
            buildChat({id: 2, threadId: 'thread-2', title: 'Background'}),
            buildChat({id: 3, threadId: 'thread-3', title: 'Idle'}),
        ];

        aiHubRunStateStore.setState({runningByChat: {'thread-1': true}});
        aiHubRunningChatIdsMock.mockResolvedValue({aiHubRunningChatIds: ['1', '2']});

        renderSidebar();

        await waitFor(() => expect(screen.getAllByLabelText('Chat is running')).toHaveLength(2));

        expect(aiHubRunningChatIdsMock).toHaveBeenCalledWith({environment: 2, workspaceId: '1'});

        aiHubRunningChatIdsMock.mockResolvedValue({aiHubRunningChatIds: ['2']});

        act(() => aiHubRunStateStore.getState().setChatRunning('thread-1', false));

        await waitFor(() => expect(screen.getAllByLabelText('Chat is running')).toHaveLength(1));

        expect(screen.getByRole('button', {name: /^Background/})).toContainElement(
            screen.getByLabelText('Chat is running')
        );
    });

    it('asks the server repeatedly only while a chat is running', async () => {
        vi.useFakeTimers({shouldAdvanceTime: true});

        try {
            mockChatsDataRef.current = [buildChat({id: 2, threadId: 'thread-2', title: 'Background'})];

            aiHubRunningChatIdsMock.mockResolvedValue({aiHubRunningChatIds: ['2']});

            renderSidebar();

            await screen.findByLabelText('Chat is running');

            aiHubRunningChatIdsMock.mockResolvedValue({aiHubRunningChatIds: []});

            await act(() => vi.advanceTimersByTimeAsync(AI_HUB_RUNNING_CHATS_POLL_INTERVAL));

            await waitFor(() => expect(screen.queryByLabelText('Chat is running')).toBeNull());

            const callCount = aiHubRunningChatIdsMock.mock.calls.length;

            await act(() => vi.advanceTimersByTimeAsync(AI_HUB_RUNNING_CHATS_POLL_INTERVAL * 3));

            expect(aiHubRunningChatIdsMock).toHaveBeenCalledTimes(callCount);
        } finally {
            vi.useRealTimers();
        }
    });

    it('offers rename, archive and delete in the row menu, and archives from it', async () => {
        const user = userEvent.setup();

        mockChatsDataRef.current = [buildChat({id: 5, title: 'Row'})];

        renderSidebar();

        await user.click(screen.getByRole('button', {name: 'Chat actions'}));

        expect(await screen.findByRole('menuitem', {name: 'Rename'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();

        await user.click(screen.getByRole('menuitem', {name: 'Archive'}));

        expect(updateChatMock).toHaveBeenCalledWith({
            input: {id: '5', status: AiHubChatStatus.Archived, workspaceId: '1'},
        });
    });

    describe('shared with me', () => {
        const sharedChat = buildChat({
            canParticipate: false,
            id: 21,
            isOwner: false,
            owner: {displayName: 'Ana Horvat', id: '2'},
            threadId: 'thread-21',
            title: 'Lead scoring',
        });

        it('hides the group when nobody shared a chat', () => {
            renderSidebar();

            expect(screen.queryByText('Shared with me')).not.toBeInTheDocument();
        });

        it('lists a shared chat with its owner and opens it, without a row menu', async () => {
            mockSharedChatsDataRef.current = [sharedChat];

            renderSidebar();

            const group = screen.getByRole('region', {name: 'Shared with me'});

            expect(within(group).getByText('Ana Horvat')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Chat actions'})).not.toBeInTheDocument();

            await userEvent.click(within(group).getByRole('button', {name: /Lead scoring/}));

            expect(switchChatMock).toHaveBeenCalledWith(sharedChat);
        });

        it('finds a shared chat by its owner', () => {
            mockSharedChatsDataRef.current = [
                sharedChat,
                buildChat({id: 22, isOwner: false, owner: {displayName: 'Ivo', id: '3'}, title: 'Reports'}),
            ];
            aiHubChatsStore.setState({searchTerm: 'horvat'});

            renderSidebar();

            expect(screen.getByText('Lead scoring')).toBeInTheDocument();
            expect(screen.queryByText('Reports')).not.toBeInTheDocument();
        });

        it('leaves the group out of the archive view', () => {
            mockSharedChatsDataRef.current = [sharedChat];
            aiHubChatsStore.setState({activeFilter: AiHubChatStatus.Archived});

            renderSidebar();

            expect(screen.queryByText('Shared with me')).not.toBeInTheDocument();
        });
    });

    it('opens the share dialog of a chat from the row menu', async () => {
        const user = userEvent.setup();

        mockChatsDataRef.current = [buildChat({id: 5, title: 'Row'})];

        renderSidebar();

        await user.click(screen.getByRole('button', {name: 'Chat actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Share'}));

        expect(screen.getByRole('dialog', {name: 'Share chat'})).toBeInTheDocument();
    });

    it('does not offer sharing for a workflow chat', async () => {
        const user = userEvent.setup();

        mockChatsDataRef.current = [buildChat({id: 5, kind: AiHubChatKind.WorkflowChat, title: 'Row'})];

        renderSidebar();

        await user.click(screen.getByRole('button', {name: 'Chat actions'}));

        expect(await screen.findByRole('menuitem', {name: 'Rename'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Share'})).not.toBeInTheDocument();
    });

    it('does not offer sharing for an archived chat', async () => {
        const user = userEvent.setup();

        aiHubChatsStore.setState({activeFilter: AiHubChatStatus.Archived});
        mockChatsDataRef.current = [buildChat({id: 5, status: AiHubChatStatus.Archived, title: 'Old'})];

        renderSidebar();

        await user.click(screen.getByRole('button', {name: 'Chat actions'}));

        expect(await screen.findByRole('menuitem', {name: 'Unarchive'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Share'})).not.toBeInTheDocument();
    });

    it('offers unarchive for an archived chat', async () => {
        const user = userEvent.setup();

        aiHubChatsStore.setState({activeFilter: AiHubChatStatus.Archived});
        mockChatsDataRef.current = [buildChat({id: 5, status: AiHubChatStatus.Archived, title: 'Old'})];

        renderSidebar();

        await user.click(screen.getByRole('button', {name: 'Chat actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Unarchive'}));

        expect(updateChatMock).toHaveBeenCalledWith({
            input: {id: '5', status: AiHubChatStatus.Active, workspaceId: '1'},
        });
    });

    it('retries a failed title generation and clears the failure on success', async () => {
        generateAiHubChatTitleMock.mockResolvedValue({generateAiHubChatTitle: buildChat({id: 5})});

        mockChatsDataRef.current = [buildChat({id: 5, title: null})];

        aiHubChatsStore.getState().markTitleGenerationFailed(5, 'model offline');

        renderSidebar();

        fireEvent.click(screen.getByRole('button', {name: 'Retry title generation'}));

        await waitFor(() => expect(aiHubChatsStore.getState().titleGenerationFailures[5]).toBeUndefined());

        expect(generateAiHubChatTitleMock.mock.calls[0]![0]).toEqual({id: '5', workspaceId: '1'});
        expect(screen.queryByRole('button', {name: 'Retry title generation'})).toBeNull();
    });

    it('keeps the retry affordance when the retry fails', async () => {
        generateAiHubChatTitleMock.mockRejectedValue(new Error('still offline'));

        mockChatsDataRef.current = [buildChat({id: 5, title: null})];

        aiHubChatsStore.getState().markTitleGenerationFailed(5, 'model offline');

        renderSidebar();

        fireEvent.click(screen.getByRole('button', {name: 'Retry title generation'}));

        await waitFor(() => expect(aiHubChatsStore.getState().titleGenerationFailures[5]).toBe('still offline'));

        expect(screen.getByRole('button', {name: 'Retry title generation'})).toBeInTheDocument();
    });
});
