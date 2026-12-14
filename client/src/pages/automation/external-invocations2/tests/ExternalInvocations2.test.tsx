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

    it('shows the first run state when nothing has been recorded', () => {
        hoisted.state = buildState({externalInvocationLogPage: undefined, externalInvocationLogs: []});

        renderPage();

        expect(screen.getByText('First run')).toBeInTheDocument();
    });

    it('hides the connected user column in Automation', () => {
        renderPage({type: PlatformType.Automation});

        expect(screen.queryByText('Connected user')).not.toBeInTheDocument();
    });
});
