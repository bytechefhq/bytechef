import {TooltipProvider} from '@/components/ui/tooltip';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver, within} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {TriggerSubscriptions} from '../TriggerSubscriptions';

interface TriggerSubscriptionRowI {
    connectedUser: {email: string | null; externalId: string; id: string; name: string | null} | null;
    triggerSubscription: {
        componentName: string;
        componentVersion: number;
        errorMessage: string | null;
        id: string;
        lastDeliveryError: string | null;
        lastDeliveryStatus: string | null;
        lastEventDate: number | null;
        name: string | null;
        status: string;
        triggerName: string;
    };
}

const hoisted = vi.hoisted(() => ({
    componentNames: [] as string[],
    connectedUsers: [] as {externalId: string; id: number; name?: string}[],
    connectedUsersQueryMock: vi.fn(),
    deleteMutateMock: vi.fn(),
    enableMutateMock: vi.fn(),
    rows: [] as TriggerSubscriptionRowI[],
    totalElements: 0,
    totalPages: 0,
    triggerSubscriptionComponentNamesQueryMock: vi.fn(),
    triggerSubscriptionsQueryMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useDeleteTriggerSubscriptionMutation: () => ({isPending: false, mutate: hoisted.deleteMutateMock}),
    useEnableTriggerSubscriptionMutation: () => ({isPending: false, mutate: hoisted.enableMutateMock}),
    useTriggerSubscriptionComponentNamesQuery: (variables: unknown) => {
        hoisted.triggerSubscriptionComponentNamesQueryMock(variables);

        return {data: {triggerSubscriptionComponentNames: hoisted.componentNames}, error: null, isLoading: false};
    },
    useTriggerSubscriptionsQuery: (variables: unknown) => {
        hoisted.triggerSubscriptionsQueryMock(variables);

        return {
            data: {
                triggerSubscriptions: {
                    content: hoisted.rows,
                    number: 0,
                    size: 20,
                    totalElements: hoisted.totalElements,
                    totalPages: hoisted.totalPages,
                },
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
        isLoading: false,
    }),
}));

vi.mock('@/ee/shared/queries/embedded/connectedUsers.queries', () => ({
    useGetConnectedUserQuery: (id: number, enabled: boolean) => ({
        data: enabled ? hoisted.connectedUsers.find((connectedUser) => connectedUser.id === id) : undefined,
    }),
    useGetConnectedUsersQuery: (request: unknown) => {
        hoisted.connectedUsersQueryMock(request);

        return {data: {content: hoisted.connectedUsers}};
    },
}));

const getConnectedUserComboBox = () =>
    within(screen.getByText('Connected User', {selector: 'label'}).parentElement!).getByRole('combobox');

const createRow = (
    id: string,
    status: string,
    connectedUser: TriggerSubscriptionRowI['connectedUser']
): TriggerSubscriptionRowI => ({
    connectedUser,
    triggerSubscription: {
        componentName: 'slack',
        componentVersion: 1,
        errorMessage: null,
        id,
        lastDeliveryError: null,
        lastDeliveryStatus: null,
        lastEventDate: null,
        name: null,
        status,
        triggerName: `trigger${id}`,
    },
});

const LocationDisplay = () => {
    const location = useLocation();

    return <div data-testid="location-search">{location.search}</div>;
};

const renderPage = (initialEntry: string) =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[initialEntry]}>
                <Routes>
                    <Route
                        element={
                            <>
                                <TriggerSubscriptions />

                                <LocationDisplay />
                            </>
                        }
                        path="/"
                    />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

describe('TriggerSubscriptions', () => {
    beforeEach(() => {
        windowResizeObserver();

        environmentStore.setState({currentEnvironmentId: 2});

        hoisted.componentNames = ['github', 'slack'];
        hoisted.connectedUsers = [
            {externalId: 'acme-42', id: 7, name: 'Acme Corp'},
            {externalId: 'globex-7', id: 8},
        ];
        hoisted.rows = [
            createRow('11', 'FAILED', {
                email: 'ops@acme.example',
                externalId: 'acme-42',
                id: '7',
                name: 'Acme Corp',
            }),
            createRow('12', 'ENABLED', {email: null, externalId: 'globex-7', id: '8', name: null}),
            createRow('13', 'DISABLED', null),
        ];
        hoisted.totalElements = 3;
        hoisted.totalPages = 1;
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it('lists the subscriptions of every connected user in the current environment', () => {
        renderPage('/');

        expect(hoisted.triggerSubscriptionsQueryMock).toHaveBeenLastCalledWith({
            componentName: undefined,
            connectedUserId: undefined,
            environmentId: '2',
            pageNumber: 0,
            status: undefined,
        });
        expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();
        expect(hoisted.triggerSubscriptionComponentNamesQueryMock).toHaveBeenLastCalledWith({environmentId: '2'});

        expect(screen.getAllByRole('columnheader').map((columnHeader) => columnHeader.textContent)).toEqual([
            'Subscription',
            'Connected user',
            'Last event',
            'Status',
        ]);

        expect(screen.getByText('trigger11')).toBeInTheDocument();
        expect(screen.getByText('acme-42')).toBeInTheDocument();
        expect(screen.getByText('Acme Corp')).toBeInTheDocument();
        expect(screen.getByText('globex-7')).toBeInTheDocument();
        expect(screen.getByText('Deleted connected user')).toBeInTheDocument();
        expect(screen.getByText('Showing 1 to 3 of 3 results')).toBeInTheDocument();
    });

    it('passes the status, component and connected user from the URL to the query', () => {
        renderPage('/?status=FAILED&componentName=slack&connectedUserId=7');

        expect(hoisted.triggerSubscriptionsQueryMock).toHaveBeenLastCalledWith({
            componentName: 'slack',
            connectedUserId: '7',
            environmentId: '2',
            pageNumber: 0,
            status: 'FAILED',
        });
        expect(getConnectedUserComboBox()).toHaveTextContent('User acme-42');
    });

    it('ignores an unknown status in the URL', () => {
        renderPage('/?status=BOGUS');

        expect(hoisted.triggerSubscriptionsQueryMock).toHaveBeenLastCalledWith(
            expect.objectContaining({status: undefined})
        );
    });

    it('keeps the component filter when a status is picked in the sidebar', async () => {
        renderPage('/?componentName=slack');

        await userEvent.click(screen.getByRole('link', {name: 'Connection Error'}));

        expect(screen.getByTestId('location-search')).toHaveTextContent('?componentName=slack&status=CONNECTION_ERROR');
    });

    it('lists the components that have subscriptions by title in the sidebar', async () => {
        renderPage('/?status=FAILED');

        await userEvent.click(screen.getByRole('link', {name: 'GitHub'}));

        expect(screen.getByTestId('location-search')).toHaveTextContent('?status=FAILED&componentName=github');
    });

    it('filters by the connected user picked in the sidebar and starts again at the first page', async () => {
        renderPage('/?status=FAILED&page=2');

        await userEvent.click(getConnectedUserComboBox());
        await userEvent.click(await screen.findByRole('option', {name: 'User acme-42'}));

        expect(screen.getByTestId('location-search')).toHaveTextContent('?status=FAILED&connectedUserId=7');
        expect(hoisted.triggerSubscriptionsQueryMock).toHaveBeenLastCalledWith(
            expect.objectContaining({connectedUserId: '7', pageNumber: 0})
        );

        await userEvent.click(getConnectedUserComboBox());
        await userEvent.click(await screen.findByRole('option', {name: 'Any'}));

        expect(screen.getByTestId('location-search')).toHaveTextContent('?status=FAILED');
    });

    it('searches connected users on the server', async () => {
        renderPage('/');

        await userEvent.click(getConnectedUserComboBox());
        await userEvent.type(screen.getByPlaceholderText('Search...'), 'acme');

        await waitFor(
            () => {
                expect(hoisted.connectedUsersQueryMock).toHaveBeenLastCalledWith({environmentId: 2, search: 'acme'});
            },
            {interval: 5, timeout: 5000}
        );
    });

    it('opens another page from the pagination', async () => {
        hoisted.totalElements = 45;
        hoisted.totalPages = 3;

        renderPage('/?status=FAILED');

        await userEvent.click(screen.getByText('2'));

        expect(screen.getByTestId('location-search')).toHaveTextContent('?status=FAILED&page=1');
        expect(hoisted.triggerSubscriptionsQueryMock).toHaveBeenLastCalledWith(
            expect.objectContaining({pageNumber: 1, status: 'FAILED'})
        );
    });

    it('explains how subscriptions are created when there are none', () => {
        hoisted.componentNames = [];
        hoisted.rows = [];
        hoisted.totalElements = 0;
        hoisted.totalPages = 0;

        renderPage('/');

        expect(screen.getByText('No trigger subscriptions yet')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How trigger subscriptions work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/embedded/build/component-kit/trigger-subscriptions'
        );
    });

    it('says nothing matches when a filter hides every subscription', () => {
        hoisted.rows = [];
        hoisted.totalElements = 0;
        hoisted.totalPages = 0;

        renderPage('/?status=FAILED');

        expect(screen.getByText('No Matching Trigger Subscriptions')).toBeInTheDocument();
    });
});
