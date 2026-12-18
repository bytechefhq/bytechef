import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import WorkflowExecutions2 from '@/pages/automation/workflow-executions2/WorkflowExecutions2';
import {
    GetWorkflowExecutionsPageSourceEnum,
    WorkflowExecution,
} from '@/shared/middleware/automation/workflow/execution';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    basePaths: [] as string[],
    state: {} as Record<string, unknown>,
}));

vi.mock('@/pages/automation/workflow-executions/hooks/useWorkflowExecutions', () => ({
    useWorkflowExecutions: (basePath: string) => {
        hoisted.basePaths.push(basePath);

        return hoisted.state;
    },
}));

vi.mock('@/pages/automation/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionSheet', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/workflow-executions/components/WorkflowExecutionsEmptyState', () => ({
    default: () => <div>First run</div>,
}));

vi.mock('@/pages/automation/workflow-executions/components/WorkflowExecutionsDropdownMenu', () => ({
    default: () => null,
}));

const EXECUTION = {
    id: 1,
    job: {
        endDate: new Date(2026, 11, 12, 17, 46, 0),
        id: '10',
        label: 'Sync leads',
        startDate: new Date(2026, 11, 12, 17, 45, 59),
        status: 'COMPLETED',
    } as WorkflowExecution['job'],
    project: {name: 'Sales'},
    projectVersion: 3,
} as WorkflowExecution;

const buildState = (overrides: Record<string, unknown> = {}) => ({
    filterSource: GetWorkflowExecutionsPageSourceEnum.Any,
    handleClearFilters: vi.fn(),
    handleEndDateChange: vi.fn(),
    handlePaginationClick: vi.fn(),
    handleProjectChange: vi.fn(),
    handleProjectDeploymentChange: vi.fn(),
    handleSourceChange: vi.fn(),
    handleStartDateChange: vi.fn(),
    handleStatusChange: vi.fn(),
    handleWorkflowChange: vi.fn(),
    hasActiveFilters: false,
    refetchWorkflowExecutions: vi.fn(),
    setFiltersInteracted: vi.fn(),
    workflowExecutionPage: {content: [EXECUTION], totalElements: 41, totalPages: 3},
    workflowExecutions: [EXECUTION],
    workflowExecutionsError: null,
    workflowExecutionsIsFetching: false,
    workflowExecutionsIsLoading: false,
    ...overrides,
});

const renderPage = () =>
    render(
        <TooltipProvider>
            <WorkflowExecutions2 />
        </TooltipProvider>
    );

describe('WorkflowExecutions2', () => {
    beforeEach(() => {
        hoisted.basePaths = [];
        hoisted.state = buildState();
    });

    it('lists the executions with their total and keeps its filters on its own path', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /Executions/})).toHaveTextContent('41');
        expect(screen.getByRole('button', {name: 'Sync leads'})).toBeInTheDocument();
        expect(screen.getByText('Sales')).toBeInTheDocument();
        expect(screen.getByText('V3')).toBeInTheDocument();
        expect(hoisted.basePaths).toContain('/automation/workflow-executions2');
    });

    it('filters by status from the chips', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Failed'}));

        expect(hoisted.state.handleStatusChange).toHaveBeenCalledWith({label: 'FAILED', value: 'FAILED'});
    });

    it('moves to the next page', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /Next/}));

        expect(hoisted.state.handlePaginationClick).toHaveBeenCalledWith(1);
    });

    it('renders the pager in the page footer, outside the scrolling list', () => {
        renderPage();

        const listFooter = screen.getByTestId('list-footer');

        expect(listFooter).toContainElement(screen.getByRole('navigation', {name: 'Execution pages'}));
        expect(screen.getByRole('list', {name: 'Executions'}).closest('.overflow-y-auto')).not.toContainElement(
            listFooter
        );
    });

    it('shows a badge for a chosen source that resets it to Any', async () => {
        hoisted.state = buildState({
            filterSource: GetWorkflowExecutionsPageSourceEnum.McpServer,
            hasActiveFilters: true,
        });

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Clear filter Source: MCP Servers'}));

        expect(hoisted.state.handleSourceChange).toHaveBeenCalledWith(GetWorkflowExecutionsPageSourceEnum.Any);
    });

    it('shows the first run state when nothing has run', () => {
        hoisted.state = buildState({
            workflowExecutionPage: {content: [], totalElements: 0, totalPages: 0},
            workflowExecutions: [],
        });

        renderPage();

        expect(screen.getByText('First run')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Execution filters'})).not.toBeInTheDocument();
    });

    it('offers the first page when the page is past the last execution', async () => {
        hoisted.state = buildState({
            filterPageNumber: 5,
            workflowExecutionPage: {content: [], totalElements: 41, totalPages: 3},
            workflowExecutions: [],
        });

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Go to first page'}));

        expect(hoisted.state.handlePaginationClick).toHaveBeenCalledWith(0);
    });

    it('offers a retry when the executions cannot be loaded', async () => {
        hoisted.state = buildState({workflowExecutionsError: new Error('boom')});

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(hoisted.state.refetchWorkflowExecutions).toHaveBeenCalledOnce();
    });
});
