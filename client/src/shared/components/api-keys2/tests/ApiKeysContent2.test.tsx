import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {ApiKeysPermissionsI, ApiKeysProvider} from '@/shared/components/api-keys/providers/apiKeysProvider';
import {useApiKeysStore} from '@/shared/components/api-keys/stores/useApiKeysStore';
import {ApiKey} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, windowResizeObserver, within} from '@/shared/util/test-utils';
import {UseMutationResult, UseQueryResult} from '@tanstack/react-query';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ApiKeysContent2 from '../ApiKeysContent2';

const MCP_CLIENT_KEY = {
    createdBy: 'editor@example.com',
    createdDate: Date.parse('2026-10-19T10:00:00Z'),
    id: '1',
    lastUsedDate: Date.parse('2026-10-20T10:00:00Z'),
    name: 'MCP client',
    secretKey: '......dpQzRB',
} as ApiKey;

const BILLING_SCRIPT_KEY = {
    createdBy: 'admin@example.com',
    createdDate: Date.parse('2026-09-01T10:00:00Z'),
    id: '2',
    lastUsedDate: null,
    name: 'Billing script',
    secretKey: '......aB12cd',
} as ApiKey;

const mutation = () => ({isPending: false, mutate: vi.fn()}) as unknown as UseMutationResult<unknown, Error>;

const renderContent = (apiKeys: ApiKey[], permissions?: ApiKeysPermissionsI) =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <ApiKeysProvider
                    value={{
                        permissions,
                        useApiKeysQuery: () =>
                            ({data: apiKeys, error: null, isLoading: false}) as unknown as UseQueryResult<
                                ApiKey[],
                                Error
                            >,
                        useCreateApiKeyMutation: mutation,
                        useDeleteApiKeyMutation: mutation,
                        useUpdateApiKeyMutation: mutation,
                    }}
                >
                    <ApiKeysContent2 description="Keys" note="Do not share an API key." title="API Keys" />
                </ApiKeysProvider>
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'API keys'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-key-id'));

const viewer: ApiKeysPermissionsI = {canCreate: false, canManage: false, canView: false, loading: false};
const editor: ApiKeysPermissionsI = {canCreate: true, canManage: true, canView: true, loading: false};

describe('ApiKeysContent2', () => {
    beforeEach(() => {
        windowResizeObserver();

        useApiKeysStore.setState({currentApiKey: undefined, showDeleteDialog: false, showEditDialog: false});
    });

    afterEach(() => {
        resetAll();
    });

    it('lists the keys by name with the masked secret, dates and creator', () => {
        renderContent([MCP_CLIENT_KEY, BILLING_SCRIPT_KEY]);

        expect(screen.getByRole('heading', {name: /API Keys/})).toHaveTextContent('2');
        expect(getRowIds()).toEqual(['2', '1']);
        expect(screen.getByText('......dpQzRB')).toBeInTheDocument();
        expect(screen.getByText('Oct 19, 2026')).toBeInTheDocument();
        expect(screen.getByText('editor@example.com')).toBeInTheDocument();
        expect(screen.getByText('Do not share an API key.')).toBeInTheDocument();
    });

    it('shows Never for a key that was never used', () => {
        renderContent([BILLING_SCRIPT_KEY]);

        const row = screen.getByRole('listitem');

        expect(within(row).getByText('Never')).toBeInTheDocument();
        expect(within(row).queryByText(/1970/)).not.toBeInTheDocument();
    });

    it('sorts by the last used date from the column header', async () => {
        renderContent([MCP_CLIENT_KEY, BILLING_SCRIPT_KEY]);

        await userEvent.click(screen.getByRole('button', {name: /^Last used: sort/}));

        expect(getRowIds()).toEqual(['1', '2']);
    });

    it('filters the keys by the search text', async () => {
        renderContent([MCP_CLIENT_KEY, BILLING_SCRIPT_KEY]);

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search API keys'}), 'billing');

        expect(getRowIds()).toEqual(['2']);
    });

    it('offers New API Key and opens the edit dialog from the row menu', async () => {
        renderContent([MCP_CLIENT_KEY], editor);

        expect(screen.getByRole('button', {name: 'New API Key'})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for MCP client'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Edit'}));

        expect(useApiKeysStore.getState().currentApiKey).toEqual(MCP_CLIENT_KEY);
        expect(useApiKeysStore.getState().showEditDialog).toBe(true);
        expect(useApiKeysStore.getState().showDeleteDialog).toBe(false);
    });

    it('opens the delete dialog from the row menu', async () => {
        renderContent([MCP_CLIENT_KEY]);

        await userEvent.click(screen.getByRole('button', {name: 'More actions for MCP client'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(useApiKeysStore.getState().currentApiKey).toEqual(MCP_CLIENT_KEY);
        expect(useApiKeysStore.getState().showDeleteDialog).toBe(true);
    });

    it('shows a viewer that only editors can manage keys, with no actions', () => {
        renderContent([MCP_CLIENT_KEY], viewer);

        expect(screen.getByText('Only workspace editors can create and manage API keys.')).toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(screen.queryByText('MCP client')).not.toBeInTheDocument();
    });

    it('hides New API Key in the empty state without the create scope', () => {
        renderContent([], {...editor, canCreate: false});

        expect(screen.getByText('No API Keys')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'New API Key'})).not.toBeInTheDocument();
    });

    it('hides the row menu without the delete scope', () => {
        renderContent([MCP_CLIENT_KEY], {...editor, canManage: false});

        expect(screen.getByText('MCP client')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'More actions for MCP client'})).not.toBeInTheDocument();
    });

    it('shows header and list placeholders while the permissions load', () => {
        renderContent([MCP_CLIENT_KEY], {...editor, loading: true});

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading API keys')).toHaveAttribute('aria-busy', 'true');
    });
});
