import {
    type AiHubResourceTabI,
    type AiHubResourceTabKindType,
    type AiHubTabType,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {ApiCollectionKeys} from '@/ee/shared/mutations/automation/apiCollections.queries';
import {APP_DEPLOYMENT_QUERY_KEYS} from '@/pages/automation/apps/utils/invalidateAppDeploymentQueries';
import {APP_DRAFT_QUERY_KEYS} from '@/pages/automation/apps/utils/invalidateAppDraftQueries';
import {AI_AGENT_EVALS_QUERY_KEYS} from '@/pages/platform/cluster-element-editor/ai-agent-evals/aiAgentEvalsQueryKeys';
import {ProjectDeploymentKeys} from '@/shared/queries/automation/projectDeployments.queries';
import {ProjectVersionKeys} from '@/shared/queries/automation/projectVersions.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {WorkflowExecutionKeys} from '@/shared/queries/automation/workflowExecutions.queries';
import {type QueryClient, type QueryKey, hashKey} from '@tanstack/react-query';
import {
    AppWindowIcon,
    ArrowLeftRightIcon,
    DatabaseIcon,
    FileTextIcon,
    FolderIcon,
    HistoryIcon,
    Link2Icon,
    type LucideIcon,
    NetworkIcon,
    PlugIcon,
    RocketIcon,
    ServerIcon,
    ShieldCheckIcon,
} from 'lucide-react';

interface ToolQueriesI {
    mutatingToolNames: string[];
    queryKeys: QueryKey[];
}

export interface AiHubResourceI extends ToolQueriesI {
    artifactTypes: string[];
    badgeClassName: string;
    icon: LucideIcon;
    idArgument: string;
    keepMounted?: boolean;
    label: string;
    openToolName: string;
    pluralLabel: string;
}

export const AI_HUB_RESOURCES: Record<AiHubResourceTabKindType, AiHubResourceI> = {
    a2aServer: {
        artifactTypes: ['A2A_SERVER'],
        badgeClassName: 'bg-indigo-100 text-indigo-700 dark:bg-indigo-950 dark:text-indigo-300',
        icon: NetworkIcon,
        idArgument: 'a2aServerId',
        label: 'A2A Server',
        mutatingToolNames: [
            'createA2aProject',
            'deleteA2aProject',
            'updateA2aProject',
            'updateA2aServer',
            'updateA2aSkill',
        ],
        openToolName: 'openA2aServerTab',
        pluralLabel: 'A2A Servers',
        queryKeys: [['a2aServers'], ['a2aProjects'], ['a2aProjectsByServerId'], ['a2aProjectWorkflowsByA2aProjectId']],
    },
    apiCollection: {
        artifactTypes: ['API_COLLECTION'],
        badgeClassName: 'bg-cyan-100 text-cyan-700 dark:bg-cyan-950 dark:text-cyan-300',
        icon: Link2Icon,
        idArgument: 'apiCollectionId',
        label: 'API Collection',
        mutatingToolNames: ['createApiCollection'],
        openToolName: 'openApiCollectionTab',
        pluralLabel: 'API Collections',
        queryKeys: [ApiCollectionKeys.apiCollections],
    },
    apiConnector: {
        artifactTypes: ['API_CONNECTOR'],
        badgeClassName: 'bg-violet-100 text-violet-700 dark:bg-violet-950 dark:text-violet-300',
        icon: PlugIcon,
        idArgument: 'apiConnectorId',
        label: 'API Connector',
        mutatingToolNames: ['createApiConnector', 'updateApiConnector', 'updateApiConnectorEndpoints'],
        openToolName: 'openApiConnectorTab',
        pluralLabel: 'API Connectors',
        queryKeys: [['apiConnectors']],
    },
    byteChefApp: {
        artifactTypes: ['APP'],
        badgeClassName: 'bg-fuchsia-100 text-fuchsia-700 dark:bg-fuchsia-950 dark:text-fuchsia-300',
        icon: AppWindowIcon,
        idArgument: 'appId',
        keepMounted: true,
        label: 'App',
        mutatingToolNames: [
            'buildByteChefAppUi',
            'createByteChefApp',
            'deleteProject',
            'deployByteChefAppWorkflows',
            'publishProjectWithApps',
            'updateByteChefAppPlan',
        ],
        openToolName: 'openByteChefAppTab',
        pluralLabel: 'Apps',
        queryKeys: [
            ...APP_DRAFT_QUERY_KEYS,
            ['app'],
            ['apps'],
            ['byteChefAppPlanReview'],
            ['byteChefApps'],
            ['projectApps'],
            ['workspaceApps'],
        ],
    },
    componentRule: {
        artifactTypes: ['COMPONENT_RULE'],
        badgeClassName: 'bg-red-100 text-red-700 dark:bg-red-950 dark:text-red-300',
        icon: ShieldCheckIcon,
        idArgument: 'componentRuleId',
        label: 'Agent Rule',
        mutatingToolNames: ['createComponentRule', 'updateComponentRule'],
        openToolName: 'openComponentRuleTab',
        pluralLabel: 'Agent Rules',
        queryKeys: [['ComponentRules']],
    },
    dataSync: {
        artifactTypes: ['DATA_SYNC'],
        badgeClassName: 'bg-fuchsia-100 text-fuchsia-700 dark:bg-fuchsia-950 dark:text-fuchsia-300',
        icon: ArrowLeftRightIcon,
        idArgument: 'dataSyncId',
        label: 'Data Sync',
        mutatingToolNames: [
            'createDataSync',
            'deleteDataSync',
            'deleteProject',
            'publishProject',
            'publishProjectWithApps',
            'runDataSyncDeployment',
            'setDataSyncElement',
            'setDataSyncMapping',
            'setDataSyncTrigger',
            'updateDataSync',
            'updateDataSyncElement',
        ],
        openToolName: 'openDataSyncTab',
        pluralLabel: 'Data Syncs',
        queryKeys: [['dataSyncs'], ['dataSync'], ['dataSyncDeployments']],
    },
    file: {
        artifactTypes: ['FILE', 'BINARY_FILE'],
        badgeClassName: 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300',
        icon: FileTextIcon,
        idArgument: 'assetFileId',
        label: 'File',
        mutatingToolNames: [
            'cloneAssetFile',
            'createAssetFile',
            'createAssetFileFromUrl',
            'createBinaryAssetFile',
            'updateAssetFileContent',
        ],
        openToolName: 'openFileTab',
        pluralLabel: 'Files',
        queryKeys: [['GetAssetFiles'], ['GetAssetFile'], ['GetAssetFileTextContent'], ['GetAssetFileVersions']],
    },
    knowledgeBase: {
        artifactTypes: ['KNOWLEDGE_BASE'],
        badgeClassName: 'bg-teal-100 text-teal-700 dark:bg-teal-950 dark:text-teal-300',
        icon: DatabaseIcon,
        idArgument: 'knowledgeBaseId',
        label: 'Knowledge Base',
        mutatingToolNames: [
            'addKnowledgeBaseDocument',
            'cloneKnowledgeBase',
            'createKnowledgeBase',
            'deleteKnowledgeBase',
            'deleteKnowledgeBaseDocument',
            'updateKnowledgeBase',
        ],
        openToolName: 'openKnowledgeBaseTab',
        pluralLabel: 'Knowledge Bases',
        queryKeys: [['knowledgeBases'], ['knowledgeBase']],
    },
    mcpServer: {
        artifactTypes: ['MCP_SERVER'],
        badgeClassName: 'bg-rose-100 text-rose-700 dark:bg-rose-950 dark:text-rose-300',
        icon: ServerIcon,
        idArgument: 'mcpServerId',
        label: 'MCP Server',
        mutatingToolNames: [],
        openToolName: 'openMcpServerTab',
        pluralLabel: 'MCP Servers',
        queryKeys: [['workspaceMcpServers'], ['mcpProjects'], ['mcpProjectsByServerId']],
    },
    project: {
        artifactTypes: ['PROJECT'],
        badgeClassName: 'bg-sky-100 text-sky-700 dark:bg-sky-950 dark:text-sky-300',
        icon: FolderIcon,
        idArgument: 'projectId',
        label: 'Project',
        mutatingToolNames: [
            'buildCodeWorkflow',
            'buildWorkflow',
            'createByteChefApp',
            'createProject',
            'createProjectDeployment',
            'createProjectWorkflow',
            'deleteProject',
            'deleteProjectDeployment',
            'deleteWorkflow',
            'deployByteChefAppWorkflows',
            'importWorkflow',
            'promoteWorkflow',
            'publishProject',
            'publishProjectWithApps',
            'saveWorkflowNodeSampleOutput',
            'saveWorkflowTestConnection',
            'updateByteChefAppPlan',
            'updateProject',
            'updateScriptComponentCode',
            'updateWorkflow',
        ],
        openToolName: 'openProjectTab',
        pluralLabel: 'Projects',
        queryKeys: [ProjectKeys.projects],
    },
    projectDeployment: {
        artifactTypes: ['PROJECT_DEPLOYMENT'],
        badgeClassName: 'bg-orange-100 text-orange-700 dark:bg-orange-950 dark:text-orange-300',
        icon: RocketIcon,
        idArgument: 'projectDeploymentId',
        label: 'Deployment',
        mutatingToolNames: [
            'createProjectDeployment',
            'deleteProject',
            'deleteProjectDeployment',
            'deployByteChefAppWorkflows',
            'promoteWorkflow',
            'rollbackProjectDeployment',
            'toggleProjectDeployment',
            'updateProjectDeployment',
            'updateProjectDeploymentWorkflow',
        ],
        openToolName: 'openProjectDeploymentTab',
        pluralLabel: 'Deployments',
        queryKeys: [
            ProjectDeploymentKeys.projectDeployments,
            ['aiAgentDeployments'],
            ['dataSyncDeployments'],
            ...APP_DEPLOYMENT_QUERY_KEYS,
        ],
    },
    workflowExecution: {
        artifactTypes: ['WORKFLOW_EXECUTION'],
        badgeClassName: 'bg-lime-100 text-lime-700 dark:bg-lime-950 dark:text-lime-300',
        icon: HistoryIcon,
        idArgument: 'workflowExecutionId',
        label: 'Execution',
        mutatingToolNames: [],
        openToolName: 'openWorkflowExecutionTab',
        pluralLabel: 'Executions',
        queryKeys: [WorkflowExecutionKeys.workflowExecutions],
    },
};

export const DATA_TABLE_QUERY_KEYS: QueryKey[] = [['dataTables'], ['dataTableRowsPage']];

const ADDITIONAL_TOOL_QUERIES: ToolQueriesI[] = [
    {
        mutatingToolNames: [
            'createAiAgentEvalJudge',
            'createAiAgentEvalScenarios',
            'createAiAgentEvalTest',
            'deleteAiAgentEvalItem',
            'saveAiAgentEvalToolSimulation',
            'startAiAgentEvalRun',
            'updateAiAgentEvalJudge',
            'updateAiAgentEvalScenario',
            'updateAiAgentEvalTest',
        ],
        queryKeys: AI_AGENT_EVALS_QUERY_KEYS,
    },
    {
        mutatingToolNames: [
            'addDataTableColumn',
            'cloneDataTable',
            'createByteChefApp',
            'createDataTable',
            'createDataTableFromCsv',
            'deleteDataTableColumn',
            'dropDataTable',
            'renameDataTableColumn',
            'updateByteChefAppPlan',
            'updateDataTable',
        ],
        queryKeys: [...DATA_TABLE_QUERY_KEYS, ['byteChefAppPlanReview']],
    },
    {
        mutatingToolNames: ['addDataTableRow', 'deleteDataTableRow', 'updateDataTableRow'],
        queryKeys: DATA_TABLE_QUERY_KEYS,
    },
    {
        mutatingToolNames: ['deployByteChefAppWorkflows', 'publishProject', 'publishProjectWithApps'],
        queryKeys: [ProjectVersionKeys.projectVersions],
    },
];

export const AI_HUB_RESOURCE_KINDS = Object.keys(AI_HUB_RESOURCES) as AiHubResourceTabKindType[];

export const AI_HUB_RESOURCE_LABELS = Object.fromEntries(
    AI_HUB_RESOURCE_KINDS.map((kind) => [kind, AI_HUB_RESOURCES[kind].label])
) as Record<AiHubResourceTabKindType, string>;

export const isResourceTab = (tab: AiHubTabType): tab is AiHubResourceTabI => tab.kind in AI_HUB_RESOURCES;

export const findResourceKindByArtifactType = (artifactType: string): AiHubResourceTabKindType | undefined =>
    AI_HUB_RESOURCE_KINDS.find((kind) => AI_HUB_RESOURCES[kind].artifactTypes.includes(artifactType));

export const findResourceKindByOpenToolName = (toolName: string): AiHubResourceTabKindType | undefined =>
    AI_HUB_RESOURCE_KINDS.find((kind) => AI_HUB_RESOURCES[kind].openToolName === toolName);

export function invalidateAiHubResourceQueries(queryClient: QueryClient, toolName: string): void {
    const queryKeysByHash = new Map(
        [...Object.values(AI_HUB_RESOURCES), ...ADDITIONAL_TOOL_QUERIES]
            .filter(({mutatingToolNames}) => mutatingToolNames.includes(toolName))
            .flatMap(({queryKeys}) => queryKeys)
            .map((queryKey) => [hashKey(queryKey), queryKey])
    );

    for (const queryKey of queryKeysByHash.values()) {
        void queryClient.invalidateQueries({queryKey});
    }
}
