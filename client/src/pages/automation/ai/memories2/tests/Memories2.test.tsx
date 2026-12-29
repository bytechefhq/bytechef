import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {AiAutoMemoryDetailI, AiAutoMemoryPrincipalI} from '../../memories/hooks/useAiAutoMemories';
import {type MemoryOwnerType} from '../../memories/hooks/useOwnedAiAutoMemories';
import Memories2 from '../Memories2';

vi.mock('@/pages/automation/ai/memories/hooks/useAiAutoMemories', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/pages/automation/ai/memories/hooks/useAiAutoMemories')>()),
    useAiAutoMemoriesQuery: vi.fn(),
    useAiAutoMemoryDetailQuery: vi.fn(),
    useAiAutoMemoryPrincipalsQuery: vi.fn(),
    useDeleteAiAutoMemoryMutation: vi.fn(),
    useUpdateAiAutoMemoryMutation: vi.fn(),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    DEFAULT_WORKSPACE_ID: 1049,
    useWorkspaceStore: vi.fn((selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7})
    ),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 0})
    ),
}));

const {authenticationState} = vi.hoisted(() => ({
    authenticationState: {
        account: undefined as {authorities?: string[]; id?: number} | undefined,
        authenticated: false,
    },
}));

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: vi.fn((selector: (state: typeof authenticationState) => unknown) =>
        selector(authenticationState)
    ),
}));

const {agentsQuery} = vi.hoisted(() => ({agentsQuery: vi.fn()}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiAgentsQuery: agentsQuery,
}));

vi.mock('sonner', () => ({
    toast: {
        error: vi.fn(),
        success: vi.fn(),
    },
}));

const {
    useAiAutoMemoriesQuery,
    useAiAutoMemoryDetailQuery,
    useAiAutoMemoryPrincipalsQuery,
    useDeleteAiAutoMemoryMutation,
    useUpdateAiAutoMemoryMutation,
} = await import('@/pages/automation/ai/memories/hooks/useAiAutoMemories');

const mockUseMemoriesQuery = vi.mocked(useAiAutoMemoriesQuery);
const mockUseMemoryDetailQuery = vi.mocked(useAiAutoMemoryDetailQuery);
const mockUsePrincipalsQuery = vi.mocked(useAiAutoMemoryPrincipalsQuery);
const mockUseDeleteMutation = vi.mocked(useDeleteAiAutoMemoryMutation);
const mockUseUpdateMutation = vi.mocked(useUpdateAiAutoMemoryMutation);

const makePrincipal = (overrides: Partial<AiAutoMemoryPrincipalI> = {}): AiAutoMemoryPrincipalI => ({
    label: 'My memories',
    memoryCount: 3,
    principalId: 42,
    principalType: 'USER',
    ...overrides,
});

const makeMemory = (overrides: Partial<AiAutoMemoryDetailI> = {}): AiAutoMemoryDetailI => ({
    content: 'Memory content.',
    createdAt: '2026-04-01T00:00:00Z',
    description: 'Default description',
    environmentId: 0,
    id: 1,
    name: 'default_name',
    principalId: 42,
    principalType: 'USER',
    title: 'Default title',
    updatedAt: '2026-04-10T00:00:00Z',
    version: 3,
    workspaceId: 7,
    ...overrides,
});

// eslint-disable-next-line @typescript-eslint/no-explicit-any
const makeQueryResult = (overrides: Record<string, unknown> = {}): any => ({
    data: [],
    error: null,
    isError: false,
    isLoading: false,
    refetch: vi.fn(),
    ...overrides,
});

// eslint-disable-next-line @typescript-eslint/no-explicit-any
const makeMutation = (): any => ({
    isPending: false,
    mutate: vi.fn(),
    reset: vi.fn(),
});

const renderPage = (owner?: MemoryOwnerType) =>
    render(
        <MemoryRouter initialEntries={['/automation/settings/ai/memories2']}>
            <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
                <TooltipProvider>
                    <Memories2 owner={owner} />
                </TooltipProvider>
            </QueryClientProvider>
        </MemoryRouter>
    );

const mockMemories = (memories: AiAutoMemoryDetailI[]) =>
    mockUseMemoriesQuery.mockReturnValue(makeQueryResult({data: memories}));

const getRowTitles = () =>
    within(screen.getByRole('list', {name: 'Memories'}))
        .getAllByRole('listitem')
        .map((listItem) => within(listItem).getAllByRole('button')[0].textContent);

const openFilterMenu = async () => {
    await userEvent.click(screen.getByRole('button', {name: /^Filter Memories/}));
};

const pickFilterOption = async (option: string) => {
    await openFilterMenu();

    await userEvent.click(await screen.findByRole('menuitem', {name: option}));
};

const openRowMenu = async (title: string) => {
    await userEvent.click(screen.getByRole('button', {name: new RegExp(`more actions for ${title}`, 'i')}));
};

beforeEach(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.scrollIntoView = vi.fn();

    mockMemories([]);
    mockUseMemoryDetailQuery.mockImplementation(((memory: AiAutoMemoryDetailI | null) =>
        makeQueryResult({
            data: memory ?? null,
            refetch: vi.fn().mockResolvedValue({data: memory ?? null}),
        })) as never);
    mockUsePrincipalsQuery.mockReturnValue(makeQueryResult({data: []}));
    mockUseDeleteMutation.mockReturnValue(makeMutation());
    mockUseUpdateMutation.mockReturnValue(makeMutation());
    agentsQuery.mockReturnValue(makeQueryResult({data: {aiAgents: []}}));

    authenticationState.account = undefined;
    authenticationState.authenticated = false;
});

describe('Memories2', () => {
    it('shows the first-run empty state when no memories exist', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /no memories yet/i})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /^Sort by/})).toBeNull();
        expect(screen.queryByRole('button', {name: /^Filter Memories/})).toBeNull();
    });

    it('offers no filter menu for AI Hub memories', () => {
        mockMemories([makeMemory()]);

        renderPage('user');

        expect(screen.getByText('Default title')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /^Filter Memories/})).toBeNull();
    });

    it('shows an admin whose memory each row is, with only Delete on the memories of others', async () => {
        authenticationState.account = {authorities: ['ROLE_ADMIN'], id: 42};
        authenticationState.authenticated = true;

        mockMemories([makeMemory({principalId: 43, title: 'Ana profile'})]);
        mockUsePrincipalsQuery.mockReturnValue(
            makeQueryResult({data: [makePrincipal({label: 'Ana Novak', principalId: 43})]})
        );

        renderPage('user');

        expect(screen.getByText('Ana Novak')).toBeInTheDocument();

        await openRowMenu('Ana profile');

        expect(await screen.findByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Edit'})).toBeNull();
    });

    it('shows a skeleton while the memories load', () => {
        mockUseMemoriesQuery.mockReturnValue(makeQueryResult({data: undefined, isLoading: true}));

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading memories')).toBeInTheDocument();
    });

    it('offers a Retry when the list fails to load', async () => {
        const refetch = vi.fn();

        mockUseMemoriesQuery.mockReturnValue(
            makeQueryResult({data: undefined, error: new Error('Access denied'), isError: true, refetch})
        );

        renderPage();

        expect(screen.getByRole('heading', {name: /could not load memories/i})).toBeInTheDocument();
        expect(screen.getByText('Access denied')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(refetch).toHaveBeenCalledTimes(1);
    });

    it('reports an owners load failure inline with a Retry button', async () => {
        const refetch = vi.fn();

        mockUsePrincipalsQuery.mockReturnValue(makeQueryResult({data: undefined, isError: true, refetch}));

        renderPage();

        expect(screen.getByRole('alert')).toHaveTextContent(/could not load memory owners/i);

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(refetch).toHaveBeenCalledTimes(1);
    });

    it('lists memories with a counted title and the sort and search toolbar', () => {
        mockMemories([
            makeMemory({id: 1, name: 'alice_profile', title: 'Alice profile'}),
            makeMemory({id: 2, name: 'concise_replies', title: 'Concise replies'}),
        ]);

        renderPage();

        expect(screen.getByRole('heading', {level: 1, name: /AI Memories/})).toBeInTheDocument();
        expect(screen.getByLabelText('2 memories')).toBeInTheDocument();
        expect(screen.getByText('Facts agents stored while working in this workspace.')).toBeInTheDocument();
        expect(screen.getByText('alice_profile')).toBeInTheDocument();
        expect(screen.queryByText('Type')).toBeNull();
        expect(screen.getByRole('button', {name: /^Sort by Updated, Newest first/})).toBeInTheDocument();
        expect(screen.getByRole('searchbox', {name: 'Search memories'})).toBeInTheDocument();
        expect(screen.getAllByText('Apr 10, 2026')).toHaveLength(2);
    });

    it('sorts by updated date by default and by title from the column header', async () => {
        mockMemories([
            makeMemory({id: 1, title: 'Bravo', updatedAt: '2026-04-01T00:00:00Z'}),
            makeMemory({id: 2, title: 'Alpha', updatedAt: '2026-03-01T00:00:00Z'}),
            makeMemory({id: 3, title: 'Charlie', updatedAt: '2026-05-01T00:00:00Z'}),
        ]);

        renderPage();

        expect(getRowTitles()).toEqual(['Charlie', 'Bravo', 'Alpha']);

        await userEvent.click(screen.getByRole('button', {name: /^Title: sort/}));

        expect(getRowTitles()).toEqual(['Alpha', 'Bravo', 'Charlie']);
    });

    it('filters rows by title or description and offers to clear a search without matches', async () => {
        mockMemories([
            makeMemory({description: 'matches alice', id: 1, title: 'Alice profile'}),
            makeMemory({description: 'unrelated', id: 2, title: 'Bob preferences'}),
        ]);

        renderPage();

        const searchInput = screen.getByRole('searchbox', {name: 'Search memories'});

        await userEvent.type(searchInput, 'alice');

        expect(screen.getByText('Alice profile')).toBeInTheDocument();
        expect(screen.queryByText('Bob preferences')).toBeNull();

        await userEvent.clear(searchInput);
        await userEvent.type(searchInput, 'nothing');

        expect(screen.getByText('No memories match “nothing”.')).toBeInTheDocument();

        await userEvent.click(screen.getAllByRole('button', {name: /clear search/i}).at(-1)!);

        expect(screen.getByText('Bob preferences')).toBeInTheDocument();
    });

    it('opens the detail dialog from the row and from its title', async () => {
        mockMemories([makeMemory({id: 1, title: 'Alice profile'})]);

        renderPage();

        await userEvent.click(screen.getByText('default_name'));

        expect(screen.getByRole('heading', {level: 2, name: /alice profile/i})).toBeInTheDocument();

        await userEvent.keyboard('{Escape}');

        screen.getByRole('button', {name: 'Alice profile'}).focus();

        await userEvent.keyboard('{Enter}');

        expect(screen.getByRole('heading', {level: 2, name: /alice profile/i})).toBeInTheDocument();
    });

    it('opens the row actions menu without the detail dialog, and Edit and Delete open their dialogs', async () => {
        mockMemories([makeMemory({id: 1, title: 'Alice profile'})]);

        renderPage();

        await openRowMenu('Alice profile');

        expect(screen.queryByRole('heading', {level: 2, name: /alice profile/i})).toBeNull();

        await userEvent.click(await screen.findByRole('menuitem', {name: /edit/i}));

        expect(screen.getByRole('heading', {name: /edit memory/i})).toBeInTheDocument();

        await userEvent.keyboard('{Escape}');

        await openRowMenu('Alice profile');

        await userEvent.click(await screen.findByRole('menuitem', {name: /delete/i}));

        expect(screen.getByRole('heading', {name: /delete this memory permanently\?/i})).toBeInTheDocument();
    });

    it('does not offer Edit or Delete on a deployment-owned row to a non-admin', () => {
        mockMemories([
            makeMemory({id: 1, principalType: 'PROJECT_DEPLOYMENT', title: 'Deployment memory'}),
            makeMemory({id: 2, principalType: 'USER', title: 'My memory'}),
        ]);

        renderPage();

        expect(screen.queryByRole('button', {name: /more actions for deployment memory/i})).toBeNull();
        expect(screen.getByRole('button', {name: /more actions for my memory/i})).toBeInTheDocument();
    });

    it('offers Edit and Delete on a deployment-owned row to a tenant admin', async () => {
        authenticationState.account = {authorities: ['ROLE_ADMIN'], id: 42};
        authenticationState.authenticated = true;

        mockMemories([makeMemory({id: 1, principalType: 'PROJECT_DEPLOYMENT', title: 'Deployment memory'})]);

        renderPage();

        await openRowMenu('Deployment memory');

        expect(await screen.findByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();
    });

    it('narrows the rows to the picked agent', async () => {
        agentsQuery.mockReturnValue(
            makeQueryResult({
                data: {aiAgents: [{name: 'sales', projectWorkflowUuid: 'sales-uuid', title: 'Sales agent'}]},
            })
        );
        mockMemories([
            makeMemory({id: 1, principalType: 'PROJECT_DEPLOYMENT', title: 'Sales memory', workflowUuid: 'sales-uuid'}),
            makeMemory({id: 2, principalType: 'PROJECT_DEPLOYMENT', title: 'Other memory'}),
        ]);

        renderPage();

        await pickFilterOption('Sales agent');

        expect(screen.getByText('Sales memory')).toBeInTheDocument();
        expect(screen.queryByText('Other memory')).toBeNull();
    });

    it('says no memory matches the filters and clears them on request', async () => {
        mockUseMemoriesQuery.mockImplementation((_workspaceId, _environmentId, principalType) =>
            makeQueryResult({data: principalType === 'PROJECT_DEPLOYMENT' ? [] : [makeMemory()]})
        );

        mockUsePrincipalsQuery.mockReturnValue(
            makeQueryResult({
                data: [
                    makePrincipal({
                        label: 'Support triage deployment',
                        principalId: 9,
                        principalType: 'PROJECT_DEPLOYMENT',
                    }),
                ],
            })
        );

        renderPage();

        await pickFilterOption('Support triage deployment');

        expect(screen.getByText('No memories match the selected filters.')).toBeInTheDocument();
        expect(screen.getByText('Project Deployment: Support triage deployment')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: /^Filter Memories/})).toBeInTheDocument();
        expect(mockUseMemoriesQuery.mock.lastCall?.[2]).toBe('PROJECT_DEPLOYMENT');

        await userEvent.click(screen.getByRole('button', {name: 'Clear filters'}));

        expect(getRowTitles()).toEqual(['Default title']);
        expect(mockUseMemoriesQuery.mock.lastCall?.[2]).toBeUndefined();
    });

    it('queries the picked owner principal pair', async () => {
        mockMemories([makeMemory()]);

        mockUsePrincipalsQuery.mockReturnValue(
            makeQueryResult({
                data: [
                    makePrincipal(),
                    makePrincipal({
                        label: 'Support triage deployment',
                        principalId: 9,
                        principalType: 'PROJECT_DEPLOYMENT',
                    }),
                ],
            })
        );

        renderPage();

        expect(mockUseMemoriesQuery.mock.lastCall?.[2]).toBeUndefined();

        await pickFilterOption('Support triage deployment');

        expect(mockUsePrincipalsQuery).toHaveBeenLastCalledWith(7, 0);
        expect(mockUseMemoriesQuery.mock.lastCall?.[2]).toBe('PROJECT_DEPLOYMENT');
        expect(mockUseMemoriesQuery.mock.lastCall?.[3]).toBe(9);
    });

    it('moves its toolbar and count to the tab row and drops its own page header inside a tab', () => {
        mockMemories([makeMemory(), makeMemory({id: 2, title: 'Second title'})]);

        render(
            <MemoryRouter>
                <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
                    <TooltipProvider>
                        <ComponentsTabToolbarProvider>
                            <div data-testid="tab-row">
                                <ComponentsTabCountSlot />

                                <ComponentsTabToolbarSlot />
                            </div>

                            <Memories2 tabbed />
                        </ComponentsTabToolbarProvider>
                    </TooltipProvider>
                </QueryClientProvider>
            </MemoryRouter>
        );

        const tabRow = within(screen.getByTestId('tab-row'));

        expect(tabRow.getByLabelText('2 memories')).toBeInTheDocument();
        expect(tabRow.getByRole('searchbox', {name: 'Search memories'})).toBeInTheDocument();
        expect(screen.queryByRole('heading', {level: 1})).not.toBeInTheDocument();
        expect(getRowTitles()).toEqual(expect.arrayContaining(['Default title', 'Second title']));
    });
});
