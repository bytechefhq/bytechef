import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useProjectDeploymentWorkflowSheetStore from '@/pages/automation/project-deployments/stores/useProjectDeploymentWorkflowSheetStore';
import useWorkflowExecutionSheetStore from '@/pages/automation/workflow-executions/stores/useWorkflowExecutionSheetStore';
import {registerChatApi} from '@/shared/edition/chat/chatApi';
import {ProjectDeploymentWorkflow, Workflow} from '@/shared/middleware/automation/configuration';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentWorkflowListItem from '../ProjectDeploymentWorkflowListItem';

vi.mock('@/shared/mutations/automation/projectDeploymentWorkflows.mutations', () => ({
    useEnableProjectDeploymentWorkflowMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

const {openInProjectState, openProjectWorkflowMock, rowPropsMock} = vi.hoisted(() => ({
    openInProjectState: {canOpenInProject: true},
    openProjectWorkflowMock: vi.fn(),
    rowPropsMock: vi.fn(),
}));

vi.mock('@/pages/automation/project-deployments/hooks/useOpenInProject', () => ({
    default: () => ({
        canOpenInProject: openInProjectState.canOpenInProject,
        openProject: vi.fn(),
        openProjectWorkflow: openProjectWorkflowMock,
    }),
}));

vi.mock('@/shared/components/workflow/WorkflowTriggerAndComponentsRow', () => ({
    default: (props: object) => {
        rowPropsMock(props);

        return null;
    },
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-list/ProjectDeploymentWorkflowListItemDropdownMenu',
    () => ({default: () => null})
);

vi.mock('@/pages/automation/project-deployments/components/ProjectDeploymentEditWorkflowDialog', () => ({
    default: () => null,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) => scope === 'DEPLOYMENT_EDIT',
}));

const workflow = {
    id: 'workflow1',
    label: 'workflow1',
    triggers: [],
    workflowUuid: 'workflow-uuid',
} as unknown as Workflow;

interface RenderListItemOverridesI {
    projectDeploymentWorkflow?: ProjectDeploymentWorkflow;
    showActionSlot?: boolean;
    workflow?: Workflow;
}

const renderListItem = (projectName?: string, projectId?: number, overrides: RenderListItemOverridesI = {}) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectDeploymentWorkflowListItem
                        environmentId={1}
                        projectDeploymentEnabled
                        projectDeploymentId={3}
                        projectDeploymentWorkflow={
                            overrides.projectDeploymentWorkflow ??
                            ({enabled: true, workflowId: 'workflow1'} as ProjectDeploymentWorkflow)
                        }
                        projectId={projectId}
                        projectName={projectName}
                        projectVersion={2}
                        showActionSlot={overrides.showActionSlot}
                        workflow={overrides.workflow ?? workflow}
                        workflowComponentDefinitions={{}}
                        workflowTaskDispatcherDefinitions={{}}
                    />
                </TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );

describe('ProjectDeploymentWorkflowListItem', () => {
    beforeEach(() => {
        openInProjectState.canOpenInProject = true;
        openProjectWorkflowMock.mockReset();

        useProjectDeploymentWorkflowSheetStore.setState({
            projectDeploymentId: undefined,
            projectDeploymentWorkflowSheetOpen: false,
            projectId: undefined,
            projectName: undefined,
            projectVersion: undefined,
            workflow: undefined,
        });
    });

    it('opens the executions sheet for its deployment, project, version and workflow when clicked', async () => {
        const user = userEvent.setup();

        renderListItem('Subflow', 7);

        await user.click(screen.getByText('workflow1'));

        const state = useProjectDeploymentWorkflowSheetStore.getState();

        expect(state.projectDeploymentWorkflowSheetOpen).toBe(true);
        expect(state.projectDeploymentId).toBe(3);
        expect(state.projectId).toBe(7);
        expect(state.projectName).toBe('Subflow');
        expect(state.projectVersion).toBe(2);
        expect(state.workflow).toBe(workflow);
    });

    it('closes an execution detail left open elsewhere so the sheet starts on the executions list', async () => {
        const user = userEvent.setup();

        useWorkflowExecutionSheetStore.setState({
            workflowExecutionId: 9,
            workflowExecutionKind: 'JOB',
            workflowExecutionSheetOpen: true,
        });

        renderListItem('Subflow');

        await user.click(screen.getByText('workflow1'));

        expect(useWorkflowExecutionSheetStore.getState().workflowExecutionSheetOpen).toBe(false);
        expect(useProjectDeploymentWorkflowSheetStore.getState().projectDeploymentWorkflowSheetOpen).toBe(true);
    });

    it('shows the start date of a running execution instead of no executions', () => {
        const startDate = new Date('2026-11-25T10:50:00Z');

        renderListItem('Sales', 7, {
            projectDeploymentWorkflow: {
                enabled: true,
                lastExecutionStartDate: startDate,
                lastExecutionStatus: 'STARTED',
                workflowId: 'workflow1',
            } as ProjectDeploymentWorkflow,
        });

        expect(
            screen.getAllByText(`at ${startDate.toLocaleDateString()} ${startDate.toLocaleTimeString()}`)
        ).toHaveLength(2);
        expect(screen.queryByText('No executions')).not.toBeInTheDocument();
    });

    it('shows the end date once the execution has finished', () => {
        const startDate = new Date('2026-11-25T10:50:00Z');
        const endDate = new Date('2026-11-25T10:55:00Z');

        renderListItem('Sales', 7, {
            projectDeploymentWorkflow: {
                enabled: true,
                lastExecutionDate: endDate,
                lastExecutionStartDate: startDate,
                lastExecutionStatus: 'COMPLETED',
                workflowId: 'workflow1',
            } as ProjectDeploymentWorkflow,
        });

        expect(screen.getAllByText(`at ${endDate.toLocaleDateString()} ${endDate.toLocaleTimeString()}`)).toHaveLength(
            2
        );
        expect(
            screen.queryByText(`at ${startDate.toLocaleDateString()} ${startDate.toLocaleTimeString()}`)
        ).not.toBeInTheDocument();
    });

    it('shows the trigger and components like the projects page', () => {
        rowPropsMock.mockClear();

        renderListItem('Subflow');

        expect(rowPropsMock).toHaveBeenLastCalledWith(
            expect.objectContaining({
                className: 'hidden @lg:flex',
                truncateTriggerLabel: true,
                workflow,
                workflowComponentDefinitions: {},
                workflowTaskDispatcherDefinitions: {},
            })
        );
        expect(rowPropsMock.mock.lastCall?.[0]).not.toHaveProperty('fitToWidth');
    });

    it('keeps the name column one width so every row starts its icons at the same position', () => {
        renderListItem('Subflow');

        const nameColumn = screen.getByText('workflow1').closest('.max-w-80');

        expect(nameColumn).toHaveClass('@lg:w-44', '@lg:shrink-0', '@3xl:w-80');
        expect(nameColumn?.nextElementSibling).toHaveClass('min-w-0');
    });

    it('shows the workflow description in a tooltip aligned to the start of the name', async () => {
        const user = userEvent.setup();

        renderListItem('Subflow', undefined, {workflow: {...workflow, description: 'Removes old bundles'}});

        await user.hover(screen.getByText('workflow1'));

        await waitFor(() =>
            expect(document.querySelector('[data-slot="tooltip-content"]')).toHaveAttribute('data-align', 'start')
        );

        expect(document.querySelector('[data-slot="tooltip-content"]')).toHaveTextContent('Removes old bundles');
    });

    it('does not show a tooltip on the workflow name when the workflow has no description', () => {
        renderListItem('Subflow');

        expect(screen.getByText('workflow1')).not.toHaveAttribute('data-slot', 'tooltip-trigger');
    });

    it('opens the workflow in its project from the icon beside the name without opening the sheet', async () => {
        const user = userEvent.setup();

        renderListItem('Subflow', 7);

        await user.click(screen.getByRole('button', {name: 'Open in project'}));

        expect(openProjectWorkflowMock).toHaveBeenCalledWith(7, 'workflow-uuid');
        expect(useProjectDeploymentWorkflowSheetStore.getState().projectDeploymentWorkflowSheetOpen).toBe(false);
    });

    it('hides the open in project icon without a project', () => {
        renderListItem('Subflow');

        expect(screen.queryByRole('button', {name: 'Open in project'})).not.toBeInTheDocument();
    });

    it('keeps one fixed action slot so the run and trigger buttons line up across rows', () => {
        const {container} = renderListItem('Subflow');

        expect(container.querySelectorAll('div.size-9.shrink-0')).toHaveLength(1);
        expect(screen.getByRole('button', {name: 'Run workflow manually'})).toBeInTheDocument();
    });

    it('leaves out the action slot when no row of the deployment has a run or trigger button', () => {
        const {container} = renderListItem('Subflow', undefined, {showActionSlot: false});

        expect(container.querySelectorAll('div.size-9.shrink-0')).toHaveLength(0);
    });

    it('hides the open in project icon from a member who may not view the project workflows', () => {
        openInProjectState.canOpenInProject = false;

        renderListItem('Subflow', 7);

        expect(screen.queryByRole('button', {name: 'Open in project'})).not.toBeInTheDocument();
    });

    it('does not open the executions sheet when the enable switch is toggled', async () => {
        const user = userEvent.setup();

        renderListItem('Subflow');

        await user.click(screen.getByRole('switch'));

        expect(useProjectDeploymentWorkflowSheetStore.getState().projectDeploymentWorkflowSheetOpen).toBe(false);
    });

    describe('trigger page links', () => {
        const staticWebhookUrl = 'http://localhost:9555/webhooks/workflow-execution-id';

        const formWorkflow = {
            ...workflow,
            triggers: [{name: 'trigger_1', type: 'form/v1/newFormRequest'}],
        } as unknown as Workflow;

        const chatWorkflow = {
            ...workflow,
            triggers: [{name: 'trigger_1', parameters: {mode: 1}, type: 'chat/v1/newChatRequest'}],
        } as unknown as Workflow;

        it('renders the form button as a link to the form page so it can open in a new tab', () => {
            renderListItem(undefined, undefined, {
                projectDeploymentWorkflow: {
                    enabled: true,
                    staticWebhookUrl,
                    workflowId: 'workflow1',
                } as ProjectDeploymentWorkflow,
                workflow: formWorkflow,
            });

            expect(screen.getByRole('link', {name: 'Open form'})).toHaveAttribute(
                'href',
                '/form/1/workflow-execution-id'
            );
        });

        it('renders the hosted chat button as a link to the chat page so it can open in a new tab', () => {
            renderListItem(undefined, undefined, {
                projectDeploymentWorkflow: {
                    enabled: true,
                    staticWebhookUrl,
                    workflowId: 'workflow1',
                } as ProjectDeploymentWorkflow,
                workflow: chatWorkflow,
            });

            expect(screen.getByRole('link', {name: 'Open hosted chat'})).toHaveAttribute(
                'href',
                '/automation/chats/workflow-execution-id'
            );
        });

        it('opens the chat in the AI Hub when the edition registers a chat opener', async () => {
            const user = userEvent.setup();
            const openChatMock = vi.fn();

            registerChatApi({useOpenChat: () => openChatMock});

            try {
                renderListItem(undefined, undefined, {
                    projectDeploymentWorkflow: {
                        enabled: true,
                        staticWebhookUrl,
                        workflowId: 'workflow1',
                    } as ProjectDeploymentWorkflow,
                    workflow: chatWorkflow,
                });

                expect(screen.queryByRole('link', {name: 'Open hosted chat'})).not.toBeInTheDocument();

                await user.click(screen.getByRole('button', {name: 'Open chat in AI Hub'}));

                expect(openChatMock).toHaveBeenCalledWith({
                    title: 'workflow1',
                    workflowExecutionId: 'workflow-execution-id',
                });
            } finally {
                registerChatApi({useOpenChat: () => null});
            }
        });

        it('renders disabled buttons instead of links while the workflow is disabled', () => {
            renderListItem(undefined, undefined, {
                projectDeploymentWorkflow: {
                    enabled: false,
                    staticWebhookUrl,
                    workflowId: 'workflow1',
                } as ProjectDeploymentWorkflow,
                workflow: formWorkflow,
            });

            expect(screen.queryByRole('link', {name: 'Open form'})).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Open form'})).toBeDisabled();
        });
    });
});
