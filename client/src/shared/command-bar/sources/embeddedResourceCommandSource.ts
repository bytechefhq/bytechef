import {buildEmbeddedSearchResultRoute, isRedesignedListsEnabled} from '@/shared/command-bar/resourceCommandRoutes';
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
import {type LucideIcon, ServerIcon, Settings2Icon, SquareIcon, UsersIcon} from 'lucide-react';

interface EmbeddedResourceCommandDescriptorI {
    group: string;
    icon: LucideIcon;
    placeholder: string;
    title: string;
    type: EmbeddedSearchAssetType;
}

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

    const developmentEnvironment = context.environmentId === DEVELOPMENT_ENVIRONMENT;
    const redesignedListsEnabled = isRedesignedListsEnabled(context);

    return (data.embeddedSearch ?? []).map((result) => {
        const descriptor = EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.find(({type}) => type === result.type);

        return {
            actions: [
                {
                    to: buildEmbeddedSearchResultRoute(
                        {
                            id: result.id,
                            integrationId: 'integrationId' in result ? result.integrationId : undefined,
                            type: result.type,
                        },
                        redesignedListsEnabled,
                        developmentEnvironment
                    ),
                    type: 'navigate',
                },
            ],
            group: descriptor?.group,
            icon: descriptor?.icon,
            id: `embedded-resource.${result.type}.${result.id}`,
            subtitle: result.description ?? undefined,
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
            when: (commandContext) => whenInEmbedded()(commandContext) && !!commandContext.tenantAdmin,
        })),
    id: 'embedded-resource',
    search: async (query, signal, context) =>
        whenInEmbedded()(context)
            ? searchEmbeddedByTypes(
                  query,
                  EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.map(({type}) => type),
                  ROOT_SEARCH_RESULT_LIMIT,
                  signal,
                  context
              )
            : [],
};
