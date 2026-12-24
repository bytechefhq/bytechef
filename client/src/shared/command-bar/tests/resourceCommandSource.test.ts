import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {RESOURCE_RESULT_LIMIT, resourceCommandSource} from '@/shared/command-bar/sources/resourceCommandSource';
import {type CommandContextI} from '@/shared/command-bar/types';
import {collectCommands} from '@/shared/command-bar/useCommandSourceRegistry';
import {ROOT_SEARCH_RESULT_LIMIT} from '@/shared/command-bar/useRootSearch';
import {AutomationSearchDocument, SearchAssetType} from '@/shared/middleware/graphql';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const {fetcherMock} = vi.hoisted(() => ({fetcherMock: vi.fn()}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (...args: unknown[]) => fetcherMock(...args),
}));

const context: CommandContextI = {
    assetFileEnabled: true,
    edition: EditionType.EE,
    isFeatureEnabled: () => false,
    knowledgeBaseEnabled: true,
    pathname: '/automation/projects',
    platformMode: PlatformType.AUTOMATION,
};

interface ResourceCommandFixtureI {
    id: string;
    knowledgeBaseId?: string;
    name: string;
    projectId?: string;
    type: SearchAssetType;
}

interface ResourceCommandCaseI {
    fixture: ResourceCommandFixtureI;
    route: string;
    type: SearchAssetType;
}

const RESOURCE_COMMAND_CASES: ResourceCommandCaseI[] = [
    {
        fixture: {id: '10', name: 'Public API', type: SearchAssetType.ApiCollection},
        route: '/automation/api-platform/api-collections?apiCollectionId=10',
        type: SearchAssetType.ApiCollection,
    },
    {
        fixture: {id: '11', name: 'Agent server', type: SearchAssetType.A2AServer},
        route: '/automation/a2a-servers?a2aServerId=11',
        type: SearchAssetType.A2AServer,
    },
    {
        fixture: {id: '12', name: 'Tools server', type: SearchAssetType.McpServer},
        route: '/automation/mcp-servers?mcpServerId=12',
        type: SearchAssetType.McpServer,
    },
    {
        fixture: {id: '13', name: 'Slack account', type: SearchAssetType.Connection},
        route: '/automation/connections?connectionId=13',
        type: SearchAssetType.Connection,
    },
    {
        fixture: {id: '14', name: 'Customers', type: SearchAssetType.DataTable},
        route: '/automation/datatables/14',
        type: SearchAssetType.DataTable,
    },
    {
        fixture: {id: '15', name: 'Prod deployment', type: SearchAssetType.Deployment},
        route: '/automation/deployments?projectDeploymentId=15',
        type: SearchAssetType.Deployment,
    },
    {
        fixture: {id: '16', name: 'Support articles', type: SearchAssetType.KnowledgeBase},
        route: '/automation/knowledge-bases/16',
        type: SearchAssetType.KnowledgeBase,
    },
    {
        fixture: {id: '17', name: 'Onboarding', type: SearchAssetType.Project},
        route: '/automation/projects',
        type: SearchAssetType.Project,
    },
    {
        fixture: {id: '18', name: 'My workflow', projectId: '5', type: SearchAssetType.Workflow},
        route: '/automation/projects/5/project-workflows/18',
        type: SearchAssetType.Workflow,
    },
    {
        fixture: {id: '20', name: 'Support agent', projectId: '5', type: SearchAssetType.AiAgent},
        route: '/automation/projects/5/agents/20',
        type: SearchAssetType.AiAgent,
    },
    {
        fixture: {id: '21', name: 'Contacts sync', projectId: '5', type: SearchAssetType.DataSync},
        route: '/automation/projects/5/data-syncs/21',
        type: SearchAssetType.DataSync,
    },
    {
        fixture: {id: '22', knowledgeBaseId: '16', name: 'Handbook', type: SearchAssetType.KnowledgeBaseDocument},
        route: '/automation/knowledge-bases/16',
        type: SearchAssetType.KnowledgeBaseDocument,
    },
    {
        fixture: {id: '23', name: 'logo.png', type: SearchAssetType.AssetFile},
        route: '/automation/asset-files/23',
        type: SearchAssetType.AssetFile,
    },
];

describe('resourceCommandSource', () => {
    beforeEach(() => {
        fetcherMock.mockReset();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('exposes one nested command per resource type', () => {
        const commands = resourceCommandSource.getCommands(context);
        const ids = commands.map((command) => command.id);
        const expectedIds = RESOURCE_COMMAND_CASES.map(
            (resourceCommandCase) => `resource.open.${resourceCommandCase.type}`
        );

        expect(ids).toHaveLength(RESOURCE_COMMAND_CASES.length);
        expect(ids).toEqual(expect.arrayContaining(expectedIds));
        expect(new Set(ids).size).toBe(ids.length);
        expect(commands.every((command) => command.children !== undefined)).toBe(true);
    });

    it('asks the server only for the type being browsed, within the result limit, with the abort signal', async () => {
        fetcherMock.mockReturnValue(async () => ({automationSearch: []}));

        const openWorkflow = resourceCommandSource
            .getCommands(context)
            .find((command) => command.id === 'resource.open.WORKFLOW')!;

        const abortController = new AbortController();

        await openWorkflow.children!.resolve('my', abortController.signal);

        expect(fetcherMock).toHaveBeenCalledWith(
            AutomationSearchDocument,
            {
                environmentId: undefined,
                limit: RESOURCE_RESULT_LIMIT,
                query: 'my',
                types: [SearchAssetType.Workflow],
                workspaceId: undefined,
            },
            {signal: abortController.signal}
        );
    });

    it('scopes the search to the current workspace and environment', async () => {
        fetcherMock.mockReturnValue(async () => ({automationSearch: []}));

        const openConnection = resourceCommandSource
            .getCommands({...context, environmentId: 2, workspaceId: 1049})
            .find((command) => command.id === 'resource.open.CONNECTION')!;

        await openConnection.children!.resolve('', new AbortController().signal);

        expect(fetcherMock.mock.calls[0][1]).toMatchObject({environmentId: '2', workspaceId: '1049'});
    });

    it('opens the redesigned page of a result when the redesigned lists are on', async () => {
        fetcherMock.mockReturnValue(async () => ({
            automationSearch: [{id: '13', name: 'Slack account', type: SearchAssetType.Connection}],
        }));

        const openConnection = resourceCommandSource
            .getCommands({...context, isFeatureEnabled: () => true})
            .find((command) => command.id === 'resource.open.CONNECTION')!;

        const [resultCommand] = await openConnection.children!.resolve('', new AbortController().signal);

        expect(resultCommand.actions).toEqual([{to: '/automation/connections2?connectionId=13', type: 'navigate'}]);
    });

    it('maps a result to a command, preferring the label and showing the description', async () => {
        fetcherMock.mockReturnValue(async () => ({
            automationSearch: [
                {
                    description: 'Main account',
                    id: '13',
                    label: 'Slack (main)',
                    name: 'slack',
                    type: SearchAssetType.Connection,
                },
                {description: null, id: '14', name: 'Customers', type: SearchAssetType.DataTable},
            ],
        }));

        const openConnection = resourceCommandSource
            .getCommands(context)
            .find((command) => command.id === `resource.open.${SearchAssetType.Connection}`)!;

        const children = await openConnection.children!.resolve('s', new AbortController().signal);

        expect(children.map(({id, subtitle, title}) => ({id, subtitle, title}))).toEqual([
            {id: 'resource.CONNECTION.13', subtitle: 'Main account', title: 'Slack (main)'},
            {id: 'resource.DATA_TABLE.14', subtitle: undefined, title: 'Customers'},
        ]);
    });

    it('drops a result without a route and warns about it', async () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});

        fetcherMock.mockReturnValue(async () => ({
            automationSearch: [
                {id: '18', name: 'Orphan workflow', type: SearchAssetType.Workflow},
                {id: '19', name: 'My workflow', projectId: '5', type: SearchAssetType.Workflow},
            ],
        }));

        const openWorkflow = resourceCommandSource
            .getCommands(context)
            .find((command) => command.id === `resource.open.${SearchAssetType.Workflow}`)!;

        const children = await openWorkflow.children!.resolve('w', new AbortController().signal);

        expect(children.map((child) => child.id)).toEqual(['resource.WORKFLOW.19']);
        expect(warn).toHaveBeenCalledWith(expect.stringContaining('18'));
    });

    it('rejects when the search request fails, so the palette can report it', async () => {
        fetcherMock.mockReturnValue(async () => {
            throw new Error('network down');
        });

        const openWorkflow = resourceCommandSource
            .getCommands(context)
            .find((command) => command.id === `resource.open.${SearchAssetType.Workflow}`)!;

        await expect(openWorkflow.children!.resolve('w', new AbortController().signal)).rejects.toThrow('network down');
    });

    it.each(RESOURCE_COMMAND_CASES)('produces the correct action shape for $type', async ({fixture, route, type}) => {
        fetcherMock.mockReturnValue(async () => ({automationSearch: [fixture]}));

        const openCommand = resourceCommandSource
            .getCommands(context)
            .find((command) => command.id === `resource.open.${type}`)!;

        const children = await openCommand.children!.resolve('query', new AbortController().signal);

        expect(children[0].actions).toEqual([{to: route, type: 'navigate'}]);
    });

    it('searches every available resource type in one request', async () => {
        fetcherMock.mockReturnValue(async () => ({automationSearch: []}));

        await resourceCommandSource.search!('acme', new AbortController().signal, context);

        expect(fetcherMock).toHaveBeenCalledTimes(1);

        const {limit, types} = fetcherMock.mock.calls[0][1];

        expect(limit).toBe(ROOT_SEARCH_RESULT_LIMIT);
        expect([...types].sort()).toEqual(RESOURCE_COMMAND_CASES.map(({type}) => type).sort());
    });

    it('lists every workflow when many share the searched name', async () => {
        const workflows = Array.from({length: 28}, (_, index) => ({
            id: String(index + 1),
            name: 'workflow1',
            projectId: String(index + 1),
            type: SearchAssetType.Workflow,
        }));

        fetcherMock.mockImplementation((_document: unknown, {limit}: {limit: number}) => async () => ({
            automationSearch: workflows.slice(0, limit),
        }));

        const openWorkflow = resourceCommandSource
            .getCommands(context)
            .find((command) => command.id === 'resource.open.WORKFLOW')!;

        const signal = new AbortController().signal;

        expect(await resourceCommandSource.search!('workflow1', signal, context)).toHaveLength(workflows.length);
        expect(await openWorkflow.children!.resolve('workflow1', signal)).toHaveLength(workflows.length);
    });

    it('leaves unavailable resource types out of the search', async () => {
        fetcherMock.mockReturnValue(async () => ({automationSearch: []}));

        await resourceCommandSource.search!('acme', new AbortController().signal, {
            ...context,
            assetFileEnabled: false,
            edition: EditionType.CE,
            environmentId: 0,
            knowledgeBaseEnabled: false,
        });

        const {types} = fetcherMock.mock.calls[0][1];

        expect(types).toContain(SearchAssetType.Workflow);
        expect(types).not.toContain(SearchAssetType.ApiCollection);
        expect(types).not.toContain(SearchAssetType.AssetFile);
        expect(types).not.toContain(SearchAssetType.Deployment);
        expect(types).not.toContain(SearchAssetType.KnowledgeBase);
        expect(types).not.toContain(SearchAssetType.KnowledgeBaseDocument);
    });

    it('sends no search request in Embedded mode', async () => {
        const results = await resourceCommandSource.search!('acme', new AbortController().signal, {
            ...context,
            platformMode: PlatformType.EMBEDDED,
        });

        expect(results).toEqual([]);
        expect(fetcherMock).not.toHaveBeenCalled();
    });

    it('groups a workflow result and names its project', async () => {
        fetcherMock.mockReturnValue(async () => ({
            automationSearch: [
                {
                    description: 'Daily',
                    id: '18',
                    name: 'Send invoice',
                    projectId: '5',
                    projectName: 'Acme',
                    type: SearchAssetType.Workflow,
                },
            ],
        }));

        const [result] = await resourceCommandSource.search!('acme', new AbortController().signal, context);

        expect(result).toMatchObject({group: 'Workflows', subtitle: 'Acme · Daily', title: 'Send invoice'});
    });

    it('hides every open command in Embedded mode', () => {
        const embeddedContext: CommandContextI = {
            ...context,
            pathname: '/embedded/integrations',
            platformMode: PlatformType.EMBEDDED,
        };

        expect(collectCommands([resourceCommandSource], embeddedContext)).toEqual([]);
    });

    it('hides "Open knowledge base" when the knowledge base is disabled', () => {
        const ids = collectCommands([resourceCommandSource], {...context, knowledgeBaseEnabled: false}).map(
            (command) => command.id
        );

        expect(ids).not.toContain(`resource.open.${SearchAssetType.KnowledgeBase}`);
        expect(ids).toContain(`resource.open.${SearchAssetType.DataTable}`);
    });

    it('shows the API Platform commands in the Enterprise Edition with no feature flag on', () => {
        const ids = collectCommands([resourceCommandSource], context).map((command) => command.id);

        expect(ids).toContain(`resource.open.${SearchAssetType.ApiCollection}`);
    });

    it('offers no "Open API endpoint" command', () => {
        const ids = collectCommands([resourceCommandSource], context).map((command) => command.id);

        expect(ids).not.toContain(`resource.open.${SearchAssetType.ApiEndpoint}`);
    });

    it('hides "Open deployment" in the Development environment, which has no deployments page', () => {
        const developmentIds = collectCommands([resourceCommandSource], {...context, environmentId: 0}).map(
            (command) => command.id
        );
        const productionIds = collectCommands([resourceCommandSource], {...context, environmentId: 2}).map(
            (command) => command.id
        );

        expect(developmentIds).not.toContain(`resource.open.${SearchAssetType.Deployment}`);
        expect(productionIds).toContain(`resource.open.${SearchAssetType.Deployment}`);
    });

    it('hides the API Platform commands in the Community Edition', () => {
        const ids = collectCommands([resourceCommandSource], {...context, edition: EditionType.CE}).map(
            (command) => command.id
        );

        expect(ids).not.toContain(`resource.open.${SearchAssetType.ApiCollection}`);
        expect(ids).toContain(`resource.open.${SearchAssetType.Workflow}`);
    });
});
