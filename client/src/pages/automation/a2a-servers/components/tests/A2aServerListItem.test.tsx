import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {A2aServer} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import A2aServerListItem from '../A2aServerListItem';

const hoisted = vi.hoisted(() => ({
    deleteMutate: vi.fn(),
    edition: 'EE',
    environments: [{id: '0', name: 'Development'}] as {id: string; name: string}[],
    promotionDialogProps: [] as Record<string, unknown>[],
    tagsMutationOptions: undefined as {onSuccess?: () => void} | undefined,
    updateMutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useA2aProjectsByServerIdQuery: () => ({
        data: {
            a2aProjectsByServerId: [
                {id: '1', projectDeploymentId: '4', projectId: '3', projectVersion: 1, workflowIds: ['a', 'b']},
            ],
        },
        isError: false,
        isLoading: false,
    }),
    useDeleteA2aServerMutation: () => ({mutate: hoisted.deleteMutate}),
    useEnvironmentsQuery: () => ({data: {environments: hoisted.environments}}),
    useUpdateA2aServerMutation: () => ({isPending: false, mutate: hoisted.updateMutate}),
    useUpdateA2aServerTagsMutation: (options?: {onSuccess?: () => void}) => {
        hoisted.tagsMutationOptions = options;

        return {isPending: false, mutate: vi.fn()};
    },
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: Record<string, unknown>) => unknown) => selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({ai: {copilot: {enabled: false}}, application: {edition: hoisted.edition}}),
}));

vi.mock('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.promotionDialogProps.push(props);

        return <div data-testid="environment-promotion-dialog" />;
    },
}));

vi.mock('../A2aServerDialog', () => ({
    default: ({open}: {open?: boolean}) => (open ? <div>Editing the A2A server</div> : null),
}));

vi.mock('../A2aServerWorkflowDialog', () => ({default: () => null}));

vi.mock('../a2a-project-list/A2aProjectList', () => ({default: () => <div>Project list</div>}));

const a2aServer = {
    authenticationRequired: true,
    enabled: true,
    environmentId: '2',
    id: '7',
    name: 'Sales agent',
    secretKey: 'server-secret',
    tags: [{id: '3', name: 'sales'}],
} as A2aServer;

const openDetailsSheet = (user: ReturnType<typeof userEvent.setup>) =>
    user.click(screen.getByRole('button', {name: /2 skills/}));

const renderListItem = (
    listedA2aServer: A2aServer = a2aServer,
    queryClient: QueryClient = new QueryClient(),
    arrived = false
) =>
    render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <A2aServerListItem a2aServer={listedA2aServer} arrived={arrived} />
            </TooltipProvider>
        </QueryClientProvider>
    );

describe('A2aServerListItem', () => {
    beforeEach(() => {
        hoisted.deleteMutate.mockReset();
        hoisted.updateMutate.mockReset();
        hoisted.edition = 'EE';
        hoisted.environments = [{id: '0', name: 'Development'}];
        hoisted.promotionDialogProps.length = 0;
    });

    it('disables the server from the enabled toggle', async () => {
        const user = userEvent.setup();

        renderListItem();

        await user.click(screen.getByRole('switch', {name: 'Enabled'}));

        await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(1));

        expect(hoisted.updateMutate.mock.calls[0][0]).toEqual({id: '7', input: {enabled: false}});
    });

    it('asks for confirmation before deleting the server', async () => {
        const user = userEvent.setup();

        renderListItem();

        await user.click(screen.getByRole('button', {name: 'Server actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Delete'}));

        expect(await screen.findByText('Are you absolutely sure?')).toBeInTheDocument();
        expect(hoisted.deleteMutate).not.toHaveBeenCalled();

        await user.click(screen.getByRole('button', {name: 'Delete'}));

        await waitFor(() => expect(hoisted.deleteMutate).toHaveBeenCalledTimes(1));

        expect(hoisted.deleteMutate.mock.calls[0][0]).toEqual({id: '7'});
    });

    it('does not delete the server when the confirmation is cancelled', async () => {
        const user = userEvent.setup();

        renderListItem();

        await user.click(screen.getByRole('button', {name: 'Server actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Delete'}));
        await user.click(await screen.findByRole('button', {name: 'Cancel'}));

        expect(hoisted.deleteMutate).not.toHaveBeenCalled();
    });

    it('offers to add workflows and lists the projects of the server in the details sheet', async () => {
        const user = userEvent.setup();

        renderListItem();

        expect(screen.queryByText('Project list')).not.toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Server actions'}));

        expect(screen.queryByRole('menuitem', {name: 'Add Workflows'})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Manage Skills'})).not.toBeInTheDocument();

        await user.keyboard('{Escape}');
        await openDetailsSheet(user);

        expect(screen.getByText('Project list')).toBeInTheDocument();

        expect(screen.getByRole('button', {name: 'Add Workflows'})).toBeInTheDocument();
    });

    it('opens the details sheet when the row itself is clicked, like an MCP server row', async () => {
        const user = userEvent.setup();

        renderListItem();

        expect(screen.queryByRole('tab', {name: 'Connect'})).not.toBeInTheDocument();

        await user.click(screen.getByText(/Modified at|No modifications/));

        expect(await screen.findByRole('tab', {name: 'Connect'})).toBeInTheDocument();
    });

    it('leaves the row a pointer shortcut and lets a keyboard user open the details sheet from its skill count', async () => {
        const user = userEvent.setup();

        const {container} = renderListItem();

        expect(container.querySelector('[role="presentation"]')).toHaveTextContent(/Modified at|No modifications/);

        screen.getByRole('button', {name: /2 skills/}).focus();

        await user.keyboard('{Enter}');

        expect(await screen.findByRole('tab', {name: 'Connect'})).toBeInTheDocument();
    });

    it('does not open the details sheet when a tag is clicked', async () => {
        const user = userEvent.setup();

        renderListItem();

        await user.click(screen.getByText('sales'));

        expect(screen.queryByRole('tab', {name: 'Connect'})).not.toBeInTheDocument();
    });

    it('shows the agent card and endpoint URLs in the Connect tab', async () => {
        const user = userEvent.setup();

        renderListItem();

        expect(screen.queryByText(/agent-card\.json/)).not.toBeInTheDocument();

        await openDetailsSheet(user);
        await user.click(screen.getByRole('tab', {name: 'Connect'}));

        const endpointUrl = `${window.location.origin}/api/automation/a2a/server-secret`;

        expect(await screen.findByText(`${endpointUrl}/.well-known/agent-card.json`)).toBeInTheDocument();
        expect(screen.getByText(endpointUrl)).toBeInTheDocument();
    });

    it('explains the server has no URL when it has no secret key', async () => {
        const user = userEvent.setup();

        renderListItem({...a2aServer, secretKey: null});

        await openDetailsSheet(user);
        await user.click(screen.getByRole('tab', {name: 'Connect'}));

        expect(await screen.findByText('This server has no URL yet.')).toBeInTheDocument();
        expect(screen.queryByText(/agent-card\.json/)).not.toBeInTheDocument();
    });

    it('shows the tags of the server', () => {
        renderListItem();

        expect(screen.getByText('sales')).toBeInTheDocument();
    });

    it('refreshes the servers after the enabled toggle is saved', async () => {
        const user = userEvent.setup();
        const queryClient = new QueryClient();
        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        hoisted.updateMutate.mockImplementation((_variables, options) => options.onSuccess());

        renderListItem(a2aServer, queryClient);

        await user.click(screen.getByRole('switch', {name: 'Enabled'}));

        await waitFor(() => expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['a2aServers']}));
    });

    it('refreshes the servers and closes the confirmation after the server is deleted', async () => {
        const user = userEvent.setup();
        const queryClient = new QueryClient();
        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        hoisted.deleteMutate.mockImplementation((_variables, options) => options.onSuccess());

        renderListItem(a2aServer, queryClient);

        await user.click(screen.getByRole('button', {name: 'Server actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Delete'}));
        await user.click(await screen.findByRole('button', {name: 'Delete'}));

        await waitFor(() => expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['a2aServers']}));

        await waitFor(() => expect(screen.queryByText('Are you absolutely sure?')).not.toBeInTheDocument());
    });

    it('refreshes the servers and their tags after the tags are saved', () => {
        const queryClient = new QueryClient();
        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        renderListItem(a2aServer, queryClient);

        hoisted.tagsMutationOptions?.onSuccess?.();

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['a2aServers']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['a2aServerTags']});
    });

    it('opens the edit dialog from the server actions', async () => {
        const user = userEvent.setup();

        renderListItem();

        await user.click(screen.getByRole('button', {name: 'Server actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Edit'}));

        expect(await screen.findByText('Editing the A2A server')).toBeInTheDocument();
    });

    it('hides the Promote to environment menu item when fewer than two environments exist', async () => {
        const user = userEvent.setup();

        renderListItem();

        await user.click(screen.getByRole('button', {name: 'Server actions'}));

        expect(await screen.findByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Promote to environment… Beta'})).not.toBeInTheDocument();
    });

    it('hides the Promote to environment menu item on CE even with multiple environments', async () => {
        const user = userEvent.setup();

        hoisted.edition = 'CE';
        hoisted.environments = [
            {id: '0', name: 'Development'},
            {id: '2', name: 'Production'},
        ];

        renderListItem();

        await user.click(screen.getByRole('button', {name: 'Server actions'}));

        expect(await screen.findByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Promote to environment… Beta'})).not.toBeInTheDocument();
    });

    it('opens the promotion dialog with the server as the source', async () => {
        const user = userEvent.setup();

        hoisted.environments = [
            {id: '0', name: 'Development'},
            {id: '2', name: 'Production'},
        ];

        renderListItem();

        await user.click(screen.getByRole('button', {name: 'Server actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Promote to environment… Beta'}));

        expect(await screen.findByTestId('environment-promotion-dialog')).toBeInTheDocument();
        expect(hoisted.promotionDialogProps.at(-1)).toMatchObject({
            resourceType: 'A2A_SERVER',
            sourceEnvironmentId: 2,
            sourceId: '7',
            sourceName: 'Sales agent',
            targetListPath: '/automation/a2a-servers',
        });
    });

    it('opens the details sheet and highlights the row the Command Bar arrived at', async () => {
        const {container} = renderListItem(a2aServer, new QueryClient(), true);

        expect(await screen.findByRole('tab', {name: 'Connect'})).toBeInTheDocument();

        const row = container.querySelector('[data-list-arrival]');

        expect(row).not.toBeNull();
        expect(row).toHaveClass(LIST_ROW_ARRIVED_CLASS_NAME);
    });

    it('keeps the details sheet closed and the row unmarked when the Command Bar did not arrive at it', () => {
        const {container} = renderListItem();

        expect(screen.queryByRole('tab', {name: 'Connect'})).not.toBeInTheDocument();
        expect(container.querySelector('[data-list-arrival]')).toBeNull();
    });
});
