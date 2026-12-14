import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useConnectedUserSheetStore from '@/ee/pages/embedded/connected-users/stores/useConnectedUserSheetStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver, within} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ConnectedUsers2 from '../ConnectedUsers2';

const hoisted = vi.hoisted(() => ({
    connectedUsersQueryMock: vi.fn(),
    content: [] as object[],
    totalElements: 0,
    totalPages: 1,
}));

vi.mock('@/ee/shared/queries/embedded/connectedUsers.queries', () => ({
    ConnectedUserKeys: {connectedUsers: ['connectedUsers']},
    useGetConnectedUsersQuery: (request: unknown) => {
        hoisted.connectedUsersQueryMock(request);

        return {
            data: {
                content: hoisted.content,
                size: 20,
                totalElements: hoisted.totalElements,
                totalPages: hoisted.totalPages,
            },
            error: null,
            isLoading: false,
        };
    },
}));

vi.mock('@/ee/shared/queries/embedded/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({
        data: [
            {icon: undefined, name: 'github', title: 'GitHub'},
            {icon: undefined, name: 'slack', title: 'Slack'},
        ],
    }),
}));

vi.mock('@/ee/shared/queries/embedded/integrations.queries', () => ({
    useGetIntegrationsQuery: () => ({
        data: [
            {componentName: 'github', id: 4},
            {componentName: 'slack', id: 5},
            {componentName: 'github', id: 6, name: 'GitHub Enterprise'},
        ],
    }),
}));

vi.mock('@/ee/shared/mutations/embedded/connectedUsers.mutations', () => ({
    useDeleteConnectedUserMutation: () => ({mutate: vi.fn()}),
    useEnableConnectedUserMutation: () => ({mutate: vi.fn()}),
}));

vi.mock('@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheet', () => ({
    default: () => null,
}));

vi.mock('@/ee/pages/embedded/connected-users/components/ConnectedUserCreateDialog', () => ({
    default: () => <div data-testid="connected-user-create-dialog" />,
}));

vi.mock('@/ee/pages/embedded/connected-users/components/ConnectedUserImportDialog', () => ({
    default: () => <div data-testid="connected-user-import-dialog" />,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({
        children,
        header,
        leftSidebarBody,
        leftSidebarHidden,
    }: {
        children: ReactNode;
        header: ReactNode;
        leftSidebarBody?: ReactNode;
        leftSidebarHidden?: boolean;
    }) => (
        <div data-left-sidebar-hidden={String(!!leftSidebarHidden)} data-testid="layout-container">
            {!leftSidebarHidden && <aside>{leftSidebarBody}</aside>}

            {header}

            {children}
        </div>
    ),
}));

const LocationDisplay = () => {
    const location = useLocation();

    return <div data-testid="location-search">{location.search}</div>;
};

const renderPage = (initialEntry = '/embedded/connected-users2') =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[initialEntry]}>
                <Routes>
                    <Route
                        element={
                            <>
                                <ConnectedUsers2 />

                                <LocationDisplay />
                            </>
                        }
                        path="/embedded/connected-users2"
                    />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

const getRows = () => within(screen.getByRole('list', {name: 'Connected users'})).getAllByRole('listitem');

describe('ConnectedUsers2', () => {
    beforeEach(() => {
        windowResizeObserver();

        environmentStore.setState({currentEnvironmentId: 1});

        useConnectedUserSheetStore.setState({connectedUserId: 0, connectedUserSheetOpen: false});

        hoisted.content = [
            {
                createdDate: '2026-11-03T09:30:00Z',
                email: 'ada@example.com',
                enabled: true,
                externalId: 'external-1',
                id: 11,
                integrationInstances: [
                    {componentName: 'github', credentialStatus: 'VALID'},
                    {componentName: 'slack', credentialStatus: 'INVALID'},
                ],
                name: 'Ada Lovelace',
            },
            {
                createdDate: '2026-11-04T09:30:00Z',
                enabled: false,
                externalId: 'external-2',
                id: 22,
                integrationInstances: [{componentName: 'github', credentialStatus: 'VALID'}],
            },
            {createdDate: '2026-11-05T09:30:00Z', enabled: true, externalId: 'external-3', id: 33, name: 'Grace'},
        ];
        hoisted.totalElements = 3;
        hoisted.totalPages = 1;
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it('lists the connected users with the total, their integrations and connection status', () => {
        renderPage();

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('All connected users3');
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');

        const [ada, unnamed, grace] = getRows();

        expect(within(ada).getByText('Ada Lovelace')).toBeInTheDocument();
        expect(within(ada).getByText('external-1 · ada@example.com')).toBeInTheDocument();
        expect(within(ada).getByLabelText('GitHub')).toBeInTheDocument();
        expect(within(ada).getByLabelText('Slack')).toBeInTheDocument();
        expect(within(ada).getByText('Needs reconnect')).toBeInTheDocument();
        expect(within(ada).getByText('Nov 3, 2026')).toBeInTheDocument();

        expect(within(unnamed).getByText('external-2')).toBeInTheDocument();
        expect(within(unnamed).getByText('Disabled')).toBeInTheDocument();
        expect(within(unnamed).getByText('Connected')).toBeInTheDocument();

        expect(within(grace).getByText('No integrations')).toBeInTheDocument();

        expect(screen.getByRole('button', {name: 'New connected user'})).toBeInTheDocument();
    });

    it('passes the search, filters and page from the URL to the query and titles the list after them', () => {
        renderPage('/embedded/connected-users2?search=ada&credentialStatus=INVALID&integrationId=5&pageNumber=2');

        expect(hoisted.connectedUsersQueryMock).toHaveBeenLastCalledWith({
            createDateFrom: undefined,
            createDateTo: undefined,
            credentialStatus: 'INVALID',
            environmentId: 1,
            integrationId: 5,
            pageNumber: 2,
            search: 'ada',
        });
        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Needs reconnect, Slack3');
        expect(screen.getByRole('searchbox', {name: 'Search connected users'})).toHaveValue('ada');
    });

    it('searches on the server and starts again at the first page', async () => {
        renderPage('/embedded/connected-users2?pageNumber=2');

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search connected users'}), 'ada');

        await waitFor(
            () => {
                expect(screen.getByTestId('location-search')).toHaveTextContent('?search=ada');
            },
            {interval: 5, timeout: 5000}
        );
    });

    it('filters by an integration picked in the sidebar and starts again at the first page', async () => {
        renderPage('/embedded/connected-users2?credentialStatus=VALID&pageNumber=2');

        await userEvent.click(screen.getByRole('link', {name: 'Slack'}));

        expect(screen.getByTestId('location-search')).toHaveTextContent('?credentialStatus=VALID&integrationId=5');
    });

    it('names an integration in the sidebar by its own name before its component', () => {
        renderPage();

        expect(screen.getByRole('link', {name: 'GitHub Enterprise'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'GitHub'})).toBeInTheDocument();
    });

    it('clears the selection when the filter changes', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('checkbox', {name: 'Select all'}));

        expect(screen.getByText('3 selected')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('link', {name: 'Needs reconnect'}));

        await waitFor(() => {
            expect(screen.queryByText('3 selected')).not.toBeInTheDocument();
        });
    });

    it('opens the connected user when a row is clicked', async () => {
        renderPage();

        await userEvent.click(within(getRows()[0]).getByText('Nov 3, 2026'));

        expect(useConnectedUserSheetStore.getState()).toMatchObject({
            connectedUserId: 11,
            connectedUserSheetOpen: true,
        });
    });

    it('names each row menu and checkbox after its connected user', () => {
        renderPage();

        expect(screen.getByRole('button', {name: 'Actions for Ada Lovelace'})).toBeInTheDocument();
        expect(screen.getByRole('checkbox', {name: 'Select external-2'})).toBeInTheDocument();
    });

    it('renders the column headers from the table columns', () => {
        renderPage();

        expect(screen.getAllByRole('columnheader').map((columnHeader) => columnHeader.textContent)).toEqual([
            'Connected user',
            'Integrations',
            'Connections',
            'Created',
        ]);
    });

    it('marks the select all checkbox from the selected rows and highlights a selected row', async () => {
        renderPage();

        const selectAllCheckbox = screen.getByRole('checkbox', {name: 'Select all'});

        expect(selectAllCheckbox).toHaveAttribute('data-state', 'unchecked');

        await userEvent.click(screen.getByRole('checkbox', {name: 'Select Ada Lovelace'}));

        expect(screen.getByText('1 selected')).toBeInTheDocument();
        expect(selectAllCheckbox).toHaveAttribute('data-state', 'indeterminate');
        expect(getRows()[0].firstElementChild).toHaveClass('bg-surface-neutral-primary-hover');
        expect(useConnectedUserSheetStore.getState().connectedUserSheetOpen).toBe(false);

        await userEvent.click(screen.getByRole('checkbox', {name: 'Select external-2'}));
        await userEvent.click(screen.getByRole('checkbox', {name: 'Select Grace'}));

        expect(selectAllCheckbox).toHaveAttribute('data-state', 'checked');

        await userEvent.click(selectAllCheckbox);

        expect(screen.queryByText('3 selected')).not.toBeInTheDocument();
        expect(selectAllCheckbox).toHaveAttribute('data-state', 'unchecked');
    });

    it('tags each row with its connected user id in the list order', () => {
        renderPage();

        expect(getRows().map((row) => row.getAttribute('data-connected-user-id'))).toEqual(['11', '22', '33']);
    });

    it('opens the connected user from the row menu details entry', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Actions for Grace'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Details'}));

        expect(useConnectedUserSheetStore.getState()).toMatchObject({
            connectedUserId: 33,
            connectedUserSheetOpen: true,
        });
    });

    it('offers Import in the New connected user dropdown instead of a separate header button', async () => {
        renderPage();

        expect(screen.queryByRole('button', {name: 'Import'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'More create options'}));

        expect(screen.getByRole('menuitem', {name: 'New connected user'})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('menuitem', {name: 'Import'}));

        expect(screen.getByTestId('connected-user-import-dialog')).toBeInTheDocument();
    });

    it('opens the create dialog from the New connected user button', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'New connected user'}));

        expect(screen.getByTestId('connected-user-create-dialog')).toBeInTheDocument();
    });

    it('invites the first connected user when there are none, without the sidebar', () => {
        hoisted.content = [];
        hoisted.totalElements = 0;

        renderPage();

        expect(screen.getByText('No connected users yet')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
    });

    it('says nothing matches when a filter hides every connected user', () => {
        hoisted.content = [];
        hoisted.totalElements = 0;

        renderPage('/embedded/connected-users2?credentialStatus=INVALID');

        expect(screen.getByText('No Matching Connected Users')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });
});
