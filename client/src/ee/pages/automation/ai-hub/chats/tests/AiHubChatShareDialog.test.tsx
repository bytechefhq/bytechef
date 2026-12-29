import {AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {AiHubChatKind, AiHubChatParticipation, AiHubChatStatus, AiHubChatVisibility} from '@/shared/middleware/graphql';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubChatShareDialog from '../AiHubChatShareDialog';

const {grantAccessMock, grantsRef, revokeAccessMock, setVisibilityMock, useGrantsQueryMock} = vi.hoisted(() => ({
    grantAccessMock: vi.fn(),
    grantsRef: {current: [] as Array<{displayName: string; id: string}>},
    revokeAccessMock: vi.fn(),
    setVisibilityMock: vi.fn(),
    useGrantsQueryMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const {useMutation} = await import('@tanstack/react-query');

    return {
        ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
        useAiHubChatGrantsQuery: (variables: unknown, options: {enabled: boolean}) => {
            useGrantsQueryMock(variables, options);

            return {data: options.enabled ? {aiHubChatGrants: grantsRef.current} : undefined, isLoading: false};
        },
        useGrantAiHubChatAccessMutation: (options: object) => useMutation({mutationFn: grantAccessMock, ...options}),
        useRevokeAiHubChatAccessMutation: (options: object) => useMutation({mutationFn: revokeAccessMock, ...options}),
        useSetAiHubChatVisibilityMutation: (options: object) =>
            useMutation({mutationFn: setVisibilityMock, ...options}),
        useWorkspaceUsersQuery: () => ({
            data: {
                workspaceUsers: [
                    {user: {email: 'me@localhost.com'}, userId: '1'},
                    {user: {email: 'ana@localhost.com'}, userId: '2'},
                    {user: {email: 'ivo@localhost.com'}, userId: '3'},
                ],
            },
        }),
    };
});

const buildChat = (overrides: Partial<AiHubChatI> = {}): AiHubChatI => ({
    canParticipate: true,
    id: 7,
    isOwner: true,
    kind: AiHubChatKind.Standard,
    lastPreview: null,
    participation: AiHubChatParticipation.View,
    status: AiHubChatStatus.Active,
    threadId: 'thread-7',
    title: 'Chat',
    visibility: AiHubChatVisibility.Private,
    ...overrides,
});

const renderDialog = (chat: AiHubChatI) => {
    const queryClient = new QueryClient();

    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

    render(
        <QueryClientProvider client={queryClient}>
            <AiHubChatShareDialog chat={chat} onClose={vi.fn()} workspaceId={3} />
        </QueryClientProvider>
    );

    return invalidateQueriesSpy;
};

describe('AiHubChatShareDialog', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        window.HTMLElement.prototype.hasPointerCapture = vi.fn();
        window.HTMLElement.prototype.scrollIntoView = vi.fn();

        grantsRef.current = [];
        grantAccessMock.mockResolvedValue({});
        revokeAccessMock.mockResolvedValue({});
        setVisibilityMock.mockResolvedValue({});

        authenticationStore.setState({account: {id: 1} as never});
    });

    it('explains what the other people see and whose access their messages use', () => {
        renderDialog(buildChat());

        expect(screen.getByText(/see everything in this chat/)).toHaveTextContent(
            'results of tools that ran with your access'
        );
        expect(screen.getByText(/runs with their own access/)).toHaveTextContent(
            "visible to everyone who can open the chat, including what the assistant read from that person's private memories or connections"
        );
        expect(screen.getByText('Only you can approve or reject a pending tool call.')).toBeInTheDocument();
    });

    it('shares with the workspace and keeps the participation', async () => {
        const invalidateQueriesSpy = renderDialog(buildChat());

        expect(screen.queryByText('What they can do')).not.toBeInTheDocument();

        await userEvent.click(screen.getByLabelText('Shared with workspace'));

        expect(setVisibilityMock.mock.calls[0][0]).toEqual({
            chatId: '7',
            participation: AiHubChatParticipation.View,
            visibility: AiHubChatVisibility.Workspace,
            workspaceId: '3',
        });

        await waitFor(() => expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiHubChats']}));

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiHubChatGrants']});
    });

    it('lets the people of a workspace chat send messages', async () => {
        renderDialog(buildChat({visibility: AiHubChatVisibility.Workspace}));

        await userEvent.click(screen.getByLabelText('View and send messages'));

        expect(setVisibilityMock.mock.calls[0][0]).toEqual({
            chatId: '7',
            participation: AiHubChatParticipation.Participate,
            visibility: AiHubChatVisibility.Workspace,
            workspaceId: '3',
        });
    });

    it('grants a colleague access without offering the owner', async () => {
        renderDialog(buildChat());

        await userEvent.click(screen.getByLabelText('Specific people'));

        expect(setVisibilityMock).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('combobox', {name: 'Add person'}));

        expect(screen.queryByRole('option', {name: 'me@localhost.com'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('option', {name: 'ana@localhost.com'}));

        expect(grantAccessMock.mock.calls[0][0]).toEqual({chatId: '7', userId: '2', workspaceId: '3'});
    });

    it('names a person who has access but is not in the workspace list, and removes them', async () => {
        grantsRef.current = [{displayName: 'Former Colleague', id: '9'}];

        renderDialog(buildChat());

        await userEvent.click(screen.getByRole('button', {name: 'Remove Former Colleague'}));

        expect(revokeAccessMock.mock.calls[0][0]).toEqual({chatId: '7', userId: '9', workspaceId: '3'});
    });

    it('removes every person when the chat becomes private, even when one removal fails', async () => {
        grantsRef.current = [
            {displayName: 'Ana Horvat', id: '2'},
            {displayName: 'Ivo Kos', id: '3'},
            {displayName: 'Former Colleague', id: '9'},
        ];
        revokeAccessMock.mockImplementation(async ({userId}: {userId: string}) => {
            if (userId === '3') {
                throw new Error('offline');
            }
        });

        const invalidateQueriesSpy = renderDialog(buildChat());

        expect(screen.getByLabelText('Specific people')).toBeChecked();

        await userEvent.click(screen.getByLabelText('Private'));

        expect(revokeAccessMock.mock.calls.map(([variables]) => variables.userId)).toEqual(['2', '3', '9']);
        expect(setVisibilityMock).not.toHaveBeenCalled();

        await waitFor(() =>
            expect(
                invalidateQueriesSpy.mock.calls.filter(([filters]) => filters?.queryKey?.[0] === 'aiHubChatGrants')
            ).toHaveLength(3)
        );

        await waitFor(() => expect(screen.getByLabelText('Private')).toBeEnabled());
    });

    it('does not read named people while the chat is shared with the workspace', () => {
        renderDialog(buildChat({visibility: AiHubChatVisibility.Workspace}));

        expect(useGrantsQueryMock).toHaveBeenCalledWith({chatId: '7', workspaceId: '3'}, {enabled: false});
    });
});
