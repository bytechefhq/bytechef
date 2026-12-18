import {type Page, expect, mergeTests} from '@playwright/test';

import {aiHubChatsTest, loginTest, projectTest, workflowDeploymentTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {ApiConnectorsPage} from '../../pages/apiConnectorsPage';
import {CopilotPanel} from '../../pages/copilotPanel';
import {prepareAiHub, readAppEnvironmentId} from '../../utils/aiHubUtils';
import {
    createConnectorConnection,
    deleteApiConnectorsByName,
    enableApiConnector,
    findApiConnector,
    importApiConnector,
    toConnectorName,
    toConnectorWorkflow,
    toPetStoreSpecification,
} from '../../utils/apiConnectorUtils';
import {prepareCopilot} from '../../utils/copilotUtils';
import {deleteConnection} from '../../utils/deploymentUtils';
import {connectManagementMcp, deleteAdminApiKey} from '../../utils/managementMcpUtils';
import {toolResultText} from '../../utils/mcpClient';
import {PRODUCTION_ENVIRONMENT_ID} from '../../utils/promotionUtils';
import {type RequestCatcherI, startRequestCatcher} from '../../utils/requestCatcher';
import {
    SCRIPTED_MODEL_SELECTION,
    SCRIPTED_PROVIDER_CATALOG,
    type ScriptedHubModelI,
    pointOllamaAt,
    startScriptedHubModel,
} from '../../utils/scriptedHubModel';

const test = mergeTests(loginTest(), projectTest, workflowDeploymentTest, aiHubChatsTest);

const DOCUMENTATION_TEXT = 'The Pet Store reference';

const SCRIPTED_AI = {defaultModel: SCRIPTED_MODEL_SELECTION, providerCatalog: SCRIPTED_PROVIDER_CATALOG};

test.describe('API connectors built with AI', () => {
    let cleanups: Array<() => Promise<unknown>> = [];
    let model: ScriptedHubModelI;
    let name: string;
    let site: RequestCatcherI;

    test.beforeEach(async ({authenticatedPage: page}) => {
        test.setTimeout(240000);

        name = toConnectorName();

        cleanups.push(() => deleteApiConnectorsByName(page, [name]));

        site = await startRequestCatcher();

        cleanups.push(site.close);

        site.respondWith('/docs', 200, `<html><body>${DOCUMENTATION_TEXT}</body></html>`);
        site.respondWith('/pets/', 200, JSON.stringify({name: 'Rex'}));

        model = await startScriptedHubModel();

        cleanups.push(model.close);
        cleanups.push(
            await pointOllamaAt(page, model.baseUrl, await readAppEnvironmentId(page), PRODUCTION_ENVIRONMENT_ID)
        );
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        cleanups = [];
    });

    const answerGeneration = (text = `\`\`\`yaml\n${toPetStoreSpecification(site.baseUrl)}\`\`\``) =>
        model.answerWith(text, DOCUMENTATION_TEXT);

    const readEndpointNames = async (page: Page) =>
        (await findApiConnector(page, name))?.endpoints.map((endpoint) => endpoint.name).sort();

    const skipWithoutLocalDocumentation = (errorText: string) =>
        test.skip(/private/i.test(errorText), 'Needs bytechef.ai.agent-utils.allowed-private-hosts with 127.0.0.1');

    test('the wizard follows the instructions and its connector runs in a workflow', async ({
        authenticatedPage: page,
        deployer,
    }) => {
        answerGeneration();

        const apiConnectorsPage = new ApiConnectorsPage(page);

        await apiConnectorsPage.gotoWizard('ai');

        await page.getByLabel('Name').fill(name);
        await page.getByLabel('Documentation URL').fill(`${site.baseUrl}/docs`);
        await page.getByLabel(/^Endpoint Instructions/).fill('Only the endpoints about single pets');

        await page.getByRole('button', {exact: true, name: 'Generate'}).click();

        const generationError = page.getByRole('alert').filter({hasText: 'Generation failed'});

        await expect(page.getByRole('checkbox').first().or(generationError)).toBeVisible({timeout: 60000});

        skipWithoutLocalDocumentation((await generationError.isVisible()) ? await generationError.innerText() : '');

        expect(model.plainRequests().join('\n')).toContain('Only the endpoints about single pets');

        await apiConnectorsPage.nextButton.click();
        await apiConnectorsPage.saveButton.click();

        await expect(apiConnectorsPage.row(name)).toBeVisible({timeout: 30000});

        const apiConnector = await findApiConnector(page, name);

        await enableApiConnector(page, apiConnector!.id);

        const connectionId = await createConnectorConnection({name, page, workspaceId: deployer.workspaceId});

        cleanups.push(() => deleteConnection(page, connectionId));

        const deployedProject = await deployer.deploy([toConnectorWorkflow(name, 'getPet', {petId: 'rex'})], {
            connectionIds: {[name]: connectionId},
        });

        await deployer.triggerWebhookAndWaitForJob(deployedProject);

        expect((await site.waitForRequest('/pets/rex')).path).toBe('/pets/rex');
    });

    test('a failed generation is explained and Copilot can look into it', async ({authenticatedPage: page}) => {
        await prepareCopilot(page, SCRIPTED_AI);

        answerGeneration('I could not find any endpoints.');

        const apiConnectorsPage = new ApiConnectorsPage(page);

        await apiConnectorsPage.gotoWizard('ai');

        await page.getByLabel('Name').fill(name);
        await page.getByLabel('Documentation URL').fill(`${site.baseUrl}/docs`);

        await page.getByRole('button', {exact: true, name: 'Generate'}).click();

        const generationError = page.getByRole('alert').filter({hasText: 'Generation failed'});

        await expect(generationError).toBeVisible({timeout: 60000});

        skipWithoutLocalDocumentation(await generationError.innerText());

        await expect(generationError).toContainText('did not return a usable OpenAPI document');

        await generationError.getByRole('button', {name: 'Ask Copilot'}).click();

        const copilotPanel = new CopilotPanel(page);

        await copilotPanel.sendAndWaitForTurnEnd('Why did it fail?');

        await expect(copilotPanel.runErrors).toHaveCount(0);

        const generationJobId = /generationJobId\W+([0-9a-f-]{36})/.exec(model.agentRequests().at(-1) ?? '')?.[1];

        expect(generationJobId, 'the failed job reaches the model').toBeDefined();

        model.callTools({arguments: {generationJobId}, name: 'getApiConnectorGenerationJob'});

        await copilotPanel.sendAndWaitForTurnEnd('Look at the job');

        expect(JSON.parse(model.lastMessage())).toMatchObject({
            errorMessage: expect.stringContaining('did not return a usable OpenAPI document'),
            status: 'FAILED',
        });
    });

    test('Copilot reads and changes the endpoint that is open', async ({authenticatedPage: page}) => {
        await prepareCopilot(page, SCRIPTED_AI);

        const apiConnectorId = await importApiConnector(page, name, toPetStoreSpecification(site.baseUrl));

        const apiConnectorsPage = new ApiConnectorsPage(page);

        await apiConnectorsPage.goto();

        const endpointPanel = await apiConnectorsPage.openEndpoint(name, 'createPet');

        await endpointPanel.getByRole('button', {name: 'Open Copilot panel'}).click();

        const copilotPanel = new CopilotPanel(page, endpointPanel);

        await test.step('Ask mode only reads', async () => {
            await copilotPanel.setBuildMode(false);

            model.callTools({
                arguments: {apiConnectorId, httpMethod: 'POST', path: '/pets'},
                name: 'getApiConnector',
            });

            await copilotPanel.sendAndWaitForTurnEnd('What does this endpoint do?');

            await expect(copilotPanel.runErrors).toHaveCount(0);

            expect(model.lastMessage()).toContain('createPet');
            expect(model.offeredToolNames()).not.toContain('updateApiConnectorEndpoints');
            expect(model.agentRequests().at(-1)).toContain('/pets');
        });

        await test.step('Build mode removes the endpoint and the panel says so', async () => {
            const {version} = JSON.parse(model.lastMessage());

            await copilotPanel.setBuildMode(true);

            model.callTools({
                arguments: {apiConnectorId, removals: [{httpMethod: 'POST', path: '/pets'}], version},
                name: 'updateApiConnectorEndpoints',
            });

            await copilotPanel.sendAndWaitForTurnEnd('Remove this endpoint');

            await expect(copilotPanel.runErrors).toHaveCount(0);

            expect(await readEndpointNames(page)).toEqual(['getPet']);

            await expect(endpointPanel.getByText('This endpoint was removed from the API connector.')).toBeVisible();
        });

        await test.step('Build mode creates a second connector from a documentation page', async () => {
            const secondName = toConnectorName();

            cleanups.push(() => deleteApiConnectorsByName(page, [secondName]));

            answerGeneration();

            model.callTools({
                arguments: {documentationUrl: `${site.baseUrl}/docs`},
                name: 'generateApiConnectorSpecification',
            });

            await copilotPanel.sendAndWaitForTurnEnd('Read the documentation');

            const {generationJobId} = JSON.parse(model.lastMessage());

            model.callTools({arguments: {generationJobId}, name: 'getApiConnectorGenerationJob'});

            await copilotPanel.sendAndWaitForTurnEnd('Wait for it');

            const generationJob = JSON.parse(model.lastMessage());

            skipWithoutLocalDocumentation(generationJob.errorMessage ?? '');

            expect(generationJob.status).toBe('COMPLETED');

            model.callTools({arguments: {generationJobId, name: secondName}, name: 'createApiConnector'});

            await copilotPanel.sendAndWaitForTurnEnd('Create it');

            expect((await findApiConnector(page, secondName))?.endpoints).toHaveLength(2);
        });
    });

    test('the management MCP server builds a connector from a documentation page', async ({
        authenticatedPage: page,
        request,
    }) => {
        const apiKeyName = `playwright_${name}`;

        cleanups.push(() => deleteAdminApiKey(page, apiKeyName));

        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const callTool = async (toolName: string, toolArguments: Record<string, unknown>) =>
            JSON.parse(toolResultText(await mcpClient.callTool(toolName, toolArguments)));

        answerGeneration();

        const {generationJobId} = await callTool('generateApiConnectorSpecification', {
            documentationUrl: `${site.baseUrl}/docs`,
            instructions: 'Everything about pets',
        });

        const generationJob = await callTool('getApiConnectorGenerationJob', {
            generationJobId,
            includeSpecification: true,
        });

        skipWithoutLocalDocumentation(generationJob.errorMessage ?? '');

        expect(generationJob.status).toBe('COMPLETED');
        expect(generationJob.specification).toContain('operationId: getPet');
        expect(model.plainRequests().join('\n')).toContain('Everything about pets');

        const created = await callTool('createApiConnector', {generationJobId, name});

        expect(created.error ?? null).toBeNull();
        expect(await readEndpointNames(page)).toEqual(['createPet', 'getPet']);

        site.respondWith('/missing', 404, 'Not found');

        const missingPage = await callTool('generateApiConnectorSpecification', {
            documentationUrl: `${site.baseUrl}/missing`,
        });

        const failedJob = await callTool('getApiConnectorGenerationJob', {
            generationJobId: missingPage.generationJobId,
        });

        expect(failedJob.status).toBe('FAILED');
        expect(failedJob.errorMessage).toContain('404');

        const refused = await callTool('createApiConnector', {
            generationJobId: missingPage.generationJobId,
            name: `${name}x`,
        });

        expect(refused.error).toContain('is FAILED, not COMPLETED');
    });

    test('the AI Hub builds a connector from a documentation page', async ({authenticatedPage: page}) => {
        await prepareAiHub(page, SCRIPTED_AI);

        const aiHubPage = new AiHubPage(page);

        await aiHubPage.goto();

        await aiHubPage.setBuildMode(true);

        const callTool = async (toolName: string, toolArguments: Record<string, unknown>, message: string) => {
            model.callTools({arguments: toolArguments, name: toolName});

            await aiHubPage.sendAndWaitForTurnEnd(message, 60000);

            await expect(aiHubPage.runErrors).toHaveCount(0);

            return JSON.parse(model.lastMessage());
        };

        answerGeneration();

        const {generationJobId} = await callTool(
            'generateApiConnectorSpecification',
            {documentationUrl: `${site.baseUrl}/docs`},
            'Read the documentation'
        );

        const generationJob = await callTool('getApiConnectorGenerationJob', {generationJobId}, 'Wait for it');

        skipWithoutLocalDocumentation(generationJob.errorMessage ?? '');

        expect(generationJob.status).toBe('COMPLETED');

        await callTool('createApiConnector', {generationJobId, name}, 'Create it');

        expect(await readEndpointNames(page)).toEqual(['createPet', 'getPet']);
    });
});
