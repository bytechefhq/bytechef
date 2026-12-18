import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {fireEvent, render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AuditEvents2 from '../AuditEvents2';

const hoisted = vi.hoisted(() => {
    return {
        auditEventTypesQueryResult: {} as Record<string, unknown>,
        auditEventsQueryResult: {} as Record<string, unknown>,
        refetchMock: vi.fn(),
        useAuditEventsQueryMock: vi.fn(),
    };
});

vi.mock('@/shared/middleware/graphql', () => ({
    AuditEventOutcome: {
        Allowed: 'ALLOWED',
        Denied: 'DENIED',
        Error: 'ERROR',
        RolledBack: 'ROLLED_BACK',
        Success: 'SUCCESS',
    },
    PlatformType: {
        Automation: 'AUTOMATION',
        Embedded: 'EMBEDDED',
    },
    useAuditEventTypesQuery: () => hoisted.auditEventTypesQueryResult,
    useAuditEventsQuery: (variables: Record<string, unknown>, options?: Record<string, unknown>) => {
        hoisted.useAuditEventsQueryMock(variables, options);

        return hoisted.auditEventsQueryResult;
    },
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children, footer, header}: {children: ReactNode; footer?: ReactNode; header: ReactNode}) => (
        <div>
            {header}

            <main>{children}</main>

            {footer}
        </div>
    ),
}));

vi.mock('@/shared/layout/Header', () => ({
    default: ({description, right, title}: {description?: string; right?: ReactNode; title: ReactNode}) => (
        <header>
            {typeof title === 'string' ? <h1>{title}</h1> : title}

            {description && <p>{description}</p>}

            {right}
        </header>
    ),
}));

vi.mock('@/components/DatePicker/DatePicker', () => ({
    default: ({onChange}: {onChange: (date?: Date) => void}) => (
        <button onClick={() => onChange(new Date(2026, 0, 15, 13, 45))} type="button">
            pick date
        </button>
    ),
}));

const auditEvent = {
    data: [{key: 'method', value: 'com.bytechef.ProjectFacade.delete'}],
    eventDate: new Date(2026, 0, 15, 10, 5).getTime(),
    eventType: 'PERMISSION_CHECK',
    id: '1',
    outcome: 'DENIED',
    platform: 'AUTOMATION',
    principal: 'alice@example.com',
};

const auditEventsPage = (content: Record<string, unknown>[], totalElements: number, totalPages: number) => ({
    data: {auditEvents: {content, number: 0, size: 25, totalElements, totalPages}},
    isError: false,
    isLoading: false,
    refetch: hoisted.refetchMock,
});

const lastQueryVariables = () => hoisted.useAuditEventsQueryMock.mock.calls.at(-1)?.[0];

const renderAuditEvents = () =>
    render(
        <TooltipProvider>
            <AuditEvents2 />
        </TooltipProvider>
    );

const openFilterMenu = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'Filter options'}));

    return screen.findByRole('menu');
};

const selectMenuItem = async (name: string | RegExp) => {
    const menu = await openFilterMenu();

    await userEvent.click(within(menu).getByRole('menuitem', {name}));
};

describe('AuditEvents2', () => {
    beforeEach(() => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}, audit: {enabled: true}});

        hoisted.useAuditEventsQueryMock.mockClear();
        hoisted.refetchMock.mockClear();
        hoisted.auditEventTypesQueryResult = {
            data: {auditEventTypes: ['JOB_COMPLETED', 'PERMISSION_CHECK']},
            isError: false,
        };
        hoisted.auditEventsQueryResult = auditEventsPage([auditEvent], 60, 3);
    });

    it('explains how to enable audit events when they are disabled and does not query them', () => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}, audit: {enabled: false}});

        renderAuditEvents();

        expect(screen.getByRole('heading', {name: 'Audit events are disabled'})).toBeInTheDocument();
        expect(screen.getByText('BYTECHEF_AUDIT_ENABLED')).toBeInTheDocument();
        expect(screen.getByRole('heading', {level: 1, name: 'Audit Events'})).toBeInTheDocument();
        expect(screen.queryByRole('list', {name: 'Audit events'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Filter options'})).not.toBeInTheDocument();
        expect(screen.queryByRole('searchbox', {name: 'Search audit events'})).not.toBeInTheDocument();
        expect(hoisted.useAuditEventsQueryMock.mock.calls.at(-1)?.[1]).toMatchObject({enabled: false});
    });

    it('shows the title with the total number of audit events and the description', () => {
        renderAuditEvents();

        const title = screen.getByRole('heading', {level: 1});

        expect(title).toHaveTextContent('Audit Events60');
        expect(within(title).getByLabelText('60 audit events')).toBeInTheDocument();
        expect(screen.getByText('A record of who did what in this account, and when.')).toBeInTheDocument();
        expect(hoisted.useAuditEventsQueryMock.mock.calls.at(-1)?.[1]).toMatchObject({enabled: true});
    });

    it('renders the column header in display order', () => {
        renderAuditEvents();

        const list = screen.getByRole('list', {name: 'Audit events'});
        const columnHeader = list.previousElementSibling as HTMLElement;

        expect(Array.from(columnHeader.children).map((column) => column.textContent)).toEqual([
            'Event Type',
            'Principal',
            'Platform',
            'Result',
            'Date',
        ]);
    });

    it('renders each audit event as a list row with its principal, platform, outcome and date', () => {
        renderAuditEvents();

        const rows = within(screen.getByRole('list', {name: 'Audit events'})).getAllByRole('listitem');

        expect(rows).toHaveLength(1);

        const [row] = rows;

        expect(row).toHaveAttribute('data-audit-event-id', '1');
        expect(within(row).getByRole('button', {name: 'PERMISSION_CHECK'})).toBeInTheDocument();
        expect(within(row).getByText('alice@example.com')).toHaveClass('text-content-neutral-secondary');
        expect(within(row).getByText('Automation')).toBeInTheDocument();
        expect(within(row).getByText('DENIED')).toBeInTheDocument();

        const time = within(row).getByText('Jan 15, 2026 10:05 AM');

        expect(time.tagName).toBe('TIME');
        expect(time).toHaveAttribute('dateTime', new Date(auditEvent.eventDate).toISOString());
    });

    it('shows the full timestamp in a tooltip on the date', async () => {
        renderAuditEvents();

        await userEvent.hover(screen.getByText('Jan 15, 2026 10:05 AM'));

        expect(await screen.findByRole('tooltip')).toHaveTextContent('Thursday, Jan 15, 2026 at 10:05:00 AM');
    });

    it('renders Embedded and a dash for an event without a platform', () => {
        hoisted.auditEventsQueryResult = auditEventsPage(
            [
                {...auditEvent, id: '1', platform: 'EMBEDDED'},
                {...auditEvent, id: '2', outcome: 'ALLOWED', platform: null},
            ],
            2,
            1
        );

        renderAuditEvents();

        const [embeddedRow, platformlessRow] = within(screen.getByRole('list', {name: 'Audit events'})).getAllByRole(
            'listitem'
        );

        expect(within(embeddedRow).getByText('Embedded')).toBeInTheDocument();
        expect(within(platformlessRow).getByText('—')).toBeInTheDocument();
        expect(within(platformlessRow).getByText('ALLOWED')).toBeInTheDocument();
    });

    it('opens the event details with every recorded data entry from the event type button', async () => {
        renderAuditEvents();

        await userEvent.click(screen.getByRole('button', {name: 'PERMISSION_CHECK'}));

        const dialog = await screen.findByRole('dialog');

        expect(within(dialog).getByText('PERMISSION_CHECK')).toBeInTheDocument();
        expect(within(dialog).getByText('alice@example.com')).toBeInTheDocument();
        expect(within(dialog).getByText('DENIED')).toBeInTheDocument();
        expect(within(dialog).getByText('Automation')).toBeInTheDocument();
        expect(within(dialog).getByText('method')).toBeInTheDocument();
        expect(within(dialog).getByText('com.bytechef.ProjectFacade.delete')).toBeInTheDocument();
    });

    it('opens the event details when anywhere else on the row is clicked', async () => {
        renderAuditEvents();

        fireEvent.click(screen.getByText('alice@example.com'));

        expect(await screen.findByRole('dialog')).toBeInTheDocument();
    });

    it('shows a skeleton while the first page loads', () => {
        hoisted.auditEventsQueryResult = {
            data: undefined,
            isError: false,
            isLoading: true,
            refetch: hoisted.refetchMock,
        };

        renderAuditEvents();

        expect(screen.getByLabelText('Loading audit events')).toHaveAttribute('aria-busy', 'true');
        expect(screen.queryByRole('list', {name: 'Audit events'})).not.toBeInTheDocument();
        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent(/^Audit Events$/);
        expect(screen.getByRole('searchbox', {name: 'Search audit events'})).toBeInTheDocument();
    });

    it('keeps the previous page on screen while the next one loads', () => {
        renderAuditEvents();

        expect(hoisted.useAuditEventsQueryMock.mock.calls.at(-1)?.[1]).toHaveProperty('placeholderData');
    });

    it('shows an error with a retry instead of the list when loading fails', async () => {
        hoisted.auditEventsQueryResult = {...auditEventsPage([auditEvent], 60, 3), isError: true};

        renderAuditEvents();

        expect(screen.getByText('Audit events could not be loaded.')).toBeInTheDocument();
        expect(screen.queryByRole('list', {name: 'Audit events'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Next'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(hoisted.refetchMock).toHaveBeenCalled();
    });

    it('shows an empty state when no audit event has been recorded yet', () => {
        hoisted.auditEventsQueryResult = auditEventsPage([], 0, 0);

        renderAuditEvents();

        expect(screen.getByRole('heading', {name: 'No audit events yet'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How audit events work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/settings/audit-events'
        );
        expect(screen.queryByRole('list', {name: 'Audit events'})).not.toBeInTheDocument();
    });

    it('tells the viewer when no audit events match the filters and clears them', async () => {
        renderAuditEvents();

        await selectMenuItem(/^JOB_COMPLETED/);

        hoisted.auditEventsQueryResult = auditEventsPage([], 0, 0);

        await selectMenuItem(/^Last 7 days/);

        expect(screen.getByText('No audit events match the selected filters.')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Next'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Clear search'}));

        expect(lastQueryVariables()).toMatchObject({eventType: undefined, fromDate: undefined, page: 0});
    });

    it('tells the viewer when no audit events match the search and clears it', async () => {
        renderAuditEvents();

        hoisted.auditEventsQueryResult = auditEventsPage([], 0, 0);

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search audit events'}), 'nobody');

        expect(await screen.findByText('No audit events match “nobody”.')).toBeInTheDocument();

        await userEvent.click(within(screen.getByRole('main')).getByRole('button', {name: 'Clear search'}));

        expect(screen.getByRole('searchbox', {name: 'Search audit events'})).toHaveValue('');

        await waitFor(() => expect(lastQueryVariables()).toMatchObject({search: undefined}));
    });

    it('pages through the results on the server', async () => {
        renderAuditEvents();

        const pagination = screen.getByRole('navigation', {name: 'Audit events pages'});

        expect(within(pagination).getByText('Page 1 of 3')).toBeInTheDocument();
        expect(within(pagination).getByRole('button', {name: 'Previous'})).toBeDisabled();

        await userEvent.click(within(pagination).getByRole('button', {name: 'Next'}));

        expect(lastQueryVariables()).toMatchObject({page: 1, size: 25});
        expect(screen.getByText('Page 2 of 3')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Next'}));

        expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: 'Previous'}));

        expect(lastQueryVariables()).toMatchObject({page: 1});
    });

    it('hides the pagination when everything fits on one page', () => {
        hoisted.auditEventsQueryResult = auditEventsPage([auditEvent], 1, 1);

        renderAuditEvents();

        expect(screen.queryByRole('navigation', {name: 'Audit events pages'})).not.toBeInTheDocument();
    });

    it('searches on the server with the trimmed text after the debounce and returns to the first page', async () => {
        renderAuditEvents();

        await userEvent.click(screen.getByRole('button', {name: 'Next'}));

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search audit events'}), '  alice  ');

        expect(lastQueryVariables()).toMatchObject({page: 1, search: undefined});

        await waitFor(() => expect(lastQueryVariables()).toMatchObject({page: 0, search: 'alice'}));
    });

    it('focuses the search with the slash key and places it before the filter button', async () => {
        renderAuditEvents();

        const header = screen.getByRole('banner');
        const searchInput = within(header).getByRole('searchbox', {name: 'Search audit events'});
        const filterButton = within(header).getByRole('button', {name: 'Filter options'});

        expect(searchInput.compareDocumentPosition(filterButton) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();

        await userEvent.keyboard('/');

        expect(searchInput).toHaveFocus();
    });

    it('filters on the server and shows the active filter chips above the list', async () => {
        renderAuditEvents();

        await userEvent.click(screen.getByRole('button', {name: 'Next'}));

        await selectMenuItem(/^Embedded/);

        expect(lastQueryVariables()).toMatchObject({page: 0, platform: 'EMBEDDED'});

        const chip = screen.getByText('Platform: Embedded');

        expect(
            chip.compareDocumentPosition(screen.getByRole('list', {name: 'Audit events'})) &
                Node.DOCUMENT_POSITION_FOLLOWING
        ).toBeTruthy();

        await userEvent.click(screen.getByRole('button', {name: 'Clear platform filter'}));

        expect(lastQueryVariables()).toMatchObject({platform: undefined});
        expect(screen.queryByText('Platform: Embedded')).not.toBeInTheDocument();
    });

    it('widens a custom date range to the local start and end of the day', async () => {
        renderAuditEvents();

        await selectMenuItem(/Custom range/);

        const [fromDateButton, toDateButton] = await screen.findAllByRole('button', {name: 'pick date'});

        await userEvent.click(fromDateButton);
        await userEvent.click(toDateButton);

        expect(lastQueryVariables()).toMatchObject({
            fromDate: new Date(2026, 0, 15, 0, 0, 0, 0).getTime(),
            page: 0,
            toDate: new Date(2026, 0, 15, 23, 59, 59, 999).getTime(),
        });
    });
});
