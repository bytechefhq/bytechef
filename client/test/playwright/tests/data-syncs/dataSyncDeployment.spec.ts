import {expect, mergeTests} from '@playwright/test';

import {dataSyncTest, loginTest, projectTest} from '../../fixtures';
import {DataSyncPage} from '../../pages/dataSyncPage';
import {
    configureDatabaseSync,
    deleteDataSyncViaApi,
    getDataSyncElement,
    updateDataSyncTrigger,
} from '../../utils/dataSyncUtils';
import {executeSql, queryRows} from '../../utils/databaseUtils';
import {waitForJobStatus, waitForNewProjectJob} from '../../utils/jobUtils';

const test = mergeTests(loginTest(), projectTest, dataSyncTest);

test.describe('Data Sync deployment', () => {
    test.beforeEach(async ({authenticatedPage, dataSyncs}) => {
        await expect(authenticatedPage).not.toHaveURL(/login/);

        await executeSql(
            `CREATE TABLE ${dataSyncs.schema}.contacts (name TEXT);
             CREATE TABLE ${dataSyncs.schema}.people (name TEXT);
             INSERT INTO ${dataSyncs.schema}.contacts VALUES ('Ana')`
        );
    });

    test('runs a deployed sync from the Deployments page until it is switched off', async ({
        authenticatedPage: page,
        dataSyncs,
        project,
    }) => {
        const dataSync = await dataSyncs.create();

        await configureDatabaseSync({
            connectionId: dataSyncs.connection.id,
            dataSyncId: dataSync.id,
            destinationTable: 'people',
            page,
            schema: dataSyncs.schema,
            sourceTable: 'contacts',
        });

        await dataSyncs.deploy(dataSync);

        await page.goto(`/automation/deployments?projectId=${project.id}`);

        const dataSyncsTab = page.getByRole('tabpanel', {name: 'Deployments'}).getByRole('tab', {name: /^Data Syncs/});

        await dataSyncsTab.click();

        const dataSyncRow = page.getByRole('listitem').filter({hasText: dataSync.title}).last();

        await expect(dataSyncRow).toContainText('Manual');
        await expect(dataSyncRow).toContainText('No executions');

        await dataSyncRow.getByRole('button', {name: 'Run now'}).click();

        await expect(page.getByText('Sync run requested.')).toBeVisible();

        const jobId = await waitForNewProjectJob({
            knownJobIds: [],
            page,
            projectId: project.id,
            workspaceId: dataSyncs.workspaceId,
        });

        await waitForJobStatus(page, jobId, 'COMPLETED');

        expect(await queryRows(`SELECT * FROM ${dataSyncs.schema}.people`)).toEqual([{name: 'Ana'}]);

        await page.goto(`/automation/deployments?projectId=${project.id}`);

        await dataSyncsTab.click();

        await expect(dataSyncRow).toContainText('Executed at');

        await dataSyncRow.getByRole('switch', {name: `Enable data sync ${dataSync.title}`}).click();

        await expect(dataSyncRow.getByRole('button', {name: 'Run now'})).toBeDisabled();
    });

    test('runs a scheduled sync on its schedule', async ({authenticatedPage: page, dataSyncs, project}) => {
        test.setTimeout(150000);

        const dataSync = await dataSyncs.create();

        await configureDatabaseSync({
            connectionId: dataSyncs.connection.id,
            dataSyncId: dataSync.id,
            destinationTable: 'people',
            page,
            schema: dataSyncs.schema,
            sourceTable: 'contacts',
        });

        await updateDataSyncTrigger(page, dataSync.id, 'SCHEDULE', {expression: '* * * * ?', timezone: 'UTC'});

        await dataSyncs.deploy(dataSync);

        const jobId = await waitForNewProjectJob({
            knownJobIds: [],
            page,
            projectId: project.id,
            timeout: 90000,
            workspaceId: dataSyncs.workspaceId,
        });

        await waitForJobStatus(page, jobId, 'COMPLETED');

        expect(await queryRows(`SELECT DISTINCT name FROM ${dataSyncs.schema}.people`)).toEqual([{name: 'Ana'}]);
    });

    test('publishes the latest edit and refuses to delete a deployed sync', async ({
        authenticatedPage: page,
        dataSyncs,
        project,
    }) => {
        const dataSync = await dataSyncs.create();

        await configureDatabaseSync({
            connectionId: dataSyncs.connection.id,
            dataSyncId: dataSync.id,
            destinationTable: 'people',
            page,
            schema: dataSyncs.schema,
            sourceTable: 'contacts',
        });

        const dataSyncPage = new DataSyncPage(page);

        await dataSyncPage.goto(project.id, dataSync.id);

        await expect(dataSyncPage.deployButton).toBeDisabled();

        await dataSyncPage.openStep('Source');
        await page.getByRole('textbox', {name: 'Condition'}).fill("name = 'Ana'");

        await dataSyncPage.publish();

        const source = await getDataSyncElement(page, dataSync.id, 'SOURCE');

        expect(source?.parameters).toMatchObject({condition: "name = 'Ana'"});

        await expect(dataSyncPage.deployButton).toBeEnabled();

        await dataSyncs.deploy(dataSync);

        const {errors} = await deleteDataSyncViaApi(page, dataSync.id);

        expect(errors?.[0].message).toContain('deployment');
    });
});
