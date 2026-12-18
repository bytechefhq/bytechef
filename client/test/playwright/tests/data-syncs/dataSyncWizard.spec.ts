import {expect, mergeTests} from '@playwright/test';

import {dataSyncTest, loginTest, projectTest} from '../../fixtures';
import {DataSyncPage} from '../../pages/dataSyncPage';
import {configureDatabaseSync, getDataSync, getDataSyncElement} from '../../utils/dataSyncUtils';
import {executeSql, queryRows} from '../../utils/databaseUtils';
import getRandomString from '../../utils/getRandomString';

const test = mergeTests(loginTest(), projectTest, dataSyncTest);

test.describe('Data Sync wizard', () => {
    test.beforeEach(async ({authenticatedPage, dataSyncs}) => {
        await expect(authenticatedPage).not.toHaveURL(/login/);

        await executeSql(
            `CREATE TABLE ${dataSyncs.schema}.contacts (full_name TEXT, email TEXT, age INTEGER);
             CREATE TABLE ${dataSyncs.schema}.people (name TEXT, mail TEXT, years INTEGER);
             INSERT INTO ${dataSyncs.schema}.contacts VALUES ('Ana Anić', 'ana@example.com', 41),
                 ('Žarko Šimić', 'zarko@example.com', 29)`
        );
    });

    test('builds a sync between two tables and the test step moves the rows', async ({
        authenticatedPage: page,
        dataSyncs,
        project,
    }) => {
        test.setTimeout(120000);

        const dataSyncPage = new DataSyncPage(page);

        const dataSyncId = await dataSyncPage.createInProject(`Contacts ${getRandomString()}`, project.name);

        await dataSyncPage.nextButton.click();

        await dataSyncPage.pickDatabase({
            connectionName: dataSyncs.connection.name,
            schema: dataSyncs.schema,
            table: 'contacts',
        });

        await dataSyncPage.nextButton.click();

        await dataSyncPage.pickDatabase({
            connectionName: dataSyncs.connection.name,
            schema: dataSyncs.schema,
            table: 'people',
        });

        for (const [index, columnName] of ['name', 'mail', 'years'].entries()) {
            await dataSyncPage.addColumn(index, columnName);
        }

        await expect(async () => {
            const destination = await getDataSyncElement(page, dataSyncId, 'DESTINATION');

            expect(destination?.parameters?.columns).toMatchObject([{name: 'name'}, {name: 'mail'}, {name: 'years'}]);
        }).toPass({timeout: 10000});

        await dataSyncPage.nextButton.click();

        await dataSyncPage.addMapping(0, 'full_name', 'name');
        await dataSyncPage.addMapping(1, 'email', 'mail');
        await dataSyncPage.addMapping(2, 'age', 'years');

        await dataSyncPage.nextButton.click();

        await dataSyncPage.runTest();

        await expect(page.getByText('Sync completed')).toBeVisible({timeout: 60000});
        await expect(page.getByText('2 records copied from the source to the destination.')).toBeVisible();

        expect(await queryRows(`SELECT * FROM ${dataSyncs.schema}.people ORDER BY name`)).toEqual([
            {mail: 'ana@example.com', name: 'Ana Anić', years: 41},
            {mail: 'zarko@example.com', name: 'Žarko Šimić', years: 29},
        ]);
    });

    test('keeps the settings of every step after a reload', async ({authenticatedPage: page, dataSyncs, project}) => {
        const dataSync = await dataSyncs.create();

        await configureDatabaseSync({
            columns: ['name', 'mail'],
            connectionId: dataSyncs.connection.id,
            dataSyncId: dataSync.id,
            destinationTable: 'people',
            mappings: {full_name: 'name'},
            page,
            schema: dataSyncs.schema,
            sourceTable: 'contacts',
        });

        const dataSyncPage = new DataSyncPage(page);

        await dataSyncPage.goto(project.id, dataSync.id);

        await dataSyncPage.openStep('Source');
        await page.getByRole('textbox', {name: 'Condition'}).fill('age > 30');

        await expect(async () => {
            const source = await getDataSyncElement(page, dataSync.id, 'SOURCE');

            expect(source?.parameters).toMatchObject({condition: 'age > 30', table: 'contacts'});
        }).toPass({timeout: 10000});

        await page.reload();

        await expect(page.getByRole('heading', {exact: true, name: 'Summary'})).toBeVisible({timeout: 30000});
        await expect(page.getByRole('region', {name: 'Source'})).toContainText('age > 30');
        await expect(page.getByRole('region', {name: 'Mapping'})).toContainText('full_name to name');

        await dataSyncPage.openStep('Source');
        await expect(dataSyncPage.tableInput).toHaveValue('contacts');
        await expect(page.getByRole('textbox', {name: 'Condition'})).toHaveValue('age > 30');

        await dataSyncPage.openStep('Destination');
        await expect(dataSyncPage.tableInput).toHaveValue('people');
        await expect(page.getByRole('textbox', {name: 'Column Name'}).nth(1)).toHaveValue('mail');

        await dataSyncPage.openStep('Mapping');
        await expect(page.getByRole('combobox', {name: 'Source field 1'})).toHaveText('full_name');
        await expect(page.getByRole('combobox', {name: 'Destination field 1'})).toHaveText('name');
    });

    test('shows the database error when the test run fails', async ({authenticatedPage: page, dataSyncs, project}) => {
        const dataSync = await dataSyncs.create();

        await configureDatabaseSync({
            connectionId: dataSyncs.connection.id,
            dataSyncId: dataSync.id,
            destinationTable: 'people',
            page,
            schema: dataSyncs.schema,
            sourceTable: 'missing',
        });

        const dataSyncPage = new DataSyncPage(page);

        await dataSyncPage.goto(project.id, dataSync.id);
        await dataSyncPage.openStep('Mapping');
        await dataSyncPage.openStep('Test');
        await dataSyncPage.runTest();

        await expect(page.getByText('Test failed')).toBeVisible({timeout: 60000});
        await expect(page.getByText(`relation "${dataSyncs.schema}.missing" does not exist`)).toBeVisible();
    });

    test('refuses a custom cron expression the scheduler cannot run', async ({
        authenticatedPage: page,
        dataSyncs,
        project,
    }) => {
        const dataSync = await dataSyncs.create();

        const dataSyncPage = new DataSyncPage(page);

        await dataSyncPage.goto(project.id, dataSync.id);

        await page.getByRole('radio', {name: /Schedule/}).click();
        await page.getByRole('combobox', {name: 'Frequency'}).click();
        await page.getByRole('option', {name: 'Custom cron'}).click();

        const cronExpressionInput = page.getByRole('textbox', {name: 'Cron expression'});

        await cronExpressionInput.fill('* * * * *');

        await expect(page.getByText('must be ?, for example "* * * * ?"')).toBeVisible();
        await expect(dataSyncPage.saveStatus).toBeVisible();

        await cronExpressionInput.fill('* * * * ?');

        await expect(dataSyncPage.saveStatus).toBeHidden();

        await expect(async () => {
            const storedDataSync = await getDataSync(page, dataSync.id);

            expect(storedDataSync.triggerParameters?.expression).toBe('* * * * ?');
        }).toPass({timeout: 10000});
    });

    test('switches between a manual and a scheduled trigger', async ({authenticatedPage: page, dataSyncs, project}) => {
        const dataSync = await dataSyncs.create();

        const dataSyncPage = new DataSyncPage(page);

        await dataSyncPage.goto(project.id, dataSync.id);

        await page.getByRole('radio', {name: /Schedule/}).click();

        await expect(async () => {
            const storedDataSync = await getDataSync(page, dataSync.id);

            expect(storedDataSync.triggerType).toBe('SCHEDULE');
            expect(storedDataSync.triggerParameters?.timezone).toBe('UTC');
        }).toPass({timeout: 10000});

        await page.reload();

        await expect(page.getByRole('radio', {name: /Schedule/})).toBeChecked();

        await page.getByRole('radio', {name: /Manual/}).click();

        await expect(async () => {
            const storedDataSync = await getDataSync(page, dataSync.id);

            expect(storedDataSync.triggerType).toBe('MANUAL');
        }).toPass({timeout: 10000});
    });
});
