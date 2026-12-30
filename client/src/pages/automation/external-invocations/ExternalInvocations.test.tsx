import {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {PlatformType} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {ExternalInvocations} from './ExternalInvocations';

const hoisted = vi.hoisted(() => ({
    useExternalInvocationsMock: vi.fn(),
}));

vi.mock('@/pages/automation/external-invocations/hooks/useExternalInvocations', () => ({
    useExternalInvocations: hoisted.useExternalInvocationsMock,
}));

vi.mock('@/components/ComboBox/ComboBox', () => ({
    default: ({'aria-label': ariaLabel, items}: {'aria-label'?: string; items: Array<ComboBoxItemType>}) => (
        <ul aria-label={ariaLabel}>
            {items.map((item) => (
                <li data-label={item.label} data-testid="combo-box-item" key={item.value}>
                    {item.value}
                </li>
            ))}
        </ul>
    ),
}));

const externalInvocationsState = () => ({
    externalInvocationLogPage: undefined,
    externalInvocationLogs: [],
    externalInvocationLogsError: null,
    externalInvocationLogsIsFetching: false,
    externalInvocationLogsIsLoading: false,
    filterPageNumber: 0,
    handleAppChange: vi.fn(),
    handleEndDateChange: vi.fn(),
    handleMcpServerChange: vi.fn(),
    handlePaginationClick: vi.fn(),
    handleSourceChange: vi.fn(),
    handleStartDateChange: vi.fn(),
    handleStatusChange: vi.fn(),
    refetchExternalInvocations: vi.fn(),
});

const renderExternalInvocations = (props: Partial<Parameters<typeof ExternalInvocations>[0]> = {}) =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <ExternalInvocations
                    firstRunEmptyState={<div>First-run guide</div>}
                    type={PlatformType.Automation}
                    {...props}
                />
            </TooltipProvider>
        </MemoryRouter>
    );

const externalInvocationLog = {
    a2aServerId: null,
    componentName: 'slack',
    componentVersion: 1,
    connectedUserId: null,
    connectionId: null,
    createdDate: 1_000,
    durationMs: 42,
    environment: 2,
    errorMessage: null,
    errorType: null,
    externalUserId: null,
    id: '1',
    integrationInstanceId: null,
    invocationName: 'slack_sendMessage',
    jobId: null,
    kind: 'COMPONENT',
    mcpServerId: 11,
    operationName: 'sendMessage',
    source: 'MCP_SERVER',
    status: 'SUCCESS',
    workflowName: null,
};

const recordedExternalInvocationsState = () => ({
    ...externalInvocationsState(),
    externalInvocationLogs: [externalInvocationLog],
});

const renderedItemValues = () => screen.getAllByTestId('combo-box-item').map((item) => item.textContent);

const renderedItemLabels = () =>
    screen.getAllByTestId('combo-box-item').map((item) => `${item.textContent}=${item.dataset.label}`);

describe('ExternalInvocations', () => {
    beforeEach(() => {
        hoisted.useExternalInvocationsMock.mockReset();
        hoisted.useExternalInvocationsMock.mockReturnValue(externalInvocationsState());
    });

    it('offers the automation MCP, A2A and app sources on the automation page', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue(recordedExternalInvocationsState());

        renderExternalInvocations({workspaceScope: {environmentId: 2, workspaceId: 7}});

        const itemValues = renderedItemValues();

        expect(itemValues).toEqual(
            expect.arrayContaining([
                'A2A_SERVER',
                'APP_ACTION',
                'APP_AGENT',
                'APP_API',
                'APP_DATA_TABLE',
                'APP_PROXY',
                'APP_TOOL',
                'APP_WORKFLOW',
                'MCP_SERVER',
            ])
        );
        expect(itemValues).not.toContain('API_ACTION');
        expect(itemValues).not.toContain('API_TOOL');
        expect(renderedItemLabels()).toEqual(
            expect.arrayContaining(['A2A_SERVER=A2A Servers', 'MCP_SERVER=MCP Servers'])
        );
        expect(screen.getByText('Source', {selector: 'label'})).toBeInTheDocument();
        expect(screen.getByRole('cell', {name: 'MCP'})).toBeInTheDocument();
    });

    it('offers the app filter only when the workspace has apps', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue(recordedExternalInvocationsState());

        const {unmount} = renderExternalInvocations({appOptions: []});

        expect(screen.queryByText('App', {selector: 'label'})).not.toBeInTheDocument();

        unmount();

        renderExternalInvocations({appOptions: [{label: 'Support', value: '5'}]});

        expect(screen.getByText('App', {selector: 'label'})).toBeInTheDocument();
        expect(renderedItemValues()).toContain('5');
    });

    it('shows the name of the A2A server an A2A skill call came through', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue({
            ...externalInvocationsState(),
            externalInvocationLogs: [
                {
                    ...externalInvocationLog,
                    a2aServerId: 4,
                    componentName: null,
                    invocationName: 'Summarize',
                    kind: 'WORKFLOW',
                    mcpServerId: null,
                    operationName: null,
                    source: 'A2A_SERVER',
                },
            ],
        });

        renderExternalInvocations({a2aServerOptions: [{label: 'Research agent', value: '4'}]});

        expect(screen.getByRole('cell', {name: 'Research agent'})).toBeInTheDocument();
        expect(screen.getByRole('cell', {name: 'A2A'})).toBeInTheDocument();
    });

    it('shows the name of the MCP server each invocation came through', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue(recordedExternalInvocationsState());

        renderExternalInvocations({mcpServerOptions: [{label: 'Sales MCP', value: '11'}]});

        expect(screen.getByRole('cell', {name: 'Sales MCP'})).toBeInTheDocument();
    });

    it('offers only the embedded sources on the embedded page', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue(recordedExternalInvocationsState());

        renderExternalInvocations({environmentId: 1, type: PlatformType.Embedded});

        const itemValues = renderedItemValues();

        expect(itemValues).toEqual(expect.arrayContaining(['API_ACTION', 'API_TOOL', 'MCP_SERVER']));
        expect(itemValues).not.toContain('A2A_SERVER');
        expect(renderedItemLabels()).toContain('MCP_SERVER=MCP Servers');
    });

    it('offers a paused run as an status filter', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue(recordedExternalInvocationsState());

        renderExternalInvocations();

        expect(renderedItemValues()).toContain('SUSPENDED');
    });

    it('reads the invocations of the platform type and environment it is given', () => {
        renderExternalInvocations({environmentId: 1, type: PlatformType.Embedded});

        expect(hoisted.useExternalInvocationsMock).toHaveBeenCalledWith({
            environmentId: 1,
            type: PlatformType.Embedded,
            workspaceScope: undefined,
        });
    });

    it('shows the first-run empty state without filters or pagination when nothing has been recorded', () => {
        renderExternalInvocations({workspaceScope: {environmentId: 2, workspaceId: 7}});

        expect(screen.getByText('First-run guide')).toBeInTheDocument();
        expect(screen.queryByText('Source')).not.toBeInTheDocument();
        expect(screen.queryByRole('table')).not.toBeInTheDocument();
        expect(screen.queryByText(/Showing/)).not.toBeInTheDocument();
    });

    it('keeps the filters and shows a no-match state when a filter hides every record', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue({...externalInvocationsState(), filterStatus: 'ERROR'});

        renderExternalInvocations();

        expect(screen.getByText('No Matching External Invocations')).toBeInTheDocument();
        expect(screen.getByText('Status')).toBeInTheDocument();
        expect(screen.queryByText('First-run guide')).not.toBeInTheDocument();
    });

    it('shows a no-match state instead of the first-run guide when only the app filter is set', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue({...externalInvocationsState(), filterAppId: '5'});

        renderExternalInvocations({appOptions: [{label: 'Support', value: '5'}]});

        expect(screen.getByText('No Matching External Invocations')).toBeInTheDocument();
        expect(screen.queryByText('First-run guide')).not.toBeInTheDocument();
    });

    it('lists the invocations with pagination and moves to the page that is clicked', async () => {
        const pagedExternalInvocationsState = {
            ...hoisted.useExternalInvocationsMock(),
            externalInvocationLogPage: {
                content: [externalInvocationLog],
                number: 0,
                size: 1,
                totalElements: 2,
                totalPages: 2,
            },
            externalInvocationLogs: [externalInvocationLog],
        };

        hoisted.useExternalInvocationsMock.mockReturnValue(pagedExternalInvocationsState);

        renderExternalInvocations({workspaceScope: {environmentId: 2, workspaceId: 7}});

        expect(screen.getByText('slack_sendMessage')).toBeInTheDocument();
        expect(screen.queryByText('First-run guide')).not.toBeInTheDocument();
        expect(screen.getByText(/Showing/)).toHaveTextContent('Showing 1 to 1 of 2 results');

        await userEvent.click(screen.getByText('2'));

        expect(pagedExternalInvocationsState.handlePaginationClick).toHaveBeenCalledWith(1);
    });

    it('opens the details of an invocation when its row is clicked', async () => {
        hoisted.useExternalInvocationsMock.mockReturnValue(recordedExternalInvocationsState());

        renderExternalInvocations({workspaceScope: {environmentId: 2, workspaceId: 7}});

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

        await userEvent.click(screen.getByText('slack_sendMessage'));

        expect(screen.getByRole('dialog', {name: 'slack_sendMessage'})).toHaveTextContent('slack / sendMessage');
    });

    it('refreshes the invocations from the header button', async () => {
        const currentExternalInvocationsState = hoisted.useExternalInvocationsMock();

        renderExternalInvocations();

        const refreshButton = screen.getByRole('button', {name: 'Refresh external invocations'});

        expect(refreshButton).toBeEnabled();

        await userEvent.click(refreshButton);

        expect(currentExternalInvocationsState.refetchExternalInvocations).toHaveBeenCalledTimes(1);
    });

    it('disables the refresh button while the invocations are being fetched', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue({
            ...externalInvocationsState(),
            externalInvocationLogsIsFetching: true,
        });

        renderExternalInvocations();

        expect(screen.getByRole('button', {name: 'Refresh external invocations'})).toBeDisabled();
    });

    it('shows an error instead of the list when the query fails', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue({
            ...externalInvocationsState(),
            externalInvocationLogsError: new Error('Access denied'),
        });

        renderExternalInvocations();

        expect(screen.getByText('Some error occurred.')).toBeInTheDocument();
        expect(screen.queryByText('First-run guide')).not.toBeInTheDocument();
    });

    it('offers the A2A server filter only when the workspace has A2A servers', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue(recordedExternalInvocationsState());

        const {unmount} = renderExternalInvocations({a2aServerOptions: []});

        expect(screen.queryByText('A2A Server', {selector: 'label'})).not.toBeInTheDocument();

        unmount();

        renderExternalInvocations({a2aServerOptions: [{label: 'Research agent', value: '4'}]});

        expect(screen.getByText('A2A Server', {selector: 'label'})).toBeInTheDocument();
        expect(renderedItemValues()).toContain('4');
        expect(screen.getByRole('list', {name: 'A2A Server'})).toBeInTheDocument();
    });

    it('offers the MCP server filter only when the workspace has MCP servers', () => {
        hoisted.useExternalInvocationsMock.mockReturnValue(recordedExternalInvocationsState());

        const {unmount} = renderExternalInvocations({mcpServerOptions: []});

        expect(screen.queryByText('MCP Server', {selector: 'label'})).not.toBeInTheDocument();

        unmount();

        renderExternalInvocations({mcpServerOptions: [{label: 'Sales tools', value: '11'}]});

        expect(screen.getByText('MCP Server', {selector: 'label'})).toBeInTheDocument();
        expect(renderedItemValues()).toContain('11');
        expect(screen.getByRole('list', {name: 'MCP Server'})).toBeInTheDocument();
    });

    it.each([
        ['A2A_SERVER', false, true],
        ['MCP_SERVER', true, false],
        [undefined, true, true],
    ])(
        'with the %s source selected shows the MCP server filter %s and the A2A server filter %s',
        (source, mcp, a2a) => {
            hoisted.useExternalInvocationsMock.mockReturnValue({
                ...recordedExternalInvocationsState(),
                filterSource: source,
            });

            renderExternalInvocations({
                a2aServerOptions: [{label: 'Research agent', value: '4'}],
                mcpServerOptions: [{label: 'Sales tools', value: '11'}],
            });

            expect(!!screen.queryByText('MCP Server', {selector: 'label'})).toBe(mcp);
            expect(!!screen.queryByText('A2A Server', {selector: 'label'})).toBe(a2a);
        }
    );
});
