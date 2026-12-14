import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import WorkflowExecutions2 from '@/ee/pages/embedded/workflow-executions2/WorkflowExecutions2';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    basePaths: [] as string[],
    setEmbeddedWorkflowExecutionId: vi.fn(),
    setEmbeddedWorkflowExecutionSheetOpen: vi.fn(),
    state: {} as Record<string, unknown>,
}));

vi.mock('@/ee/pages/embedded/workflow-executions/hooks/useEmbeddedWorkflowExecutionsPage', () => ({
    useEmbeddedWorkflowExecutionsPage: (basePath: string) => {
        hoisted.basePaths.push(basePath);

        return hoisted.state;
    },
}));

vi.mock('@/ee/pages/embedded/workflow-executions/stores/useWorkflowExecutionSheetStore', () => ({
    default: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({
            setWorkflowExecutionId: hoisted.setEmbeddedWorkflowExecutionId,
            setWorkflowExecutionSheetOpen: hoisted.setEmbeddedWorkflowExecutionSheetOpen,
        }),
}));

vi.mock('@/ee/pages/embedded/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionSheet', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionSheet', () => ({
    default: () => null,
}));

vi.mock('@/ee/pages/embedded/workflow-executions/components/EmbeddedWorkflowExecutionConnectedUser', () => ({
    default: ({connectedUserId}: {connectedUserId?: number}) => <span>User {connectedUserId}</span>,
}));

vi.mock('@/ee/pages/embedded/workflow-executions/components/EmbeddedWorkflowExecutionIntegration', () => ({
    default: ({componentName}: {componentName?: string}) => <span>{componentName}</span>,
}));

vi.mock('@/ee/pages/embedded/workflow-executions/components/EmbeddedWorkflowExecutionsEmptyState', () => ({
    default: () => <div>First run</div>,
}));

const INTEGRATION_EXECUTION = {
    id: 7,
    integration: {componentName: 'cevisio'},
    integrationInstance: {connectedUserId: 42},
    integrationInstanceConfiguration: {integrationVersion: 2},
    job: {id: '70', startDate: new Date(2026, 10, 23, 10, 41, 3), status: 'COMPLETED'},
    workflow: {label: 'Rate Ticket from Email'},
};

const buildState = (overrides: Record<string, unknown> = {}) => ({
    activeFilters: [
        {label: 'Source', value: 'Integrations'},
        {label: 'Status', value: undefined},
    ],
    filterSource: 'INTEGRATIONS',
    handleClearFilters: vi.fn(),
    handleConnectedUserChange: vi.fn(),
    handleEndDateChange: vi.fn(),
    handleIntegrationChange: vi.fn(),
    handleIntegrationInstanceConfigurationChange: vi.fn(),
    handlePaginationClick: vi.fn(),
    handleSourceChange: vi.fn(),
    handleStartDateChange: vi.fn(),
    handleStatusChange: vi.fn(),
    handleWorkflowChange: vi.fn(),
    isFirstRun: false,
    refetchWorkflowExecutions: vi.fn(),
    workflowExecutionPage: {content: [INTEGRATION_EXECUTION], totalElements: 1, totalPages: 1},
    workflowExecutions: [INTEGRATION_EXECUTION],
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

describe('Embedded WorkflowExecutions2', () => {
    beforeEach(() => {
        hoisted.basePaths = [];
        hoisted.setEmbeddedWorkflowExecutionId.mockClear();
        hoisted.setEmbeddedWorkflowExecutionSheetOpen.mockClear();
        hoisted.state = buildState();
    });

    it('lists integration executions with the integration and connected user columns', () => {
        renderPage();

        expect(screen.getAllByText('Integration')).toHaveLength(2);
        expect(screen.getByText('Connected user')).toBeInTheDocument();
        expect(screen.getByText('cevisio')).toBeInTheDocument();
        expect(screen.getByText('User 42')).toBeInTheDocument();
        expect(screen.getByText('V2')).toBeInTheDocument();
        expect(hoisted.basePaths).toContain('/embedded/workflow-executions2');
    });

    it('opens an integration execution in the Embedded sheet', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Rate Ticket from Email'}));

        expect(hoisted.setEmbeddedWorkflowExecutionId).toHaveBeenCalledWith(7);
        expect(hoisted.setEmbeddedWorkflowExecutionSheetOpen).toHaveBeenCalledWith(true);
    });

    it('resets a chosen source to Any from its badge', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Clear filter Source: Integrations'}));

        expect(hoisted.state.handleSourceChange).toHaveBeenCalledWith('ANY');
    });

    it('shows no source badge for Any', () => {
        hoisted.state = buildState({activeFilters: [{label: 'Source', value: 'Any'}], filterSource: 'ANY'});

        renderPage();

        expect(screen.queryByRole('button', {name: /Clear filter Source/})).not.toBeInTheDocument();
    });

    it('shows the filter fields in the left sidebar', () => {
        renderPage();

        expect(screen.getByText('Connected User')).toBeInTheDocument();
    });

    it('shows the first run state', () => {
        hoisted.state = buildState({isFirstRun: true, workflowExecutions: []});

        renderPage();

        expect(screen.getByText('First run')).toBeInTheDocument();
    });
});
