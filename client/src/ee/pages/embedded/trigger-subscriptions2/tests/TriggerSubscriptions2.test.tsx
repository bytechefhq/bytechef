import {TooltipProvider} from '@/components/ui/tooltip';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {render, resetAll, screen, userEvent, windowResizeObserver, within} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import TriggerSubscriptions2 from '../TriggerSubscriptions2';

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
                                <TriggerSubscriptions2 />

                                <LocationDisplay />
                            </>
                        }
                        path="/"
                    />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

describe('TriggerSubscriptions2', () => {
    beforeEach(() => {
        windowResizeObserver();

        environmentStore.setState({currentEnvironmentId: 2});

        hoisted.componentNames = ['github', 'slack'];
        hoisted.connectedUsers = [{externalId: 'acme-42', id: 7, name: 'Acme Corp'}];
        hoisted.rows = [
            {
                ...createRow('11', 'CONNECTION_ERROR', {
                    email: 'ops@acme.example',
                    externalId: 'acme-42',
                    id: '7',
                    name: 'Acme Corp',
                }),
            },
            createRow('12', 'ENABLED', {email: null, externalId: 'globex-7', id: '8', name: null}),
            createRow('13', 'DISABLED', null),
        ];
        hoisted.rows[0].triggerSubscription.name = 'New issues';
        hoisted.rows[0].triggerSubscription.lastDeliveryStatus = 'FAILED';
        hoisted.rows[0].triggerSubscription.lastEventDate = Date.UTC(2026, 10, 3, 9, 30);
        hoisted.totalElements = 3;
        hoisted.totalPages = 1;
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it('lists every subscription with the total, beside the sidebar filters', () => {
        renderPage('/');

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('All trigger subscriptions3');
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
        expect(screen.getByRole('link', {name: 'Connection Error'})).toBeInTheDocument();
        expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();

        const rows = within(screen.getByRole('list', {name: 'Trigger subscriptions'})).getAllByRole('listitem');

        expect(rows).toHaveLength(3);
        expect(within(rows[0]).getByText('New issues')).toBeInTheDocument();
        expect(within(rows[0]).getByText('Slack · trigger11')).toBeInTheDocument();
        expect(within(rows[0]).getByText('acme-42')).toBeInTheDocument();
        expect(within(rows[0]).getByText('Acme Corp')).toBeInTheDocument();
        expect(within(rows[0]).getByText('Nov 3, 2026')).toBeInTheDocument();
        expect(within(rows[0]).getByText('Delivery failed')).toBeInTheDocument();
        expect(within(rows[0]).getByText('Connection Error')).toBeInTheDocument();
        expect(within(rows[1]).getByText('No events')).toBeInTheDocument();
        expect(within(rows[2]).getByText('Deleted connected user')).toBeInTheDocument();
    });

    it('names each row menu after its subscription', () => {
        renderPage('/');

        expect(screen.getByRole('button', {name: 'Actions for New issues'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Actions for trigger12'})).toBeInTheDocument();
    });

    it('titles the list after the status and component it is filtered by', () => {
        renderPage('/?status=CONNECTION_ERROR&componentName=slack');

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Connection Error, Slack3');
    });

    it('opens another page from the pagination', async () => {
        hoisted.totalElements = 45;
        hoisted.totalPages = 3;

        renderPage('/?status=FAILED');

        await userEvent.click(screen.getByText('2'));

        expect(screen.getByTestId('location-search')).toHaveTextContent('?status=FAILED&page=1');
    });

    it('explains how subscriptions are created when there are none, without the sidebar', () => {
        hoisted.componentNames = [];
        hoisted.rows = [];
        hoisted.totalElements = 0;
        hoisted.totalPages = 0;

        renderPage('/');

        expect(screen.getByText('No trigger subscriptions yet')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
    });

    it('says nothing matches when a filter hides every subscription', () => {
        hoisted.rows = [];
        hoisted.totalElements = 0;
        hoisted.totalPages = 0;

        renderPage('/?status=FAILED');

        expect(screen.getByText('No Matching Trigger Subscriptions')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });
});
