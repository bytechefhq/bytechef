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
        ...['createProjectDeployment', 'deleteProjectDeployment', 'promoteWorkflow'].map(
            (toolName): [string, string[][]] => [
                toolName,
                [['projects'], ['projectDeployments'], ['aiAgentDeployments'], ['dataSyncDeployments']],
            ]
        ),
        ...[
            'addDataTableColumn',
            'addDataTableRow',
            'cloneDataTable',
            'createDataTable',
            'createDataTableFromCsv',
            'deleteDataTableColumn',
            'deleteDataTableRow',
            'dropDataTable',
            'renameDataTableColumn',
            'updateDataTable',
            'updateDataTableRow',
        ].map((toolName): [string, string[][]] => [toolName, [['dataTables'], ['dataTableRowsPage']]]),
        [
            'startAiAgentEvalRun',
            [['aiAgentEvalRun'], ['aiAgentEvalRuns'], ['aiAgentEvalTest'], ['aiAgentEvalTests'], ['aiAgentJudges']],
        ],
        ['rollbackProjectDeployment', [['projectDeployments'], ['aiAgentDeployments'], ['dataSyncDeployments']]],
        ['updateProjectDeploymentWorkflow', [['projectDeployments'], ['aiAgentDeployments'], ['dataSyncDeployments']]],
        [
            'updateA2aServer',
            [['a2aServers'], ['a2aProjects'], ['a2aProjectsByServerId'], ['a2aProjectWorkflowsByA2aProjectId']],
        ],
        ...['createChart', 'createPresentation', 'createWordDocument', 'updateAssetFileContent'].map(
            (toolName): [string, string[][]] => [
                toolName,
                [['GetAssetFiles'], ['GetAssetFile'], ['GetAssetFileTextContent'], ['GetAssetFileVersions']],
            ]
        ),
    ])('refreshes the queries %s affects', (toolName, queryKeys) => {
        expect(getInvalidatedKeys(toolName)).toEqual(queryKeys);
    });

    it('refreshes nothing after a tool that only reads', () => {
        expect(getInvalidatedKeys('listAssetFiles')).toEqual([]);
    });
});
