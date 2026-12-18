import {expect, mergeTests} from '@playwright/test';

import {aiHubChatsTest, loginTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {ApiConnectorsPage} from '../../pages/apiConnectorsPage';
import {prepareAiHub, readAppEnvironmentId, waitForHubWorkspaceId} from '../../utils/aiHubUtils';
import {
    deleteApiConnectorsByName,
    findApiConnector,
    toConnectorName,
    toPetStoreSpecification,
} from '../../utils/apiConnectorUtils';
import {lastUsedModelStorageKey} from '../../utils/copilotUtils';
import {connectManagementMcp, deleteAdminApiKey} from '../../utils/managementMcpUtils';
import {toolResultText} from '../../utils/mcpClient';
import {PRODUCTION_ENVIRONMENT_ID} from '../../utils/promotionUtils';
import {startRequestCatcher} from '../../utils/requestCatcher';
import {
    SCRIPTED_MODEL_SELECTION,
    SCRIPTED_PROVIDER_CATALOG,
    type ScriptedHubModelI,
    pointOllamaAt,
    startScriptedHubModel,
} from '../../utils/scriptedHubModel';

const test = mergeTests(loginTest(), aiHubChatsTest);

const SPECIFICATION = toPetStoreSpecification('https://pets.example.com');

const LIST_PETS_ENDPOINT = {
    httpMethod: 'GET',
    operation: {
        operationId: 'listPets',
        responses: {200: {description: 'The pets.'}},
        summary: 'List the pets',
    },
    path: '/pets',
};

const CREATE_PET_REMOVAL = {httpMethod: 'POST', path: '/pets'};

test.describe('API connector tools', () => {
    let cleanups: Array<() => Promise<void>> = [];
    let name: string;

    test.beforeEach(async ({authenticatedPage: page}) => {
        test.setTimeout(240000);

        await expect(page).not.toHaveURL(/login/);

        name = toConnectorName();

        cleanups.push(() => deleteApiConnectorsByName(page, [name]));
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        cleanups = [];
    });

    const readEndpointNames = async (page: Parameters<typeof findApiConnector>[0]) => {
        const apiConnector = await findApiConnector(page, name);

        return apiConnector?.endpoints.map((endpoint) => endpoint.name).sort();
    };

    test('the management MCP server creates, reads and changes a connector', async ({
        authenticatedPage: page,
        request,
    }) => {
        const apiKeyName = `playwright_${name}`;

        cleanups.push(() => deleteAdminApiKey(page, apiKeyName));

        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const callTool = async (toolName: string, toolArguments: Record<string, unknown>) =>
            JSON.parse(toolResultText(await mcpClient.callTool(toolName, toolArguments)));

        const created = await callTool('createApiConnector', {name, specification: SPECIFICATION});

        expect(created.error ?? null).toBeNull();

        const {apiConnectorId} = created;

        expect(await callTool('listApiConnectors', {})).toContainEqual(
            expect.objectContaining({apiConnectorId, enabled: false, endpointCount: 2, name, title: 'Pet Store'})
        );

        const duplicate = await callTool('createApiConnector', {name, specification: SPECIFICATION});

        expect(duplicate.error).toContain('already');

        const unusable = await callTool('createApiConnector', {
            name: `${name}x`,
            specification: "swagger: '2.0'\ninfo: {title: Old, version: '1'}\npaths: {}\n",
        });

        expect(unusable.error).toContain('Swagger 2.0 documents are not supported');

        const {version} = await callTool('getApiConnector', {apiConnectorId});

        const changed = await callTool('updateApiConnectorEndpoints', {
            apiConnectorId,
            removals: [CREATE_PET_REMOVAL],
            upserts: [LIST_PETS_ENDPOINT],
            version,
        });

        expect(changed.error ?? null).toBeNull();
        expect(await readEndpointNames(page)).toEqual(['getPet', 'listPets']);

        const stale = await callTool('updateApiConnector', {apiConnectorId, specification: SPECIFICATION, version});

        expect(stale.error).toContain('modified by someone else');
        expect(await readEndpointNames(page)).toEqual(['getPet', 'listPets']);

        const {operation, version: currentVersion} = await callTool('getApiConnector', {
            apiConnectorId,
            httpMethod: 'GET',
            path: '/pets',
        });

        expect(JSON.stringify(operation)).toContain('listPets');

        const replaced = await callTool('updateApiConnector', {
            apiConnectorId,
            specification: toPetStoreSpecification('https://pets.example.com', 'Shelter'),
            version: currentVersion,
        });

        expect(replaced.error ?? null).toBeNull();

        const storedApiConnector = await findApiConnector(page, name);

        expect(storedApiConnector?.title).toBe('Shelter');
        expect(await readEndpointNames(page)).toEqual(['createPet', 'getPet']);
    });

    test('the AI Hub creates a connector and asks before it changes one', async ({authenticatedPage: page}) => {
        const model: ScriptedHubModelI = await startScriptedHubModel();

        cleanups.push(model.close);
        cleanups.push(await pointOllamaAt(page, model.baseUrl, await readAppEnvironmentId(page)));

        await prepareAiHub(page, {
            defaultModel: SCRIPTED_MODEL_SELECTION,
            providerCatalog: SCRIPTED_PROVIDER_CATALOG,
        });

        const aiHubPage = new AiHubPage(page);

        const allowButton = page.getByRole('button', {exact: true, name: 'Allow'});
        const denyButton = page.getByRole('button', {exact: true, name: 'Deny'});

        const workspaceIdPromise = waitForHubWorkspaceId(page);

        await aiHubPage.goto();

        const workspaceId = await workspaceIdPromise;

        await page.evaluate(
            ({model: storedModel, storageKey}) => window.localStorage.setItem(storageKey, JSON.stringify(storedModel)),
            {model: SCRIPTED_MODEL_SELECTION, storageKey: lastUsedModelStorageKey(workspaceId)}
        );

        await aiHubPage.goto();

        await aiHubPage.setBuildMode(true);

        let turnNumber = 0;

        const send = async (toolName: string, toolArguments: Record<string, unknown>) => {
            model.callTools({arguments: toolArguments, name: toolName});

            turnNumber += 1;

            await aiHubPage.sendAndWaitForTurnEnd(`Request ${turnNumber}`, 60000);

            await expect(aiHubPage.runErrors).toHaveCount(0);
        };

        await send('createApiConnector', {name, specification: SPECIFICATION});

        const {apiConnectorId} = JSON.parse(model.lastMessage());

        expect(await readEndpointNames(page)).toEqual(['createPet', 'getPet']);

        await send('getApiConnector', {apiConnectorId});

        const {version} = JSON.parse(model.lastMessage());

        const change = {apiConnectorId, removals: [CREATE_PET_REMOVAL], upserts: [LIST_PETS_ENDPOINT], version};

        await test.step('A denied change leaves the connector as it was', async () => {
            await send('updateApiConnectorEndpoints', change);

            await denyButton.click();

            await expect.poll(() => model.lastMessage(), {timeout: 30000}).toContain('rejected');

            await aiHubPage.waitForTurnEnd(60000);

            expect(await readEndpointNames(page)).toEqual(['createPet', 'getPet']);
        });

        await test.step('An allowed change is applied', async () => {
            await send('updateApiConnectorEndpoints', change);

            await allowButton.click();

            await expect.poll(() => model.lastMessage(), {timeout: 30000}).toContain('approved and executed');

            await aiHubPage.waitForTurnEnd(60000);

            expect(await readEndpointNames(page)).toEqual(['getPet', 'listPets']);
        });
    });

    test('the AI wizard turns a documentation page into a connector with the chosen endpoints', async ({
        authenticatedPage: page,
    }) => {
        const documentation = await startRequestCatcher();

        cleanups.push(documentation.close);

        documentation.respondWith('/docs', 200, '<html><body>GET /pets/{petId} and POST /pets</body></html>');

        const model = await startScriptedHubModel();

        cleanups.push(model.close);
        cleanups.push(await pointOllamaAt(page, model.baseUrl, PRODUCTION_ENVIRONMENT_ID));

        model.answerWith(`\`\`\`yaml\n${SPECIFICATION}\`\`\``);

        const apiConnectorsPage = new ApiConnectorsPage(page);

        await apiConnectorsPage.gotoWizard('ai');

        await page.getByLabel('Name').fill(name);
        await page.getByLabel('Documentation URL').fill(`${documentation.baseUrl}/docs`);

        await page.getByRole('button', {exact: true, name: 'Generate'}).click();

        const createPetCheckbox = page.getByRole('checkbox', {name: /\/pets(?!\/)/});
        const generationError = page.getByRole('alert').filter({hasText: 'Generation failed'});

        await expect(createPetCheckbox.or(generationError)).toBeVisible({timeout: 60000});

        const errorText = (await generationError.isVisible()) ? await generationError.innerText() : '';

        test.skip(/private/i.test(errorText), 'Needs bytechef.ai.agent-utils.allowed-private-hosts with 127.0.0.1');

        expect(errorText).toBe('');

        await createPetCheckbox.click();

        await apiConnectorsPage.nextButton.click();

        await apiConnectorsPage.saveButton.click();

        await expect(apiConnectorsPage.row(name)).toBeVisible({timeout: 30000});

        expect(await readEndpointNames(page)).toEqual(['getPet']);
    });
});
