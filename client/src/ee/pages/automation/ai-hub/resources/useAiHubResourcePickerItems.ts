import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {type PickerKindType} from '@/ee/pages/automation/ai-hub/resource-picker/pickerKinds';
import {
    COMPONENT_RULE_ACTION_LABELS,
    getComponentRuleName,
} from '@/ee/pages/settings/automation/ai/rules2/components/componentRuleRowGrid';
import {getApiConnectorTitle} from '@/ee/pages/settings/platform/api-connectors2/utils/apiConnectorList';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import {WorkflowExecutionFromJSON} from '@/shared/middleware/automation/workflow/execution';
import {
    useA2aServersQuery,
    useApiConnectorsQuery,
    useByteChefAppsQuery,
    useComponentRulesQuery,
    useCustomComponentsQuery,
    useDataSyncsQuery,
    useDataTablesQuery,
    useGetAssetFilesQuery,
    useKnowledgeBasesQuery,
    useWorkspaceMcpServersQuery,
} from '@/shared/middleware/graphql';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery} from '@/shared/queries/automation/workflowExecutions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

export interface AiHubResourcePickerItemI {
    detail?: string;
    id: string;
    language?: string;
    name: string;
}

export interface AiHubResourcePickerSectionI {
    isError: boolean;
    isLoading: boolean;
    isLoadingMore?: boolean;
    items: AiHubResourcePickerItemI[];
    onLoadMore?: () => void;
}

interface NamedResourceI {
    id?: number | string | null;
    name?: string | null;
}

const toItems = (resources: ReadonlyArray<NamedResourceI | null | undefined> | null | undefined) =>
    (resources ?? []).flatMap((resource) =>
        resource?.id == null ? [] : [{id: String(resource.id), name: resource.name || String(resource.id)}]
    );

export default function useAiHubResourcePickerItems(
    workspaceId: number,
    isKindShown: (kind: PickerKindType) => boolean
): Record<PickerKindType, AiHubResourcePickerSectionI> {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const workspaceIdKnown = isWorkspaceIdKnown(workspaceId);

    const isKindEnabled = (kind: PickerKindType) => workspaceIdKnown && isKindShown(kind);

    const isCurrentEnvironment = (resource: {environmentId?: number | string | null} | null) =>
        Number(resource?.environmentId) === currentEnvironmentId;

    const a2aServersQuery = useA2aServersQuery(
        {workspaceId: String(workspaceId)},
        {enabled: isKindEnabled('a2aServer')}
    );
    const apiCollectionsQuery = useGetApiCollectionsQuery(
        {environmentId: currentEnvironmentId, id: workspaceId},
        isKindEnabled('apiCollection')
    );
    const apiConnectorsQuery = useApiConnectorsQuery(undefined, {enabled: isKindEnabled('apiConnector')});
    const byteChefAppsQuery = useByteChefAppsQuery(
        {workspaceId: String(workspaceId)},
        {enabled: isKindEnabled('byteChefApp')}
    );
    const componentRulesQuery = useComponentRulesQuery(
        {componentName: undefined, workspaceId: String(workspaceId)},
        {enabled: isKindEnabled('componentRule')}
    );
    const customComponentsQuery = useCustomComponentsQuery(undefined, {enabled: isKindEnabled('customComponent')});
    const dataSyncsQuery = useDataSyncsQuery({workspaceId: String(workspaceId)}, {enabled: isKindEnabled('dataSync')});
    const dataTablesQuery = useDataTablesQuery(
        {environmentId: String(currentEnvironmentId), workspaceId: String(workspaceId)},
        {enabled: isKindEnabled('dataTable')}
    );
    const filesQuery = useGetAssetFilesQuery(
        {environment: currentEnvironmentId, workspaceId: String(workspaceId)},
        {enabled: isKindEnabled('file')}
    );
    const knowledgeBasesQuery = useKnowledgeBasesQuery(
        {environmentId: String(currentEnvironmentId), workspaceId: String(workspaceId)},
        {enabled: isKindEnabled('knowledgeBase')}
    );
    const mcpServersQuery = useWorkspaceMcpServersQuery(
        {workspaceId: String(workspaceId)},
        {enabled: isKindEnabled('mcpServer')}
    );
    const projectDeploymentsQuery = useGetWorkspaceProjectDeploymentsQuery(
        {environmentId: currentEnvironmentId, id: workspaceId},
        isKindEnabled('projectDeployment')
    );
    const projectsQuery = useGetWorkspaceProjectsQuery(
        {id: workspaceId},
        isKindEnabled('codeWorkflow') || isKindEnabled('project')
    );
    const workflowExecutionsQuery = useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery(
        {environmentId: currentEnvironmentId, id: workspaceId},
        isKindEnabled('workflowExecution')
    );

    const toSection = (
        {isError, isLoading}: {isError: boolean; isLoading: boolean},
        items: AiHubResourcePickerItemI[]
    ): AiHubResourcePickerSectionI => ({isError, isLoading, items});

    const workflowExecutionItems = (workflowExecutionsQuery.data?.pages ?? [])
        .flatMap((page) => page.content ?? [])
        .map((workflowExecution) => WorkflowExecutionFromJSON(workflowExecution))
        .filter(
            (workflowExecution, index, workflowExecutions) =>
                workflowExecution.job != null &&
                workflowExecutions.findIndex(
                    (candidate) => candidate.job != null && candidate.id === workflowExecution.id
                ) === index
        )
        .map((workflowExecution) => ({
            id: String(workflowExecution.id),
            name: `${workflowExecution.job?.label || workflowExecution.workflow?.label || 'Execution'} #${workflowExecution.id}`,
        }));

    return {
        a2aServer: toSection(
            a2aServersQuery,
            toItems(a2aServersQuery.data?.a2aServers?.filter((server) => isCurrentEnvironment(server)))
        ),
        apiCollection: toSection(apiCollectionsQuery, toItems(apiCollectionsQuery.data)),
        apiConnector: toSection(
            apiConnectorsQuery,
            (apiConnectorsQuery.data?.apiConnectors ?? []).map((apiConnector) => ({
                id: apiConnector.id,
                name: getApiConnectorTitle(apiConnector),
            }))
        ),
        byteChefApp: toSection(
            byteChefAppsQuery,
            toItems(byteChefAppsQuery.data?.byteChefApps?.map(({appId, name}) => ({id: appId, name})))
        ),
        codeWorkflow: toSection(
            projectsQuery,
            (projectsQuery.data ?? []).flatMap(({codeWorkflow, codeWorkflowLanguage, id, name}) =>
                codeWorkflow && codeWorkflowLanguage && id != null
                    ? [{id: String(id), language: codeWorkflowLanguage, name}]
                    : []
            )
        ),
        componentRule: toSection(
            componentRulesQuery,
            (componentRulesQuery.data?.componentRules ?? []).map((componentRule) => ({
                detail: COMPONENT_RULE_ACTION_LABELS[componentRule.ruleAction],
                id: componentRule.id,
                name: getComponentRuleName(componentRule),
            }))
        ),
        customComponent: toSection(
            customComponentsQuery,
            toItems(
                customComponentsQuery.data?.customComponents?.map(
                    (customComponent) =>
                        customComponent && {
                            id: customComponent.id,
                            name: customComponent.title || customComponent.name,
                        }
                )
            )
        ),
        dataSync: toSection(
            dataSyncsQuery,
            toItems(
                dataSyncsQuery.data?.dataSyncs?.map((dataSync) => dataSync && {id: dataSync.id, name: dataSync.title})
            )
        ),
        dataTable: toSection(
            dataTablesQuery,
            toItems(
                dataTablesQuery.data?.dataTables?.map((dataTable) => ({id: dataTable.id, name: dataTable.baseName}))
            )
        ),
        file: toSection(filesQuery, toItems(filesQuery.data?.assetFiles)),
        knowledgeBase: toSection(knowledgeBasesQuery, toItems(knowledgeBasesQuery.data?.knowledgeBases)),
        mcpServer: toSection(
            mcpServersQuery,
            toItems(mcpServersQuery.data?.workspaceMcpServers?.filter((server) => isCurrentEnvironment(server)))
        ),
        project: toSection(projectsQuery, toItems(projectsQuery.data)),
        projectDeployment: toSection(projectDeploymentsQuery, toItems(projectDeploymentsQuery.data)),
        workflowExecution: {
            ...toSection(workflowExecutionsQuery, workflowExecutionItems),
            isLoadingMore: workflowExecutionsQuery.isFetchingNextPage,
            onLoadMore: workflowExecutionsQuery.hasNextPage
                ? () => void workflowExecutionsQuery.fetchNextPage()
                : undefined,
        },
    };
}
