import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {HttpMethod} from '@/shared/middleware/graphql';
import {render, resetAll, screen, within} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, test, vi} from 'vitest';

import ApiConnectors2 from '../ApiConnectors2';

const hoisted = vi.hoisted(() => ({
    deleteMutate: vi.fn(),
    enableMutate: vi.fn(),
    mockUseApiConnectorsQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useApiConnectorsQuery: hoisted.mockUseApiConnectorsQuery,
        useDeleteApiConnectorMutation: () => ({mutate: hoisted.deleteMutate}),
        useEnableApiConnectorMutation: () => ({mutate: hoisted.enableMutate}),
    };
});

const createApiConnector = (
    id: string,
    title: string,
    enabled: boolean,
    lastModifiedDate: string,
    endpointCount: number
) => ({
    connectorVersion: 1,
    createdBy: null,
    createdDate: null,
    definition: null,
    description: null,
    enabled,
    endpoints: Array.from({length: endpointCount}, (_, index) => ({
        description: null,
        httpMethod: HttpMethod.Get,
        id: `${id}-endpoint-${index}`,
        name: `${title} endpoint ${index}`,
        path: `/${title.toLowerCase().replace(' ', '-')}/${index}`,
    })),
    icon: null,
    id,
    lastModifiedBy: null,
    lastModifiedDate,
    name: title.toLowerCase().replace(' ', '-'),
    specification: null,
    title,
    version: 1,
});

const renderApiConnectors = () =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={['/settings/api-connectors2']}>
                <Routes>
                    <Route element={<ApiConnectors2 />} path="/settings/api-connectors2" />

                    <Route element={<div>Manual connector page</div>} path="*" />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowTitles = () =>
    within(screen.getByRole('list', {name: 'API connectors'}))
        .getAllByRole('listitem')
        .filter((row) => row.parentElement?.getAttribute('aria-label') === 'API connectors')
        .map((row) => within(row).getByText(/^(Acme|Zendesk)/).textContent);

beforeEach(() => {
    hoisted.mockUseApiConnectorsQuery.mockReturnValue({
        data: {
            apiConnectors: [
                createApiConnector('1', 'Zendesk Tickets', true, '2026-01-02T10:00:00Z', 1),
                createApiConnector('2', 'Acme Orders', false, '2026-03-02T10:00:00Z', 3),
            ],
        },
        error: null,
        isLoading: false,
    });
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('ApiConnectors2', () => {
    test('shows a loading skeleton while the connectors load', () => {
        hoisted.mockUseApiConnectorsQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderApiConnectors();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading API connectors')).toBeInTheDocument();
    });

    test('shows the empty state with the New API Connector menu when there are no connectors', async () => {
        hoisted.mockUseApiConnectorsQuery.mockReturnValue({data: {apiConnectors: []}, error: null, isLoading: false});

        const user = userEvent.setup();

        renderApiConnectors();

        expect(screen.getByText('No API Connectors')).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: /new api connector/i}));

        expect(screen.getByRole('menuitem', {name: 'New API Connector'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Import OpenAPI File'})).toBeInTheDocument();

        await user.click(screen.getByRole('menuitem', {name: 'Create from Documentation URL'}));

        expect(screen.getByText('Manual connector page')).toBeInTheDocument();
    });

    test('lists connectors with a count, sorts them and searches them', async () => {
        const user = userEvent.setup();

        renderApiConnectors();

        expect(screen.getByLabelText('2 API connectors')).toBeInTheDocument();
        expect(getRowTitles()).toEqual(['Acme Orders', 'Zendesk Tickets']);
        expect(screen.getByText('3 endpoints')).toBeInTheDocument();
        expect(screen.getByText('1 endpoint')).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: /^name: sort/i}));

        expect(getRowTitles()).toEqual(['Zendesk Tickets', 'Acme Orders']);

        await user.click(screen.getByRole('button', {name: /^endpoints: sort/i}));

        expect(getRowTitles()).toEqual(['Acme Orders', 'Zendesk Tickets']);

        await user.type(screen.getByRole('searchbox', {name: 'Search API connectors'}), 'zendesk');

        expect(getRowTitles()).toEqual(['Zendesk Tickets']);

        await user.clear(screen.getByRole('searchbox', {name: 'Search API connectors'}));
        await user.type(screen.getByRole('searchbox', {name: 'Search API connectors'}), 'nothing');

        expect(screen.getByText('No API connectors match “nothing”.')).toBeInTheDocument();
    });

    test('enables a connector from its toggle', async () => {
        const user = userEvent.setup();

        renderApiConnectors();

        await user.click(screen.getByRole('switch', {name: 'Enable Acme Orders'}));

        expect(hoisted.enableMutate).toHaveBeenCalledWith({enable: true, id: '2'});
    });

    test('deletes a connector from its row menu after confirmation', async () => {
        const user = userEvent.setup();

        renderApiConnectors();

        await user.click(screen.getByRole('button', {name: 'More actions for Zendesk Tickets'}));
        await user.click(screen.getByRole('menuitem', {name: 'Delete'}));
        await user.click(await screen.findByRole('button', {name: 'Delete'}));

        expect(hoisted.deleteMutate).toHaveBeenCalledWith({id: '1'});
    });

    test('expands a connector to show its endpoints', async () => {
        const user = userEvent.setup();

        renderApiConnectors();

        await user.click(screen.getByRole('button', {name: 'Show endpoints of Acme Orders'}));

        expect(
            within(screen.getByRole('list', {name: 'Endpoints of Acme Orders'})).getAllByRole('listitem')
        ).toHaveLength(3);
    });
});
