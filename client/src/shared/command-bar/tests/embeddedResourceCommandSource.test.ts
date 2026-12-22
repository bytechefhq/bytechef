import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {
    EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS,
    embeddedResourceCommandSource,
} from '@/shared/command-bar/sources/embeddedResourceCommandSource';
import {RESOURCE_RESULT_LIMIT} from '@/shared/command-bar/sources/resourceCommandSource';
import {type CommandContextI} from '@/shared/command-bar/types';
import {collectCommands} from '@/shared/command-bar/useCommandSourceRegistry';
import {EmbeddedSearchAssetType, EmbeddedSearchDocument} from '@/shared/middleware/graphql';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {fetcherMock} = vi.hoisted(() => ({fetcherMock: vi.fn()}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (...args: unknown[]) => fetcherMock(...args),
}));

const context: CommandContextI = {
    edition: EditionType.EE,
    environmentId: 1,
    isFeatureEnabled: () => false,
    knowledgeBaseEnabled: true,
    pathname: '/embedded/integrations',
    platformMode: PlatformType.EMBEDDED,
    tenantAdmin: true,
    workspaceId: 1049,
};

const getOpenCommand = (type: EmbeddedSearchAssetType, commandContext: CommandContextI = context) =>
    embeddedResourceCommandSource
        .getCommands(commandContext)
        .find((command) => command.id === `embedded-resource.open.${type}`)!;

describe('embeddedResourceCommandSource', () => {
    beforeEach(() => {
        fetcherMock.mockReset();
    });

    it('shows one open command per Embedded type in Embedded mode of the Enterprise Edition', () => {
        const ids = collectCommands([embeddedResourceCommandSource], context).map((command) => command.id);

        expect(ids).toEqual(
            EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.map((descriptor) => `embedded-resource.open.${descriptor.type}`)
        );
    });

    it('hides the open commands in Automation mode and in the Community Edition', () => {
        expect(
            collectCommands([embeddedResourceCommandSource], {...context, platformMode: PlatformType.AUTOMATION})
        ).toEqual([]);
        expect(collectCommands([embeddedResourceCommandSource], {...context, edition: EditionType.CE})).toEqual([]);
    });

    it('hides the open commands from a member who is not a tenant admin', () => {
        expect(collectCommands([embeddedResourceCommandSource], {...context, tenantAdmin: false})).toEqual([]);
    });

    it('asks the server for the browsed type in the current environment, with no workspace', async () => {
        fetcherMock.mockReturnValue(async () => ({embeddedSearch: []}));

        const abortController = new AbortController();

        await getOpenCommand(EmbeddedSearchAssetType.ConnectedUser).children!.resolve('ann', abortController.signal);

        expect(fetcherMock).toHaveBeenCalledWith(
            EmbeddedSearchDocument,
            {
                environmentId: '1',
                limit: RESOURCE_RESULT_LIMIT,
                query: 'ann',
                types: [EmbeddedSearchAssetType.ConnectedUser],
            },
            {signal: abortController.signal}
        );
    });

    it('maps a result to a command that opens its list page', async () => {
        fetcherMock.mockReturnValue(async () => ({
            embeddedSearch: [
                {description: 'ann@example.com', id: '7', name: 'Ann', type: EmbeddedSearchAssetType.ConnectedUser},
            ],
        }));

        const [resultCommand] = await getOpenCommand(EmbeddedSearchAssetType.ConnectedUser).children!.resolve(
            '',
            new AbortController().signal
        );

        expect(resultCommand).toEqual({
            actions: [{to: '/embedded/connected-users?connectedUserId=7', type: 'navigate'}],
            group: 'Connected Users',
            icon: expect.anything(),
            id: 'embedded-resource.CONNECTED_USER.7',
            subtitle: 'ann@example.com',
            title: 'Ann',
        });
    });

    it('opens the redesigned page when the redesigned lists are on', async () => {
        fetcherMock.mockReturnValue(async () => ({
            embeddedSearch: [{description: null, id: '3', name: 'Tools', type: EmbeddedSearchAssetType.McpServer}],
        }));

        const [resultCommand] = await getOpenCommand(EmbeddedSearchAssetType.McpServer, {
            ...context,
            isFeatureEnabled: () => true,
        }).children!.resolve('', new AbortController().signal);

        expect(resultCommand.actions).toEqual([{to: '/embedded/mcp-servers2?mcpServerId=3', type: 'navigate'}]);
        expect(resultCommand.subtitle).toBeUndefined();
    });

    it('searches every resource type in one request, only in Embedded mode', async () => {
        fetcherMock.mockReturnValue(async () => ({
            embeddedSearch: [{id: '1', name: 'Slack', type: EmbeddedSearchAssetType.Integration}],
        }));

        const signal = new AbortController().signal;

        const [result] = await embeddedResourceCommandSource.search!('sl', signal, context);

        expect(result).toMatchObject({group: 'Integrations', title: 'Slack'});
        expect(fetcherMock.mock.calls[0][1].types).toHaveLength(EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.length);

        fetcherMock.mockClear();

        await embeddedResourceCommandSource.search!('sl', signal, {...context, platformMode: PlatformType.AUTOMATION});

        expect(fetcherMock).not.toHaveBeenCalled();
    });
});
