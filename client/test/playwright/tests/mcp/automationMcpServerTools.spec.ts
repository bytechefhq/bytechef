import {type Locator, type Page, type Route, expect} from '@playwright/test';

import {projectTest as test} from '../../fixtures';
import {DEVELOPMENT_ENVIRONMENT_ID, graphqlData} from '../../utils/apiUtils';
import {getProjectWorkspaceId} from '../../utils/deploymentUtils';
import getRandomString from '../../utils/getRandomString';

const MCP_SERVERS_ROUTE = '/automation/mcp-servers';

const MCP_CLIENT_CONNECTION_ID = 7805001;

const MCP_CLIENT_CONNECTION_NAME = 'Notion e2e connection';

const WORKSPACE_CONNECTIONS_URL = /\/workspaces\/\d+\/connections(\?.*)?$/;

const CREATE_WORKSPACE_MCP_SERVER = `mutation createMcpServer($input: CreateWorkspaceMcpServerInput!) {
    createWorkspaceMcpServer(input: $input) { id }
}`;

const DELETE_WORKSPACE_MCP_SERVER = `mutation deleteWorkspaceMcpServer($id: ID!) {
    deleteWorkspaceMcpServer(id: $id)
}`;

const CATALOG_ENTRIES = [
    {
        authentication: null,
        component: 'notion',
        description: 'Read and write Notion pages.',
        slug: 'notion',
        title: 'Notion',
        transportType: 'httpStreamable',
        url: 'https://mcp.notion.com/mcp',
        urlParameters: null,
        websiteUrl: 'https://www.notion.so',
    },
    {
        authentication: null,
        component: 'linear',
        description: 'Track Linear issues.',
        slug: 'linear',
        title: 'Linear',
        transportType: 'httpStreamable',
        url: 'https://mcp.linear.app/mcp',
        urlParameters: null,
        websiteUrl: 'https://linear.app',
    },
];

function buildMcpClientComponent(
    id: string,
    mcpServerId: string,
    catalogEntry: {slug: string; title: string} | null,
    toolParameters: Record<string, unknown>
) {
    return {
        componentName: 'mcpClient',
        componentVersion: 1,
        connectionId: String(MCP_CLIENT_CONNECTION_ID),
        id,
        lastModifiedDate: null,
        mcpServerCatalogEntry: catalogEntry && {component: catalogEntry.slug, ...catalogEntry},
        mcpServerId,
        mcpTools: [
            {
                enabled: true,
                id: `${id}-tool`,
                mcpComponentId: id,
                name: 'mcpClient',
                parameters: toolParameters,
                title: 'MCP Client',
                version: 1,
            },
        ],
        requiredAuthorities: [],
        title: 'MCP Client',
        version: 0,
    };
}

async function setCatalogFlag(page: Page, enabled: boolean): Promise<void> {
    await page.route('**/actuator/info', async (route) => {
        const response = await route.fetch();
        const applicationInfo = await response.json();

        await route.fulfill({
            json: {...applicationInfo, mcpServerCatalog: {enabled: String(enabled)}},
            response,
        });
    });
}

async function mockCatalog(page: Page, catalogEntries: unknown[]): Promise<void> {
    await page.route('**/graphql', async (route: Route) => {
        const requestBody = route.request().postData() ?? '';

        if (requestBody.includes('query mcpServerCatalog')) {
            await route.fulfill({json: {data: {mcpServerCatalog: catalogEntries}}});

            return;
        }

        await route.continue();
    });
}

async function mockMcpClientEntries(page: Page, mcpServerId: string): Promise<void> {
    const mcpComponents = [
        buildMcpClientComponent(
            '7805101',
            mcpServerId,
            {slug: 'notion', title: 'Notion'},
            {
                toolFilterType: 'include',
                toolsToInclude: ['search', 'fetch'],
            }
        ),
        buildMcpClientComponent(
            '7805102',
            mcpServerId,
            {slug: 'linear', title: 'Linear'},
            {
                toolFilterType: 'exclude',
                toolsToExclude: ['delete_issue'],
            }
        ),
        buildMcpClientComponent('7805103', mcpServerId, null, {toolFilterType: 'all'}),
    ];

    await page.route('**/graphql', async (route: Route) => {
        const requestBody = route.request().postData() ?? '';

        if (requestBody.includes('query mcpComponentsByServerId')) {
            await route.fulfill({json: {data: {mcpComponentsByServerId: mcpComponents}}});

            return;
        }

        await route.fallback();
    });
}

async function mockMcpClientConnections(page: Page): Promise<void> {
    await page.route(WORKSPACE_CONNECTIONS_URL, async (route) => {
        await route.fulfill({
            json: [
                {
                    componentName: 'mcpClient',
                    connectionVersion: 1,
                    environmentId: DEVELOPMENT_ENVIRONMENT_ID,
                    id: MCP_CLIENT_CONNECTION_ID,
                    name: MCP_CLIENT_CONNECTION_NAME,
                    tags: [],
                    version: 0,
                },
            ],
        });
    });
}

async function openMcpServer(page: Page, serverName: string): Promise<Locator> {
    await page.goto(MCP_SERVERS_ROUTE);

    const serverItem = page.locator('div.group').filter({hasText: serverName}).first();

    await expect(serverItem).toBeVisible({timeout: 30000});

    await serverItem.getByRole('button', {name: 'Toggle MCP server'}).click();

    await expect(serverItem.getByRole('tab', {name: 'Component Tools'})).toBeVisible();

    return serverItem;
}

test.describe('Automation MCP Server Tools tab (#7805)', () => {
    let mcpServerId: string;
    let mcpServerName: string;

    test.beforeEach(async ({page, project}) => {
        const workspaceId = await getProjectWorkspaceId(page, project.id);

        mcpServerName = `mcp_server_${getRandomString()}`;

        const {createWorkspaceMcpServer} = await graphqlData<{createWorkspaceMcpServer: {id: string}}>(
            page,
            CREATE_WORKSPACE_MCP_SERVER,
            {
                input: {
                    enabled: true,
                    environmentId: String(DEVELOPMENT_ENVIRONMENT_ID),
                    name: mcpServerName,
                    type: 'AUTOMATION',
                    workspaceId: String(workspaceId),
                },
            }
        );

        mcpServerId = createWorkspaceMcpServer.id;
    });

    test.afterEach(async ({page}) => {
        await graphqlData(page, DELETE_WORKSPACE_MCP_SERVER, {id: mcpServerId});
    });

    test('should show the MCP Server Tools tab when the catalog flag is on and the catalog has entries', async ({
        page,
    }) => {
        await setCatalogFlag(page, true);
        await mockCatalog(page, CATALOG_ENTRIES);

        const serverItem = await openMcpServer(page, mcpServerName);

        await expect(serverItem.getByRole('tab', {name: 'MCP Server Tools'})).toBeVisible();
    });

    test('should hide the MCP Server Tools tab when the catalog flag is off', async ({page}) => {
        await setCatalogFlag(page, false);
        await mockCatalog(page, CATALOG_ENTRIES);

        const serverItem = await openMcpServer(page, mcpServerName);

        await expect(serverItem.getByRole('tab', {name: 'Workflow Tools'})).toBeVisible();
        await expect(serverItem.getByRole('tab', {name: 'MCP Server Tools'})).toHaveCount(0);
    });

    test('should hide the MCP Server Tools tab when the catalog is empty', async ({page}) => {
        await setCatalogFlag(page, true);
        await mockCatalog(page, []);

        const serverItem = await openMcpServer(page, mcpServerName);

        await expect(serverItem.getByRole('tab', {name: 'Workflow Tools'})).toBeVisible();
        await expect(serverItem.getByRole('tab', {name: 'MCP Server Tools'})).toHaveCount(0);
    });

    test('should offer the catalog servers and a custom MCP server when adding from the tab', async ({page}) => {
        await setCatalogFlag(page, true);
        await mockCatalog(page, CATALOG_ENTRIES);

        const serverItem = await openMcpServer(page, mcpServerName);

        await serverItem.getByRole('tab', {name: 'MCP Server Tools'}).click();

        await expect(serverItem.getByText('No MCP servers added to this server.')).toBeVisible();

        await serverItem.getByRole('button', {name: 'Add MCP Server'}).first().click();

        const dialog = page.getByRole('dialog');

        await expect(dialog.getByRole('heading', {name: 'Select MCP Server'})).toBeVisible();
        await expect(dialog.getByText('Notion', {exact: true})).toBeVisible();
        await expect(dialog.getByText('Linear', {exact: true})).toBeVisible();
        await expect(dialog.getByText('Custom MCP server', {exact: true})).toBeVisible();
    });

    test('should proceed to tool selection after choosing a catalog server', async ({page}) => {
        await setCatalogFlag(page, true);
        await mockCatalog(page, CATALOG_ENTRIES);
        await mockMcpClientConnections(page);

        const serverItem = await openMcpServer(page, mcpServerName);

        await serverItem.getByRole('tab', {name: 'MCP Server Tools'}).click();

        await serverItem.getByRole('button', {name: 'Add MCP Server'}).first().click();

        const dialog = page.getByRole('dialog');

        await dialog.getByText('Notion', {exact: true}).click();

        await expect(dialog.getByRole('heading', {name: 'Select Tools from Notion'})).toBeVisible();
        await expect(dialog.getByText('Connection', {exact: true})).toBeVisible();
        await expect(dialog.getByRole('button', {name: 'Save'})).toBeDisabled();
    });

    test('should list an added MCP Client entry with its catalog title or connection name and its tool summary', async ({
        page,
    }) => {
        await setCatalogFlag(page, true);
        await mockCatalog(page, CATALOG_ENTRIES);
        await mockMcpClientConnections(page);
        await mockMcpClientEntries(page, mcpServerId);

        const serverItem = await openMcpServer(page, mcpServerName);

        await serverItem.getByRole('tab', {name: 'MCP Server Tools'}).click();

        await expect(serverItem.getByText('Notion', {exact: true})).toBeVisible();
        await expect(serverItem.getByText('2 tools', {exact: true})).toBeVisible();
        await expect(serverItem.getByText('Linear', {exact: true})).toBeVisible();
        await expect(serverItem.getByText('All but 1 tool', {exact: true})).toBeVisible();
        await expect(serverItem.getByText(MCP_CLIENT_CONNECTION_NAME, {exact: true})).toHaveCount(3);
        await expect(serverItem.getByText('All tools', {exact: true})).toBeVisible();

        await serverItem.getByRole('tab', {name: 'Component Tools'}).click();

        await expect(serverItem.getByText('No components added to this server.')).toBeVisible();
    });
});
