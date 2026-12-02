import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import DeploymentRow from '../DeploymentRow';

const hoisted = vi.hoisted(() => ({canUpdateDeployment: true}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-list/useProjectDeploymentListItemActions',
    () => ({
        useProjectDeploymentListItemActions: () => ({
            canEditDeployment: true,
            canUpdateDeployment: hoisted.canUpdateDeployment,
            dialogs: null,
            enabledSwitch: null,
            menu: null,
            openChangeProjectVersion: vi.fn(),
            openEdit: vi.fn(),
            updateProjectDeploymentTagsMutation: {mutate: vi.fn()},
        }),
    })
);

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-list/ProjectDeploymentWorkflowList',
    () => ({
        default: ({hideTitle}: {hideTitle?: boolean}) => (
            <div data-hide-title={String(!!hideTitle)} data-testid="deployment-workflow-list" />
        ),
    })
);

const projectDeployment = {
    enabled: true,
    environmentId: 1,
    id: 5,
    name: 'TextHelper 2',
    projectDeploymentWorkflows: [{enabled: true, workflowId: 'w1'}],
    projectId: 7,
    projectVersion: 3,
} as ProjectDeployment;

const renderRow = (embedded: boolean, open = true, deployment: ProjectDeployment = projectDeployment) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <TooltipProvider>
                <ul>
                    <DeploymentRow
                        embedded={embedded}
                        latestPublishedVersion={12}
                        onOpenChange={vi.fn()}
                        open={open}
                        project={{id: 7, name: 'TextHelper'}}
                        projectDeployment={deployment}
                    />
                </ul>
            </TooltipProvider>
        </QueryClientProvider>
    );

describe('DeploymentRow', () => {
    beforeEach(() => {
        hoisted.canUpdateDeployment = true;
    });

    it.each([false, true])('frames the open workflow list (embedded: %s)', (embedded) => {
        renderRow(embedded);

        expect(screen.getByTestId('deployment-workflow-list').parentElement).toHaveClass(
            'rounded-md',
            'border',
            'border-stroke-neutral-secondary'
        );
    });

    it('leaves the Workflows heading out of the box, since the row already counts them', () => {
        renderRow(false);

        expect(screen.getByTestId('deployment-workflow-list')).toHaveAttribute('data-hide-title', 'true');
    });

    it('lets the box of an open deployment in a project close it off without a divider below', () => {
        renderRow(true);

        expect(screen.getByRole('listitem')).not.toHaveClass('border-b');
    });

    it.each([
        ['a closed deployment in a project', true, false],
        ['an open deployment on the Deployments page', false, true],
    ])('keeps the divider below %s', (_description, embedded, open) => {
        renderRow(embedded, open);

        expect(screen.getByRole('listitem')).toHaveClass('border-b');
    });

    it('shows a running deployment as Running, keeping its start time for the tooltip', async () => {
        renderRow(true, false, {
            ...projectDeployment,
            lastExecutionStartDate: new Date('2026-12-12T15:04:00'),
        } as ProjectDeployment);

        const running = screen.getByText('Running');

        expect(screen.queryByText(/Running since/)).not.toBeInTheDocument();
        expect(running.closest('[class*="grid-area:lastRun"]')).toHaveClass('min-w-0');

        await userEvent.hover(running);

        expect(await screen.findByRole('tooltip')).toHaveTextContent('Running since Dec 12, 2026 at 3:04 PM');
    });

    it('offers the newer version as a yellow badge that opens the update', () => {
        renderRow(false);

        const updateButton = screen.getByRole('button', {name: 'Update TextHelper 2 to V12'});

        expect(updateButton).toHaveTextContent('V12 available');
        expect(updateButton).toHaveClass(
            'rounded-full',
            'bg-surface-warning-secondary',
            'text-content-warning-primary'
        );
    });

    it('offers no newer version to a member who may not update the deployment', () => {
        hoisted.canUpdateDeployment = false;

        renderRow(false);

        expect(screen.getByText('TextHelper 2')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Update TextHelper 2 to V12'})).not.toBeInTheDocument();
    });
});
