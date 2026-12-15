import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {type AiHubResourceTabKindType} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import {WorkflowExecutionFromJSON} from '@/shared/middleware/automation/workflow/execution';
import {
    useA2aServersQuery,
    useDataSyncsQuery,
    useGetAssetFilesQuery,
    useKnowledgeBasesQuery,
    useWorkspaceMcpServersQuery,
} from '@/shared/middleware/graphql';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery} from '@/shared/queries/automation/workflowExecutions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

export interface AiHubResourcePickerItemI {
    id: string;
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
    isKindShown: (kind: AiHubResourceTabKindType) => boolean
): Record<AiHubResourceTabKindType, AiHubResourcePickerSectionI> {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const workspaceIdKnown = isWorkspaceIdKnown(workspaceId);

    const isKindEnabled = (kind: AiHubResourceTabKindType) => workspaceIdKnown && isKindShown(kind);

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
    const dataSyncsQuery = useDataSyncsQuery({workspaceId: String(workspaceId)}, {enabled: isKindEnabled('dataSync')});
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
    const projectsQuery = useGetWorkspaceProjectsQuery({id: workspaceId}, isKindEnabled('project'));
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
        dataSync: toSection(
            dataSyncsQuery,
            toItems(
                dataSyncsQuery.data?.dataSyncs?.map((dataSync) => dataSync && {id: dataSync.id, name: dataSync.title})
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
