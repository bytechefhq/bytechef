import {expect, mergeTests} from '@playwright/test';

import {aiHubChatsTest, loginTest, projectTest, workflowDeploymentTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {deleteAgentRule, saveAgentRule} from '../../utils/agentRuleUtils';
import {
    createAiAgentThroughApi,
    createKnowledgeBaseThroughApi,
    deleteKnowledgeBaseThroughApi,
} from '../../utils/aiAgentUtils';
import {postGraphQl, prepareAiHub, readAppEnvironmentId} from '../../utils/aiHubUtils';
import {deleteApiConnector, importApiConnector} from '../../utils/apiConnectorUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import {deleteAssetFile, uploadAssetFile} from '../../utils/assetFileUtils';
import {lastUsedModelStorageKey} from '../../utils/copilotUtils';
import {deleteProjectViaApi} from '../../utils/deploymentUtils';
import {uniqueName} from '../../utils/getRandomString';
import {apiGreeterWorkflow, webhookGreeterWorkflow} from '../../utils/greeterWorkflows';
import {waitForJobStatus} from '../../utils/jobUtils';
import {
    createA2aServer,
    createApiCollection,
    createApiCollectionEndpoint,
    createDataTable,
    createWorkspaceMcpServer,
    deleteA2aServerQuietly,
    deleteApiCollectionQuietly,
    deleteWorkspaceMcpServerQuietly,
    dropDataTableQuietly,
    insertDataTableRow,
} from '../../utils/promotionUtils';
import {
    SCRIPTED_MODEL_SELECTION,
    SCRIPTED_PROVIDER_CATALOG,
    type ScriptedHubModelI,
    pointOllamaAt,
    startScriptedHubModel,
} from '../../utils/scriptedHubModel';

const test = mergeTests(loginTest(), projectTest, workflowDeploymentTest, aiHubChatsTest);

test.describe('Resources in the AI Hub panel', () => {
    let aiHubPage: AiHubPage;
    let cleanups: Array<() => Promise<unknown>>;
    let model: ScriptedHubModelI;

    const openTab = async (toolName: string, toolArguments: {name: string} & Record<string, unknown>) => {
        model.callTools({arguments: toolArguments, name: toolName});

        await aiHubPage.sendAndWaitForTurnEnd(`Open ${toolArguments.name}`, 60000);

        await expect(aiHubPage.runErrors).toHaveCount(0);
        await expect(aiHubPage.resourceTab(toolArguments.name)).toBeVisible();
    };

    test.beforeEach(async ({authenticatedPage: page, deployer}) => {
        test.setTimeout(600000);

        cleanups = [];
        model = await startScriptedHubModel();

        cleanups.push(model.close);

        cleanups.push(await pointOllamaAt(page, model.baseUrl, await readAppEnvironmentId(page)));

        await prepareAiHub(page, {
            defaultModel: SCRIPTED_MODEL_SELECTION,
            providerCatalog: SCRIPTED_PROVIDER_CATALOG,
        });

        await page.evaluate(
            ({model: storedModel, storageKey}) => window.localStorage.setItem(storageKey, JSON.stringify(storedModel)),
            {model: SCRIPTED_MODEL_SELECTION, storageKey: lastUsedModelStorageKey(deployer.workspaceId)}
        );

        aiHubPage = new AiHubPage(page);
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup().catch((error) => console.warn('Failed to clean up after the test:', error));
        }
    });

    test('opens a project, its deployment, an execution and an API collection', async ({
        authenticatedPage: page,
        deployer,
        project,
    }) => {
        const apiWorkflowLabel = uniqueName('Answer ');
        const webhookWorkflowLabel = uniqueName('Greet ');

        const deployedProject = await deployer.deploy([
            webhookGreeterWorkflow(webhookWorkflowLabel),
            apiGreeterWorkflow(apiWorkflowLabel),
        ]);

        const startedJob = await deployer.triggerWebhookAndWaitForJob(deployedProject, {}, webhookWorkflowLabel);

        await waitForJobStatus(page, startedJob.id, 'COMPLETED');

        const apiCollectionId = await createApiCollection({
            name: uniqueName('Collection '),
            page,
            projectId: project.id,
            projectVersion: 1,
            workspaceId: deployer.workspaceId,
        });

        cleanups.push(() => deleteApiCollectionQuietly(page, apiCollectionId));

        await createApiCollectionEndpoint(page, apiCollectionId, {
            name: 'Read the greeting',
            path: 'greeting',
            workflowUuid: deployedProject.workflows.find((workflow) => workflow.label === apiWorkflowLabel)!
                .workflowUuid,
        });

        await aiHubPage.goto();

        await openTab('openProjectTab', {name: 'Project tab', projectId: Number(project.id)});

        await expect(aiHubPage.resourcePanel).toContainText(project.name);
        await expect(aiHubPage.resourcePanel).toContainText(webhookWorkflowLabel);

        await openTab('openProjectDeploymentTab', {
            name: 'Deployment tab',
            projectDeploymentId: deployedProject.deploymentId,
        });

        await expect(aiHubPage.resourcePanel).toContainText(/completed/i);
        await expect(aiHubPage.resourcePanel).toContainText(webhookWorkflowLabel);

        await openTab('openWorkflowExecutionTab', {name: 'Execution tab', workflowExecutionId: Number(startedJob.id)});

        await expect(aiHubPage.resourcePanel).toContainText('1 task executed');
        await expect(aiHubPage.resourcePanel).toContainText('Greeting');

        await openTab('openApiCollectionTab', {apiCollectionId, name: 'Collection tab'});

        await expect(aiHubPage.resourcePanel).toContainText('Read the greeting');
    });

    test('opens servers, a knowledge base and a file', async ({authenticatedPage: page, deployer}) => {
        const {workspaceId} = deployer;

        const mcpServerName = uniqueName('MCP ');
        const mcpServerId = await createWorkspaceMcpServer(page, workspaceId, mcpServerName);

        cleanups.push(() => deleteWorkspaceMcpServerQuietly(page, mcpServerId));

        const a2aServerName = uniqueName('A2A ');
        const a2aServerId = await createA2aServer(page, workspaceId, a2aServerName);

        cleanups.push(() => deleteA2aServerQuietly(page, a2aServerId));

        const knowledgeBaseName = uniqueName('Handbook ');
        const knowledgeBaseId = await createKnowledgeBaseThroughApi(page, {
            environmentId: DEVELOPMENT_ENVIRONMENT_ID,
            name: knowledgeBaseName,
            workspaceId,
        });

        cleanups.push(() => deleteKnowledgeBaseThroughApi(page, knowledgeBaseId));

        const assetFileId = await uploadAssetFile(page, workspaceId, {
            content: '# Launch notes',
            name: `${uniqueName('notes-')}.md`,
        });

        cleanups.push(() => deleteAssetFile(page, assetFileId));

        await aiHubPage.goto();

        await openTab('openMcpServerTab', {mcpServerId: Number(mcpServerId), name: 'MCP tab'});

        await expect(aiHubPage.resourcePanel).toContainText('No components added to this server.');

        await openTab('openA2aServerTab', {a2aServerId: Number(a2aServerId), name: 'A2A tab'});

        await expect(aiHubPage.resourcePanel).toContainText('Workflow Skills');

        await openTab('openKnowledgeBaseTab', {knowledgeBaseId: Number(knowledgeBaseId), name: 'Knowledge tab'});

        await expect(aiHubPage.resourcePanel).toContainText(knowledgeBaseName);

        await openTab('openFileTab', {assetFileId, name: 'File tab'});

        await expect(aiHubPage.resourcePanel.getByRole('heading', {name: 'Launch notes'})).toBeVisible();
    });

    test('opens an AI agent, a code workflow and a custom component', async ({
        authenticatedPage: page,
        deployer,
        project,
    }) => {
        const {workspaceId} = deployer;

        const aiAgentId = await createAiAgentThroughApi(page, {projectId: project.id, title: 'Adder', workspaceId});

        const codeWorkflowName = uniqueName('code_');

        const {createCodeWorkflow: codeWorkflowProjectId} = await postGraphQl<{createCodeWorkflow: string}>(
            page,
            'mutation createCodeWorkflow($workspaceId: ID!, $name: String!) { createCodeWorkflow(workspaceId: $workspaceId, name: $name, language: JAVASCRIPT) }',
            {name: codeWorkflowName, workspaceId: String(workspaceId)}
        );

        cleanups.push(() => deleteProjectViaApi(page, codeWorkflowProjectId));

        const customComponentName = uniqueName('custom');

        const {createCustomComponent: customComponent} = await postGraphQl<{createCustomComponent: {id: string}}>(
            page,
            'mutation createCustomComponent($name: String!) { createCustomComponent(name: $name, language: JAVASCRIPT) { id } }',
            {name: customComponentName}
        );

        cleanups.push(() =>
            postGraphQl(page, 'mutation deleteCustomComponent($id: ID!) { deleteCustomComponent(id: $id) }', {
                id: customComponent.id,
            })
        );

        await aiHubPage.goto();

        await openTab('openAiAgentTab', {aiAgentId: Number(aiAgentId), name: 'Agent tab'});

        await expect(aiHubPage.resourcePanel.getByRole('button', {name: 'Test'})).toBeVisible();

        await openTab('openCodeWorkflowTab', {
            language: 'JAVASCRIPT',
            name: 'Code tab',
            projectId: Number(codeWorkflowProjectId),
        });

        await expect(aiHubPage.resourcePanel).toContainText(codeWorkflowName, {timeout: 30000});

        await openTab('openCustomComponentTab', {customComponentId: Number(customComponent.id), name: 'Component tab'});

        await expect(aiHubPage.resourcePanel).toContainText(customComponentName, {timeout: 30000});
    });

    test('opens an API connector and an agent rule', async ({authenticatedPage: page, deployer}) => {
        const apiConnectorName = uniqueName('connector');
        const apiConnectorId = await importApiConnector(page, apiConnectorName);

        cleanups.push(() => deleteApiConnector(page, apiConnectorId));

        const ruleCondition = `amount > ${Math.floor(Math.random() * 1_000_000_000)}`;

        const agentRule = await saveAgentRule(page, {
            condition: ruleCondition,
            ruleAction: 'TAG',
            workspaceId: String(deployer.workspaceId),
        });

        cleanups.push(() => deleteAgentRule(page, agentRule.id));

        await aiHubPage.goto();

        await openTab('openApiConnectorTab', {apiConnectorId: Number(apiConnectorId), name: 'Connector tab'});

        await expect(aiHubPage.resourcePanel).toContainText('/orders');

        await openTab('openComponentRuleTab', {componentRuleId: Number(agentRule.id), name: 'Rule tab'});

        await expect(aiHubPage.resourcePanel).toContainText(ruleCondition);
    });

    test('opens the resources picked from the panel', async ({authenticatedPage: page, deployer}) => {
        const {workspaceId} = deployer;

        const fileName = `${uniqueName('notes-')}.md`;

        const assetFileId = await uploadAssetFile(page, workspaceId, {content: '# Picked notes', name: fileName});

        cleanups.push(() => deleteAssetFile(page, assetFileId));

        const tableName = uniqueName('cities_');
        const dataTableId = await createDataTable(page, workspaceId, tableName, [{name: 'city', type: 'STRING'}]);

        cleanups.push(() => dropDataTableQuietly(page, DEVELOPMENT_ENVIRONMENT_ID, dataTableId));

        await insertDataTableRow(page, DEVELOPMENT_ENVIRONMENT_ID, dataTableId, {city: 'Zagreb'});

        await aiHubPage.goto();

        await aiHubPage.sendAndWaitForTurnEnd('Hello', 60000);

        await page.getByRole('button', {name: 'Open resource panel'}).click();

        await aiHubPage.pickResource(fileName);

        await expect(aiHubPage.resourcePanel.getByRole('heading', {name: 'Picked notes'})).toBeVisible();

        await aiHubPage.pickResource(tableName);

        await expect(aiHubPage.resourcePanel).toContainText('Zagreb');
    });
});
