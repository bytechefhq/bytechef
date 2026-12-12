import {ProjectDeploymentWorkflow} from '@/shared/middleware/automation/configuration';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentWorkflowList from '../ProjectDeploymentWorkflowList';

const defaultWorkflows = [
    {id: 'workflow1', label: 'Enabled workflow'},
    {id: 'workflow2', label: 'Disabled workflow'},
];

const {hoisted, listItemPropsMock} = vi.hoisted(() => ({
    hoisted: {workflows: [] as object[]},
    listItemPropsMock: vi.fn(),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectVersionWorkflowsQuery: () => ({
        data: hoisted.workflows,
        isLoading: false,
    }),
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-list/ProjectDeploymentWorkflowListItem',
    () => ({
        default: (props: {projectName?: string; workflow: {label: string}}) => {
            listItemPropsMock(props);

            return <li>{props.workflow.label}</li>;
        },
    })
);

const projectDeploymentWorkflows = [
    {enabled: true, workflowId: 'workflow1'},
    {enabled: false, workflowId: 'workflow2'},
] as ProjectDeploymentWorkflow[];

describe('ProjectDeploymentWorkflowList', () => {
    beforeEach(() => {
        hoisted.workflows = defaultWorkflows;

        listItemPropsMock.mockReset();
    });

    const renderWorkflowList = (workflows: ProjectDeploymentWorkflow[]) =>
        render(
            <ProjectDeploymentWorkflowList
                componentDefinitions={[]}
                environmentId={1}
                projectDeploymentEnabled
                projectDeploymentId={3}
                projectDeploymentWorkflows={workflows}
                projectId={7}
                projectName="Sales"
                projectVersion={2}
                taskDispatcherDefinitions={[]}
            />
        );

    it('passes each component name of a workflow to its item once', () => {
        hoisted.workflows = [
            {
                id: 'workflow1',
                label: 'Enabled workflow',
                workflowTaskComponentNames: ['slack', 'gmail', 'slack'],
                workflowTriggerComponentNames: ['gmail'],
            },
        ];

        renderWorkflowList([{enabled: true, workflowId: 'workflow1'} as ProjectDeploymentWorkflow]);

        expect(listItemPropsMock).toHaveBeenLastCalledWith(
            expect.objectContaining({filteredComponentNames: ['gmail', 'slack']})
        );
    });

    it('lists workflows by label without reordering the shared query data', () => {
        const queryWorkflows = [
            {id: 'workflow2', label: 'Disabled workflow'},
            {id: 'workflow1', label: 'Enabled workflow'},
            {id: 'workflow3', label: 'Another enabled workflow'},
        ];

        hoisted.workflows = queryWorkflows;

        renderWorkflowList([
            {enabled: true, workflowId: 'workflow1'},
            {enabled: false, workflowId: 'workflow2'},
            {enabled: true, workflowId: 'workflow3'},
        ] as ProjectDeploymentWorkflow[]);

        expect(queryWorkflows.map((workflow) => workflow.id)).toEqual(['workflow2', 'workflow1', 'workflow3']);
        expect(screen.getAllByRole('listitem').map((listItem) => listItem.textContent)).toEqual([
            'Another enabled workflow',
            'Enabled workflow',
        ]);
    });

    it('leaves out its Workflows heading when asked to', () => {
        const {rerender} = renderWorkflowList([{enabled: true, workflowId: 'workflow1'} as ProjectDeploymentWorkflow]);

        expect(screen.getByRole('heading', {name: 'Workflows'})).toBeInTheDocument();

        rerender(
            <ProjectDeploymentWorkflowList
                componentDefinitions={[]}
                environmentId={1}
                hideTitle
                projectDeploymentEnabled
                projectDeploymentId={3}
                projectDeploymentWorkflows={[{enabled: true, workflowId: 'workflow1'} as ProjectDeploymentWorkflow]}
                projectId={7}
                projectName="Sales"
                projectVersion={2}
                taskDispatcherDefinitions={[]}
            />
        );

        expect(screen.queryByRole('heading', {name: 'Workflows'})).not.toBeInTheDocument();
    });

    it('explains how to enable a workflow when none is enabled', () => {
        renderWorkflowList([{enabled: false, workflowId: 'workflow2'} as ProjectDeploymentWorkflow]);

        expect(
            screen.getByText('No enabled workflows. Enable a workflow in the project to run it in this deployment.')
        ).toBeInTheDocument();
        expect(screen.queryByText('Enabled workflow')).not.toBeInTheDocument();
    });

    it('passes the project name, version and deployment to enabled and disabled workflow items', async () => {
        const user = userEvent.setup();

        render(
            <ProjectDeploymentWorkflowList
                componentDefinitions={[]}
                environmentId={1}
                projectDeploymentEnabled
                projectDeploymentId={3}
                projectDeploymentWorkflows={projectDeploymentWorkflows}
                projectId={7}
                projectName="Sales"
                projectVersion={2}
                taskDispatcherDefinitions={[]}
            />
        );

        expect(screen.getByText('Enabled workflow')).toBeInTheDocument();

        await user.click(screen.getByText('Disabled Workflows'));

        expect(await screen.findByText('Disabled workflow')).toBeInTheDocument();

        const renderedWorkflowIds = new Set(
            listItemPropsMock.mock.calls.map(([props]) => {
                expect(props).toEqual(
                    expect.objectContaining({projectDeploymentId: 3, projectName: 'Sales', projectVersion: 2})
                );

                return props.workflow.id;
            })
        );

        expect(renderedWorkflowIds).toEqual(new Set(['workflow1', 'workflow2']));
    });
});
