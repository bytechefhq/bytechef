import {buildEmbeddedSearchResultRoute, isRedesignedListsEnabled} from '@/shared/command-bar/resourceCommandRoutes';
import {RESOURCE_RESULT_LIMIT} from '@/shared/command-bar/sources/resourceCommandSource';
import {whenInEmbedded} from '@/shared/command-bar/sources/whenInEmbedded';
import {type ActionCommandI, type CommandContextI, type CommandSourceI} from '@/shared/command-bar/types';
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

async function searchEmbeddedByType(
    query: string,
    type: EmbeddedSearchAssetType,
    signal: AbortSignal,
    context: CommandContextI
): Promise<ActionCommandI[]> {
    const data = await fetcher<EmbeddedSearchQuery, EmbeddedSearchQueryVariables>(
        EmbeddedSearchDocument,
        {
            environmentId: context.environmentId?.toString(),
            limit: RESOURCE_RESULT_LIMIT,
            query,
            types: [type],
        },
        {signal}
    )();

    const developmentEnvironment = context.environmentId === DEVELOPMENT_ENVIRONMENT;
    const redesignedListsEnabled = isRedesignedListsEnabled(context);

    return (data.embeddedSearch ?? []).map((result) => ({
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
        id: `embedded-resource.${result.type}.${result.id}`,
        subtitle: result.description ?? undefined,
        title: result.name,
    }));
}

export const embeddedResourceCommandSource: CommandSourceI = {
    getCommands: (context) =>
        EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.map((descriptor) => ({
            children: {
                minQueryLength: 0,
                placeholder: descriptor.placeholder,
                resolve: (query: string, signal: AbortSignal) =>
                    searchEmbeddedByType(query, descriptor.type, signal, context),
            },
            group: descriptor.group,
            icon: descriptor.icon,
            id: `embedded-resource.open.${descriptor.type}`,
            title: descriptor.title,
            when: whenInEmbedded(),
        })),
    id: 'embedded-resource',
};
