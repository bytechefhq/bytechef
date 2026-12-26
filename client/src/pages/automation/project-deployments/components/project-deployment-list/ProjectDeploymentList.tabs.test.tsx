import {useProjectDeploymentsEnabledStore} from '@/pages/automation/project-deployments/stores/useProjectDeploymentsEnabledStore';
import {Project, ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {act, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {createContext, useContext} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentList from './ProjectDeploymentList';

interface TabsContextValueI {
    onValueChange?: (value: string) => void;
    value?: string;
}

const TabsContext = createContext<TabsContextValueI>({});

const hoisted = vi.hoisted(() => ({
    agentDeployments: [] as {agentId: string; agentTitle: string; id: string; workflows: {workflowId: string}[]}[],
    agentListPropsMock: vi.fn(),
    agents: [] as {id: string; projectId: string; projectWorkflowUuid: string}[],
    appInstances: [] as {id: string}[],
    appsEnabled: false,
    dataSyncDeploymentListPropsMock: vi.fn(),
    dataSyncDeployments: [] as {dataSyncId: string; dataSyncTitle: string; id: string; workflowId: string}[],
    dataSyncs: [] as {id: string; projectId: string; projectWorkflowUuid: string}[],
    workflowListPropsMock: vi.fn(),
}));

vi.mock('@/components/ui/collapsible', () => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    Collapsible: ({children}: any) => <div>{children}</div>,
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    CollapsibleContent: ({children}: any) => <div>{children}</div>,
}));

vi.mock('@/components/ui/tabs', () => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    Tabs: ({children, onValueChange, value}: any) => (
        <TabsContext.Provider value={{onValueChange, value}}>
            <div>{children}</div>
        </TabsContext.Provider>
    ),
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    TabsContent: ({children, value}: any) => {
        const {value: activeValue} = useContext(TabsContext);

        return activeValue === value ? <div data-testid={`tabs-content-${value}`}>{children}</div> : null;
    },
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    TabsList: ({children}: any) => <div>{children}</div>,
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    TabsTrigger: ({children, value}: any) => {
        const {onValueChange} = useContext(TabsContext);

        return (
            <button data-testid={`tabs-trigger-${value}`} onClick={() => onValueChange?.(value)}>
                {children}
            </button>
        );
    },
}));

vi.mock('@/pages/automation/agents/hooks/useAgents', () => ({
    default: () => ({agents: hoisted.agents}),
}));

vi.mock('@/pages/automation/apps/hooks/useProjectDeploymentApps', () => ({
    default: () => ({appInstances: hoisted.appInstances, appsEnabled: hoisted.appsEnabled}),
}));

vi.mock('@/pages/automation/apps/components/ProjectDeploymentApps', () => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    default: ({projectDeployment}: any) => (
        <div data-testid="app-list">{`${projectDeployment.id} ${projectDeployment.enabled ? 'on' : 'off'}`}</div>
    ),
}));

vi.mock('@/pages/automation/data-syncs/hooks/useDataSyncs', () => ({
    default: () => ({dataSyncs: hoisted.dataSyncs}),
}));

vi.mock('@/pages/automation/project-deployments/hooks/useAgentDeployments', () => ({
    default: () => ({agentDeployments: hoisted.agentDeployments}),
}));

vi.mock('@/pages/automation/project-deployments/hooks/useDataSyncDeployments', () => ({
    default: () => ({dataSyncDeployments: hoisted.dataSyncDeployments}),
}));

vi.mock('./ProjectDeploymentListItem', () => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    default: ({projectDeployment}: any) => <div data-testid="list-item">{projectDeployment.name}</div>,
}));

vi.mock('../project-deployment-workflow-list/ProjectDeploymentWorkflowList', () => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    default: (props: any) => {
        hoisted.workflowListPropsMock(props);

        return <div data-testid="workflow-list" />;
    },
}));

vi.mock('../project-deployment-agent-list/ProjectDeploymentAgentList', () => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    default: (props: any) => {
        hoisted.agentListPropsMock(props);

        return <div data-testid="agent-list" />;
    },
}));

vi.mock('../project-deployment-data-sync-list/ProjectDeploymentDataSyncList', () => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    default: (props: any) => {
        hoisted.dataSyncDeploymentListPropsMock(props);

        return <div data-testid="data-sync-list" />;
    },
}));

const project = {id: 7, name: 'Sales'} as Project;

const projectDeployment = {
    enabled: true,
    environmentId: 1,
    id: 50,
    name: 'Sales Deployment',
    projectDeploymentWorkflows: [
        {enabled: true, workflowId: 'workflow1', workflowUuid: 'uuid-1'},
        {enabled: true, workflowId: 'workflow2', workflowUuid: 'uuid-2'},
        {enabled: true, workflowId: 'agent-workflow', workflowUuid: 'uuid-agent'},
    ],
    projectVersion: 2,
    tags: [],
} as ProjectDeployment;

const renderList = (projectDeployments: ProjectDeployment[] = [projectDeployment]) =>
    render(
        <ProjectDeploymentList
            componentDefinitions={[]}
            project={project}
            projectDeployments={projectDeployments}
            tags={[]}
            taskDispatcherDefinitions={[]}
        />
    );

describe('ProjectDeploymentList', () => {
    beforeEach(() => {
        hoisted.agentDeployments = [
            {agentId: '1', agentTitle: 'Support Bot', id: '50', workflows: [{workflowId: 'agent-workflow'}]},
            {agentId: '2', agentTitle: 'Elsewhere Bot', id: '51', workflows: [{workflowId: 'other-workflow'}]},
        ];
        hoisted.agents = [];
        hoisted.appInstances = [];
        hoisted.appsEnabled = false;
        hoisted.dataSyncDeployments = [];
        hoisted.dataSyncs = [];
        hoisted.agentListPropsMock.mockReset();
        hoisted.dataSyncDeploymentListPropsMock.mockReset();
        hoisted.workflowListPropsMock.mockReset();
    });

    it('shows Workflows and Agents tabs with their counts, opening on Workflows', () => {
        renderList();

        expect(screen.getByTestId('tabs-trigger-workflows')).toHaveTextContent('Workflows (2)');
        expect(screen.getByTestId('tabs-trigger-agents')).toHaveTextContent('Agents (1)');
        expect(screen.getByTestId('tabs-content-workflows')).toBeInTheDocument();
        expect(screen.queryByTestId('tabs-content-agents')).not.toBeInTheDocument();
    });

    it('opens rows on the Agents tab when that is the default', () => {
        render(
            <ProjectDeploymentList
                componentDefinitions={[]}
                defaultActiveTab="agents"
                project={project}
                projectDeployments={[projectDeployment]}
                tags={[]}
                taskDispatcherDefinitions={[]}
            />
        );

        expect(screen.getByTestId('tabs-content-agents')).toBeInTheDocument();
        expect(screen.queryByTestId('tabs-content-workflows')).not.toBeInTheDocument();
    });

    it("leaves an agent's generated workflow out of the Workflows tab", () => {
        renderList();

        expect(hoisted.workflowListPropsMock).toHaveBeenLastCalledWith(
            expect.objectContaining({
                projectDeploymentWorkflows: [
                    expect.objectContaining({workflowId: 'workflow1'}),
                    expect.objectContaining({workflowId: 'workflow2'}),
                ],
            })
        );
    });

    it('also recognises an agent workflow by the agent workflow uuid', () => {
        hoisted.agentDeployments = [];
        hoisted.agents = [{id: '1', projectId: '7', projectWorkflowUuid: 'uuid-2'}];

        renderList();

        expect(screen.getByTestId('tabs-trigger-workflows')).toHaveTextContent('Workflows (2)');
        expect(screen.getByTestId('tabs-trigger-agents')).toHaveTextContent('Agents (0)');
    });

    it("passes only this deployment's agents to the Agents tab", async () => {
        const user = userEvent.setup();

        renderList();

        await user.click(screen.getByTestId('tabs-trigger-agents'));

        expect(screen.getByTestId('agent-list')).toBeInTheDocument();
        expect(hoisted.agentListPropsMock).toHaveBeenLastCalledWith(
            expect.objectContaining({
                agentDeployments: [expect.objectContaining({agentTitle: 'Support Bot'})],
                projectDeploymentWorkflows: projectDeployment.projectDeploymentWorkflows,
            })
        );
    });

    it('shows No Workflows when the deployment only carries agents', () => {
        renderList([
            {
                ...projectDeployment,
                projectDeploymentWorkflows: [{enabled: true, workflowId: 'agent-workflow'}],
            } as ProjectDeployment,
        ]);

        expect(screen.getByTestId('tabs-trigger-workflows')).toHaveTextContent('Workflows (0)');
        expect(screen.getByText('No Workflows')).toBeInTheDocument();
        expect(screen.queryByTestId('workflow-list')).not.toBeInTheDocument();
    });

    it('lists a data sync under Data Syncs and leaves its generated workflow out of the Workflows tab', async () => {
        const user = userEvent.setup();

        hoisted.dataSyncDeployments = [{dataSyncId: '1', dataSyncTitle: 'CRM Sync', id: '50', workflowId: 'workflow2'}];

        renderList();

        expect(screen.getByTestId('tabs-trigger-workflows')).toHaveTextContent('Workflows (1)');
        expect(screen.getByTestId('tabs-trigger-dataSyncs')).toHaveTextContent('Data Syncs (1)');
        expect(hoisted.workflowListPropsMock).toHaveBeenLastCalledWith(
            expect.objectContaining({
                projectDeploymentWorkflows: [expect.objectContaining({workflowId: 'workflow1'})],
            })
        );

        await user.click(screen.getByTestId('tabs-trigger-dataSyncs'));

        expect(hoisted.dataSyncDeploymentListPropsMock).toHaveBeenLastCalledWith(
            expect.objectContaining({
                dataSyncDeployments: [expect.objectContaining({dataSyncId: '1'})],
            })
        );
    });

    it('shows an Apps tab with the apps of the deployment to a member who may see them', async () => {
        const user = userEvent.setup();

        hoisted.appInstances = [{id: '11'}, {id: '12'}];
        hoisted.appsEnabled = true;

        renderList();

        expect(screen.getByTestId('tabs-trigger-apps')).toHaveTextContent('Apps (2)');

        await user.click(screen.getByTestId('tabs-trigger-apps'));

        expect(screen.getByTestId('app-list')).toHaveTextContent('50 on');

        act(() => useProjectDeploymentsEnabledStore.getState().setProjectDeploymentEnabled(50, false));

        expect(screen.getByTestId('app-list')).toHaveTextContent('50 off');
    });

    it('opens on the Apps tab when the deployment has apps and no workflows', async () => {
        const user = userEvent.setup();

        hoisted.appInstances = [{id: '11'}];
        hoisted.appsEnabled = true;

        renderList([{...projectDeployment, projectDeploymentWorkflows: []} as ProjectDeployment]);

        expect(screen.getByTestId('tabs-content-apps')).toBeInTheDocument();
        expect(screen.queryByText('No Workflows')).not.toBeInTheDocument();

        await user.click(screen.getByTestId('tabs-trigger-workflows'));

        expect(screen.getByTestId('tabs-content-workflows')).toBeInTheDocument();
        expect(screen.queryByTestId('tabs-content-apps')).not.toBeInTheDocument();
    });

    it('opens on Workflows when the deployment has apps and only the workflow of an agent', () => {
        hoisted.appInstances = [{id: '11'}];
        hoisted.appsEnabled = true;

        renderList([
            {
                ...projectDeployment,
                projectDeploymentWorkflows: [{enabled: true, workflowId: 'agent-workflow'}],
            } as ProjectDeployment,
        ]);

        expect(screen.getByTestId('tabs-content-workflows')).toBeInTheDocument();
    });

    it('opens on Workflows when the deployment has apps and workflows, or neither', () => {
        hoisted.appInstances = [{id: '11'}];
        hoisted.appsEnabled = true;

        const {unmount} = renderList();

        expect(screen.getByTestId('tabs-content-workflows')).toBeInTheDocument();

        unmount();

        hoisted.appInstances = [];

        renderList([{...projectDeployment, projectDeploymentWorkflows: []} as ProjectDeployment]);

        expect(screen.getByText('No Workflows')).toBeInTheDocument();
    });

    it('shows no Apps tab to a member who may not see apps', () => {
        renderList();

        expect(screen.queryByTestId('tabs-trigger-apps')).not.toBeInTheDocument();
    });
});
