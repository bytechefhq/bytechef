import {type Page, expect, mergeTests} from '@playwright/test';

import {type DataSyncHelperI, dataSyncTest, loginTest, projectTest} from '../../fixtures';
import {configureDatabaseSync, runDataSyncDeployment} from '../../utils/dataSyncUtils';
import {executeSql, queryRows} from '../../utils/databaseUtils';
import {type JobStatusType, getTaskErrorMessage, waitForJobStatus} from '../../utils/jobUtils';

const test = mergeTests(loginTest(), projectTest, dataSyncTest);

const DATA_STREAM_TASK_NAME = 'dataStream_1';

type DatabaseSyncType = Omit<
    Parameters<typeof configureDatabaseSync>[0],
    'connectionId' | 'dataSyncId' | 'page' | 'schema'
>;

async function runSync(
    page: Page,
    dataSyncs: DataSyncHelperI,
    databaseSync: DatabaseSyncType,
    expectedStatus: JobStatusType = 'COMPLETED'
): Promise<string> {
    const dataSync = await dataSyncs.create();

    await configureDatabaseSync({
        ...databaseSync,
        connectionId: dataSyncs.connection.id,
        dataSyncId: dataSync.id,
        page,
        schema: dataSyncs.schema,
    });

    const {deploymentId} = await dataSyncs.deploy(dataSync);

    const jobId = await runDataSyncDeployment(page, dataSync.id, deploymentId);

    await waitForJobStatus(page, jobId, expectedStatus);

    return jobId;
}

test.describe('Data Sync run', () => {
    test.beforeEach(async ({authenticatedPage, dataSyncs}) => {
        await expect(authenticatedPage).not.toHaveURL(/login/);

        await executeSql(
            `CREATE TABLE ${dataSyncs.schema}.contacts (full_name TEXT, email TEXT, age INTEGER);
             CREATE TABLE ${dataSyncs.schema}.people (name TEXT DEFAULT 'unknown', mail TEXT, years INTEGER);
             INSERT INTO ${dataSyncs.schema}.contacts VALUES ('Ana', 'ana@example.com', 41),
                 ('Ivo', NULL, 29), ('Iva', 'iva@example.com', 35)`
        );
    });

    test('writes the mapped fields of the rows that match the condition', async ({
        authenticatedPage: page,
        dataSyncs,
    }) => {
        await runSync(page, dataSyncs, {
            columns: ['name', 'mail', 'years'],
            destinationTable: 'people',
            mappings: {age: 'years', full_name: 'name'},
            source: {condition: 'age > 30', orderBy: 'age', orderDirection: 'DESC'},
            sourceTable: 'contacts',
        });

        expect(await queryRows(`SELECT * FROM ${dataSyncs.schema}.people`)).toEqual([
            {mail: null, name: 'Ana', years: 41},
            {mail: null, name: 'Iva', years: 35},
        ]);
    });

    test('copies every field and column type when nothing is mapped', async ({authenticatedPage: page, dataSyncs}) => {
        const {schema} = dataSyncs;

        await executeSql(
            `CREATE TABLE ${schema}.records AS
                 SELECT n AS id, 'Žarko ' || n AS "Full Name", n + 0.25 AS amount, n % 2 = 0 AS active,
                     DATE '2026-01-01' + n AS born, TIMESTAMP '2026-01-01 10:00' + n * INTERVAL '1 hour' AS created_at,
                     now() AS seen_at, TIME '10:11:12' AS starts_at, gen_random_uuid() AS external_id,
                     '{"tags": ["a"]}'::jsonb AS document, NULL::TEXT AS note
                 FROM generate_series(1, 3) AS n;
             CREATE TABLE ${schema}.records_copy (LIKE ${schema}.records)`
        );

        await runSync(page, dataSyncs, {destinationTable: 'records_copy', sourceTable: 'records'});

        expect(await queryRows(`SELECT * FROM ${schema}.records_copy ORDER BY id`)).toEqual(
            await queryRows(`SELECT * FROM ${schema}.records ORDER BY id`)
        );
    });

    test('copies more rows than one batch holds', async ({authenticatedPage: page, dataSyncs}) => {
        const {schema} = dataSyncs;

        await executeSql(
            `CREATE TABLE ${schema}.numbers AS SELECT n AS id FROM generate_series(1, 1234) AS n;
             CREATE TABLE ${schema}.numbers_copy (id INTEGER)`
        );

        await runSync(page, dataSyncs, {destinationTable: 'numbers_copy', sourceTable: 'numbers'});

        expect(
            await queryRows(`SELECT count(*) AS rows, count(DISTINCT id) AS ids FROM ${schema}.numbers_copy`)
        ).toEqual([{ids: 1234, rows: 1234}]);
    });

    test('fails with the error of the database when a row is refused', async ({authenticatedPage: page, dataSyncs}) => {
        await executeSql(`ALTER TABLE ${dataSyncs.schema}.people ALTER COLUMN mail SET NOT NULL`);

        const jobId = await runSync(
            page,
            dataSyncs,
            {
                columns: ['name', 'mail'],
                destinationTable: 'people',
                mappings: {email: 'mail', full_name: 'name'},
                sourceTable: 'contacts',
            },
            'FAILED'
        );

        expect(await getTaskErrorMessage(page, jobId, DATA_STREAM_TASK_NAME)).toContain('null value in column "mail"');
        expect(await queryRows(`SELECT * FROM ${dataSyncs.schema}.people`)).toEqual([]);
    });
});
