import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ExternalInvocations2 from '@/pages/automation/external-invocations2/ExternalInvocations2';
import {PlatformType} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({state: {} as Record<string, unknown>}));

vi.mock('@/pages/automation/external-invocations/hooks/useExternalInvocations', () => ({
    useExternalInvocations: () => hoisted.state,
}));

vi.mock('@/pages/automation/external-invocations/components/ExternalInvocationDetailsDialog', () => ({
    default: ({externalInvocationLog}: {externalInvocationLog: {invocationName: string}}) => (
        <div>Details of {externalInvocationLog.invocationName}</div>
    ),
}));

const buildLog = (overrides: Record<string, unknown> = {}) => ({
    connectedUserId: null,
    createdDate: new Date(2026, 10, 18, 8, 22, 40).getTime(),
    durationMs: 252,
    externalUserId: 'demo-user',
    id: '1',
    invocationName: 'SLACK_SEARCH_MESSAGES',
    jobId: null,
    kind: 'COMPONENT',
    mcpServerId: 5,
    source: 'MCP_SERVER',
    status: 'SUCCESS',
    ...overrides,
});

const buildState = (overrides: Record<string, unknown> = {}) => ({
    externalInvocationLogPage: {content: [buildLog()], totalElements: 35, totalPages: 2},
    externalInvocationLogs: [buildLog()],
    externalInvocationLogsError: null,
    externalInvocationLogsIsFetching: false,
    externalInvocationLogsIsLoading: false,
    filterPageNumber: 0,
    handleA2aServerChange: vi.fn(),
    handleEndDateChange: vi.fn(),
    handleMcpServerChange: vi.fn(),
    handlePaginationClick: vi.fn(),
    handleSourceChange: vi.fn(),
    handleStartDateChange: vi.fn(),
    handleStatusChange: vi.fn(),
    refetchExternalInvocations: vi.fn(),
    ...overrides,
});

const renderPage = (props: Partial<Parameters<typeof ExternalInvocations2>[0]> = {}) =>
    render(
        <TooltipProvider>
            <ExternalInvocations2
                firstRunEmptyState={<div>First run</div>}
                mcpServerOptions={[{label: 'Slack tools', value: '5'}]}
                type={PlatformType.Embedded}
                {...props}
            />
        </TooltipProvider>
    );

describe('ExternalInvocations2', () => {
    beforeEach(() => {
        hoisted.state = buildState();
    });

    it('lists invocations with their source, server and connected user', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /External Invocations/})).toHaveTextContent('35');
        expect(screen.getByText('MCP · Slack tools')).toBeInTheDocument();
        expect(screen.getByText('demo-user')).toBeInTheDocument();
        expect(screen.getByText('252ms')).toBeInTheDocument();
    });

    it('opens the details of an invocation without a job', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'SLACK_SEARCH_MESSAGES'}));

        expect(screen.getByText('Details of SLACK_SEARCH_MESSAGES')).toBeInTheDocument();
    });

    it('opens the job of an invocation that started one', async () => {
        const onViewJob = vi.fn();

        hoisted.state = buildState({externalInvocationLogs: [buildLog({jobId: '99'})]});

        renderPage({onViewJob});

        await userEvent.click(screen.getByRole('button', {name: 'SLACK_SEARCH_MESSAGES'}));

        expect(onViewJob).toHaveBeenCalledWith(99);
    });

    it('filters by status and pages forward', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Error'}));
        await userEvent.click(screen.getByRole('button', {name: /Next/}));

        expect(hoisted.state.handleStatusChange).toHaveBeenCalledWith({label: 'ERROR', value: 'ERROR'});
        expect(hoisted.state.handlePaginationClick).toHaveBeenCalledWith(1);
    });

    it('renders the pager in the page footer and hides it while loading', () => {
        const {unmount} = renderPage();

        expect(screen.getByTestId('list-footer')).toContainElement(
            screen.getByRole('navigation', {name: 'External invocation pages'})
        );

        unmount();

        hoisted.state = buildState({externalInvocationLogsIsLoading: true});

        renderPage();

        expect(screen.queryByTestId('list-footer')).not.toBeInTheDocument();
    });

    it('shows the first run state when nothing has been recorded', () => {
        hoisted.state = buildState({externalInvocationLogPage: undefined, externalInvocationLogs: []});

        renderPage();

        expect(screen.getByText('First run')).toBeInTheDocument();
    });

    it('hides the connected user column in Automation', () => {
        renderPage({type: PlatformType.Automation});

        expect(screen.queryByText('Connected user')).not.toBeInTheDocument();
        expect(screen.queryByText('demo-user')).not.toBeInTheDocument();
    });

    it('renders the column header labels in order', () => {
        renderPage();

        const headerLabels = Array.from(
            screen.getByText('Connected user').parentElement?.querySelectorAll(':scope > span') ?? []
        )
            .map((headerLabel) => headerLabel.textContent)
            .filter(Boolean);

        expect(headerLabels).toEqual(['Status', 'Name', 'Server', 'Connected user', 'Target', 'Duration', 'Date']);
    });

    it('places each cell in its grid area', () => {
        renderPage();

        const nameButton = screen.getByRole('button', {name: 'SLACK_SEARCH_MESSAGES'});

        expect(nameButton.parentElement).toHaveClass('[grid-area:name]');
        expect(screen.getByText('SUCCESS').closest('[class*="grid-area:status"]')).not.toBeNull();
        expect(screen.getByText('MCP · Slack tools').closest('[class*="grid-area:server"]')).not.toBeNull();
        expect(screen.getByText('demo-user')).toHaveClass('[grid-area:user]');
        expect(screen.getByText('252ms')).toHaveClass('[grid-area:duration]');
        expect(screen.getByText('MCP · Slack tools')).toHaveAttribute('title', 'MCP · Slack tools');
    });

    it('renders one row per invocation and opens the details on a row click', async () => {
        hoisted.state = buildState({
            externalInvocationLogs: [buildLog(), buildLog({id: '2', invocationName: 'GITHUB_LIST_ISSUES'})],
        });

        renderPage();

        expect(screen.getAllByRole('listitem')).toHaveLength(2);

        await userEvent.click(screen.getAllByText('demo-user')[0]);

        expect(screen.getByText('Details of SLACK_SEARCH_MESSAGES')).toBeInTheDocument();
    });

    it('shows the job menu only for invocations that started a job', () => {
        hoisted.state = buildState({
            externalInvocationLogs: [buildLog({jobId: '99'}), buildLog({id: '2', invocationName: 'OTHER'})],
        });

        renderPage({onViewJob: vi.fn()});

        expect(screen.getAllByRole('button', {name: 'External invocation actions'})).toHaveLength(1);
    });

    it('shows the column header while loading', () => {
        hoisted.state = buildState({externalInvocationLogsIsLoading: true});

        renderPage();

        expect(screen.getByText('Connected user')).toBeInTheDocument();
        expect(screen.queryByText('SLACK_SEARCH_MESSAGES')).not.toBeInTheDocument();
    });
});
