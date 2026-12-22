import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ProjectDeploymentRows from '../ProjectDeploymentRows';

vi.mock('@/pages/automation/project-deployments2/hooks/useLatestPublishedVersions', () => ({
    useLatestPublishedVersions: () => new Map([[7, 4]]),
}));

vi.mock('@/pages/automation/project-deployments2/components/DeploymentRow', () => ({
    default: ({
        attention,
        embedded,
        hideOpenWorkflowInProject,
        latestPublishedVersion,
        nested,
        onOpenChange,
        open,
        project,
        projectDeployment,
    }: {
        attention?: {kind: string};
        embedded?: boolean;
        hideOpenWorkflowInProject?: boolean;
        latestPublishedVersion?: number;
        nested?: boolean;
        onOpenChange: (open: boolean) => void;
        open: boolean;
        project?: {id?: number};
        projectDeployment: ProjectDeployment;
    }) => (
        <li
            data-attention={attention?.kind ?? 'none'}
            data-embedded={String(!!embedded)}
            data-hide-open-workflow-in-project={String(!!hideOpenWorkflowInProject)}
            data-latest-version={latestPublishedVersion}
            data-nested={String(!!nested)}
            data-open={String(open)}
            data-project-id={project?.id}
            data-testid="deployment-row"
        >
            {projectDeployment.name}

            <button onClick={() => onOpenChange(!open)} type="button">
                Toggle {projectDeployment.name}
            </button>
        </li>
    ),
}));

const projectDeployments = [
    {
        enabled: true,
        id: 1,
        name: 'Orders A',
        projectDeploymentWorkflows: [{enabled: false, workflowId: 'w0'}],
        projectId: 7,
        projectVersion: 3,
    },
    {
        enabled: true,
        id: 2,
        name: 'Orders B',
        projectDeploymentWorkflows: [{enabled: true, lastExecutionStatus: 'FAILED', workflowId: 'w1'}],
        projectId: 7,
        projectVersion: 4,
    },
] as ProjectDeployment[];

describe('ProjectDeploymentRows', () => {
    it('draws each deployment as a nested new-style row with its attention and latest version', () => {
        render(
            <ProjectDeploymentRows
                expandAll
                project={{id: 7, name: 'Orders'}}
                projectDeployments={projectDeployments}
            />
        );

        const rows = screen.getAllByTestId('deployment-row');

        expect(rows.map((row) => row.textContent)).toEqual(['Orders AToggle Orders A', 'Orders BToggle Orders B']);
        expect(rows.map((row) => row.dataset.nested)).toEqual(['true', 'true']);
        expect(rows.map((row) => row.dataset.embedded)).toEqual(['true', 'true']);
        expect(rows.map((row) => row.dataset.latestVersion)).toEqual(['4', '4']);
        expect(rows.map((row) => row.dataset.attention)).toEqual(['noEnabledWorkflows', 'failedRun']);
    });

    it('draws standalone rows without the open workflow in project link when asked to', () => {
        render(
            <ProjectDeploymentRows
                embedded={false}
                hideOpenWorkflowInProject
                project={{id: 7, name: 'Orders'}}
                projectDeployments={projectDeployments}
            />
        );

        const rows = screen.getAllByTestId('deployment-row');

        expect(rows.map((row) => row.dataset.embedded)).toEqual(['false', 'false']);
        expect(rows.map((row) => row.dataset.hideOpenWorkflowInProject)).toEqual(['true', 'true']);
    });

    it('hands each row its project so the row can list its workflows', () => {
        render(
            <ProjectDeploymentRows
                expandAll
                project={{id: 7, name: 'Orders'}}
                projectDeployments={projectDeployments}
            />
        );

        expect(screen.getAllByTestId('deployment-row').map((row) => row.dataset.projectId)).toEqual(['7', '7']);
    });

    it('opens every row when expanded by default and lets each one close', async () => {
        render(
            <ProjectDeploymentRows
                expandAll
                project={{id: 7, name: 'Orders'}}
                projectDeployments={projectDeployments}
            />
        );

        await userEvent.click(screen.getByRole('button', {name: 'Toggle Orders A'}));

        expect(screen.getAllByTestId('deployment-row').map((row) => row.dataset.open)).toEqual(['false', 'true']);
    });

    it('opens only the newly saved deployment when not expanded by default', () => {
        render(
            <ProjectDeploymentRows
                expandedProjectDeploymentId={2}
                project={{id: 7, name: 'Orders'}}
                projectDeployments={projectDeployments}
            />
        );

        expect(screen.getAllByTestId('deployment-row').map((row) => row.dataset.open)).toEqual(['false', 'true']);
    });
});
