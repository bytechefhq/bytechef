import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppEvents2 from '../AppEvents2';

const APP_EVENTS = [
    {
        createdDate: new Date('2026-01-05T10:00:00Z'),
        id: 1,
        lastModifiedDate: new Date('2026-02-05T10:00:00Z'),
        name: 'Order placed',
        schema: '{"orderId": "1", "total": 10, "currency": "EUR"}',
    },
    {
        createdDate: new Date('2026-03-05T10:00:00Z'),
        id: 2,
        lastModifiedDate: new Date('2026-03-05T10:00:00Z'),
        name: 'User signed up',
        schema: '{"userId": "1"}',
    },
    {
        createdDate: new Date('2026-01-01T10:00:00Z'),
        id: 3,
        name: 'Broken payload',
        schema: 'not json',
    },
];

const hoisted = vi.hoisted(() => ({
    appEvents: [] as unknown[],
    currentEnvironmentId: 0,
    hasScope: true,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: () => hoisted.hasScope,
}));

vi.mock('@/ee/shared/queries/embedded/appEvents.queries', () => ({
    AppEventKeys: {appEvents: ['appEvents']},
    useGetAppEventsQuery: () => ({data: hoisted.appEvents, error: null, isLoading: false}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: hoisted.currentEnvironmentId}),
}));

vi.mock('@/ee/pages/embedded/app-events/components/AppEventDialog', () => ({
    default: ({appEvent, triggerNode}: {appEvent?: {name: string}; triggerNode?: ReactNode}) =>
        triggerNode ?? <div data-testid="app-event-dialog">{appEvent?.name}</div>,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({
        children,
        header,
        leftSidebarHidden,
    }: {
        children: ReactNode;
        header: ReactNode;
        leftSidebarHidden?: boolean;
    }) => (
        <div data-left-sidebar-hidden={String(!!leftSidebarHidden)} data-testid="layout-container">
            {header}

            {children}
        </div>
    ),
}));

const renderPage = (initialEntry = '/embedded/app-events2') =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <AppEvents2 />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowNames = () =>
    Array.from(document.querySelectorAll('[data-app-event-id]')).map(
        (row) => row.getAttribute('data-app-event-name') ?? ''
    );

describe('AppEvents2', () => {
    beforeEach(() => {
        hoisted.hasScope = true;

        hoisted.appEvents = APP_EVENTS;
        hoisted.currentEnvironmentId = 0;
    });

    it('hides the create button from a member who may not create an app event', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New App Event'})).not.toBeInTheDocument();
    });

    it('lists the app events by name with their payload field counts and no sidebar', () => {
        renderPage();

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('All app events3');
        expect(getRowNames()).toEqual(['Broken payload', 'Order placed', 'User signed up']);
        expect(within(screen.getByRole('listitem', {name: 'Order placed'})).getByText('3 fields')).toBeInTheDocument();
        expect(within(screen.getByRole('listitem', {name: 'User signed up'})).getByText('1 field')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByRole('button', {name: 'New App Event'})).toBeInTheDocument();
    });

    it('sorts by field count', () => {
        renderPage('/embedded/app-events2?sort=tools&dir=desc');

        expect(getRowNames()).toEqual(['Order placed', 'User signed up', 'Broken payload']);
    });

    it('sorts by the last change, falling back to the created date', () => {
        renderPage('/embedded/app-events2?sort=modified&dir=desc');

        expect(getRowNames()).toEqual(['User signed up', 'Order placed', 'Broken payload']);
    });

    it('narrows the list as you search', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search app events'}), 'order');

        expect(getRowNames()).toEqual(['Order placed']);
    });

    it('opens the edit dialog when a row is clicked', async () => {
        renderPage();

        await userEvent.click(screen.getByText('3 fields'));

        expect(screen.getByTestId('app-event-dialog')).toHaveTextContent('Order placed');
    });

    it('leaves out the create button outside the Development environment', () => {
        hoisted.currentEnvironmentId = 2;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New App Event'})).not.toBeInTheDocument();
    });

    it('invites the first app event when there are none', () => {
        hoisted.appEvents = [];

        renderPage();

        expect(screen.getByText('Create your first app event')).toBeInTheDocument();
    });
});
