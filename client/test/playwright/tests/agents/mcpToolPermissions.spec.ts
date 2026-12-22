import {type Page, expect} from '@playwright/test';

import {loginTest} from '../../fixtures';
import {AiAgentPage} from '../../pages/aiAgentPage';
import {ApprovalFormPage} from '../../pages/approvalFormPage';
import {ApprovalTasksPage} from '../../pages/approvalTasksPage';
import {WorkflowPage} from '../../pages/workflowPage';
import {
    addAiAgentElementThroughApi,
    createAiAgentThroughApi,
    findAiAgentTool,
    readAiAgent,
} from '../../utils/aiAgentUtils';
import {DEVELOPMENT_ENVIRONMENT_ID, graphqlData} from '../../utils/apiUtils';
import {buildApprovalGate, buildApprovalTaskChannel} from '../../utils/approvalGateWorkflowDefinitions';
import {waitForAppWorkspaceId} from '../../utils/copilotUtils';
import {
    createConnection,
    createProjectViaApi,
    deleteConnection,
    deleteDeployment,
    deleteProjectViaApi,
    deployProject,
    getProjectWorkflow,
    importWorkflowDefinition,
} from '../../utils/deploymentUtils';
import getRandomString from '../../utils/getRandomString';
import {getTaskOutput, postWebhook, waitForJobStatus, waitForNewProjectJob} from '../../utils/jobUtils';
import {CATALOG_ENTRIES, mockCatalog, setCatalogFlag} from '../../utils/mcpServerCatalogUtils';
import {
    READ_TOOL_NAME,
    type ScriptedMcpServerI,
    WRITE_TOOL_NAME,
    startScriptedMcpServer,
} from '../../utils/scriptedMcpServer';
import {SCRIPTED_MODEL_NAME, type ScriptedModelI, startScriptedModel} from '../../utils/scriptedModel';
import {getWorkflowDefinition} from '../../utils/workflowUtils';

const test = loginTest();

const PROMPT = 'Use the tool';

const WRITE_TOOL_ARGUMENTS = {title: 'Notes'};

const PERMISSIONS = {
    knownReadOnlyTools: [READ_TOOL_NAME],
    readOnlyToolsPermission: 'allow',
    toolFilterType: 'permissions',
    writeToolsPermission: 'ask',
};

const buildMcpElement = (parameters: Record<string, unknown>) => ({
    label: 'MCP Client',
    name: 'mcpClient_1',
    parameters,
    type: 'mcpClient/v1/mcpTools',
});

const buildAgentWorkflow = (tools: Record<string, unknown>[]) => ({
    label: 'Canvas agent',
    tasks: [
        {
            clusterElements: {
                model: {name: 'model_1', parameters: {model: SCRIPTED_MODEL_NAME}, type: 'ollama/v1/model'},
                tools,
            },
            label: 'AI Agent',
            name: 'aiAgent_1',
            parameters: {format: 'SIMPLE', response: {responseFormat: 'TEXT'}, userPrompt: PROMPT},
            type: 'aiAgent/v1/chat',
        },
    ],
    triggers: [{name: 'trigger_1', parameters: {}, type: 'webhook/v1/autoRespondWithHTTP200'}],
});

async function approveToolCall(page: Page, taskTitle: string | RegExp, marker: string): Promise<void> {
    const approvalFormPage = new ApprovalFormPage(page);
    const approvalTasksPage = new ApprovalTasksPage(page);

    await approvalTasksPage.goto();

    const approvalTaskCard = page
        .getByRole('button')
        .filter({has: page.getByRole('heading', {level: 3, name: taskTitle}), hasText: marker});

    await expect(async () => {
        await page.reload();

        await expect(approvalTaskCard).toBeVisible({timeout: 5000});
    }).toPass({timeout: 60000});

    await approvalTaskCard.click();

    await approvalFormPage.approveButton.click();

    await expect(approvalTaskCard).toBeHidden();
}

test.describe('Tool permissions of an MCP server (#7805)', () => {
    let connectionIds: number[];
    let deploymentIds: number[];
    let marker: string;
    let mcpConnectionId: number;
    let mcpServer: ScriptedMcpServerI;
    let models: ScriptedModelI[];
    let projectId: string;
    let workspaceId: number;

    const createModelConnection = async (page: Page, toolName: string): Promise<number> => {
        const model = await startScriptedModel({
            arguments: toolName === WRITE_TOOL_NAME ? {...WRITE_TOOL_ARGUMENTS, title: marker} : {},
            name: toolName,
        });

        models.push(model);

        const connectionId = await createConnection(page, workspaceId, 'ollama', {url: model.baseUrl});

        connectionIds.push(connectionId);

        return connectionId;
    };

    const runDeployed = async (page: Page, workflowLabel: string, modelConnectionId: number) => {
        const deployedProject = await deployProject({
            connectionIdResolver: async () => modelConnectionId,
            connectionIds: {mcpClient: mcpConnectionId, ollama: modelConnectionId},
            page,
            projectId,
        });

        deploymentIds.push(deployedProject.deploymentId);

        const workflow = deployedProject.workflows.find(({label}) => label === workflowLabel)!;

        await postWebhook(page.request, workflow.webhookUrl, {});

        return waitForNewProjectJob({knownJobIds: [], page, projectId, workspaceId});
    };

    const createCalledAgent = async (
        page: Page,
        toolName: string,
        parameters: Record<string, unknown>
    ): Promise<number> => {
        const modelConnectionId = await createModelConnection(page, toolName);

        const aiAgentId = await createAiAgentThroughApi(page, {projectId, title: `Agent ${marker}`, workspaceId});

        await addAiAgentElementThroughApi(page, {
            aiAgentId,
            connectionId: modelConnectionId,
            kind: 'MODEL',
            parameters: {model: SCRIPTED_MODEL_NAME, provider: 'ollama'},
        });

        await addAiAgentElementThroughApi(page, {
            aiAgentId,
            connectionId: mcpConnectionId,
            kind: 'TOOL',
            parameters: {actionName: 'mcpTools', componentName: 'mcpClient', componentVersion: 1, parameters},
        });

        const aiAgent = await readAiAgent(page, aiAgentId);

        await importWorkflowDefinition(page, projectId, {
            label: 'Caller',
            tasks: [
                {
                    name: 'callAiAgent_1',
                    parameters: {agentUuid: aiAgent.uuid, message: PROMPT},
                    type: 'callAiAgent/v1',
                },
            ],
            triggers: [{name: 'trigger_1', parameters: {}, type: 'webhook/v1/autoRespondWithHTTP200'}],
        });

        return modelConnectionId;
    };

    test.beforeEach(async ({authenticatedPage: page}) => {
        test.setTimeout(240000);

        connectionIds = [];
        deploymentIds = [];
        marker = getRandomString();
        models = [];
        mcpServer = await startScriptedMcpServer();

        const workspaceIdPromise = waitForAppWorkspaceId(page);

        await page.goto('/automation/projects');

        workspaceId = await workspaceIdPromise;
        projectId = await createProjectViaApi(page, workspaceId, `mcp_permissions_${marker}`);

        mcpConnectionId = await createConnection(
            page,
            workspaceId,
            'mcpClient',
            {url: mcpServer.url},
            `Pages ${marker}`
        );

        connectionIds.push(mcpConnectionId);
    });

    test.afterEach(async ({authenticatedPage: page}) => {
        await page.unrouteAll({behavior: 'ignoreErrors'});

        for (const deploymentId of deploymentIds) {
            await deleteDeployment(page, deploymentId);
        }

        await deleteProjectViaApi(page, projectId);

        for (const connectionId of connectionIds) {
            await deleteConnection(page, connectionId);
        }

        await mcpServer.close();

        for (const model of models) {
            await model.close();
        }
    });

    test('a server added to an agent allows reads and asks for writes', async ({authenticatedPage: page}) => {
        const aiAgentId = await createAiAgentThroughApi(page, {
            projectId,
            title: `Agent ${marker}`,
            workspaceId,
        });

        await setCatalogFlag(page, true);
        await mockCatalog(page, CATALOG_ENTRIES);

        const aiAgentPage = new AiAgentPage(page);

        await aiAgentPage.goto(projectId, aiAgentId);

        const dialog = await aiAgentPage.openMcpServers();

        await dialog.getByText('Custom MCP server', {exact: true}).click();

        await dialog.getByRole('tabpanel', {name: 'Connection'}).getByRole('combobox').click();
        await page.getByRole('option', {name: `Pages ${marker}`}).click();

        await dialog.getByRole('tab', {name: 'Properties'}).click();

        await expect(dialog.getByText('Create page')).toBeVisible({timeout: 30000});
        await expect(dialog.getByRole('combobox', {name: 'Read-only tools'})).toHaveText('Allow');
        await expect(dialog.getByRole('combobox', {name: 'Create page'})).toHaveText('Ask first');

        await dialog.getByRole('button', {exact: true, name: 'Add'}).click();

        await expect(dialog).toBeHidden();

        await page.reload();

        const toolRow = page.getByRole('listitem', {name: `Pages ${marker}`});

        await expect(toolRow).toContainText('Read-only: Allow, Write: Ask first', {timeout: 30000});

        const tool = findAiAgentTool(await readAiAgent(page, aiAgentId), 'mcpClient');

        expect(tool?.parameters?.parameters).toMatchObject({
            knownReadOnlyTools: [READ_TOOL_NAME],
            toolFilterType: 'permissions',
        });
    });

    test('a deployed agent asks before it runs an Ask first tool', async ({authenticatedPage: page}) => {
        const modelConnectionId = await createCalledAgent(page, WRITE_TOOL_NAME, PERMISSIONS);

        const jobId = await runDeployed(page, 'Caller', modelConnectionId);

        await approveToolCall(page, new RegExp(WRITE_TOOL_NAME), marker);

        await waitForJobStatus(page, jobId, 'COMPLETED');

        expect(mcpServer.countToolCalls(WRITE_TOOL_NAME)).toBe(1);
        expect(JSON.stringify(await getTaskOutput(page, jobId, 'callAiAgent_1'))).toContain('create_page done');
    });

    test('a deployed agent runs an allowed tool without asking', async ({authenticatedPage: page}) => {
        const modelConnectionId = await createCalledAgent(page, READ_TOOL_NAME, PERMISSIONS);

        const jobId = await runDeployed(page, 'Caller', modelConnectionId);

        await waitForJobStatus(page, jobId, 'COMPLETED');

        expect(mcpServer.countToolCalls(READ_TOOL_NAME)).toBe(1);
    });

    test('a deployed agent is not offered a blocked tool', async ({authenticatedPage: page}) => {
        const modelConnectionId = await createCalledAgent(page, WRITE_TOOL_NAME, {
            ...PERMISSIONS,
            toolPermissions: {[WRITE_TOOL_NAME]: 'block'},
        });

        const jobId = await runDeployed(page, 'Caller', modelConnectionId);

        await waitForJobStatus(page, jobId, 'COMPLETED');

        expect(mcpServer.countToolCalls(WRITE_TOOL_NAME)).toBe(0);
        expect(JSON.stringify(await getTaskOutput(page, jobId, 'callAiAgent_1'))).toContain('I heard');
    });

    test('an MCP Client on the canvas gets an approval gate for Ask first', async ({authenticatedPage: page}) => {
        await importWorkflowDefinition(
            page,
            projectId,
            buildAgentWorkflow([buildMcpElement({...PERMISSIONS, writeToolsPermission: 'block'})])
        );

        const {id, projectWorkflowId} = await getProjectWorkflow(page, projectId, 'Canvas agent');

        await graphqlData(
            page,
            `mutation saveClusterElementTestConfigurationConnection($workflowId: String!, $connectionId: Long!, $environmentId: Long!) {
                saveClusterElementTestConfigurationConnection(
                    workflowId: $workflowId
                    workflowNodeName: "aiAgent_1"
                    clusterElementType: "TOOLS"
                    clusterElementWorkflowNodeName: "mcpClient_1"
                    workflowConnectionKey: "mcpClient_1"
                    connectionId: $connectionId
                    environmentId: $environmentId
                )
            }`,
            {connectionId: mcpConnectionId, environmentId: DEVELOPMENT_ENVIRONMENT_ID, workflowId: id}
        );

        const workflowPage = new WorkflowPage(page);

        await workflowPage.goToWorkflowEditor(projectId, String(projectWorkflowId));

        const openPermissions = async () => {
            await page.getByLabel('mcpClient_1 node', {exact: true}).click();
            await page.getByRole('button', {exact: true, name: 'Properties'}).click();
            await expect(page.getByText('Create page', {exact: true})).toBeVisible({timeout: 30000});
        };

        await openPermissions();

        await page.getByRole('combobox', {name: 'Write and delete tools'}).click();
        await page.getByRole('option', {name: 'Ask first'}).click();
        await page.getByRole('button', {name: 'Add approval gate'}).click();

        await expect(page.getByLabel('aiAgentUtils_1 node', {exact: true})).toBeVisible();
        await expect(page.getByRole('button', {name: 'Add approval gate'})).toBeHidden();

        const workflowDefinition = await getWorkflowDefinition(page, String(projectWorkflowId));

        expect(JSON.parse(JSON.stringify(workflowDefinition)).tasks[0].clusterElements.tools).toMatchObject([
            {
                clusterElements: {
                    tools: [{name: 'mcpClient_1', parameters: {...PERMISSIONS, writeToolsPermission: 'ask'}}],
                },
                name: 'aiAgentUtils_1',
                type: 'aiAgentUtils/v1/approvalToolGate',
            },
        ]);

        await page.reload();
        await workflowPage.waitForCanvasReady();
        await openPermissions();

        await expect(page.getByRole('combobox', {name: 'Create page'})).toHaveText('Ask first');

        const gateBox = await page.getByLabel('aiAgentUtils_1 node', {exact: true}).boundingBox();
        const elementBox = await page.getByLabel('mcpClient_1 node', {exact: true}).boundingBox();

        expect(elementBox!.y).toBeGreaterThanOrEqual(gateBox!.y + gateBox!.height);
    });

    for (const {asks, name, parameters, toolName} of [
        {asks: true, name: 'an Ask first tool', parameters: PERMISSIONS, toolName: WRITE_TOOL_NAME},
        {asks: false, name: 'an allowed tool', parameters: PERMISSIONS, toolName: READ_TOOL_NAME},
        {
            asks: true,
            name: 'a read tool of a legacy element',
            parameters: {toolFilterType: 'all'},
            toolName: READ_TOOL_NAME,
        },
    ]) {
        test(`a deployed workflow ${asks ? 'asks before' : 'does not ask for'} ${name} in a gate`, async ({
            authenticatedPage: page,
        }) => {
            const gateName = `Gate ${marker}`;

            await importWorkflowDefinition(
                page,
                projectId,
                buildAgentWorkflow([
                    buildApprovalGate({
                        approvalChannels: [buildApprovalTaskChannel()],
                        label: 'Approval gate',
                        name: gateName,
                        tools: [buildMcpElement(parameters)],
                    }),
                ])
            );

            const jobId = await runDeployed(page, 'Canvas agent', await createModelConnection(page, toolName));

            if (asks) {
                await approveToolCall(page, new RegExp(gateName), marker);
            }

            await waitForJobStatus(page, jobId, 'COMPLETED');

            expect(mcpServer.countToolCalls(toolName)).toBe(1);
        });
    }
});
