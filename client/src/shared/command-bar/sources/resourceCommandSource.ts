import {
    type SearchResultRouteInputI,
    buildSearchResultActions,
    isRedesignedListsEnabled,
} from '@/shared/command-bar/resourceCommandRoutes';
import {whenInAutomation} from '@/shared/command-bar/sources/whenInAutomation';
import {type ActionCommandI, type CommandContextI, type CommandSourceI} from '@/shared/command-bar/types';
import {
    AutomationSearchDocument,
    type AutomationSearchQuery,
    type AutomationSearchQueryVariables,
    SearchAssetType,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {
    FolderIcon,
    Layers3Icon,
    LayoutTemplateIcon,
    Link2Icon,
    type LucideIcon,
    RouteIcon,
    Table2Icon,
    VectorSquareIcon,
    ZapIcon,
} from 'lucide-react';

const API_PLATFORM_FEATURE_FLAG = 'ff-1023';

export const RESOURCE_RESULT_LIMIT = 20;

interface ResourceCommandDescriptorI {
    available?: (context: CommandContextI) => boolean;
    group: string;
    icon: LucideIcon;
    placeholder: string;
    title: string;
    type: SearchAssetType;
}

const isApiPlatformAvailable = (context: CommandContextI) =>
    context.edition === EditionType.EE && context.isFeatureEnabled(API_PLATFORM_FEATURE_FLAG);

export const RESOURCE_COMMAND_DESCRIPTORS: readonly ResourceCommandDescriptorI[] = [
    {
        group: 'Workflows',
        icon: ZapIcon,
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
        available: isApiPlatformAvailable,
        group: 'API Platform',
        icon: RouteIcon,
        placeholder: 'Search by endpoint name...',
        title: 'Open API endpoint',
        type: SearchAssetType.ApiEndpoint,
    },
    {
        available: (context) => context.knowledgeBaseEnabled,
        group: 'Knowledge Base',
        icon: VectorSquareIcon,
        placeholder: 'Search by knowledge base name...',
        title: 'Open knowledge base',
        type: SearchAssetType.KnowledgeBase,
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

    return {
        actions,
        id: `resource.${result.type}.${result.id}`,
        subtitle: result.description ?? undefined,
        title: 'label' in result && result.label ? result.label : result.name,
    };
}

async function searchByType(
    query: string,
    type: SearchAssetType,
    signal: AbortSignal,
    redesignedListsEnabled: boolean
): Promise<ActionCommandI[]> {
    const data = await fetcher<AutomationSearchQuery, AutomationSearchQueryVariables>(
        AutomationSearchDocument,
        {
            limit: RESOURCE_RESULT_LIMIT,
            query,
            types: [type],
        },
        {signal}
    )();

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
                    searchByType(query, descriptor.type, signal, isRedesignedListsEnabled(context)),
            },
            group: descriptor.group,
            icon: descriptor.icon,
            id: `resource.open.${descriptor.type}`,
            title: descriptor.title,
            when: whenInAutomation(descriptor.available),
        })),
    id: 'resource',
};
