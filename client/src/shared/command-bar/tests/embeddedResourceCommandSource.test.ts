import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {
    EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS,
    embeddedResourceCommandSource,
} from '@/shared/command-bar/sources/embeddedResourceCommandSource';
import {RESOURCE_RESULT_LIMIT} from '@/shared/command-bar/sources/resourceCommandSource';
import {type CommandContextI} from '@/shared/command-bar/types';
import {collectCommands} from '@/shared/command-bar/useCommandSourceRegistry';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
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

const developmentContext: CommandContextI = {...context, environmentId: DEVELOPMENT_ENVIRONMENT};

const getOpenCommand = (type: EmbeddedSearchAssetType, commandContext: CommandContextI = context) =>
    embeddedResourceCommandSource
        .getCommands(commandContext)
        .find((command) => command.id === `embedded-resource.open.${type}`)!;

describe('embeddedResourceCommandSource', () => {
    beforeEach(() => {
        fetcherMock.mockReset();
    });

    it('shows one open command per Embedded type in Embedded mode of the Enterprise Edition', () => {
        const ids = collectCommands([embeddedResourceCommandSource], developmentContext).map((command) => command.id);

        expect(ids).toEqual(
            EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.map((descriptor) => `embedded-resource.open.${descriptor.type}`)
        );
    });

    it('offers automations and workflows only in Development, where their pages exist', async () => {
        fetcherMock.mockReturnValue(async () => ({embeddedSearch: []}));

        const developmentOnlyTypes = [
            EmbeddedSearchAssetType.AutomationProject,
            EmbeddedSearchAssetType.AutomationWorkflow,
            EmbeddedSearchAssetType.IntegrationWorkflow,
        ];

        const ids = collectCommands([embeddedResourceCommandSource], context).map((command) => command.id);

        await embeddedResourceCommandSource.search!('sl', new AbortController().signal, context);

        const searchedTypes = fetcherMock.mock.calls[0][1].types;

        developmentOnlyTypes.forEach((type) => {
            expect(ids).not.toContain(`embedded-resource.open.${type}`);
            expect(searchedTypes).not.toContain(type);
        });

        expect(searchedTypes).toHaveLength(EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.length - developmentOnlyTypes.length);
    });

    it('names the project or integration of a workflow before its description', async () => {
        fetcherMock.mockReturnValue(async () => ({
            embeddedSearch: [
                {
                    codeWorkflow: false,
                    description: 'Every hour',
                    id: '4',
                    name: 'Sync contacts',
                    projectId: '9',
                    projectName: 'CRM',
                    type: EmbeddedSearchAssetType.AutomationWorkflow,
                    workflowUuid: 'uuid-4',
                },
                {
                    codeWorkflow: false,
                    description: null,
                    id: '5',
                    integrationId: '8',
                    integrationName: 'Slack',
                    name: 'Sync channels',
                    type: EmbeddedSearchAssetType.IntegrationWorkflow,
                },
            ],
        }));

        const results = await embeddedResourceCommandSource.search!(
            'sync',
            new AbortController().signal,
            developmentContext
        );

        expect(results).toMatchObject([
            {
                actions: [{to: '/embedded/automations/uuid-4/editor', type: 'navigate'}],
                group: 'Workflows',
                subtitle: 'CRM · Every hour',
            },
            {
                actions: [{to: '/embedded/integrations/8/integration-workflows/5', type: 'navigate'}],
                group: 'Workflows',
                subtitle: 'Slack',
            },
        ]);
    });

    it('opens code workflows and automation configurations in the list of their project or integration', async () => {
        fetcherMock.mockReturnValue(async () => ({
            embeddedSearch: [
                {
                    codeWorkflow: true,
                    id: '4',
                    name: 'Sync contacts',
                    projectId: '9',
                    projectName: 'CRM',
                    type: EmbeddedSearchAssetType.AutomationWorkflow,
                    workflowUuid: 'uuid-4',
                },
                {
                    codeWorkflow: true,
                    id: '5',
                    integrationId: '8',
                    integrationName: 'Slack',
                    name: 'Sync channels',
                    type: EmbeddedSearchAssetType.IntegrationWorkflow,
                },
                {
                    id: '6',
                    name: 'Sync settings',
                    projectId: '9',
                    projectName: 'CRM',
                    type: EmbeddedSearchAssetType.AutomationProjectConfiguration,
                },
            ],
        }));

        const signal = new AbortController().signal;

        const developmentResults = await embeddedResourceCommandSource.search!('sync', signal, developmentContext);
        const [, , configurationResult] = await embeddedResourceCommandSource.search!('sync', signal, context);

        expect(developmentResults).toMatchObject([
            {actions: [{to: '/embedded/automations?projectId=9'}]},
            {actions: [{to: '/embedded/integrations?integrationId=8'}]},
            {actions: [{to: '/embedded/automations?projectId=9&tab=configurations'}]},
        ]);
        expect(configurationResult).toMatchObject({
            actions: [{to: '/embedded/automation-configurations?projectId=9'}],
        });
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

        const [result] = await embeddedResourceCommandSource.search!('sl', signal, developmentContext);

        expect(result).toMatchObject({group: 'Integrations', title: 'Slack'});
        expect(fetcherMock.mock.calls[0][1].types).toHaveLength(EMBEDDED_RESOURCE_COMMAND_DESCRIPTORS.length);

        fetcherMock.mockClear();

        await embeddedResourceCommandSource.search!('sl', signal, {...context, platformMode: PlatformType.AUTOMATION});

        expect(fetcherMock).not.toHaveBeenCalled();
    });
});
