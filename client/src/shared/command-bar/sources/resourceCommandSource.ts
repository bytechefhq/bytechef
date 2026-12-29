import {
    type SearchResultRouteInputI,
    buildSearchResultActions,
    isRedesignedListsEnabled,
} from '@/shared/command-bar/resourceCommandRoutes';
import {whenInAutomation} from '@/shared/command-bar/sources/whenInAutomation';
import {type ActionCommandI, type CommandContextI, type CommandSourceI} from '@/shared/command-bar/types';
import {ROOT_SEARCH_RESULT_LIMIT} from '@/shared/command-bar/useRootSearch';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {
    AutomationSearchDocument,
    type AutomationSearchQuery,
    type AutomationSearchQueryVariables,
    SearchAssetType,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {
    BotIcon,
    FileIcon,
    FileTextIcon,
    FolderIcon,
    Layers3Icon,
    LayoutTemplateIcon,
    Link2Icon,
    type LucideIcon,
    NetworkIcon,
    RefreshCwIcon,
    ServerIcon,
    Table2Icon,
    VectorSquareIcon,
    WorkflowIcon,
} from 'lucide-react';

export const RESOURCE_RESULT_LIMIT = 100;

interface ResourceCommandDescriptorI {
    available?: (context: CommandContextI) => boolean;
    group: string;
    icon: LucideIcon;
    placeholder: string;
    title: string;
    type: SearchAssetType;
}

const isApiPlatformAvailable = (context: CommandContextI) => context.edition === EditionType.EE;

export const RESOURCE_COMMAND_DESCRIPTORS: readonly ResourceCommandDescriptorI[] = [
    {
        group: 'Workflows',
        icon: WorkflowIcon,
        placeholder: 'Search by workflow name...',
        title: 'Open workflow',
        type: SearchAssetType.Workflow,
    },
    {
        group: 'Projects',
        icon: FolderIcon,
        placeholder: 'Search by project name...',
        title: 'Open project',
        type: SearchAssetType.Project,
    },
    {
        group: 'Agents',
        icon: BotIcon,
        placeholder: 'Search by agent name...',
        title: 'Open agent',
        type: SearchAssetType.AiAgent,
    },
    {
        group: 'Data Syncs',
        icon: RefreshCwIcon,
        placeholder: 'Search by data sync name...',
        title: 'Open data sync',
        type: SearchAssetType.DataSync,
    },
    {
        group: 'Connections',
        icon: Link2Icon,
        placeholder: 'Search by connection name...',
        title: 'Open connection',
        type: SearchAssetType.Connection,
    },
    {
        group: 'Data Tables',
        icon: Table2Icon,
        placeholder: 'Search by table name...',
        title: 'Open data table',
        type: SearchAssetType.DataTable,
    },
    {
        available: (context) => context.environmentId !== DEVELOPMENT_ENVIRONMENT,
        group: 'Deployments',
        icon: Layers3Icon,
        placeholder: 'Search by deployment name...',
        title: 'Open deployment',
        type: SearchAssetType.Deployment,
    },
    {
        available: isApiPlatformAvailable,
        group: 'API Platform',
        icon: LayoutTemplateIcon,
        placeholder: 'Search by collection name...',
        title: 'Open API collection',
        type: SearchAssetType.ApiCollection,
    },
    {
        group: 'Servers',
        icon: ServerIcon,
        placeholder: 'Search by MCP server name...',
        title: 'Open MCP server',
        type: SearchAssetType.McpServer,
    },
    {
        group: 'Servers',
        icon: NetworkIcon,
        placeholder: 'Search by A2A server name...',
        title: 'Open A2A server',
        type: SearchAssetType.A2AServer,
    },
    {
        available: (context) => context.knowledgeBaseEnabled,
        group: 'Knowledge Base',
        icon: VectorSquareIcon,
        placeholder: 'Search by knowledge base name...',
        title: 'Open knowledge base',
        type: SearchAssetType.KnowledgeBase,
    },
    {
        available: (context) => context.knowledgeBaseEnabled,
        group: 'Knowledge Base',
        icon: FileTextIcon,
        placeholder: 'Search by document name...',
        title: 'Open knowledge base document',
        type: SearchAssetType.KnowledgeBaseDocument,
    },
    {
        available: (context) => context.assetFileEnabled === true,
        group: 'Files',
        icon: FileIcon,
        placeholder: 'Search by file name...',
        title: 'Open file',
        type: SearchAssetType.AssetFile,
    },
];

type AutomationSearchResultType = AutomationSearchQuery['automationSearch'][number];

function toRouteInput(result: AutomationSearchResultType): SearchResultRouteInputI {
    return {
        id: result.id,
        knowledgeBaseId: 'knowledgeBaseId' in result ? result.knowledgeBaseId : undefined,
        projectId: 'projectId' in result ? result.projectId : undefined,
        projectWorkflowId: 'projectWorkflowId' in result ? (result.projectWorkflowId ?? undefined) : undefined,
        type: result.type,
    };
}

function toResultCommand(
    result: AutomationSearchResultType,
    redesignedListsEnabled: boolean
): ActionCommandI | undefined {
    const actions = buildSearchResultActions(toRouteInput(result), redesignedListsEnabled);

    if (actions.length === 0) {
        console.warn(`Search result ${result.type} ${result.id} has no route and is not shown.`);

        return undefined;
    }

    const descriptor = RESOURCE_COMMAND_DESCRIPTORS.find(({type}) => type === result.type);
    const projectName = 'projectName' in result ? result.projectName : undefined;

    return {
        actions,
        group: descriptor?.group,
        icon: descriptor?.icon,
        id: `resource.${result.type}.${result.id}`,
        subtitle: [projectName, result.description].filter(Boolean).join(' · ') || undefined,
        title: 'label' in result && result.label ? result.label : result.name,
    };
}

async function searchByTypes(
    query: string,
    types: SearchAssetType[],
    limit: number,
    signal: AbortSignal,
    context: CommandContextI
): Promise<ActionCommandI[]> {
    const data = await fetcher<AutomationSearchQuery, AutomationSearchQueryVariables>(
        AutomationSearchDocument,
        {
            environmentId: context.environmentId?.toString(),
            limit,
            query,
            types,
            workspaceId: context.workspaceId?.toString(),
        },
        {signal}
    )();

    const redesignedListsEnabled = isRedesignedListsEnabled(context);

    return (data.automationSearch ?? [])
        .map((result) => toResultCommand(result, redesignedListsEnabled))
        .filter((command): command is ActionCommandI => command !== undefined);
}

export const resourceCommandSource: CommandSourceI = {
    getCommands: (context) =>
        RESOURCE_COMMAND_DESCRIPTORS.map((descriptor) => ({
            children: {
                minQueryLength: 0,
                placeholder: descriptor.placeholder,
                resolve: (query: string, signal: AbortSignal) =>
                    searchByTypes(query, [descriptor.type], RESOURCE_RESULT_LIMIT, signal, context),
            },
            group: descriptor.group,
            icon: descriptor.icon,
            id: `resource.open.${descriptor.type}`,
            title: descriptor.title,
            when: whenInAutomation(descriptor.available),
        })),
    id: 'resource',
    search: async (query, signal, context) => {
        const types = RESOURCE_COMMAND_DESCRIPTORS.filter(({available}) => whenInAutomation(available)(context)).map(
            ({type}) => type
        );

        return types.length > 0 ? searchByTypes(query, types, ROOT_SEARCH_RESULT_LIMIT, signal, context) : [];
    },
};
