import {type APIRequestContext, type Page, expect, mergeTests} from '@playwright/test';

import {type DataSyncHelperI, aiHubChatsTest, dataSyncTest, loginTest, projectTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {DataSyncPage} from '../../pages/dataSyncPage';
import {
    AI_HUB_CHAT_URL,
    type AgUiStubTurnType,
    completedTurn,
    stubAgUiRun,
    textMessage,
    toolCall,
} from '../../utils/agUiStreamStub';
import {prepareAiHub} from '../../utils/aiHubUtils';
import {
    type DataSyncI,
    configureDatabaseSync,
    createDatabaseConnection,
    getDataSyncElement,
} from '../../utils/dataSyncUtils';
import {executeSql} from '../../utils/databaseUtils';
import {deleteConnection} from '../../utils/deploymentUtils';
import {connectManagementMcp, deleteAdminApiKey} from '../../utils/managementMcpUtils';
import {toolResultText} from '../../utils/mcpClient';

const test = mergeTests(loginTest(), projectTest, dataSyncTest, aiHubChatsTest);

const apiKeyName = (dataSync: DataSyncI) => `playwright_chat_edits_${dataSync.id}`;

interface DataSyncChatI {
    dataSyncPage: DataSyncPage;
    runTool: (toolName: string, toolArguments?: Record<string, unknown>) => Promise<void>;
}

async function openDataSyncFromChat(
    page: Page,
    request: APIRequestContext,
    dataSync: DataSyncI
): Promise<DataSyncChatI> {
    const turns: AgUiStubTurnType[] = [
        completedTurn(
            toolCall(
                'openDataSyncTab',
                {dataSyncId: dataSync.id, name: dataSync.title},
                JSON.stringify({dataSyncId: dataSync.id, name: dataSync.title, opened: true})
            ),
            textMessage('It is open.')
        ),
    ];

    await prepareAiHub(page);

    await stubAgUiRun(page, AI_HUB_CHAT_URL, turns);

    const aiHubPage = new AiHubPage(page);
    const dataSyncPage = new DataSyncPage(page);

    await aiHubPage.goto();

    await aiHubPage.sendAndWaitForTurnEnd('Open the data sync');

    await expect(dataSyncPage.nextButton).toBeVisible({timeout: 30000});

    const mcpClient = await connectManagementMcp(page, request, apiKeyName(dataSync));

    return {
        dataSyncPage,
        runTool: async (toolName, toolArguments = {}) => {
            const dataSyncArguments = {...toolArguments, dataSyncId: Number(dataSync.id)};

            const toolResult = toolResultText(await mcpClient.callTool(toolName, dataSyncArguments));

            expect(JSON.parse(toolResult).error).toBeUndefined();

            turns.push(completedTurn(toolCall(toolName, dataSyncArguments, toolResult), textMessage('Done.')));

            await aiHubPage.sendAndWaitForTurnEnd(`Run ${toolName} (${turns.length})`);
        },
    };
}

async function createConfiguredDataSync(page: Page, dataSyncs: DataSyncHelperI): Promise<DataSyncI> {
    const dataSync = await dataSyncs.create();

    await configureDatabaseSync({
        columns: ['name', 'mail'],
        connectionId: dataSyncs.connection.id,
        dataSyncId: dataSync.id,
        destinationTable: 'people',
        mappings: {full_name: 'name'},
        page,
        schema: dataSyncs.schema,
        source: {condition: 'age > 30', orderBy: 'email', orderDirection: 'ASC'},
        sourceTable: 'contacts',
    });

    return dataSync;
}

test.describe('Data Sync edited from the AI Hub chat while a step is open', () => {
    let dataSync: DataSyncI;

    test.beforeEach(async ({authenticatedPage, dataSyncs}) => {
        test.setTimeout(120000);

        await expect(authenticatedPage).not.toHaveURL(/login/);

        await executeSql(
            `CREATE TABLE ${dataSyncs.schema}.contacts (full_name TEXT, email TEXT, age INTEGER);
             CREATE TABLE ${dataSyncs.schema}.leads (lead_name TEXT, lead_mail TEXT);
             CREATE TABLE ${dataSyncs.schema}.people (name TEXT, mail TEXT)`
        );

        dataSync = await createConfiguredDataSync(authenticatedPage, dataSyncs);
    });

    test.afterEach(async ({page}) => {
        await deleteAdminApiKey(page, apiKeyName(dataSync));
    });

    test('the Trigger step shows the new schedule', async ({authenticatedPage: page, request}) => {
        const {runTool} = await openDataSyncFromChat(page, request, dataSync);

        await runTool('setDataSyncTrigger', {
            expression: '30 7 ? * MON-FRI',
            timezone: 'Europe/Zagreb',
            triggerType: 'SCHEDULE',
        });

        await expect(page.getByRole('radio', {name: /Schedule/})).toBeChecked();
        await expect(page.getByRole('textbox', {name: 'Cron expression'})).toHaveValue('30 7 ? * MON-FRI');
        await expect(page.getByRole('combobox', {name: 'Timezone'})).toHaveText('Europe/Zagreb');

        await runTool('setDataSyncTrigger', {expression: '0 9 ? * MON-FRI', triggerType: 'SCHEDULE'});

        await expect(page.getByRole('textbox', {name: 'Cron expression'})).toHaveValue('0 9 ? * MON-FRI');
        await expect(page.getByRole('combobox', {name: 'Timezone'})).toHaveText('UTC');

        await runTool('setDataSyncTrigger', {triggerType: 'MANUAL'});

        await expect(page.getByRole('radio', {name: /Manual/})).toBeChecked();
    });

    test('the Source step shows the new table and connection, and the next edit keeps them', async ({
        authenticatedPage: page,
        dataSyncs,
        request,
    }) => {
        const connection = await createDatabaseConnection(page, dataSyncs.workspaceId);

        try {
            const {dataSyncPage, runTool} = await openDataSyncFromChat(page, request, dataSync);

            const conditionInput = page.getByRole('textbox', {name: 'Condition'});

            await dataSyncPage.openStep('Source');

            await expect(dataSyncPage.tableInput).toHaveValue('contacts');

            await runTool('updateDataSyncElement', {
                connectionId: connection.id,
                kind: 'SOURCE',
                parameters: {condition: `lead_mail <> ''`, schema: dataSyncs.schema, table: 'leads'},
            });

            await expect(dataSyncPage.tableInput).toHaveValue('leads');
            await expect(conditionInput).toHaveValue(`lead_mail <> ''`);
            await expect(page.getByRole('combobox', {name: 'Connection'})).toHaveText(connection.name);

            await conditionInput.fill('1 = 1');

            await expect(async () => {
                const source = await getDataSyncElement(page, dataSync.id, 'SOURCE');

                expect(source).toMatchObject({
                    connectionId: String(connection.id),
                    parameters: {condition: '1 = 1', table: 'leads'},
                });
            }).toPass({timeout: 10000});
        } finally {
            await deleteConnection(page, connection.id);
        }
    });

    test('the Destination step shows the new columns, and the next edit keeps them', async ({
        authenticatedPage: page,
        dataSyncs,
        request,
    }) => {
        const {dataSyncPage, runTool} = await openDataSyncFromChat(page, request, dataSync);

        const columnNameInputs = page.getByRole('textbox', {name: 'Column Name'});

        await dataSyncPage.openStep('Destination');

        await expect(columnNameInputs).toHaveCount(2);

        await runTool('updateDataSyncElement', {
            kind: 'DESTINATION',
            parameters: {columns: [{name: 'mail', type: 'STRING'}], schema: dataSyncs.schema, table: 'people'},
        });

        await expect(columnNameInputs).toHaveCount(1);
        await expect(columnNameInputs.first()).toHaveValue('mail');

        await dataSyncPage.addColumn(1, 'name');

        await expect(async () => {
            const destination = await getDataSyncElement(page, dataSync.id, 'DESTINATION');

            expect(destination?.parameters?.columns).toMatchObject([{name: 'mail'}, {name: 'name'}]);
        }).toPass({timeout: 10000});
    });

    test('the Mapping step shows the fields of the new source table and the new mapping', async ({
        authenticatedPage: page,
        dataSyncs,
        request,
    }) => {
        const {dataSyncPage, runTool} = await openDataSyncFromChat(page, request, dataSync);

        const sourceField = page.getByRole('combobox', {name: 'Source field 1'});

        await dataSyncPage.openStep('Mapping');

        await expect(sourceField).toHaveText('full_name');

        await runTool('updateDataSyncElement', {
            kind: 'SOURCE',
            parameters: {schema: dataSyncs.schema, table: 'leads'},
        });

        await runTool('setDataSyncMapping', {mappings: [{destinationField: 'mail', sourceField: 'lead_mail'}]});

        await expect(sourceField).toHaveText('lead_mail');
        await expect(page.getByRole('combobox', {name: 'Destination field 1'})).toHaveText('mail');

        await sourceField.click();

        await expect(page.getByRole('option')).toHaveText(['lead_name', 'lead_mail']);
    });

    test('the Mapping step stays usable when the source operation is replaced twice', async ({
        authenticatedPage: page,
        dataSyncs,
        request,
    }) => {
        const {dataSyncPage, runTool} = await openDataSyncFromChat(page, request, dataSync);

        await dataSyncPage.openStep('Mapping');

        await expect(dataSyncPage.addMappingButton).toBeVisible();

        await runTool('setDataSyncElement', {
            componentName: 'csvFile',
            componentVersion: 1,
            deleteMapping: true,
            kind: 'SOURCE',
            operationName: 'reader',
        });

        await expect(async () => {
            expect(await getDataSyncElement(page, dataSync.id, 'PROCESSOR')).toBeDefined();
        }).toPass({timeout: 10000});

        await expect(page.getByText('No fields mapped')).toBeVisible();

        await runTool('setDataSyncElement', {
            componentName: 'postgresql',
            componentVersion: 1,
            connectionId: dataSyncs.connection.id,
            deleteMapping: true,
            kind: 'SOURCE',
            operationName: 'reader',
            parameters: {schema: dataSyncs.schema, table: 'leads'},
        });

        await dataSyncPage.addMapping(0, 'lead_name', 'name');
    });

    test('the panel says that a deleted sync is gone', async ({authenticatedPage: page, request}) => {
        const {dataSyncPage, runTool} = await openDataSyncFromChat(page, request, dataSync);

        await runTool('deleteDataSync');

        await expect(page.getByText('This data sync no longer exists.')).toBeVisible({timeout: 30000});
        await expect(dataSyncPage.nextButton).toBeHidden();
    });
});
