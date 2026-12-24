import {type FrameLocator, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    type DataTableColumnI,
    acceptAppDraft,
    createDataTable,
    dropDataTables,
    saveAppNeeds,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {ENVIRONMENT_IDS, graphql} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const DECEMBER_IN_AUCKLAND_BUT_NOVEMBER_IN_UTC = '2026-11-30T12:30:00';

const WRITABLE_COLUMNS: DataTableColumnI[] = [
    {name: 'item', type: 'STRING'},
    {name: 'amount', type: 'NUMBER'},
    {name: 'requested', type: 'DATE_TIME'},
];

const COLUMNS: DataTableColumnI[] = [...WRITABLE_COLUMNS, {name: 'requester', type: 'STRING'}];

interface RequestGroupI {
    amount: number;
    count: number;
    requested: string;
    requesterId: string;
}

const toCsvLines = ({amount, count, requested, requesterId}: RequestGroupI) =>
    Array.from({length: count}, (_, index) => `Request ${index + 1},${amount},${requested},${requesterId}`);

const getStat = (app: FrameLocator, label: string, value: string) => app.getByText(`${label}${value}`, {exact: true});

test.use({timezoneId: 'Pacific/Auckland'});

test.describe('Summaries in apps run by ByteChef', () => {
    test('totals cover every row of the person, with months in the time zone of the browser, and follow an insert', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const tableName = `summaries_${getRandomString().slice(0, 8)}`;

        cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));

        const tableId = await createDataTable(adminApi, workspaceId, tableName, COLUMNS);

        const accountResponse = await adminApi.get('/api/account');

        const {id: accountId} = (await accountResponse.json()) as {id: number};

        expect(accountId, 'id of the signed-in person').toBeGreaterThan(0);

        const requesterId = String(accountId);
        const otherRequesterId = String(accountId + 1);

        const requestGroups: RequestGroupI[] = [
            {amount: 1.25, count: 100, requested: '2026-10-15T09:00:00', requesterId},
            {amount: 2.5, count: 109, requested: '2026-11-15T09:00:00', requesterId},
            {amount: 7, count: 1, requested: DECEMBER_IN_AUCKLAND_BUT_NOVEMBER_IN_UTC, requesterId},
            {amount: 100, count: 40, requested: '2026-11-15T09:00:00', requesterId: otherRequesterId},
        ];

        const csv = ['item,amount,requested,requester', ...requestGroups.flatMap(toCsvLines)].join('\n');

        await graphql(
            adminApi,
            'mutation importDataTableCsv($input: ImportCsvInput!) { importDataTableCsv(input: $input) }',
            {input: {csv, environmentId: String(ENVIRONMENT_IDS.DEVELOPMENT), tableId}}
        );

        const {appId, instanceId} = await createByteChefApp(readByteChefAppSource('summaries'));

        await saveAppNeeds(adminApi, appId, {
            tables: [
                {
                    columns: COLUMNS,
                    key: 'requests',
                    operations: ['READ', 'CREATE'],
                    ownerColumn: 'requester',
                    serverSetValues: [],
                    tableName,
                    writableColumns: WRITABLE_COLUMNS.map((column) => column.name),
                },
            ],
        });

        await acceptAppDraft(adminApi, appId);

        await graphql(
            adminApi,
            'mutation setAppPreviewChoices($appId: ID!, $choices: AppNeedChoicesInput!) { setAppPreviewChoices(appId: $appId, choices: $choices) { appInstance { id } } }',
            {appId, choices: {tables: [{id: tableId, key: 'requests'}]}}
        );

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        const rows = app.getByRole('row');

        await expect(app.getByText('Months in the time zone Pacific/Auckland')).toBeVisible();

        await expect(getStat(app, 'Loaded rows', '200')).toBeVisible();

        await expect(getStat(app, 'All requests', '210')).toBeVisible();

        await expect(getStat(app, 'Total cost', '404.5')).toBeVisible();

        await expect(rows).toHaveText(['MonthRequestsCost', '2026-10-01100125', '2026-11-01109272.5', '2026-12-0117']);

        await clickWhenPointerArrives(app.getByRole('button', {name: 'Add request'}));

        await expect(app.getByText('The request was added')).toBeVisible();

        await expect(getStat(app, 'All requests', '211')).toBeVisible();

        await expect(getStat(app, 'Total cost', '1405')).toBeVisible();

        await expect(rows).toHaveText(['MonthRequestsCost', '2026-10-01100125', '2026-11-011101273', '2026-12-0117']);
    });
});
