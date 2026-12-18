import {expect, mergeTests} from '@playwright/test';

import {aiHubChatsTest, dataSyncTest, loginTest, projectTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {DataSyncPage} from '../../pages/dataSyncPage';
import {prepareAiHub, readAppEnvironmentId} from '../../utils/aiHubUtils';
import {lastUsedModelStorageKey} from '../../utils/copilotUtils';
import {executeSql, queryRows} from '../../utils/databaseUtils';
import {
    SCRIPTED_MODEL_SELECTION,
    SCRIPTED_PROVIDER_CATALOG,
    type ScriptedHubModelI,
    TOOL_SEARCH_TOOL_NAME,
    pointOllamaAt,
    startScriptedHubModel,
} from '../../utils/scriptedHubModel';
import {type ScriptedToolCallI} from '../../utils/scriptedModel';

const test = mergeTests(loginTest(), projectTest, dataSyncTest, aiHubChatsTest);

const DATA_SYNC_READ_TOOL_NAMES = ['getDataSync', 'listDataSyncFields', 'listDataSyncs', 'searchDataSyncOperations'];

const DATA_SYNC_WRITE_TOOL_NAMES = [
    'createDataSync',
    'deleteDataSync',
    'runDataSyncDeployment',
    'setDataSyncElement',
    'setDataSyncMapping',
    'setDataSyncTrigger',
    'updateDataSync',
    'updateDataSyncElement',
];

const toolCall = (name: string, toolArguments: Record<string, unknown>): ScriptedToolCallI => ({
    arguments: toolArguments,
    name,
});

test.describe('Data Sync from the AI Hub with a scripted model', () => {
    let model: ScriptedHubModelI;
    let cleanups: Array<() => Promise<void>> = [];

    test.beforeEach(async ({authenticatedPage: page, dataSyncs}) => {
        test.setTimeout(600000);

        await expect(page).not.toHaveURL(/login/);

        await executeSql(
            `CREATE TABLE ${dataSyncs.schema}.contacts (full_name TEXT, email TEXT);
             CREATE TABLE ${dataSyncs.schema}.people (name TEXT, mail TEXT);
             INSERT INTO ${dataSyncs.schema}.contacts VALUES ('Ana', 'ana@example.com')`
        );

        model = await startScriptedHubModel();

        cleanups.push(model.close);

        cleanups.push(await pointOllamaAt(page, model.baseUrl, await readAppEnvironmentId(page)));
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        cleanups = [];
    });

    test('builds, deploys, runs and deletes a Data Sync, with an approval where one is needed', async ({
        authenticatedPage: page,
        dataSyncs,
        project,
    }) => {
        await prepareAiHub(page, {
            defaultModel: SCRIPTED_MODEL_SELECTION,
            providerCatalog: SCRIPTED_PROVIDER_CATALOG,
        });

        const aiHubPage = new AiHubPage(page);
        const dataSyncPage = new DataSyncPage(page);

        const allowButton = page.getByRole('button', {exact: true, name: 'Allow'});
        const denyButton = page.getByRole('button', {exact: true, name: 'Deny'});

        let turnNumber = 0;

        const send = async (...toolCalls: ScriptedToolCallI[]) => {
            model.callTools(...toolCalls);

            turnNumber += 1;

            await aiHubPage.sendAndWaitForTurnEnd(`Request ${turnNumber}`, 60000);

            await expect(aiHubPage.runErrors).toHaveCount(0);
        };

        const runTools = async (...toolCalls: ScriptedToolCallI[]) => {
            await send(...toolCalls);

            return JSON.parse(model.lastMessage());
        };

        const requestApproval = async (name: string, toolArguments: Record<string, unknown>) => {
            await send(toolCall(name, toolArguments));

            await expect(allowButton).toBeVisible();
        };

        const runApprovedTool = async (name: string, toolArguments: Record<string, unknown>) => {
            await requestApproval(name, toolArguments);

            await allowButton.click();

            await expect.poll(() => model.lastMessage(), {timeout: 30000}).toContain(`Tool: ${name}`);

            const message = model.lastMessage();

            expect(message).toContain('approved and executed');

            await aiHubPage.waitForTurnEnd(60000);

            return JSON.parse(message.slice(message.indexOf('{'), message.lastIndexOf('}') + 1));
        };

        const readPeople = () => queryRows(`SELECT name, mail FROM ${dataSyncs.schema}.people`);

        const projectId = Number(project.id);

        await page.evaluate(
            ({model: storedModel, storageKey}) => window.localStorage.setItem(storageKey, JSON.stringify(storedModel)),
            {model: SCRIPTED_MODEL_SELECTION, storageKey: lastUsedModelStorageKey(dataSyncs.workspaceId)}
        );

        await aiHubPage.goto();

        await aiHubPage.setBuildMode(true);

        const {id: dataSyncId} = await runTools(toolCall('createDataSync', {projectId, title: 'Hub sync'}));

        await runTools(toolCall('openDataSyncTab', {dataSyncId, name: 'Hub sync'}));

        await expect(dataSyncPage.nextButton).toBeVisible({timeout: 30000});

        const side = {
            componentName: 'postgresql',
            componentVersion: 1,
            connectionId: dataSyncs.connection.id,
            dataSyncId,
        };

        const dataSync = await runTools(
            toolCall('setDataSyncElement', {
                ...side,
                kind: 'SOURCE',
                operationName: 'reader',
                parameters: {schema: dataSyncs.schema, table: 'contacts'},
            }),
            toolCall('setDataSyncElement', {
                ...side,
                kind: 'DESTINATION',
                operationName: 'writer',
                parameters: {
                    columns: [
                        {name: 'name', type: 'STRING'},
                        {name: 'mail', type: 'STRING'},
                    ],
                    schema: dataSyncs.schema,
                    table: 'people',
                },
            }),
            toolCall('setDataSyncMapping', {
                dataSyncId,
                mappings: [
                    {destinationField: 'name', sourceField: 'full_name'},
                    {destinationField: 'mail', sourceField: 'email'},
                ],
            }),
            toolCall('setDataSyncTrigger', {dataSyncId, expression: '0 9 ? * MON-FRI', triggerType: 'SCHEDULE'}),
            toolCall('getDataSync', {dataSyncId})
        );

        expect(dataSync.elements).toHaveLength(3);
        expect(dataSync.triggerParameters).toEqual({expression: '0 9 ? * MON-FRI', timezone: 'UTC'});

        await expect(page.getByRole('textbox', {name: 'Cron expression'})).toHaveValue('0 9 ? * MON-FRI');
        await expect(page.getByRole('combobox', {name: 'Timezone'})).toHaveText('UTC');

        await runApprovedTool('publishProject', {projectId});

        const {projectDeploymentId} = await runApprovedTool('createProjectDeployment', {
            environment: 'DEVELOPMENT',
            projectId,
            projectVersion: 1,
        });

        const {name, workflows} = await runTools(toolCall('getProjectDeployment', {projectDeploymentId}));

        expect(name).toBe(project.name);

        await runApprovedTool('updateProjectDeploymentWorkflow', {
            connections: ['source_1', 'destination_1'].map((workflowConnectionKey) => ({
                connectionId: dataSyncs.connection.id,
                workflowConnectionKey,
                workflowNodeName: 'dataStream_1',
            })),
            enabled: true,
            projectDeploymentId,
            workflowId: workflows[0].workflowId,
        });

        await runApprovedTool('toggleProjectDeployment', {enabled: true, projectDeploymentId});

        await requestApproval('runDataSyncDeployment', {dataSyncId, projectDeploymentId});

        await denyButton.click();

        await expect.poll(() => model.lastMessage(), {timeout: 30000}).toContain('rejected');

        await aiHubPage.waitForTurnEnd(60000);

        expect(await readPeople()).toEqual([]);

        await runApprovedTool('runDataSyncDeployment', {dataSyncId, projectDeploymentId});

        await expect.poll(readPeople, {timeout: 30000}).toEqual([{mail: 'ana@example.com', name: 'Ana'}]);

        const refusedDelete = await runApprovedTool('deleteDataSync', {dataSyncId});

        expect(refusedDelete.error).toContain('cannot be deleted while it is enabled in a deployment');

        await runApprovedTool('deleteProjectDeployment', {projectDeploymentId});
        await runApprovedTool('deleteDataSync', {dataSyncId});

        await expect(page.getByText('This data sync no longer exists. It may have been deleted.')).toBeVisible({
            timeout: 3000,
        });

        await aiHubPage.setBuildMode(false);

        expect(await runTools(toolCall('listDataSyncs', {}))).not.toContainEqual(
            expect.objectContaining({id: dataSyncId})
        );

        const findAvailableTools = async (toolNames: string[]) => {
            const offeredToolNames = model.offeredToolNames();

            if (!offeredToolNames.includes(TOOL_SEARCH_TOOL_NAME)) {
                return toolNames.filter((toolName) => offeredToolNames.includes(toolName));
            }

            const foundToolNames: string[] = await runTools(
                toolCall(TOOL_SEARCH_TOOL_NAME, {maxResults: toolNames.length, query: toolNames.join(' ')})
            );

            return toolNames.filter((toolName) => foundToolNames.includes(toolName));
        };

        expect(await findAvailableTools(DATA_SYNC_READ_TOOL_NAMES)).toEqual(DATA_SYNC_READ_TOOL_NAMES);
        expect(await findAvailableTools(DATA_SYNC_WRITE_TOOL_NAMES)).toEqual([]);
    });

    test('goes on with the turn after the model calls a tool that does not exist', async ({
        authenticatedPage: page,
        dataSyncs,
    }) => {
        await prepareAiHub(page, {
            defaultModel: SCRIPTED_MODEL_SELECTION,
            providerCatalog: SCRIPTED_PROVIDER_CATALOG,
        });

        await page.evaluate(
            ({model: storedModel, storageKey}) => window.localStorage.setItem(storageKey, JSON.stringify(storedModel)),
            {model: SCRIPTED_MODEL_SELECTION, storageKey: lastUsedModelStorageKey(dataSyncs.workspaceId)}
        );

        const aiHubPage = new AiHubPage(page);

        await aiHubPage.goto();

        model.callTools(toolCall('orderPizza', {}), toolCall('listDataSyncs', {}));

        await aiHubPage.sendAndWaitForTurnEnd('Order a pizza, then list my data syncs', 60000);

        await expect(aiHubPage.runErrors).toHaveCount(0);
        await expect(aiHubPage.assistantMessages.last()).toContainText('Done.');

        const [unknownToolResult, listedDataSyncs] = model.toolResults();

        expect(unknownToolResult).toContain('No ToolCallback found for tool name: orderPizza');
        expect(JSON.parse(listedDataSyncs)).toBeInstanceOf(Array);
    });
});
