import {WorkflowExecution} from '@/shared/middleware/automation/workflow/execution';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkflowExecutionSheetStore from '../../stores/useWorkflowExecutionSheetStore';
import WorkflowExecutionsDropdownMenu from '../WorkflowExecutionsDropdownMenu';

const {hoisted, restartJobMutateMock, stopJobMutateMock} = vi.hoisted(() => ({
    hoisted: {grantedScopes: [] as string[]},
    restartJobMutateMock: vi.fn(),
    stopJobMutateMock: vi.fn(),
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (workspaceId: number | undefined, scope: string) => hoisted.grantedScopes.includes(scope),
}));

vi.mock('@/shared/mutations/platform/jobs.mutations', () => ({
    useRestartJobMutation: () => ({mutate: restartJobMutateMock}),
    useStopJobMutation: () => ({mutate: stopJobMutateMock}),
}));

const failedTriggerExecution = {
    id: 77,
    triggerExecution: {id: '77', status: 'FAILED'},
} as unknown as WorkflowExecution;

const failedJobExecution = {
    id: 9,
    job: {id: '9', status: 'FAILED'},
} as unknown as WorkflowExecution;

const failedSubflowChildJobExecution = {
    id: 12,
    job: {id: '12', parentTaskExecutionId: 30, status: 'FAILED'},
} as unknown as WorkflowExecution;

const stoppedJobExecution = {
    id: 11,
    job: {id: '11', status: 'STOPPED'},
} as unknown as WorkflowExecution;

const waitingJobExecution = {
    id: 14,
    job: {id: '14', status: 'WAITING'},
} as unknown as WorkflowExecution;

const paymentRequiredJobExecution = {
    id: 13,
    job: {id: '13', status: 'PAYMENT_REQUIRED'},
} as unknown as WorkflowExecution;

const jobExecution = {
    id: 5,
    job: {id: '5', status: 'STARTED'},
} as unknown as WorkflowExecution;

const renderMenu = (execution: WorkflowExecution) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <WorkflowExecutionsDropdownMenu execution={execution} />
        </QueryClientProvider>
    );

describe('WorkflowExecutionsDropdownMenu', () => {
    beforeEach(() => {
        hoisted.grantedScopes = ['DEPLOYMENT_EDIT'];

        restartJobMutateMock.mockReset();
        stopJobMutateMock.mockReset();

        useWorkflowExecutionSheetStore.setState({
            workflowExecutionId: 0,
            workflowExecutionKind: 'JOB',
            workflowExecutionSheetOpen: false,
        });
    });

    it('opens a trigger-only row as a trigger execution, which has no job to fetch', async () => {
        const user = userEvent.setup();

        renderMenu(failedTriggerExecution);

        await user.click(screen.getByRole('button'));
        await user.click(await screen.findByText('View'));

        expect(useWorkflowExecutionSheetStore.getState().workflowExecutionId).toBe(77);
        expect(useWorkflowExecutionSheetStore.getState().workflowExecutionKind).toBe('TRIGGER_EXECUTION');
        expect(useWorkflowExecutionSheetStore.getState().workflowExecutionSheetOpen).toBe(true);
    });

    it('opens a job-backed row as a job', async () => {
        const user = userEvent.setup();

        renderMenu(jobExecution);

        await user.click(screen.getByRole('button'));
        await user.click(await screen.findByText('View'));

        expect(useWorkflowExecutionSheetStore.getState().workflowExecutionId).toBe(5);
        expect(useWorkflowExecutionSheetStore.getState().workflowExecutionKind).toBe('JOB');
    });

    it('aligns the menu to the end of the actions button', async () => {
        const user = userEvent.setup();

        renderMenu(jobExecution);

        await user.click(screen.getByRole('button'));

        expect(await screen.findByRole('menu')).toHaveAttribute('data-align', 'end');
    });

    it('restarts a failed job', async () => {
        const user = userEvent.setup();

        renderMenu(failedJobExecution);

        await user.click(screen.getByRole('button'));

        const restartMenuItem = await screen.findByRole('menuitem', {name: /Restart/});

        expect(restartMenuItem).not.toHaveAttribute('data-disabled');

        await user.click(restartMenuItem);

        expect(restartJobMutateMock).toHaveBeenCalledWith(9);
    });

    it('restarts a stopped job', async () => {
        const user = userEvent.setup();

        renderMenu(stoppedJobExecution);

        await user.click(screen.getByRole('button'));

        const restartMenuItem = await screen.findByRole('menuitem', {name: /Restart/});

        expect(restartMenuItem).not.toHaveAttribute('data-disabled');

        await user.click(restartMenuItem);

        expect(restartJobMutateMock).toHaveBeenCalledWith(11);
    });

    it('restarts a job that required payment', async () => {
        const user = userEvent.setup();

        renderMenu(paymentRequiredJobExecution);

        await user.click(screen.getByRole('button'));

        const restartMenuItem = await screen.findByRole('menuitem', {name: /Restart/});

        expect(restartMenuItem).not.toHaveAttribute('data-disabled');

        await user.click(restartMenuItem);

        expect(restartJobMutateMock).toHaveBeenCalledWith(13);
    });

    it('renders with the design-system DropdownMenu', async () => {
        const user = userEvent.setup();

        renderMenu(jobExecution);

        await user.click(screen.getByRole('button'));

        expect(await screen.findByRole('menu')).toHaveClass('bg-surface-neutral-primary');
        expect(screen.getByRole('menuitem', {name: 'View'})).toHaveClass('text-content-neutral-primary');
        expect(screen.getByRole('menuitem', {name: 'Stop'})).toHaveClass('text-content-destructive-primary');
    });

    it('stops a started job', async () => {
        const user = userEvent.setup();

        renderMenu(jobExecution);

        await user.click(screen.getByRole('button'));
        await user.click(await screen.findByRole('menuitem', {name: 'Stop'}));

        expect(stopJobMutateMock).toHaveBeenCalledWith(5);
    });

    it('stops a waiting job, which cannot be restarted', async () => {
        const user = userEvent.setup();

        renderMenu(waitingJobExecution);

        await user.click(screen.getByRole('button'));

        expect(await screen.findByRole('menuitem', {name: /Restart/})).toHaveAttribute('data-disabled');

        await user.click(screen.getByRole('menuitem', {name: 'Stop'}));

        expect(stopJobMutateMock).toHaveBeenCalledWith(14);
    });

    it('disables Stop for a job that is not running', async () => {
        const user = userEvent.setup();

        renderMenu(failedJobExecution);

        await user.click(screen.getByRole('button'));

        expect(await screen.findByRole('menuitem', {name: 'Stop'})).toHaveAttribute('data-disabled');
    });

    it('disables Restart for a job that is still running', async () => {
        const user = userEvent.setup();

        renderMenu(jobExecution);

        await user.click(screen.getByRole('button'));

        expect(await screen.findByRole('menuitem', {name: /Restart/})).toHaveAttribute('data-disabled');
    });

    it('disables Restart for a trigger-only row', async () => {
        const user = userEvent.setup();

        renderMenu(failedTriggerExecution);

        await user.click(screen.getByRole('button'));

        expect(await screen.findByRole('menuitem', {name: /Restart/})).toHaveAttribute('data-disabled');
    });

    it('disables Restart for a failed subflow child job, which cannot be resumed on its own', async () => {
        const user = userEvent.setup();

        renderMenu(failedSubflowChildJobExecution);

        await user.click(screen.getByRole('button'));

        expect(await screen.findByRole('menuitem', {name: /Restart/})).toHaveAttribute('data-disabled');
    });

    it('offers Stop for a running job to a member holding DEPLOYMENT_EDIT', async () => {
        const user = userEvent.setup();

        renderMenu(jobExecution);

        await user.click(screen.getByRole('button'));
        await user.click(await screen.findByRole('menuitem', {name: 'Stop'}));

        expect(stopJobMutateMock).toHaveBeenCalledWith(5);
    });

    it('hides Restart and Stop from a member without DEPLOYMENT_EDIT', async () => {
        hoisted.grantedScopes = ['WORKFLOW_VIEW'];

        const user = userEvent.setup();

        renderMenu(jobExecution);

        await user.click(screen.getByRole('button'));

        expect(await screen.findByRole('menuitem', {name: 'View'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Stop'})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: /Restart/})).not.toBeInTheDocument();
    });
});
