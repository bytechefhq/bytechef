import {toArtifactType} from '@/ee/pages/automation/ai-hub/chats/hooks/useRecordReferencedArtifacts';
import {REFERENCED_RESOURCE_KIND_LABELS} from '@/ee/pages/automation/ai-hub/messages/referencedResources';
import {
    AI_HUB_RESOURCES,
    AI_HUB_RESOURCE_KINDS,
    findResourceKindByArtifactType,
    findResourceKindByOpenToolName,
    invalidateAiHubResourceQueries,
    isResourceTab,
} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {QueryClient} from '@tanstack/react-query';
import {describe, expect, it, vi} from 'vitest';

const DEPLOYMENT_QUERY_KEYS = [
    ['projectDeployments'],
    ['aiAgentDeployments'],
    ['dataSyncDeployments'],
    ['app'],
    ['appBindableAgents'],
    ['appConfirmedNeeds'],
    ['appInstance'],
    ['appInstanceAgents'],
    ['appMissingNeeds'],
    ['appReleases'],
    ['apps'],
    ['projectDeploymentApps'],
];

const getDeploymentKeysWithout = (...names: string[]) =>
    DEPLOYMENT_QUERY_KEYS.filter(([name]) => !names.includes(name));

const BYTECHEF_APP_QUERY_KEYS = [
    ['appAgents'],
    ['appDraft'],
    ['appInstanceAgents'],
    ['appPreview'],
    ['appVersions'],
    ['byteChefAppBuilderState'],
    ['byteChefAppPublishSource'],
    ['byteChefAppSourceDiff'],
    ['projectAppPublishReview'],
    ['app'],
    ['apps'],
    ['byteChefAppPlanReview'],
    ['byteChefApps'],
    ['projectApps'],
    ['workspaceApps'],
];

const DATA_TABLE_QUERY_KEYS = [['dataTables'], ['dataTableRowsPage']];

const getInvalidatedKeys = (toolName: string) => {
    const queryClient = new QueryClient();
    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

    invalidateAiHubResourceQueries(queryClient, toolName);

    return invalidateQueriesSpy.mock.calls.map(([filters]) => filters?.queryKey);
};

describe('aiHubResources', () => {
    it.each(AI_HUB_RESOURCE_KINDS)('maps %s to its artifact type, open tool and label', (kind) => {
        const {artifactTypes, label, openToolName} = AI_HUB_RESOURCES[kind];
        const tab = {id: 'tab', kind, name: 'Orders', resourceId: '9'};

        expect(isResourceTab(tab)).toBe(true);
        expect(toArtifactType(tab)).toBe(artifactTypes[0]);
        expect(artifactTypes.map(findResourceKindByArtifactType)).toEqual(artifactTypes.map(() => kind));
        expect(REFERENCED_RESOURCE_KIND_LABELS[kind]).toBe(label);
        expect(findResourceKindByOpenToolName(openToolName)).toBe(kind);
    });

    it.each([
        ['createApiCollection', [['apiCollections']]],
        ['updateApiConnectorEndpoints', [['apiConnectors']]],
        ['createComponentRule', [['ComponentRules']]],
        ['createKnowledgeBase', [['knowledgeBases'], ['knowledgeBase']]],
        ['updateKnowledgeBase', [['knowledgeBases'], ['knowledgeBase']]],
        ...[
            'createDataSync',
            'deleteDataSync',
            'runDataSyncDeployment',
            'setDataSyncElement',
            'setDataSyncMapping',
            'setDataSyncTrigger',
            'updateDataSync',
            'updateDataSyncElement',
        ].map((toolName): [string, string[][]] => [toolName, [['dataSyncs'], ['dataSync'], ['dataSyncDeployments']]]),
        ['createProjectWorkflow', [['projects']]],
        ['saveWorkflowNodeSampleOutput', [['projects']]],
        ['saveWorkflowTestConnection', [['projects']]],
        ['updateScriptComponentCode', [['projects']]],
        ['publishProject', [['dataSyncs'], ['dataSync'], ['dataSyncDeployments'], ['projects'], ['projectVersions']]],
        ['buildCodeWorkflow', [['projects']]],
        ['buildByteChefAppUi', BYTECHEF_APP_QUERY_KEYS],
        ...['createByteChefApp', 'updateByteChefAppPlan'].map((toolName): [string, string[][]] => [
            toolName,
            [...BYTECHEF_APP_QUERY_KEYS, ['projects'], ...DATA_TABLE_QUERY_KEYS],
        ]),
        [
            'deployByteChefAppWorkflows',
            [
                ...BYTECHEF_APP_QUERY_KEYS,
                ['projects'],
                ...getDeploymentKeysWithout('app', 'appInstanceAgents', 'apps'),
                ['projectVersions'],
            ],
        ],
        [
            'publishProjectWithApps',
            [
                ...BYTECHEF_APP_QUERY_KEYS,
                ['dataSyncs'],
                ['dataSync'],
                ['dataSyncDeployments'],
                ['projects'],
                ['projectVersions'],
            ],
        ],
        [
            'deleteProject',
            [
                ...BYTECHEF_APP_QUERY_KEYS,
                ['dataSyncs'],
                ['dataSync'],
                ['dataSyncDeployments'],
                ['projects'],
                ...getDeploymentKeysWithout('app', 'appInstanceAgents', 'apps', 'dataSyncDeployments'),
            ],
        ],
        ...['createProjectDeployment', 'deleteProjectDeployment', 'promoteWorkflow'].map(
            (toolName): [string, string[][]] => [toolName, [['projects'], ...DEPLOYMENT_QUERY_KEYS]]
        ),
        ...[
            'addDataTableColumn',
            'cloneDataTable',
            'createDataTable',
            'createDataTableFromCsv',
            'deleteDataTableColumn',
            'dropDataTable',
            'renameDataTableColumn',
            'updateDataTable',
        ].map((toolName): [string, string[][]] => [toolName, [...DATA_TABLE_QUERY_KEYS, ['byteChefAppPlanReview']]]),
        ['addDataTableRow', DATA_TABLE_QUERY_KEYS],
        ['deleteDataTableRow', DATA_TABLE_QUERY_KEYS],
        ['updateDataTableRow', DATA_TABLE_QUERY_KEYS],
        [
            'startAiAgentEvalRun',
            [['aiAgentEvalRun'], ['aiAgentEvalRuns'], ['aiAgentEvalTest'], ['aiAgentEvalTests'], ['aiAgentJudges']],
        ],
        ['rollbackProjectDeployment', DEPLOYMENT_QUERY_KEYS],
        ['updateProjectDeploymentWorkflow', DEPLOYMENT_QUERY_KEYS],
        [
            'updateA2aServer',
            [['a2aServers'], ['a2aProjects'], ['a2aProjectsByServerId'], ['a2aProjectWorkflowsByA2aProjectId']],
        ],
        [
            'updateAssetFileContent',
            [['GetAssetFiles'], ['GetAssetFile'], ['GetAssetFileTextContent'], ['GetAssetFileVersions']],
        ],
    ])('refreshes the queries %s affects', (toolName, queryKeys) => {
        expect(getInvalidatedKeys(toolName)).toEqual(queryKeys);
    });

    it('opens an app run by ByteChef from its artifact and its tool, and keeps only its tab running', () => {
        expect(findResourceKindByArtifactType('APP')).toBe('byteChefApp');
        expect(findResourceKindByOpenToolName('openByteChefAppTab')).toBe('byteChefApp');
        expect(AI_HUB_RESOURCES.byteChefApp.idArgument).toBe('appId');
        expect(AI_HUB_RESOURCE_KINDS.filter((kind) => AI_HUB_RESOURCES[kind].keepMounted)).toEqual(['byteChefApp']);
    });

    it('refreshes nothing after a tool that only reads', () => {
        expect(getInvalidatedKeys('listAssetFiles')).toEqual([]);
    });
});
