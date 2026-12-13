import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {EmbeddedAiAutoMemoriesQuery, EmbeddedAiAutoMemoryConnectedUsersQuery} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import EmbeddedMemories2 from '../EmbeddedMemories2';

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useDeleteEmbeddedAiAutoMemoryMutation: vi.fn(),
    useEmbeddedAiAutoMemoriesQuery: vi.fn(),
    useEmbeddedAiAutoMemoryConnectedUsersQuery: vi.fn(),
    useUpdateEmbeddedAiAutoMemoryMutation: vi.fn(),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 2})
    ),
}));

vi.mock('sonner', () => ({
    toast: {
        error: vi.fn(),
        success: vi.fn(),
    },
}));

const {
    useDeleteEmbeddedAiAutoMemoryMutation,
    useEmbeddedAiAutoMemoriesQuery,
    useEmbeddedAiAutoMemoryConnectedUsersQuery,
    useUpdateEmbeddedAiAutoMemoryMutation,
} = await import('@/shared/middleware/graphql');

const mockUseMemoriesQuery = vi.mocked(useEmbeddedAiAutoMemoriesQuery);
const mockUseConnectedUsersQuery = vi.mocked(useEmbeddedAiAutoMemoryConnectedUsersQuery);
const mockUseDeleteMutation = vi.mocked(useDeleteEmbeddedAiAutoMemoryMutation);
const mockUseUpdateMutation = vi.mocked(useUpdateEmbeddedAiAutoMemoryMutation);

type GraphQlMemoryType = EmbeddedAiAutoMemoriesQuery['embeddedAiAutoMemories'][number];

const makeGraphQlMemory = (overrides: Partial<GraphQlMemoryType> = {}): GraphQlMemoryType => ({
    automation: null,
    connectedUser: {email: 'ada@example.com', externalId: 'ext-ada', id: '21', name: 'Ada'},
    content: 'Customer is on the **Pro** plan.',
    createdAt: Date.parse('2026-04-01T00:00:00Z'),
    description: 'Which plan the customer is on',
    environmentId: 2,
    id: '3',
    integration: {componentName: 'memoryDemo', id: '31', name: 'Memory Demo'},
    memoryType: 'USER' as GraphQlMemoryType['memoryType'],
    name: 'customer_plan',
    principalId: 11,
    principalType: 'INTEGRATION_INSTANCE' as GraphQlMemoryType['principalType'],
    title: 'Plan',
    updatedAt: Date.parse('2026-04-10T00:00:00Z'),
    version: 4,
    ...overrides,
});

const makeAutomationMemory = (overrides: Partial<GraphQlMemoryType> = {}): GraphQlMemoryType =>
    makeGraphQlMemory({
        automation: {id: '51', name: 'Lead Notes'},
        id: '5',
        integration: null,
        name: 'contact_preference',
        principalId: 41,
        principalType: 'PROJECT_DEPLOYMENT' as GraphQlMemoryType['principalType'],
        title: 'Contact preference',
        ...overrides,
    });

const connectedUsersData: EmbeddedAiAutoMemoryConnectedUsersQuery = {
    embeddedAiAutoMemoryConnectedUsers: [
        {email: 'ada@example.com', externalId: 'ext-ada', id: '21', memoryCount: 1, name: 'Ada'},
        {email: null, externalId: 'ext-bob', id: '22', memoryCount: 2, name: null},
    ],
};

// eslint-disable-next-line @typescript-eslint/no-explicit-any
const makeQueryResult = (data: unknown): any => ({
    data,
    error: null,
    isError: false,
    isLoading: false,
    refetch: vi.fn(),
});

const mockMemories = (memories: GraphQlMemoryType[]) => {
    mockUseMemoriesQuery.mockImplementation(((
        _variables: unknown,
        options: {select: (data: EmbeddedAiAutoMemoriesQuery) => unknown}
    ) => makeQueryResult(options.select({embeddedAiAutoMemories: memories}))) as never);
};

const deleteMutate = vi.fn();
const updateMutate = vi.fn();

const renderPage = () =>
    render(
        <MemoryRouter>
            <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
                <TooltipProvider>
                    <EmbeddedMemories2 />
                </TooltipProvider>
            </QueryClientProvider>
        </MemoryRouter>
    );

const getRow = (title: string) => screen.getByRole('button', {name: title}).closest('li')!;

const pickFilterOption = async (option: string) => {
    await userEvent.click(screen.getByRole('button', {name: /^Filter Memories/}));

    await userEvent.click(await screen.findByRole('menuitem', {name: option}));
};

const openRowMenu = async (title: string) => {
    await userEvent.click(screen.getByRole('button', {name: new RegExp(`more actions for ${title}`, 'i')}));
};

beforeEach(() => {
    deleteMutate.mockReset();
    updateMutate.mockReset();

    mockMemories([makeGraphQlMemory()]);

    mockUseConnectedUsersQuery.mockImplementation(((
        _variables: unknown,
        options: {select: (data: EmbeddedAiAutoMemoryConnectedUsersQuery) => unknown}
    ) => makeQueryResult(options.select(connectedUsersData))) as never);

    mockUseDeleteMutation.mockReturnValue({isPending: false, mutate: deleteMutate} as never);
    mockUseUpdateMutation.mockReturnValue({isPending: false, mutate: updateMutate} as never);
});

describe('EmbeddedMemories2', () => {
    it('lists each memory with its connected user and integration under Connected User and Source columns', () => {
        renderPage();

        const row = getRow('Plan');

        expect(within(row).getByText('Ada')).toBeInTheDocument();
        expect(within(row).getByText('ext-ada')).toBeInTheDocument();
        expect(within(row).getByText('Memory Demo')).toBeInTheDocument();
        expect(within(row).getByText('Integration')).toBeInTheDocument();
        expect(within(row).getByText('User')).toBeInTheDocument();
        expect(screen.getByText('Connected User')).toBeInTheDocument();
        expect(screen.getByText('Source')).toBeInTheDocument();
        expect(screen.getByText('Facts agents stored for each connected user.')).toBeInTheDocument();
    });

    it('lists an automation memory with its automation, or Custom workflows without one', () => {
        mockMemories([makeAutomationMemory(), makeAutomationMemory({automation: null, id: '6', title: 'Tone'})]);

        renderPage();

        expect(within(getRow('Contact preference')).getByText('Lead Notes')).toBeInTheDocument();
        expect(within(getRow('Contact preference')).getByText('Automation')).toBeInTheDocument();
        expect(within(getRow('Tone')).getByText('Custom workflows')).toBeInTheDocument();
    });

    it('shows the external id once for a connected user without a name or email', () => {
        mockMemories([makeGraphQlMemory({connectedUser: {email: null, externalId: 'ext-bob', id: '22', name: null}})]);

        renderPage();

        expect(within(getRow('Plan')).getAllByText('ext-bob')).toHaveLength(1);
    });

    it('marks a memory whose connected user and integration were deleted', () => {
        mockMemories([makeGraphQlMemory({connectedUser: null, integration: null})]);

        renderPage();

        expect(within(getRow('Plan')).getByText('Deleted connected user')).toBeInTheDocument();
        expect(within(getRow('Plan')).getByText('Deleted integration')).toBeInTheDocument();
    });

    it('passes the picked connected user and memory type to the query', async () => {
        renderPage();

        expect(mockUseMemoriesQuery).toHaveBeenLastCalledWith(
            {connectedUserId: undefined, environment: 2, memoryType: undefined},
            expect.anything()
        );

        await pickFilterOption('ext-bob');
        await pickFilterOption('Feedback');

        expect(mockUseMemoriesQuery).toHaveBeenLastCalledWith(
            {connectedUserId: '22', environment: 2, memoryType: 'FEEDBACK'},
            expect.anything()
        );
    });

    it('shows the memory content when a row is opened', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Plan'}));

        expect(await screen.findByText('Pro')).toBeInTheDocument();
    });

    it('deletes an automation memory through its deployment owner', async () => {
        mockMemories([makeAutomationMemory()]);

        renderPage();

        await openRowMenu('Contact preference');

        await userEvent.click(await screen.findByRole('menuitem', {name: /delete/i}));

        await userEvent.click(screen.getByRole('button', {name: 'Delete permanently'}));

        expect(deleteMutate).toHaveBeenCalledWith(
            {environment: 2, id: '5', principalId: '41', principalType: 'PROJECT_DEPLOYMENT'},
            expect.anything()
        );
    });

    it('shows the empty state when no agent has saved a memory', () => {
        mockMemories([]);

        renderPage();

        expect(screen.getByText('No memories yet')).toBeInTheDocument();
    });
});
