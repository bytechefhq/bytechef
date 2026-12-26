import {type FrameLocator, type Page, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {
    type ByteChefAppFixturesType,
    type ByteChefAppWorkerFixturesType,
    byteChefAppTest,
    openViewer,
    readByteChefAppSource,
} from '../../fixtures/byteChefApp';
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

const COLUMNS: DataTableColumnI[] = [
    {name: 'item', type: 'STRING'},
    {name: 'amount', type: 'NUMBER'},
    {name: 'needed', type: 'DATE'},
    {name: 'requested', type: 'DATE_TIME'},
    {name: 'status', type: 'STRING'},
];

const DAY_IN_A_WRONG_YEAR = '0202-11-15';

const MONTHS = [
    {count: 10, label: 'Nov 2025', month: '2025-11'},
    {count: 12, label: 'Dec 2025', month: '2025-12'},
    {count: 14, label: 'Jan 2026', month: '2026-01'},
    {count: 16, label: 'Feb 2026', month: '2026-02'},
    {count: 18, label: 'Mar 2026', month: '2026-03'},
    {count: 0, label: 'Apr 2026', month: '2026-04'},
    {count: 20, label: 'May 2026', month: '2026-05'},
    {count: 22, label: 'Jun 2026', month: '2026-06'},
    {count: 24, label: 'Jul 2026', month: '2026-07'},
    {count: 26, label: 'Aug 2026', month: '2026-08'},
    {count: 28, label: 'Sep 2026', month: '2026-09'},
    {count: 30, label: 'Oct 2026', month: '2026-10'},
    {count: 13, label: 'Nov 2026', month: '2026-11'},
    {count: 17, label: 'Dec 2026', month: '2026-12'},
];

const LAYOUT_TITLES = [
    'Chart in a card',
    'Chart in a row',
    'Chart in columns',
    'Chart in a grid',
    'Chart in a table cell',
];

const MINIMUM_CHART_WIDTH = 200;
const NARROW_WIDTH = 375;
const RESIZE_STEPS = 60;
const STATUSES = ['closed', 'open'];

const STATUS_BY_MONTH: Record<string, string> = {'2026-11': 'open', '2026-12': 'closed'};

const VIEWPORT = {height: 900, width: 1200};

type ChartsAppPropsType = Pick<ByteChefAppFixturesType, 'cleanUpAfterwards' | 'createByteChefApp'> &
    ByteChefAppWorkerFixturesType & {authenticatedPage: Page};

const test = mergeTests(loginTest(), byteChefAppTest);

const getChart = (app: FrameLocator, title: string) => app.getByRole('group', {exact: true, name: title});

const getRows = (app: FrameLocator, title: string) => getChart(app, title).getByRole('row');

const toMonthRows = (additionalRequests: Record<string, number> = {}) => [
    'Requests',
    ...MONTHS.map(({count, label}) => `${label}${count + (additionalRequests[label] || 0)}`),
];

async function openChartsApp({
    adminApi,
    authenticatedPage,
    cleanUpAfterwards,
    createByteChefApp,
    workspaceId,
}: ChartsAppPropsType): Promise<FrameLocator> {
    const tableName = `charts_${getRandomString().slice(0, 8)}`;

    cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));

    const tableId = await createDataTable(adminApi, workspaceId, tableName, COLUMNS);

    const rows = MONTHS.flatMap(({count, month}) =>
        Array.from({length: count}, (_, index) => ({
            day: `${month}-15`,
            item: `Request ${index + 1}`,
            status: STATUS_BY_MONTH[month] || STATUSES[index % STATUSES.length],
        }))
    );

    expect(rows).toHaveLength(250);

    const csv = [
        'item,amount,needed,requested,status',
        ...rows.map(
            ({day, item, status}, index) =>
                `${item},2.5,${index === 0 ? DAY_IN_A_WRONG_YEAR : day},${day}T09:00:00,${status}`
        ),
    ].join('\n');

    await graphql(
        adminApi,
        'mutation importDataTableCsv($input: ImportCsvInput!) { importDataTableCsv(input: $input) }',
        {input: {csv, environmentId: String(ENVIRONMENT_IDS.DEVELOPMENT), tableId}}
    );

    const {appId, instanceId} = await createByteChefApp(readByteChefAppSource('charts'));

    await saveAppNeeds(adminApi, appId, {
        tables: [
            {
                columns: COLUMNS,
                key: 'requests',
                operations: ['READ', 'CREATE'],
                serverSetValues: [],
                tableName,
                writableColumns: COLUMNS.map((column) => column.name),
            },
        ],
    });

    await acceptAppDraft(adminApi, appId);

    await graphql(
        adminApi,
        'mutation setAppPreviewChoices($appId: ID!, $choices: AppNeedChoicesInput!) { setAppPreviewChoices(appId: $appId, choices: $choices) { appInstance { id } } }',
        {appId, choices: {tables: [{id: tableId, key: 'requests'}]}}
    );

    await openViewer(authenticatedPage, instanceId, true);

    return authenticatedPage.frameLocator('iframe');
}

test.use({viewport: VIEWPORT});

test.describe('Charts in apps run by ByteChef', () => {
    test('a chart shows every month with its total, follows an insert and is read by the keyboard', async ({
        adminApi,
        authenticatedPage,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const app = await openChartsApp({
            adminApi,
            authenticatedPage,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const monthChart = getChart(app, 'Requests per month');

        await expect(getRows(app, 'Requests per month')).toHaveText(toMonthRows());

        await expect(monthChart.locator('svg path')).toHaveCount(MONTHS.length - 1);

        await expect(getRows(app, 'Requests per day')).toHaveCount(501);

        await expect(app.getByText('The groups go from Nov 15, 202 to Dec 15, 2026')).toBeVisible();

        await clickWhenPointerArrives(app.getByRole('button', {name: 'Add request'}));

        await expect(app.getByText('The request was added')).toBeVisible();

        await expect(getRows(app, 'Requests per month')).toHaveText(toMonthRows({'Nov 2026': 1}));

        await authenticatedPage.keyboard.press('Tab');

        await expect(monthChart).toBeFocused();

        const box = monthChart.locator('.chart-box');

        await expect(box).toHaveText('Nov 2025Requests10');

        await authenticatedPage.keyboard.press('ArrowRight');

        await expect(box).toHaveText('Dec 2025Requests12');

        await expect(monthChart.locator('[aria-live="polite"]')).toHaveText('Dec 2025: Requests 12');
    });

    test('a chart of cut-off groups says so and shows no 0 for a month whose groups were cut off', async ({
        adminApi,
        authenticatedPage,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const app = await openChartsApp({
            adminApi,
            authenticatedPage,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const rows = getRows(app, 'Newest requests by status');

        await expect(rows).toHaveCount(3);

        await expect(rows.nth(0).getByRole('columnheader')).toHaveText(['open', 'closed']);

        await expect(rows.nth(1)).toHaveText('Nov 2026130');

        await expect(rows.nth(2)).toHaveText('Dec 2026017');

        await expect(
            app.locator('.chart').filter({hasText: 'Newest requests by status'}).locator('.chart-note')
        ).toHaveText('Not all groups are shown');

        await expect(getChart(app, 'Newest requests by status').locator('svg path')).toHaveCount(2);
    });

    test('a chart in a hidden part is drawn when the part is shown', async ({
        adminApi,
        authenticatedPage,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const app = await openChartsApp({
            adminApi,
            authenticatedPage,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        await expect(getRows(app, 'Requests per month')).toHaveText(toMonthRows());

        const costImage = app.locator('.chart').filter({hasText: 'Cost per month'}).locator('svg');

        await expect(costImage).toHaveCount(0);

        await clickWhenPointerArrives(app.getByRole('button', {name: 'Show the costs'}));

        await expect(costImage).toBeVisible();

        await expect(getRows(app, 'Cost per month').nth(1)).toHaveText('Nov 2025\u20ac25.00');

        await expect(getRows(app, 'Cost per month')).toHaveCount(MONTHS.length + 1);
    });

    test('charts in every layout follow a window that gets narrower, and the page never scrolls sideways', async ({
        adminApi,
        authenticatedPage,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const app = await openChartsApp({
            adminApi,
            authenticatedPage,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const frameRoot = app.locator('html');

        const getOverflow = () => frameRoot.evaluate((element) => element.scrollWidth - element.clientWidth);

        const getTableOverflow = () =>
            app.locator('.app-scroll').evaluate((element) => element.scrollWidth - element.clientWidth);

        const waitForWidth = (width: number) =>
            expect.poll(() => frameRoot.evaluate((element) => element.clientWidth)).toBe(width);

        const getImageGaps = () =>
            app
                .locator('.chart-plot')
                .evaluateAll((plots) =>
                    plots.map((plot) =>
                        Math.round(
                            plot.getBoundingClientRect().width -
                                (plot.querySelector('svg')?.getBoundingClientRect().width ?? 0)
                        )
                    )
                );

        for (const title of LAYOUT_TITLES) {
            const chart = getChart(app, title);

            await expect(chart.locator('svg')).toBeVisible();

            const chartBox = await chart.boundingBox();

            expect(chartBox?.width, `width of '${title}'`).toBeGreaterThanOrEqual(MINIMUM_CHART_WIDTH);
        }

        await expect(getRows(app, 'Requests per month')).toHaveText(toMonthRows());

        await expect(getRows(app, 'Requests per day')).toHaveCount(501);

        expect(await getOverflow()).toBe(0);
        expect(await getTableOverflow()).toBe(0);

        const wideningSteps: {overflow: number; tableOverflow: number; width: number}[] = [];

        for (let step = 1; step <= RESIZE_STEPS; step++) {
            const width = Math.round(VIEWPORT.width - (step * (VIEWPORT.width - NARROW_WIDTH)) / RESIZE_STEPS);

            await authenticatedPage.setViewportSize({height: VIEWPORT.height, width});

            await waitForWidth(width);

            const overflow = await getOverflow();
            const tableOverflow = await getTableOverflow();

            if (overflow > 0 || tableOverflow > 0) {
                wideningSteps.push({overflow, tableOverflow, width});
            }
        }

        expect(wideningSteps, 'window widths at which the page or the table scrolls sideways').toEqual([]);

        await expect.poll(getImageGaps).toEqual(Array(LAYOUT_TITLES.length + 3).fill(0));

        expect(await getOverflow()).toBe(0);
        expect(await getTableOverflow()).toBe(0);

        await clickWhenPointerArrives(app.getByRole('button', {name: 'Add request'}));

        await expect(getRows(app, 'Requests per month')).toHaveText(toMonthRows({'Nov 2026': 1}));
    });
});
