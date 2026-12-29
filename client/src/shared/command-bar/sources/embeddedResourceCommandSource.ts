import {
    type EmbeddedSearchResultRouteInputI,
    buildEmbeddedSearchResultRoute,
    isRedesignedListsEnabled,
} from '@/shared/command-bar/resourceCommandRoutes';
import {RESOURCE_RESULT_LIMIT} from '@/shared/command-bar/sources/resourceCommandSource';
import {whenInEmbedded} from '@/shared/command-bar/sources/whenInEmbedded';
import {type ActionCommandI, type CommandContextI, type CommandSourceI} from '@/shared/command-bar/types';
import {ROOT_SEARCH_RESULT_LIMIT} from '@/shared/command-bar/useRootSearch';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {
    EmbeddedSearchAssetType,
    EmbeddedSearchDocument,
    type EmbeddedSearchQuery,
    type EmbeddedSearchQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {
    FolderIcon,
    Link2Icon,
    type LucideIcon,
    ServerIcon,
    Settings2Icon,
    SquareIcon,
    UsersIcon,
    WorkflowIcon,
} from 'lucide-react';

interface EmbeddedResourceCommandDescriptorI {
    available?: (context: CommandContextI) => boolean;
    group: string;
    icon: LucideIcon;
    placeholder: string;
    title: string;
    type: EmbeddedSearchAssetType;
}

const isDevelopmentEnvironment = (context: CommandContextI) => context.environmentId === DEVELOPMENT_ENVIRONMENT;

export const EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS: readonly EmbeddedResourceCommandDescriptorI[] = [
    {
        group: 'Integrations',
        icon: SquareIcon,
        placeholder: 'Search by integration name...',
        title: 'Open integration',
        type: EmbeddedSearchAssetType.Integration,
    },
    {
        group: 'Integrations',
        icon: Settings2Icon,
        placeholder: 'Search by instance configuration name...',
        title: 'Open instance configuration',
        type: EmbeddedSearchAssetType.IntegrationInstanceConfiguration,
    },
    {
        available: isDevelopmentEnvironment,
        group: 'Automations',
        icon: FolderIcon,
        placeholder: 'Search by automation name...',
        title: 'Open automation',
        type: EmbeddedSearchAssetType.AutomationProject,
    },
    {
        group: 'Automations',
        icon: Settings2Icon,
        placeholder: 'Search by automation configuration name...',
        title: 'Open automation configuration',
        type: EmbeddedSearchAssetType.AutomationProjectConfiguration,
    },
    {
        available: isDevelopmentEnvironment,
        group: 'Workflows',
        icon: WorkflowIcon,
        placeholder: 'Search by integration workflow name...',
        title: 'Open integration workflow',
        type: EmbeddedSearchAssetType.IntegrationWorkflow,
    },
    {
        available: isDevelopmentEnvironment,
        group: 'Workflows',
        icon: WorkflowIcon,
        placeholder: 'Search by automation workflow name...',
        title: 'Open automation workflow',
        type: EmbeddedSearchAssetType.AutomationWorkflow,
    },
    {
        group: 'Connections',
        icon: Link2Icon,
        placeholder: 'Search by connection name...',
        title: 'Open connection',
        type: EmbeddedSearchAssetType.Connection,
    },
    {
        group: 'Connected Users',
        icon: UsersIcon,
        placeholder: 'Search by connected user name or email...',
        title: 'Open connected user',
        type: EmbeddedSearchAssetType.ConnectedUser,
    },
    {
        group: 'Servers',
        icon: ServerIcon,
        placeholder: 'Search by MCP server name...',
        title: 'Open MCP server',
        type: EmbeddedSearchAssetType.McpServer,
    },
];

type EmbeddedSearchResultType = EmbeddedSearchQuery['embeddedSearch'][number];

function toRouteInput(result: EmbeddedSearchResultType): EmbeddedSearchResultRouteInputI {
    return {
        codeWorkflow: 'codeWorkflow' in result ? result.codeWorkflow : undefined,
        id: result.id,
        integrationId: 'integrationId' in result ? result.integrationId : undefined,
        projectId: 'projectId' in result ? result.projectId : undefined,
        type: result.type,
        workflowUuid: 'workflowUuid' in result ? result.workflowUuid : undefined,
    };
}

function getParentName(result: EmbeddedSearchResultType): string | undefined {
    if ('integrationName' in result) {
        return result.integrationName;
    }

    return 'projectName' in result ? result.projectName : undefined;
}

async function searchEmbeddedByTypes(
    query: string,
    types: EmbeddedSearchAssetType[],
    limit: number,
    signal: AbortSignal,
    context: CommandContextI
): Promise<ActionCommandI[]> {
    const data = await fetcher<EmbeddedSearchQuery, EmbeddedSearchQueryVariables>(
        EmbeddedSearchDocument,
        {
            environmentId: context.environmentId?.toString(),
            limit,
            query,
            types,
        },
        {signal}
    )();

    const developmentEnvironment = isDevelopmentEnvironment(context);
    const redesignedListsEnabled = isRedesignedListsEnabled(context);

    return (data.embeddedSearch ?? []).map((result) => {
        const descriptor = EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.find(({type}) => type === result.type);

        return {
            actions: [
                {
                    to: buildEmbeddedSearchResultRoute(
                        toRouteInput(result),
                        redesignedListsEnabled,
                        developmentEnvironment
                    ),
                    type: 'navigate',
                },
            ],
            group: descriptor?.group,
            icon: descriptor?.icon,
            id: `embedded-resource.${result.type}.${result.id}`,
            subtitle: [getParentName(result), result.description].filter(Boolean).join(' · ') || undefined,
            title: result.name,
        };
    });
}

export const embeddedResourceCommandSource: CommandSourceI = {
    getCommands: (context) =>
        EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.map((descriptor) => ({
            children: {
                minQueryLength: 0,
                placeholder: descriptor.placeholder,
                resolve: (query: string, signal: AbortSignal) =>
                    searchEmbeddedByTypes(query, [descriptor.type], RESOURCE_RESULT_LIMIT, signal, context),
            },
            group: descriptor.group,
            icon: descriptor.icon,
            id: `embedded-resource.open.${descriptor.type}`,
            title: descriptor.title,
            when: (commandContext) =>
                whenInEmbedded(descriptor.available)(commandContext) && !!commandContext.tenantAdmin,
        })),
    id: 'embedded-resource',
    search: async (query, signal, context) => {
        const types = EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.filter(({available}) =>
            whenInEmbedded(available)(context)
        ).map(({type}) => type);

        return types.length > 0 ? searchEmbeddedByTypes(query, types, ROOT_SEARCH_RESULT_LIMIT, signal, context) : [];
    },
};
