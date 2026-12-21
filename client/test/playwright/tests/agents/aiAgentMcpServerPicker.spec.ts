import {type Locator, type Page, expect} from '@playwright/test';

import {projectTest as test} from '../../fixtures';
import {AiAgentPage} from '../../pages/aiAgentPage';
import {createAiAgentThroughApi, findAiAgentElements, readAiAgent} from '../../utils/aiAgentUtils';
import {createConnection, deleteConnection, getProjectWorkspaceId} from '../../utils/deploymentUtils';
import getRandomString from '../../utils/getRandomString';
import {CATALOG_ENTRIES, mockCatalog, setCatalogFlag} from '../../utils/mcpServerCatalogUtils';

const LINEAR_URL = 'https://mcp.linear.app/mcp';

const NOTION_URL = 'https://mcp.notion.com/mcp';

const WORKSPACE_CONNECTIONS_URL = /\/workspaces\/\d+\/connections(\?.*)?$/;

const getConnectionSelect = (dialog: Locator) =>
    dialog.getByRole('tabpanel', {name: 'Connection'}).getByRole('combobox');

const getAddButton = (dialog: Locator) => dialog.getByRole('button', {exact: true, name: 'Add'});

test.describe('MCP servers of an AI agent (#7805)', () => {
    let aiAgentId: string;
    let aiAgentPage: AiAgentPage;
    let connectionIds: number[] = [];
    let suffix: string;
    let workspaceId: number;

    const addConnection = async (page: Page, name: string, url: string): Promise<number> => {
        const connectionId = await createConnection(page, workspaceId, 'mcpClient', {url}, name);

        connectionIds.push(connectionId);

        return connectionId;
    };

    const showOnlyOwnConnections = async (page: Page): Promise<void> => {
        await page.route(WORKSPACE_CONNECTIONS_URL, async (route) => {
            const response = await route.fetch();
            const connections = (await response.json()) as {id: number}[];

            await route.fulfill({
                json: connections.filter((connection) => connectionIds.includes(connection.id)),
                response,
            });
        });
    };

    test.beforeEach(async ({page, project}) => {
        aiAgentPage = new AiAgentPage(page);
        connectionIds = [];
        suffix = getRandomString();
        workspaceId = await getProjectWorkspaceId(page, project.id);

        aiAgentId = await createAiAgentThroughApi(page, {
            projectId: project.id,
            title: `MCP agent ${suffix}`,
            workspaceId,
        });

        await setCatalogFlag(page, true);
        await mockCatalog(page, CATALOG_ENTRIES);
        await showOnlyOwnConnections(page);
    });

    test.afterEach(async ({page}) => {
        await page.unrouteAll({behavior: 'ignoreErrors'});

        for (const connectionId of connectionIds) {
            await deleteConnection(page, connectionId);
        }
    });

    test('should add a known MCP server and list it by name', async ({page, project}) => {
        const linearName = `Team Linear ${suffix}`;
        const notionName = `Team Notion ${suffix}`;

        const notionId = await addConnection(page, notionName, NOTION_URL);

        await addConnection(page, linearName, LINEAR_URL);

        await aiAgentPage.goto(project.id, aiAgentId);

        const dialog = await aiAgentPage.openMcpServers();

        await dialog.getByText('Notion', {exact: true}).click();

        const connectionSelect = getConnectionSelect(dialog);

        await expect(connectionSelect).toHaveText(notionName);

        await connectionSelect.click();

        await expect(page.getByRole('option', {name: notionName})).toBeVisible();
        await expect(page.getByRole('option', {name: linearName})).toHaveCount(0);

        await page.getByRole('option', {name: notionName}).click();

        await getAddButton(dialog).click();

        await expect(dialog).toBeHidden();

        const toolRow = page.getByRole('listitem', {name: `Notion / ${notionName}`});

        await expect(toolRow).toBeVisible();

        await page.reload();

        await expect(toolRow).toBeVisible({timeout: 30000});

        const toolElements = findAiAgentElements(await readAiAgent(page, aiAgentId), 'TOOL');

        expect(toolElements).toHaveLength(1);
        expect(toolElements[0].connectionId).toBe(String(notionId));
        expect(toolElements[0].parameters).toMatchObject({actionName: 'mcpTools', componentName: 'mcpClient'});
    });

    test('should not offer the connection of another MCP server', async ({page, project}) => {
        const linearName = `Team Linear ${suffix}`;

        await addConnection(page, linearName, LINEAR_URL);

        await aiAgentPage.goto(project.id, aiAgentId);

        const dialog = await aiAgentPage.openMcpServers();

        await dialog.getByText('Linear', {exact: true}).click();

        await expect(getConnectionSelect(dialog)).toHaveText(linearName);

        await dialog.getByRole('button', {name: 'Change'}).click();
        await dialog.getByText('Notion', {exact: true}).click();

        await expect(getConnectionSelect(dialog)).toHaveText('No connections available');
        await expect(getAddButton(dialog)).toBeDisabled();

        await dialog.getByRole('button', {name: 'Change'}).click();
        await dialog.getByText('Linear', {exact: true}).click();

        await expect(getConnectionSelect(dialog)).toHaveText(linearName);
        await expect(getAddButton(dialog)).toBeEnabled();
    });

    test('should prefill a new connection', async ({page, project}) => {
        await aiAgentPage.goto(project.id, aiAgentId);

        const dialog = await aiAgentPage.openMcpServers();

        await dialog.getByText('Notion', {exact: true}).click();

        await dialog.getByRole('button', {name: 'Create new connection'}).click();

        const connectionDialog = page.getByRole('dialog', {name: 'Create Connection'});

        await expect(connectionDialog.getByLabel('Server URL')).toHaveValue(NOTION_URL);

        await connectionDialog.getByRole('button', {name: 'Cancel'}).click();

        await expect(connectionDialog).toBeHidden();
        await expect(dialog.getByRole('button', {name: 'Change'})).toBeVisible();
        await expect(dialog.getByText('Notion', {exact: true})).toBeVisible();
    });

    test('should connect a custom MCP server', async ({page, project}) => {
        const internalName = `Team Internal ${suffix}`;

        await addConnection(page, internalName, 'https://mcp.internal.example.com/mcp');

        await aiAgentPage.goto(project.id, aiAgentId);

        const dialog = await aiAgentPage.openMcpServers();

        await dialog.getByPlaceholder('Search MCP servers by name...').fill('nothing matches this');
        await dialog.getByText('Custom MCP server', {exact: true}).click();

        await expect(getConnectionSelect(dialog)).toHaveText(internalName);

        await getAddButton(dialog).click();

        await expect(dialog).toBeHidden();
        await expect(page.getByRole('listitem', {exact: true, name: internalName})).toBeVisible();
    });

    test('should keep the plain dialog when the catalog is off', async ({page, project}) => {
        await setCatalogFlag(page, false);

        await aiAgentPage.goto(project.id, aiAgentId);

        await aiAgentPage.addToolButton.click();

        const dialog = page.getByRole('dialog', {name: 'Add Tool'});

        await dialog.getByRole('combobox', {name: 'Component'}).click();

        await page
            .getByPlaceholder(/search/i)
            .last()
            .fill('MCP Client');

        await expect(page.getByRole('option', {exact: true, name: 'MCP Client'})).toBeVisible();
        await expect(dialog.getByRole('tab', {name: 'MCP servers'})).toHaveCount(0);
    });
});
