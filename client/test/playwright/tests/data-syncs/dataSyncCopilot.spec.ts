import {expect, mergeTests} from '@playwright/test';

import {dataSyncTest, loginTest, projectTest, scriptedAssistantTest} from '../../fixtures';
import {CopilotPanel} from '../../pages/copilotPanel';
import {DataSyncPage} from '../../pages/dataSyncPage';
import {getDataSync} from '../../utils/dataSyncUtils';
import {executeSql, queryRows} from '../../utils/databaseUtils';

const test = mergeTests(loginTest(), projectTest, dataSyncTest, scriptedAssistantTest);

test.describe('Data Sync Copilot with a scripted model', () => {
    test('configures the sync but cannot run or delete it', async ({
        authenticatedPage: page,
        dataSyncs,
        project,
        scriptedAssistant,
    }) => {
        test.setTimeout(300000);

        await executeSql(
            `CREATE TABLE ${dataSyncs.schema}.contacts (full_name TEXT);
             CREATE TABLE ${dataSyncs.schema}.people (name TEXT);
             INSERT INTO ${dataSyncs.schema}.contacts VALUES ('Ana')`
        );

        const {id: dataSyncId} = await dataSyncs.create();

        const copilotPanel = new CopilotPanel(page);
        const dataSyncPage = new DataSyncPage(page);

        await dataSyncPage.goto(project.id, dataSyncId);

        await dataSyncPage.openStep('Source');

        await page.getByRole('button', {name: 'Ask Copilot'}).click();

        await copilotPanel.setBuildMode(true);

        const side = {
            componentName: 'postgresql',
            componentVersion: 1,
            connectionId: dataSyncs.connection.id,
            dataSyncId: Number(dataSyncId),
        };

        scriptedAssistant.callTools(
            {
                arguments: {
                    ...side,
                    kind: 'SOURCE',
                    operationName: 'reader',
                    parameters: {schema: dataSyncs.schema, table: 'contacts'},
                },
                name: 'setDataSyncElement',
            },
            {
                arguments: {
                    ...side,
                    kind: 'DESTINATION',
                    operationName: 'writer',
                    parameters: {
                        columns: [{name: 'name', type: 'STRING'}],
                        schema: dataSyncs.schema,
                        table: 'people',
                    },
                },
                name: 'setDataSyncElement',
            },
            {
                arguments: {
                    dataSyncId: Number(dataSyncId),
                    mappings: [{destinationField: 'name', sourceField: 'full_name'}],
                },
                name: 'setDataSyncMapping',
            }
        );

        await copilotPanel.sendAndWaitForTurnEnd('Copy the contacts to people');

        await expect(dataSyncPage.tableInput).toHaveValue('contacts');

        const dataSync = await getDataSync(page, dataSyncId);

        expect(dataSync.elements.map((element) => element.kind).sort()).toEqual(['DESTINATION', 'PROCESSOR', 'SOURCE']);

        const offeredToolNames = scriptedAssistant.offeredToolNames();

        expect(offeredToolNames).toContain('setDataSyncElement');
        expect(offeredToolNames).not.toContain('deleteDataSync');
        expect(offeredToolNames).not.toContain('runDataSyncDeployment');

        expect(await queryRows(`SELECT name FROM ${dataSyncs.schema}.people`)).toEqual([]);
    });
});
