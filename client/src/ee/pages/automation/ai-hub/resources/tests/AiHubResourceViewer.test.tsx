import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {ResponseError} from '@/shared/middleware/automation/workflow/execution';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {fireEvent, render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {type AiHubResourceTabKindType, aiHubTabsStore} from '../../stores/useAiHubTabsStore';
import AiHubResourceViewer from '../AiHubResourceViewer';

const hoisted = vi.hoisted(() => ({
    useA2aServersQuery: vi.fn(),
    useApiConnectorsQuery: vi.fn(),
    useComponentRulesQuery: vi.fn(),
    useDataSyncQuery: vi.fn(),
    useDataSyncsQuery: vi.fn(),
    useGetApiCollectionsQuery: vi.fn(),
    useGetAssetFileQuery: vi.fn(),
    useGetAssetFilesQuery: vi.fn(),
    useGetProjectWorkflowExecutionQuery: vi.fn(),
    useGetWorkspaceProjectDeploymentsQuery: vi.fn(),
    useGetWorkspaceProjectsQuery: vi.fn(),
    useKnowledgeBaseQuery: vi.fn(),
    useKnowledgeBasesQuery: vi.fn(),
    useWorkspaceMcpServersQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useA2aServersQuery: hoisted.useA2aServersQuery,
    useApiConnectorsQuery: hoisted.useApiConnectorsQuery,
    useComponentRulesQuery: hoisted.useComponentRulesQuery,
    useDataSyncQuery: hoisted.useDataSyncQuery,
    useDataSyncsQuery: hoisted.useDataSyncsQuery,
    useGetAssetFileQuery: hoisted.useGetAssetFileQuery,
    useGetAssetFilesQuery: hoisted.useGetAssetFilesQuery,
    useKnowledgeBaseQuery: hoisted.useKnowledgeBaseQuery,
    useKnowledgeBasesQuery: hoisted.useKnowledgeBasesQuery,
    useMcpProjectsByServerIdQuery: () => ({
        data: {mcpProjectsByServerId: [{mcpProjectWorkflows: [{id: '1'}, null, {id: '2'}]}]},
    }),
    useWorkspaceMcpServersQuery: hoisted.useWorkspaceMcpServersQuery,
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', () => ({
    useGetApiCollectionsQuery: hoisted.useGetApiCollectionsQuery,
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', () => ({
    useGetWorkspaceProjectDeploymentsQuery: hoisted.useGetWorkspaceProjectDeploymentsQuery,
}));

vi.mock('@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons', () => ({
    default: ({onBeforePublish, project}: {onBeforePublish?: () => Promise<boolean>; project: {name: string}}) => (
        <button onClick={() => void onBeforePublish?.()}>{`Publish and deploy ${project.name}`}</button>
    ),
}));

vi.mock('@/pages/automation/project/hooks/useProjectOfItem', () => ({
    default: () => ({id: 4, name: 'Orders'}),
}));

vi.mock('@/shared/queries/automation/projects.queries', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useGetWorkspaceProjectsQuery: hoisted.useGetWorkspaceProjectsQuery,
}));

vi.mock('@/shared/queries/automation/workflowExecutions.queries', () => ({
    useGetProjectWorkflowExecutionQuery: hoisted.useGetProjectWorkflowExecutionQuery,
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/platform/taskDispatcherDefinitions.queries', () => ({
    useGetTaskDispatcherDefinitionsQuery: () => ({data: []}),
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock('@/pages/automation/a2a-servers/components/A2aServerTabs', () => ({
    default: ({a2aServer}: {a2aServer: {name: string}}) => <div>{`a2a body ${a2aServer.name}`}</div>,
}));

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionEndpoints', () => ({
    default: ({apiCollection}: {apiCollection: {name: string}}) => <div>{`endpoints of ${apiCollection.name}`}</div>,
}));

vi.mock('@/ee/pages/settings/platform/api-connectors2/components/ApiConnectorRow2', () => ({
    default: ({apiConnector, defaultExpanded}: {apiConnector: {name: string}; defaultExpanded: boolean}) => (
        <li>{`connector row ${apiConnector.name} ${defaultExpanded ? 'expanded' : 'collapsed'}`}</li>
    ),
}));

vi.mock('@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointDetailPanel', () => ({
    default: () => null,
}));

vi.mock('@/ee/pages/settings/automation/ai/rules2/components/ComponentRuleRow2', () => ({
    default: ({componentRule, onEdit}: {componentRule: {toolName: string}; onEdit: () => void}) => (
        <li>
            <button onClick={onEdit}>{`rule row ${componentRule.toolName}`}</button>
        </li>
    ),
}));

vi.mock('@/ee/pages/settings/automation/ai/rules/components/ComponentRuleDialog', () => ({
    default: ({open}: {open: boolean}) => (open ? <div>rule dialog</div> : null),
}));

vi.mock('@/pages/automation/asset-files/components/AssetFileDetail', () => ({
    default: ({actions, file}: {actions?: unknown; file: {name: string}}) => (
        <div>{`content of ${file.name}${actions ? ' with actions' : ''}`}</div>
    ),
}));

vi.mock('@/shared/components/SavingIndicator', () => ({default: () => null}));

vi.mock('@/pages/automation/data-syncs/hooks/useSavePendingDataSyncChanges', () => ({
    default: () => vi.fn(),
}));

vi.mock('@/pages/automation/data-syncs/components/wizard/DataSyncWizard', () => ({
    default: ({dataSync, onFinish}: {dataSync: {title: string}; onFinish: () => void}) => (
        <button onClick={onFinish}>{`finish ${dataSync.title}`}</button>
    ),
}));

vi.mock('@/pages/automation/knowledge-base/components/KnowledgeBaseContent', () => ({
    default: ({knowledgeBase, onDeleted}: {knowledgeBase: {name: string}; onDeleted: () => void}) => (
        <button onClick={onDeleted}>{`delete ${knowledgeBase.name}`}</button>
    ),
}));

vi.mock('@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBaseEmbeddingActive', () => ({
    default: () => ({embeddingActive: true, isLoading: false}),
}));

vi.mock('@/shared/components/mcp-server/McpServerTabs', () => ({
    default: ({mcpServer, workflowToolCount}: {mcpServer: {name: string}; workflowToolCount: number}) => (
        <div>{`tools of ${mcpServer.name}: ${workflowToolCount}`}</div>
    ),
}));

vi.mock('@/pages/automation/mcp-servers/components/McpProjectWorkflowDialog', () => ({default: () => null}));
vi.mock('@/pages/automation/mcp-servers/components/mcp-component-dialog/McpComponentDialog', () => ({
    default: () => null,
}));
vi.mock('@/pages/automation/mcp-servers/components/mcp-server-list/McpServerToolsContent', () => ({
    default: () => null,
}));
vi.mock('@/pages/automation/mcp-servers/components/mcp-server-list/hooks/useMcpServerList', () => ({
    default: () => ({createHandleRefresh: () => vi.fn(), sortedMcpServers: []}),
}));
vi.mock('@/shared/components/mcp-server/hooks/useMcpServerCatalogTab', () => ({
    default: () => ({isMcpServerToolsTabEnabled: false}),
}));

vi.mock('@/pages/automation/project-deployments2/components/DeploymentRow', () => ({
    default: ({projectDeployment}: {projectDeployment: {id: number}}) => (
        <li>{`workflows of deployment ${projectDeployment.id}`}</li>
    ),
}));

vi.mock('@/pages/automation/project-deployments2/hooks/useLatestPublishedVersions', () => ({
    useLatestPublishedVersions: () => new Map(),
}));

vi.mock('@/shared/queries/automation/projectDeploymentTags.queries', () => ({
    useGetProjectDeploymentTagsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/automation/projectTags.queries', () => ({
    useGetProjectTagsQuery: () => ({data: []}),
}));

vi.mock('@/shared/edition/project-git/projectGitApi', () => ({
    getProjectGitApi: () => ({useWorkspaceProjectGitConfigurationsQuery: () => ({data: []})}),
}));

vi.mock('@/pages/automation/agents/hooks/useAgents', () => ({default: () => ({agents: []})}));
vi.mock('@/pages/automation/data-syncs/hooks/useDataSyncs', () => ({default: () => ({dataSyncs: []})}));
vi.mock('@/pages/automation/project/components/ProjectDeploymentsPanel', () => ({default: () => null}));

vi.mock('@/pages/automation/projects/components/project-workflow-list/ProjectWorkflowList', () => ({
    default: ({onWorkflowOpen, project}: {onWorkflowOpen: (workflow: object) => void; project: {name: string}}) => (
        <button onClick={() => onWorkflowOpen({id: 'wf-2', label: 'Sync Orders', projectWorkflowId: 22})}>
            {`workflow of ${project.name}`}
        </button>
    ),
}));

vi.mock('@/pages/automation/projects/components/project-agent-list/ProjectAgentList', () => ({
    default: ({onAgentOpen, project}: {onAgentOpen: (agent: object) => void; project: {name: string}}) => (
        <button onClick={() => onAgentOpen({id: '5', title: 'Helper'})}>{`agent of ${project.name}`}</button>
    ),
}));

vi.mock('@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncList', () => ({
    default: ({onDataSyncOpen, project}: {onDataSyncOpen: (dataSync: object) => void; project: {name: string}}) => (
        <button onClick={() => onDataSyncOpen({id: '6', title: 'Leads'})}>{`data sync of ${project.name}`}</button>
    ),
}));

vi.mock('@/pages/automation/projects2/components/ProjectRow', () => ({
    default: ({
        agentsContent,
        dataSyncsContent,
        project,
        workflowsContent,
    }: {
        agentsContent: ReactNode;
        dataSyncsContent: ReactNode;
        project: {name: string};
        workflowsContent: ReactNode;
    }) => (
        <li>
            <span>{`project row ${project.name}`}</span>

            {workflowsContent}

            {agentsContent}

            {dataSyncsContent}
        </li>
    ),
}));

vi.mock('@/pages/automation/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionDetail', () => ({
    default: ({
        workflowExecutionId,
        workflowExecutionKind,
    }: {
        workflowExecutionId: number;
        workflowExecutionKind: string;
    }) => <div>{`execution ${workflowExecutionId} ${workflowExecutionKind}`}</div>,
}));

const renderViewer = (kind: AiHubResourceTabKindType) => {
    const tab = {id: 'tab-1', kind, name: 'Orders', resourceId: '9'};

    aiHubTabsStore.setState({activeTabId: tab.id, openTabs: [tab]});

    return render(
        <MemoryRouter>
            <TooltipProvider>
                <AiHubResourceViewer tab={tab} />
            </TooltipProvider>
        </MemoryRouter>
    );
};

const loaded = (data: unknown) => ({data, error: null, isLoading: false});
const loading = {data: undefined, error: null, isLoading: true};
const failed = {data: undefined, error: new Error('boom'), isLoading: false};
const retrying = {data: undefined, error: null, failureReason: new Error('boom'), isLoading: true};

const LISTED_KINDS = [
    {
        body: 'a2a body Orders',
        emptyData: {a2aServers: [{id: '1', name: 'Other'}]},
        foundData: {a2aServers: [{id: '9', name: 'Orders'}]},
        kind: 'a2aServer' as const,
        noun: 'A2A server',
        query: hoisted.useA2aServersQuery,
    },
    {
        body: 'endpoints of Orders',
        emptyData: [{id: 1, name: 'Other'}],
        foundData: [{id: 9, name: 'Orders'}],
        kind: 'apiCollection' as const,
        noun: 'API collection',
        query: hoisted.useGetApiCollectionsQuery,
    },
    {
        body: 'connector row Orders expanded',
        emptyData: {apiConnectors: [{id: '1', name: 'Other'}]},
        foundData: {apiConnectors: [{id: '9', name: 'Orders'}]},
        kind: 'apiConnector' as const,
        noun: 'API connector',
        query: hoisted.useApiConnectorsQuery,
    },
    {
        body: 'rule row sendMessage',
        emptyData: {componentRules: [{id: '1', toolName: 'other'}]},
        foundData: {componentRules: [{id: '9', toolName: 'sendMessage'}]},
        kind: 'componentRule' as const,
        noun: 'agent rule',
        query: hoisted.useComponentRulesQuery,
    },
    {
        body: 'tools of Orders: 2',
        emptyData: {workspaceMcpServers: [{id: '1', name: 'Other'}]},
        foundData: {workspaceMcpServers: [{id: '9', name: 'Orders'}]},
        kind: 'mcpServer' as const,
        noun: 'MCP server',
        query: hoisted.useWorkspaceMcpServersQuery,
    },
    {
        body: 'project row Orders',
        emptyData: [{id: 1, name: 'Other'}],
        foundData: [{id: 9, lastProjectVersion: 1, lastStatus: 'DRAFT', name: 'Orders'}],
        kind: 'project' as const,
        noun: 'project',
        query: hoisted.useGetWorkspaceProjectsQuery,
    },
    {
        body: 'workflows of deployment 9',
        emptyData: [{id: 1, name: 'Other'}],
        foundData: [{enabled: true, environmentId: 0, id: 9, name: 'Orders', projectVersion: 3}],
        kind: 'projectDeployment' as const,
        noun: 'project deployment',
        query: hoisted.useGetWorkspaceProjectDeploymentsQuery,
    },
];

const BY_ID_KINDS = [
    {
        foundData: {dataSync: {id: '9', projectId: '4', title: 'Orders'}},
        kind: 'dataSync' as const,
        listQuery: hoisted.useDataSyncsQuery,
        listedData: {dataSyncs: [{id: '9'}]},
        missingData: {dataSyncs: []},
        noun: 'data sync',
        query: hoisted.useDataSyncQuery,
    },
    {
        foundData: {assetFile: {environmentId: '0', id: '9', name: 'Orders'}},
        kind: 'file' as const,
        listQuery: hoisted.useGetAssetFilesQuery,
        listedData: {assetFiles: [{id: '9'}]},
        missingData: {assetFiles: []},
        noun: 'file',
        query: hoisted.useGetAssetFileQuery,
    },
    {
        foundData: {knowledgeBase: {documents: [], id: '9', name: 'Orders'}},
        kind: 'knowledgeBase' as const,
        listQuery: hoisted.useKnowledgeBasesQuery,
        listedData: {knowledgeBases: [{id: '9'}]},
        missingData: {knowledgeBases: []},
        noun: 'knowledge base',
        query: hoisted.useKnowledgeBaseQuery,
    },
];

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useParams: () => ({}),
}));

describe('AiHubResourceViewer', () => {
    beforeEach(() => {
        Object.values(hoisted).forEach((query) => query.mockReset());

        environmentStore.setState({currentEnvironmentId: 0});
        useWorkspaceStore.setState({currentWorkspaceId: 3});
    });

    describe('project', () => {
        const mockProject = (project: object = {}) =>
            hoisted.useGetWorkspaceProjectsQuery.mockReturnValue(loaded([{id: 9, name: 'Orders', ...project}]));

        it('opens a workflow, an agent and a data sync of the project in a tab', () => {
            mockProject();

            renderViewer('project');

            fireEvent.click(screen.getByRole('button', {name: 'workflow of Orders'}));
            fireEvent.click(screen.getByRole('button', {name: 'agent of Orders'}));
            fireEvent.click(screen.getByRole('button', {name: 'data sync of Orders'}));

            const {openTabs} = aiHubTabsStore.getState();

            expect(openTabs).toContainEqual(
                expect.objectContaining({
                    kind: 'workflow',
                    name: 'Sync Orders',
                    projectId: '9',
                    projectWorkflowId: 22,
                    workflowId: 'wf-2',
                })
            );
            expect(openTabs).toContainEqual(expect.objectContaining({aiAgentId: '5', kind: 'aiAgent'}));
            expect(openTabs).toContainEqual(expect.objectContaining({kind: 'dataSync', resourceId: '6'}));
        });

        it('opens a workflow of a code project in the code editor', () => {
            mockProject({codeWorkflow: true, codeWorkflowLanguage: 'JAVASCRIPT'});

            renderViewer('project');

            fireEvent.click(screen.getByRole('button', {name: 'workflow of Orders'}));

            expect(aiHubTabsStore.getState().openTabs).toContainEqual(
                expect.objectContaining({kind: 'codeWorkflow', language: 'JAVASCRIPT', projectId: '9'})
            );
        });
    });

    it('edits an agent rule in its dialog', () => {
        hoisted.useComponentRulesQuery.mockReturnValue(loaded({componentRules: [{id: '9', toolName: 'sendMessage'}]}));

        renderViewer('componentRule');

        expect(screen.queryByText('rule dialog')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'rule row sendMessage'}));

        expect(screen.getByText('rule dialog')).toBeInTheDocument();
    });

    it('names the environment of a deployment only when it is not the current one', () => {
        hoisted.useGetWorkspaceProjectDeploymentsQuery.mockReturnValue(
            loaded([{enabled: true, environmentId: 2, id: 9, name: 'Orders', projectVersion: 3}])
        );

        environmentStore.setState({environments: [{id: 2, name: 'PRODUCTION'}]});

        const {unmount} = renderViewer('projectDeployment');

        expect(screen.getByText('PRODUCTION')).toBeInTheDocument();

        unmount();

        environmentStore.setState({currentEnvironmentId: 2});

        renderViewer('projectDeployment');

        expect(screen.queryByText('PRODUCTION')).not.toBeInTheDocument();
    });

    describe.each(LISTED_KINDS)('$kind', ({body, emptyData, foundData, kind, noun, query}) => {
        it('shows the resource', () => {
            query.mockReturnValue(loaded(foundData));

            renderViewer(kind);

            expect(screen.getByText(body)).toBeInTheDocument();
        });

        it('keeps showing the resource when a refetch fails', () => {
            query.mockReturnValue({data: foundData, error: new Error('boom'), isLoading: false});

            renderViewer(kind);

            expect(screen.getByText(body)).toBeInTheDocument();
        });

        it('shows the loading, load error and no longer exists states', () => {
            query.mockReturnValue(loading);

            renderViewer(kind);

            expect(screen.getByText(`Loading ${noun}...`)).toBeInTheDocument();

            query.mockReturnValue(failed);

            renderViewer(kind);

            expect(screen.getByText(`Failed to load the ${noun}.`)).toBeInTheDocument();

            query.mockReturnValue(loaded(emptyData));

            renderViewer(kind);

            expect(screen.getByText(`This ${noun} no longer exists. It may have been deleted.`)).toBeInTheDocument();
        });
    });

    describe.each(BY_ID_KINDS)('$kind', ({foundData, kind, listQuery, listedData, missingData, noun, query}) => {
        it('shows the loading, load error and no longer exists states', () => {
            listQuery.mockReturnValue(loaded(undefined));
            query.mockReturnValue(loading);

            renderViewer(kind);

            expect(screen.getByText(`Loading ${noun}...`)).toBeInTheDocument();

            query.mockReturnValue(failed);
            listQuery.mockReturnValue(loaded(listedData));

            renderViewer(kind);

            expect(screen.getByText(`Failed to load the ${noun}.`)).toBeInTheDocument();

            listQuery.mockReturnValue(loaded(missingData));

            renderViewer(kind);

            expect(screen.getByText(`This ${noun} no longer exists. It may have been deleted.`)).toBeInTheDocument();
        });

        it('keeps showing the resource when a refetch fails, unless it is gone from the list', () => {
            const missingMessage = `This ${noun} no longer exists. It may have been deleted.`;

            query.mockReturnValue({data: foundData, error: new Error('boom'), isLoading: false});

            for (const list of [loading, failed, loaded(listedData), {...loaded(missingData), isFetching: true}]) {
                listQuery.mockReturnValue(list);

                const {unmount} = renderViewer(kind);

                expect(screen.queryByText(missingMessage)).not.toBeInTheDocument();
                expect(screen.getAllByText(/Orders/)).not.toHaveLength(0);

                unmount();
            }

            listQuery.mockReturnValue(loaded(missingData));

            renderViewer(kind);

            expect(screen.getByText(missingMessage)).toBeInTheDocument();
        });

        it('says the resource no longer exists after the first failed request, while the retries still run', () => {
            const missingMessage = `This ${noun} no longer exists. It may have been deleted.`;

            query.mockReturnValue(retrying);
            listQuery.mockReturnValue(loaded(listedData));

            const {unmount} = renderViewer(kind);

            expect(screen.getByText(`Loading ${noun}...`)).toBeInTheDocument();
            expect(listQuery).toHaveBeenLastCalledWith(expect.anything(), {enabled: true});

            unmount();

            listQuery.mockReturnValue({...loaded(missingData), isFetching: true});

            const {unmount: unmountFetching} = renderViewer(kind);

            expect(screen.queryByText(missingMessage)).not.toBeInTheDocument();

            unmountFetching();

            listQuery.mockReturnValue(loaded(missingData));

            renderViewer(kind);

            expect(screen.getByText(missingMessage)).toBeInTheDocument();
        });

        it('does not read the list while the resource itself loads fine', () => {
            listQuery.mockReturnValue(loaded(undefined));
            query.mockReturnValue(loaded(foundData));

            renderViewer(kind);

            expect(listQuery).toHaveBeenLastCalledWith(expect.anything(), {enabled: false});
        });
    });

    it('shows a file without the Copilot and close buttons of the sheet', () => {
        hoisted.useGetAssetFileQuery.mockReturnValue(loaded({assetFile: {id: '9', name: 'report.md'}}));
        hoisted.useGetAssetFilesQuery.mockReturnValue(loaded(undefined));

        renderViewer('file');

        expect(screen.getByText('content of report.md')).toBeInTheDocument();
    });

    it('keeps a loaded file of another environment when a refetch fails', () => {
        hoisted.useGetAssetFileQuery.mockReturnValue({
            data: {assetFile: {environmentId: '2', id: '9', name: 'report.md'}},
            error: new Error('boom'),
            isLoading: false,
        });
        hoisted.useGetAssetFilesQuery.mockReturnValue(loaded({assetFiles: []}));

        renderViewer('file');

        expect(screen.getByText('content of report.md')).toBeInTheDocument();
    });

    it('edits a data sync in the panel, links to its page and closes the tab on finish', () => {
        hoisted.useDataSyncQuery.mockReturnValue(loaded({dataSync: {id: '9', projectId: '4', title: 'Contacts Sync'}}));
        hoisted.useDataSyncsQuery.mockReturnValue(loaded(undefined));

        renderViewer('dataSync');

        expect(screen.getByRole('navigation')).toHaveTextContent(/Orders.*Contacts Sync/);
        expect(screen.getByRole('button', {name: 'Publish and deploy Orders'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Open in full view'})).toHaveAttribute(
            'href',
            '/automation/projects/4/data-syncs/9'
        );

        fireEvent.click(screen.getByRole('button', {name: 'finish Contacts Sync'}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it('closes the tab when its knowledge base is deleted in the panel', () => {
        hoisted.useKnowledgeBaseQuery.mockReturnValue(
            loaded({knowledgeBase: {documents: [], id: '9', name: 'Handbook'}})
        );
        hoisted.useKnowledgeBasesQuery.mockReturnValue(loaded(undefined));

        renderViewer('knowledgeBase');

        fireEvent.click(screen.getByRole('button', {name: 'delete Handbook'}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it('shows a job execution, and says so when it no longer exists', () => {
        hoisted.useGetProjectWorkflowExecutionQuery.mockReturnValue(loaded({id: 9}));

        renderViewer('workflowExecution');

        expect(screen.getByText('execution 9 JOB')).toBeInTheDocument();

        hoisted.useGetProjectWorkflowExecutionQuery.mockReturnValue({
            error: new ResponseError(new Response(null, {status: 404})),
        });

        renderViewer('workflowExecution');

        expect(
            screen.getByText('This workflow execution no longer exists. It may have been deleted.')
        ).toBeInTheDocument();
    });

    it('says a job execution no longer exists without waiting for the retries', () => {
        hoisted.useGetProjectWorkflowExecutionQuery.mockReturnValue({
            error: null,
            failureReason: new ResponseError(new Response(null, {status: 404})),
        });

        renderViewer('workflowExecution');

        expect(
            screen.getByText('This workflow execution no longer exists. It may have been deleted.')
        ).toBeInTheDocument();
    });

    it('leaves a failed execution request to the detail, which offers a retry', () => {
        hoisted.useGetProjectWorkflowExecutionQuery.mockReturnValue({
            error: new ResponseError(new Response(null, {status: 500})),
        });

        renderViewer('workflowExecution');

        expect(screen.getByText('execution 9 JOB')).toBeInTheDocument();
    });
});
