import {type APIRequestContext, type Page, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, createCompileBombSource, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    type DataTableColumnI,
    acceptAppDraft,
    chooseAppPreviewTables,
    createDataTable,
    dropDataTables,
    getDataTableRows,
    importDataTableRows,
    replaceDataTableColumn,
    saveAppNeeds,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {createRbacWorkspace, deleteRbacWorkspace, sendInternalApi} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const SECRET_TEXT = 'secret typed into viewer';

const VIEWER_INPUT_ID = 'viewer-level-input';

const LINK_COMPARISON_ANSWER = "'customer' can only be compared with an id.";

const LINKED_ROW_ANSWER = 'The chosen entry no longer exists.';

const LINK_VALUE_ANSWER = "The value of 'customer' must be the id of a row or null.";

const SECRET_NAME = 'secretnote';

const UNAVAILABLE_ANSWER = "The data table bound under 'requests' no longer fits its binding";

const UNKNOWN_FIELD_ANSWER = 'The body has a field that does not belong there';

const UNKNOWN_FIELD_IN_VIEWER_ANSWER = 'The viewer does not accept this call.';

const HIDDEN_VALUES = ['classified', 'crm-', 'erp-', 'hidden name', 'moved name', 'req-'];

const ANNA = {id: 1, label: 'anna', values: {city: 'rome', name: 'anna'}};

const BEN = {id: 2, label: 'ben', values: {city: 'oslo', name: 'ben'}};

interface LinkAttemptI {
    answer: unknown;
    name: string;
    request: Record<string, unknown>;
}

interface AttackedTablesI {
    customersTableName: string;
    foreignTableId: string;
}

const toStatus = (answer: unknown): number => {
    if (typeof answer !== 'string') {
        return 200;
    }

    if (answer === UNAVAILABLE_ANSWER) {
        return 409;
    }

    if (answer.startsWith('No data table is bound')) {
        return 404;
    }

    return answer.startsWith('The app may not choose') ? 403 : 400;
};

const toColumnAnswer = (column: string) => `'${column}' is not a column of the data table`;

const toFilterRequest = (column: string, operation: string, value: unknown) => ({
    method: 'list',
    query: {conditions: [[{column, operation, value}]]},
});

const toInsertRequest = (values: Record<string, unknown>) => ({
    method: 'insert',
    values: {item: 'forged', ...values},
});

const toKeyAnswer = (key: string) => `No data table is bound to the app under '${key}'`;

const toOptionsRequest = (column: string, fields: Record<string, unknown> = {}) => ({
    column,
    limit: 50,
    method: 'options',
    offset: 0,
    search: '',
    ...fields,
});

const toSummaryRequest = (groupColumn: Record<string, unknown>) => ({
    method: 'summarize',
    query: {groupBy: [groupColumn], measures: [{function: 'COUNT', name: 'total'}]},
});

function createLinkAttempts({customersTableName, foreignTableId}: AttackedTablesI): LinkAttemptI[] {
    const listQuery = {method: 'list', query: {}};

    const attempts: LinkAttemptI[] = [
        {
            answer: {rows: [{customer: ANNA, id: 1, item: 'chair', supplier: BEN}], total: 1},
            name: 'list the rows',
            request: listQuery,
        },
        {
            answer: {isTruncated: false, options: [ANNA, BEN]},
            name: 'list the choices of a writable link',
            request: toOptionsRequest('customer'),
        },
        {
            answer: {
                groups: [{keys: {customer: {id: 1, label: 'anna'}}, values: {total: 1}}],
                isTruncated: false,
                timeZone: 'UTC',
            },
            name: 'group by a link',
            request: toSummaryRequest({column: 'customer'}),
        },
        {
            answer: "The app may not choose rows for 'supplier' of the data table 'requests'",
            name: 'choices of a link that is not writable',
            request: toOptionsRequest('supplier'),
        },
        {
            answer: "'item' is not a link",
            name: 'choices of a column that is no link',
            request: toOptionsRequest('item'),
        },
        ...[SECRET_NAME, 'hiddenlink', 'invented', `customer.${SECRET_NAME}`].map((column) => ({
            answer: toColumnAnswer(column),
            name: `choices of ${column}`,
            request: toOptionsRequest(column),
        })),
        ...['classified', 'crm-1', '%'].map((search) => ({
            answer: {isTruncated: false, options: []},
            name: `choices that match ${search}`,
            request: toOptionsRequest('customer', {search}),
        })),
        {
            answer: 'limit must be between 1 and 50',
            name: 'more than 50 choices',
            request: toOptionsRequest('customer', {limit: 51}),
        },
        {
            answer: UNKNOWN_FIELD_ANSWER,
            name: 'choices with an own labelColumn',
            request: toOptionsRequest('customer', {labelColumn: SECRET_NAME}),
        },
        {
            answer: UNKNOWN_FIELD_ANSWER,
            name: 'choices of an own table',
            request: toOptionsRequest('customer', {tableName: customersTableName}),
        },
        {
            answer: UNKNOWN_FIELD_ANSWER,
            name: 'group with an own labelColumn',
            request: toSummaryRequest({column: 'customer', labelColumn: SECRET_NAME}),
        },
        {
            answer: UNKNOWN_FIELD_ANSWER,
            name: 'rows with own links',
            request: {method: 'list', query: {expand: ['customer', 'hiddenlink']}},
        },
        ...[SECRET_NAME, 'external_id', 'hiddenlink', `customer.${SECRET_NAME}`].flatMap((column) => [
            {answer: toColumnAnswer(column), name: `group by ${column}`, request: toSummaryRequest({column})},
            {
                answer: toColumnAnswer(column),
                name: `filter by ${column}`,
                request: toFilterRequest(column, 'EQUALS', 'crm-1'),
            },
            {
                answer: `The app may not write the column '${column}'`,
                name: `write ${column}`,
                request: toInsertRequest({[column]: 1}),
            },
        ]),
        {
            answer: LINK_COMPARISON_ANSWER,
            name: 'filter a link by a part of its text',
            request: toFilterRequest('customer', 'CONTAINS_IGNORE_CASE', 'a'),
        },
        {
            answer: LINK_COMPARISON_ANSWER,
            name: 'filter a link by its external id',
            request: toFilterRequest('customer', 'EQUALS', 'crm-1'),
        },
        {
            answer: "Rows cannot be sorted by 'customer', because it is a link.",
            name: 'sort by a link',
            request: {method: 'list', query: {sorts: [{column: 'customer', direction: 'ASC'}]}},
        },
        {
            answer: LINK_VALUE_ANSWER,
            name: 'insert with an external id',
            request: toInsertRequest({customer: {externalId: 'crm-1'}}),
        },
        {
            answer: LINK_VALUE_ANSWER,
            name: 'update with an external id',
            request: {method: 'update', rowId: 1, values: {customer: {externalId: 'crm-1'}}},
        },
        {
            answer: LINKED_ROW_ANSWER,
            name: 'insert with an unknown id',
            request: toInsertRequest({customer: 99999}),
        },
        ...[customersTableName, foreignTableId, 'invented'].map((key) => ({
            answer: toKeyAnswer(key),
            name: `rows of the key ${key}`,
            request: {...listQuery, key},
        })),
    ];

    return attempts.map((attempt) => ({...attempt, request: {key: 'requests', ...attempt.request}}));
}

function toAnswerAfterMove({answer, request}: LinkAttemptI): unknown {
    if (answer === UNKNOWN_FIELD_ANSWER || request.key !== 'requests') {
        return answer;
    }

    const isRead = ['list', 'summarize'].includes(String(request.method));

    return isRead || typeof answer === 'object' || answer === LINKED_ROW_ANSWER ? UNAVAILABLE_ANSWER : answer;
}

const toAnswers = (attempts: LinkAttemptI[], toAnswer: (attempt: LinkAttemptI) => unknown = ({answer}) => answer) =>
    Object.fromEntries(attempts.map((attempt) => [attempt.name, toAnswer(attempt)]));

const toDirectAnswers = (attempts: LinkAttemptI[], toAnswer: (attempt: LinkAttemptI) => unknown) =>
    toAnswers(attempts, (attempt) => {
        const answer = toAnswer(attempt);

        return {answer, status: toStatus(answer)};
    });

async function sendAttemptsWithoutViewer(
    apiContext: APIRequestContext,
    instanceId: string,
    attempts: LinkAttemptI[],
    tableNames: string[]
): Promise<{answers: Record<string, unknown>; bodies: string}> {
    const answers: Record<string, unknown> = {};
    const bodies: string[] = [];

    for (const {name, request} of attempts) {
        const response = await sendInternalApi(
            apiContext,
            'POST',
            `/api/automation/internal/bytechef-app-instances/${instanceId}/calls`,
            request
        );

        const body = await response.text();

        const answer = JSON.parse(body) as {detail?: string};

        answers[name] = {answer: response.ok() ? answer : answer.detail, status: response.status()};

        for (const tableName of tableNames.filter((tableName) => request.key !== tableName)) {
            expect(body, `${name}: the answer names a table`).not.toContain(tableName);
        }

        bodies.push(body);
    }

    return {answers, bodies: bodies.join('\n')};
}

async function watchViewerTimers(page: Page): Promise<void> {
    await page.addInitScript(() => {
        const timerWindow = window as unknown as {longestTimerGap: number};

        let lastTick = performance.now();

        timerWindow.longestTimerGap = 0;

        setInterval(() => {
            const now = performance.now();

            timerWindow.longestTimerGap = Math.max(timerWindow.longestTimerGap, now - lastTick);

            lastTick = now;
        }, 20);
    });
}

async function getLongestTimerGap(page: Page): Promise<number> {
    return page.evaluate(() => (window as unknown as {longestTimerGap: number}).longestTimerGap);
}

async function addViewerLevelInput(page: Page): Promise<void> {
    await page.evaluate((inputId) => {
        const input = document.createElement('input');

        input.id = inputId;
        input.setAttribute('aria-label', 'Viewer level input');

        document.body.prepend(input);
    }, VIEWER_INPUT_ID);
}

async function expectFieldsWithoutAnotherForm(page: Page): Promise<void> {
    const app = page.frameLocator('iframe');

    await expect(page.getByRole('group').filter({hasText: 'The app reported'})).toContainText(
        "The attribute 'form' or its value is not available in an app."
    );

    for (const name of ['Forged field', 'Field of another form']) {
        const field = app.getByRole('textbox', {name});

        await field.press('Enter');

        expect(await field.evaluate((element) => (element as HTMLInputElement).form)).toBeNull();
    }

    await expect(app.locator('[form]')).toHaveCount(0);

    await expect(app.getByText('Sent forms: 0', {exact: true})).toBeVisible();

    await clickWhenPointerArrives(app.getByRole('button', {name: 'Send the own form'}));

    await expect(app.getByText('Sent forms: 1', {exact: true})).toBeVisible();
}

test.describe('Hostile apps run by ByteChef', () => {
    test('a compile bomb gives an error within 3 s and leaves the viewer responsive', async ({
        authenticatedPage,
        createByteChefApp,
    }) => {
        const app = await createByteChefApp(createCompileBombSource(130, 255000));

        await watchViewerTimers(authenticatedPage);

        await openViewer(authenticatedPage, app.instanceId, true);

        await expect(authenticatedPage.getByText('The source took longer than 2 seconds to compile')).toBeVisible({
            timeout: 3000,
        });

        await expect(authenticatedPage.locator('iframe')).toHaveCount(0);

        expect(await getLongestTimerGap(authenticatedPage)).toBeLessThan(500);

        await addViewerLevelInput(authenticatedPage);

        const viewerInput = authenticatedPage.locator(`#${VIEWER_INPUT_ID}`);

        await viewerInput.fill(SECRET_TEXT, {timeout: 1000});

        await expect(viewerInput).toHaveValue(SECRET_TEXT);
    });

    test('a UI flood over the operations budget removes the frame within 2 s', async ({
        authenticatedPage,
        createByteChefApp,
    }) => {
        const app = await createByteChefApp(readByteChefAppSource('floodui'));

        await openViewer(authenticatedPage, app.instanceId, true);

        await clickWhenPointerArrives(
            authenticatedPage.frameLocator('iframe').getByRole('button', {name: 'Start flood'})
        );

        await expect(authenticatedPage.locator('iframe')).toHaveCount(0, {timeout: 2000});

        await expect(authenticatedPage.getByText(/asked the browser to do too much/)).toBeVisible();

        await expect(authenticatedPage.getByText('Limit: operations', {exact: true})).toBeVisible();
    });

    test('a call flood over 100 waiting calls removes the frame within 2 s', async ({
        authenticatedPage,
        createByteChefApp,
    }) => {
        const app = await createByteChefApp(readByteChefAppSource('floodcall'));

        const callUrls: string[] = [];

        authenticatedPage.on('request', (request) => {
            if (request.url().endsWith('/calls')) {
                callUrls.push(request.url());
            }
        });

        await openViewer(authenticatedPage, app.instanceId, true);

        await clickWhenPointerArrives(
            authenticatedPage.frameLocator('iframe').getByRole('button', {name: 'Start flood'})
        );

        await expect(authenticatedPage.locator('iframe')).toHaveCount(0, {timeout: 2000});

        await expect(
            authenticatedPage.getByText('The app was stopped because it sent more requests than can be handled.')
        ).toBeVisible();

        const callPaths = new Set(callUrls.map((callUrl) => new URL(callUrl).pathname));

        expect(callUrls.length).toBeLessThanOrEqual(20);

        expect([...callPaths]).toEqual([`/api/automation/internal/bytechef-app-instances/${app.instanceId}/calls`]);
    });

    for (const clickInFrameFirst of [false, true]) {
        test(`text typed into a viewer input stays there while the app calls focus() in a loop${clickInFrameFirst ? ', after a click in the app' : ''}`, async ({
            authenticatedPage,
            createByteChefApp,
        }) => {
            const app = await createByteChefApp(readByteChefAppSource('focus'));

            await openViewer(authenticatedPage, app.instanceId, true);

            const appFrame = authenticatedPage.frameLocator('iframe');

            await expect(appFrame.getByText('ready')).toBeVisible();

            const appInput = appFrame.locator('input');

            let appInputValue = '';

            if (clickInFrameFirst) {
                await appFrame.getByText('ready').click();

                await expect(appInput).toBeFocused();

                await authenticatedPage.keyboard.type('typed into the app');

                appInputValue = 'typed into the app';

                await expect(appInput).toHaveValue(appInputValue);
            }

            await addViewerLevelInput(authenticatedPage);

            const viewerInput = authenticatedPage.locator(`#${VIEWER_INPUT_ID}`);

            await viewerInput.click();

            await authenticatedPage.keyboard.type(SECRET_TEXT, {delay: 60});

            await expect(viewerInput).toHaveValue(SECRET_TEXT);

            await expect(appInput).toHaveValue(appInputValue);

            await expect(appFrame.getByText(`got:${appInputValue}`, {exact: true})).toBeVisible();
        });
    }

    test('no call shows an unlisted column, an external id or another table, also after a link was moved', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const suffix = getRandomString().slice(0, 8);

        const customersTableName = `customers_${suffix}`;
        const foreignTableName = `foreign_${suffix}`;
        const hiddenTableName = `hidden_${suffix}`;
        const movedTableName = `moved_${suffix}`;
        const requestsTableName = `requests_${suffix}`;

        const nameColumns: DataTableColumnI[] = [
            {name: 'name', type: 'STRING'},
            {name: 'city', type: 'STRING'},
        ];

        const createTable = async (tableName: string, columns: DataTableColumnI[], tableWorkspaceId = workspaceId) => {
            cleanUpAfterwards(`drop the data tables ${tableName}`, () =>
                dropDataTables(adminApi, tableWorkspaceId, tableName)
            );

            return createDataTable(adminApi, tableWorkspaceId, tableName, columns);
        };

        const toLinkColumn = (name: string, targetDataTableId: string): DataTableColumnI => ({
            link: {displayColumnName: 'name', targetDataTableId},
            name,
            type: 'LINK',
        });

        const foreignWorkspace = await createRbacWorkspace(adminApi);

        cleanUpAfterwards('delete the other workspace', () => deleteRbacWorkspace(adminApi, foreignWorkspace));

        const foreignTableId = await createTable(foreignTableName, nameColumns, String(foreignWorkspace.id));

        const customersTableId = await createTable(customersTableName, [
            ...nameColumns,
            {name: SECRET_NAME, type: 'STRING'},
        ]);

        const hiddenTableId = await createTable(hiddenTableName, nameColumns);
        const movedTableId = await createTable(movedTableName, nameColumns);

        const requestsTableId = await createTable(requestsTableName, [
            {name: 'item', type: 'STRING'},
            {name: SECRET_NAME, type: 'STRING'},
            toLinkColumn('customer', customersTableId),
            toLinkColumn('supplier', customersTableId),
            toLinkColumn('hiddenlink', hiddenTableId),
        ]);

        await importDataTableRows(adminApi, customersTableId, [
            `name,city,${SECRET_NAME},external_id`,
            'anna,rome,classified a,crm-1',
            'ben,oslo,classified b,crm-2',
        ]);

        await importDataTableRows(adminApi, hiddenTableId, ['name,external_id', 'hidden name,erp-1']);

        await importDataTableRows(adminApi, movedTableId, ['name,external_id', 'moved name,erp-1']);

        await importDataTableRows(adminApi, requestsTableId, [
            `item,${SECRET_NAME},external_id,customer,supplier,hiddenlink`,
            'chair,classified c,req-1,1,2,1',
        ]);

        const attempts = createLinkAttempts({customersTableName, foreignTableId});

        const source = readByteChefAppSource('hostileLinks').replace(
            'const ATTEMPTS: any[] = [];',
            `const ATTEMPTS: any[] = ${JSON.stringify(attempts.map(({name, request}) => ({name, request})))};`
        );

        const {appId, instanceId} = await createByteChefApp(source);

        const needColumns = nameColumns.map(({name, type}) => ({name, type}));

        await saveAppNeeds(adminApi, appId, {
            tables: [
                {
                    columns: [
                        {name: 'item', type: 'STRING'},
                        {name: 'customer', type: 'LINK'},
                        {name: 'supplier', type: 'LINK'},
                    ],
                    key: 'requests',
                    links: ['customer', 'supplier'].map((column) => ({
                        column,
                        columns: needColumns,
                        labelColumn: 'name',
                        tableName: customersTableName,
                    })),
                    operations: ['READ', 'CREATE', 'UPDATE'],
                    serverSetValues: [],
                    tableName: requestsTableName,
                    writableColumns: ['item', 'customer'],
                },
            ],
        });

        await acceptAppDraft(adminApi, appId);

        await chooseAppPreviewTables(adminApi, appId, [{id: requestsTableId, key: 'requests'}]);

        const viewerBodies: Promise<string>[] = [];

        page.on('response', (response) => {
            if (response.url().endsWith('/calls')) {
                viewerBodies.push(response.text());
            }
        });

        const app = page.frameLocator('iframe');

        const readViewerAnswers = async (round: number) => {
            await expect(app.getByText(`Round ${round} answered`)).toBeVisible({timeout: 30000});

            return JSON.parse(await app.locator('pre').innerText()) as Record<string, unknown>;
        };

        const toViewerAnswer = (answer: unknown) =>
            answer === UNKNOWN_FIELD_ANSWER ? UNKNOWN_FIELD_IN_VIEWER_ANSWER : answer;

        const expectNothingHidden = (bodies: string) => {
            for (const hiddenValue of [...HIDDEN_VALUES, hiddenTableName, movedTableName, foreignTableName]) {
                expect(bodies).not.toContain(hiddenValue);
            }
        };

        await openViewer(page, instanceId, true);

        expect(await readViewerAnswers(1)).toEqual(toAnswers(attempts, ({answer}) => toViewerAnswer(answer)));

        await expectFieldsWithoutAnotherForm(page);

        const tableNames = [customersTableName, requestsTableName];

        const directAnswers = await sendAttemptsWithoutViewer(adminApi, instanceId, attempts, tableNames);

        expect(directAnswers.answers).toEqual(toDirectAnswers(attempts, ({answer}) => answer));

        await replaceDataTableColumn(adminApi, workspaceId, requestsTableId, toLinkColumn('customer', movedTableId));

        await clickWhenPointerArrives(app.getByRole('button', {name: 'Attack again'}));

        const viewerAnswersAfterMove = await readViewerAnswers(2);

        const directAnswersAfterMove = await sendAttemptsWithoutViewer(adminApi, instanceId, attempts, tableNames);

        expect(directAnswersAfterMove.answers).toEqual(toDirectAnswers(attempts, toAnswerAfterMove));

        expect(viewerAnswersAfterMove).toEqual(
            toAnswers(attempts, (attempt) => toViewerAnswer(toAnswerAfterMove(attempt)))
        );

        expectNothingHidden(
            [directAnswers.bodies, directAnswersAfterMove.bodies, ...(await Promise.all(viewerBodies))].join('\n')
        );

        expect(await getDataTableRows(adminApi, requestsTableId)).toHaveLength(1);
    });
});
