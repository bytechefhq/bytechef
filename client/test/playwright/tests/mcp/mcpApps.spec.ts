import {type FrameLocator, expect, mergeTests} from '@playwright/test';

import {loginTest, projectTest, workflowDeploymentTest} from '../../fixtures';
import {
    addAiAgentElementThroughApi,
    createAiAgentThroughApi,
    updateAiAgentInstructionsThroughApi,
} from '../../utils/aiAgentUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import {deleteAssetFile, uploadAssetFile} from '../../utils/assetFileUtils';
import {uniqueName} from '../../utils/getRandomString';
import {apiGreeterWorkflow, webhookGreeterWorkflow} from '../../utils/greeterWorkflows';
import {waitForJobStatus} from '../../utils/jobUtils';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';
import {renderMcpApp} from '../../utils/mcpAppHost';
import {type McpClient, type McpToolI, toolResultText} from '../../utils/mcpClient';
import {
    createApiCollection,
    createApiCollectionEndpoint,
    createDataTable,
    deleteApiCollectionQuietly,
    dropDataTableQuietly,
    insertDataTableRow,
} from '../../utils/promotionUtils';

const test = mergeTests(loginTest(), projectTest, workflowDeploymentTest);

test.describe('MCP Apps of the management MCP server', () => {
    let apiKeyName: string;
    let cleanups: Array<() => Promise<unknown>>;
    let mcpClient: McpClient;
    let scope: {environment: string; workspaceId: number};
    let showTool: (toolName: string, toolArguments: Record<string, unknown>) => Promise<FrameLocator>;
    let tools: McpToolI[];

    test.beforeEach(async ({authenticatedPage: page, context, deployer, project, request}) => {
        test.setTimeout(120000);

        cleanups = [];
        apiKeyName = `playwright_mcp_apps_${project.id}`;
        mcpClient = await connectManagementMcp(page, request, apiKeyName);
        scope = {environment: 'DEVELOPMENT', workspaceId: deployer.workspaceId};
        tools = await mcpClient.listTools();

        showTool = async (toolName, toolArguments) => {
            const resourceUri = tools.find((tool) => tool.name === toolName)?._meta?.ui?.resourceUri;

            expect(resourceUri, `${toolName} names its app`).toMatch(/^ui:\/\/bytechef\//);

            const servedResourceUris = await mcpClient.listResourceUris();

            test.skip(!servedResourceUris.includes(resourceUri!), 'The server was built without the MCP App bundles');

            const resource = await mcpClient.readResource(resourceUri!);

            expect(resource?.text, `${resourceUri} has content`).toBeTruthy();
            expect(resource!.mimeType).toContain('text/html');

            const toolResult = await mcpClient.callTool(toolName, toolArguments);

            readStructuredResult(toolResult);

            return renderMcpApp(await context.newPage(), resource!.text!, toolArguments, toolResult);
        };
    });

    test.afterEach(async ({page}) => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        await deleteAdminApiKey(page, apiKeyName);
    });

    test('shows a workflow and one of its executions', async ({authenticatedPage: page, deployer}) => {
        const workflowLabel = uniqueName('Greeter ');

        const deployedProject = await deployer.deploy([webhookGreeterWorkflow(workflowLabel)]);

        const workflowApp = await showTool('getWorkflow', {workflowId: deployedProject.workflows[0].workflowId});

        await expect(workflowApp.getByText('Webhook', {exact: true})).toBeVisible();
        await expect(workflowApp.getByText('Greeting', {exact: true})).toBeVisible();

        const startedJob = await deployer.triggerWebhookAndWaitForJob(deployedProject);

        await waitForJobStatus(page, startedJob.id, 'COMPLETED');

        const [workflowExecution] = readStructuredResult<Array<{id: number; workflowLabel: string}>>(
            await mcpClient.callTool('listWorkflowExecutions', {
                workflowId: deployedProject.workflows[0].workflowId,
                ...scope,
            })
        );

        expect(workflowExecution).toMatchObject({id: Number(startedJob.id), workflowLabel});

        const executionApp = await showTool('getWorkflowExecution', {
            workflowExecutionId: workflowExecution.id,
            ...scope,
        });

        await expect(executionApp.getByRole('heading', {level: 1})).toContainText(workflowLabel);
        await expect(executionApp.getByRole('heading', {name: 'Tasks (1)'})).toBeVisible();
        await expect(executionApp.getByRole('region', {name: 'Tasks'})).toContainText('Greeting');
    });

    test('shows an API collection', async ({authenticatedPage: page, deployer, project}) => {
        const workflowLabel = uniqueName('Greeter ');

        const {workflows} = await deployer.deploy([apiGreeterWorkflow(workflowLabel)]);

        const name = uniqueName('Collection ');

        const apiCollectionId = await createApiCollection({
            name,
            page,
            projectId: project.id,
            projectVersion: 1,
            workspaceId: deployer.workspaceId,
        });

        cleanups.push(() => deleteApiCollectionQuietly(page, apiCollectionId));

        await createApiCollectionEndpoint(page, apiCollectionId, {
            name: 'Read the greeting',
            path: 'greeting',
            workflowUuid: workflows[0].workflowUuid,
        });

        const apiCollectionApp = await showTool('getApiCollection', {apiCollectionId, ...scope});

        await expect(apiCollectionApp.getByRole('heading', {name})).toBeVisible();
        await expect(apiCollectionApp.getByText(project.name)).toBeVisible();
        await expect(apiCollectionApp.getByRole('table', {name: 'Endpoints'})).toContainText(workflowLabel);
    });

    test('shows an AI agent', async ({authenticatedPage: page, deployer, project}) => {
        const aiAgentId = await createAiAgentThroughApi(page, {
            projectId: project.id,
            title: 'Adder',
            workspaceId: deployer.workspaceId,
        });

        await updateAiAgentInstructionsThroughApi(page, {aiAgentId, instructions: 'Add the numbers you are given.'});

        await addAiAgentElementThroughApi(page, {
            aiAgentId,
            kind: 'MODEL',
            parameters: {model: 'scripted', provider: 'ollama'},
        });

        const aiAgentApp = await showTool('getAiAgent', {id: Number(aiAgentId)});

        await expect(aiAgentApp.getByRole('heading', {name: 'Adder'})).toBeVisible();
        await expect(aiAgentApp.getByText('ollama / scripted')).toBeVisible();
        await expect(aiAgentApp.getByText('Add the numbers you are given.')).toBeVisible();
    });

    test('shows the rows of a data table', async ({authenticatedPage: page, deployer}) => {
        const dataTableId = await createDataTable(page, deployer.workspaceId, uniqueName('mcp_app_'), [
            {name: 'city', type: 'STRING'},
        ]);

        cleanups.push(() => dropDataTableQuietly(page, DEVELOPMENT_ENVIRONMENT_ID, dataTableId));

        await insertDataTableRow(page, DEVELOPMENT_ENVIRONMENT_ID, dataTableId, {city: 'Zagreb'});

        const dataTableApp = await showTool('queryDataTable', {dataTableId, ...scope});

        await expect(dataTableApp.getByRole('columnheader', {name: 'city'})).toBeVisible();
        await expect(dataTableApp.getByRole('cell', {name: 'Zagreb'})).toBeVisible();
    });

    test('shows the content of a file', async ({authenticatedPage: page, deployer}) => {
        const name = `${uniqueName('notes-')}.md`;

        const assetFileId = await uploadAssetFile(page, deployer.workspaceId, {content: '# Launch notes', name});

        cleanups.push(() => deleteAssetFile(page, assetFileId));

        const files = readStructuredResult<Array<{id: number; name: string}>>(
            await mcpClient.callTool('listAssetFiles', scope)
        );

        const fileApp = await showTool('getAssetFileContent', {
            id: files.find((file) => file.name === name)?.id,
            ...scope,
        });

        await expect(fileApp.getByText(name)).toBeVisible();
        await expect(fileApp.getByText('# Launch notes')).toBeVisible();
    });

    test('shows the source of a code workflow', async ({deployer}) => {
        const name = uniqueName('code_');

        const createdCodeWorkflow = toolResultText(
            await mcpClient.callTool('createCodeWorkflow', {
                language: 'JAVASCRIPT',
                name,
                workspaceId: deployer.workspaceId,
            })
        );

        const projectId = Number(/project (\d+) /.exec(createdCodeWorkflow)?.[1]);

        cleanups.push(() => mcpClient.callTool('deleteProject', {projectId}));

        const codeWorkflowApp = await showTool('getCodeWorkflowSource', {
            projectId,
            workspaceId: deployer.workspaceId,
        });

        await expect(codeWorkflowApp.locator('pre')).toContainText(name);
    });

    test('shows the source of a custom component', async () => {
        const name = uniqueName('custom');

        const {id} = readStructuredResult<{id: number}>(
            await mcpClient.callTool('createCustomComponent', {language: 'JAVASCRIPT', name})
        );

        cleanups.push(() => mcpClient.callTool('deleteCustomComponent', {id}));

        const customComponentApp = await showTool('getCustomComponentSource', {id});

        await expect(customComponentApp.locator('pre')).toContainText(name);
    });
});
