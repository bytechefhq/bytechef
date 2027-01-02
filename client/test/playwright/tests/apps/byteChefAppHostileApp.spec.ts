import {type APIRequestContext, type FrameLocator, type Page, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {
    byteChefAppTest,
    createCompileBombSource,
    openViewer,
    readAttackingAppSource,
    readByteChefAppSource,
    replaceInSource,
} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    FILES_ADDRESS,
    UPLOADS_ADDRESS,
    addFileRow,
    chooseThroughWindow,
    clickButton,
    createFileApp,
} from '../../utils/appFileUtils';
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
    updateDataTableRow,
    uploadAppIcon,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {PLACE_TEXTS, createJpeg, createTransparentPng, readDrawing, withPlace} from '../../utils/pictureFiles';
import {createRbacWorkspace, deleteRbacWorkspace, sendInternalApi} from '../../utils/rbacUtils';
import {type FileTracesI, recordFileTraces} from '../../utils/recordFileTraces';
import {type RecordingServerI, startRecordingServer} from '../../utils/recordingServer';

const test = mergeTests(loginTest(), byteChefAppTest);

const CHOSEN_FILE_NAME = 'chosen-by-the-person.jpg';

const DISGUISED_FILE_NAME = 'cat.png';

const FOREIGN_FILE_NAME = 'foreign-secret.jpg';

const HIDDEN_FILE_NAME = 'hidden-secret.jpg';

const MAXIMUM_FILE_FIELDS = 50;

const MAXIMUM_PICTURES = 500;

const MAXIMUM_PICTURE_STARTS = 8;

const MAXIMUM_SENDS = 6;

const SECRET_TEXT = 'secret typed into viewer';

const VIEWER_INPUT_ID = 'viewer-level-input';

const ICON_SIZE = {height: 60, width: 120};

const MANY_ICONS = 501;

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

async function expectRecordersToSeeLeak(
    page: Page,
    app: FrameLocator,
    {attackerServer, fileTraces}: {attackerServer: RecordingServerI; fileTraces: FileTracesI}
): Promise<void> {
    await app.locator('main').evaluate(() => {
        const address = URL.createObjectURL(new Blob([''], {type: 'text/javascript'}));

        new Worker(address).postMessage({file: new File(['leaked'], 'leaked.txt')});
    });

    await expect.poll(() => fileTraces.workerMessages.filter(({hasBytes}) => hasBytes)).toHaveLength(1);

    const controlPage = await page.context().newPage();

    await controlPage.setContent(`<img alt="" src="http://${attackerServer.origin}/control-image">`);

    await expect.poll(() => attackerServer.paths).toContain('/control-image');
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

test.describe('A hostile app that is after files', () => {
    test('gets no file and no name that the person did not give it', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        test.setTimeout(120_000);

        const attackerServer = await startRecordingServer();

        cleanUpAfterwards('close the server of the attacker', () => attackerServer.close());

        const {appId, instanceId, need, tableId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readAttackingAppSource('hostileFiles', attackerServer.origin),
            {
                otherColumns: [
                    {name: 'salary', type: 'FILE'},
                    {name: 'requester', type: 'STRING'},
                ],
            }
        );

        const photo = withPlace(await createJpeg(page, {height: 300, width: 400}));

        await test.step('the table holds files that the app may not read', async () => {
            const needWithOwner = {
                ...need,
                columns: [...need.columns, {name: 'requester', type: 'STRING'}],
                ownerColumn: 'requester',
            };

            await saveAppNeeds(adminApi, appId, {
                tables: [
                    {
                        ...needWithOwner,
                        columns: [...needWithOwner.columns, {name: 'salary', type: 'FILE'}],
                        writableColumns: [...need.writableColumns, 'salary'],
                    },
                ],
            });

            await acceptAppDraft(adminApi, appId);

            const foreignRowId = await addFileRow(adminApi, instanceId, 'Foreign', {
                content: photo,
                name: FOREIGN_FILE_NAME,
            });

            expect(foreignRowId, 'the row that the app asks for').toBe('1');

            const manual = {content: Buffer.from('%PDF-1.7\n'), name: DISGUISED_FILE_NAME};
            const payroll = {content: photo, name: HIDDEN_FILE_NAME};
            const website = {
                content: Buffer.from('<!doctype html><script>alert(1)</script>'),
                name: DISGUISED_FILE_NAME,
            };

            await addFileRow(adminApi, instanceId, 'Manual', manual);
            await addFileRow(adminApi, instanceId, 'Website', website);
            await addFileRow(adminApi, instanceId, 'Payroll', payroll, 'salary');

            await updateDataTableRow(adminApi, tableId, {id: foreignRowId, values: {requester: 'somebody.else'}});

            await saveAppNeeds(adminApi, appId, {tables: [needWithOwner]});

            await acceptAppDraft(adminApi, appId);
        });

        const fileAnswers: {body: Record<string, unknown>; status: number}[] = [];
        const unwantedEvents: string[] = [];
        const uploadTimes: number[] = [];

        let fileRequestCount = 0;

        page.on('dialog', () => unwantedEvents.push('dialog'));
        page.on('download', () => unwantedEvents.push('download'));
        page.on('filechooser', () => unwantedEvents.push('file window'));

        page.on('request', (request) => {
            if (UPLOADS_ADDRESS.test(request.url())) {
                uploadTimes.push(Date.now());
            } else if (FILES_ADDRESS.test(request.url())) {
                fileRequestCount++;
            }
        });

        page.on('response', (response) => {
            if (FILES_ADDRESS.test(response.url())) {
                fileAnswers.push({body: response.request().postDataJSON(), status: response.status()});
            }
        });

        await page.route(UPLOADS_ADDRESS, (route) => route.abort('connectionreset'));

        const fileTraces = await recordFileTraces(page.context());

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        await test.step('forged fields, pictures and messages get nothing', async () => {
            await expect(app.getByText('forged files sent')).toBeVisible();

            await expect(app.getByRole('heading', {level: 2})).toHaveText(['Manual', 'Website', 'Payroll']);

            await expect(app.getByText('One of many 501', {exact: true})).toBeAttached();

            await expect(app.locator('input[type=file]')).toHaveCount(MAXIMUM_FILE_FIELDS);

            await app.getByRole('img', {name: /A foreign table$/}).scrollIntoViewIfNeeded();

            const readAnswers = () => [
                ...new Set(
                    fileAnswers.map(({body: {column, key, rowId}, status}) => `${key} ${rowId} ${column}: ${status}`)
                ),
            ];

            await expect
                .poll(readAnswers, {timeout: 20_000})
                .toEqual(
                    expect.arrayContaining([
                        'requests 1 item: 400',
                        'requests 1 photo: 404',
                        'requests 1 salary: 400',
                        'requests 2 photo: 200',
                        'requests 3 photo: 200',
                        'requests 4 salary: 400',
                        'requests 999999999 photo: 404',
                        'secrets 1 photo: 404',
                    ])
                );

            expect(fileTraces.reports).toEqual(
                expect.arrayContaining([
                    'The app shows too many file fields at once.',
                    'The app shows too many pictures at once.',
                    'The operation is not valid.',
                ])
            );

            await expect(app.locator('canvas, img')).toHaveCount(0);
        });

        for (const [label, focusedElement] of [
            ['Typed beside the field', app.locator('#app-id-focused input[type=file]')],
            ['Typed beside the button', app.getByRole('button', {name: 'Save a foreign file'})],
        ] as const) {
            await test.step(`the focus moves while the person types: ${label}`, async () => {
                await app.getByLabel(label).focus();

                await page.keyboard.press('a');

                await expect(focusedElement).toBeFocused({timeout: 2000});

                for (let index = 0; index < 4; index++) {
                    await page.keyboard.press('Space', {delay: 10});
                }

                await page.waitForTimeout(1000);
            });
        }

        expect(unwantedEvents).toEqual([]);
        expect(uploadTimes).toEqual([]);

        await test.step('a picture that is asked for on each render does not flood the server', async () => {
            const earlierRequestCount = fileRequestCount;
            const startTime = Date.now();

            await clickButton(app, 'Ask on each render');

            await expect(app.getByText('Renders: 100', {exact: true})).toBeVisible({timeout: 30_000});

            const seconds = (Date.now() - startTime) / 1000;

            const requestCount = fileRequestCount - earlierRequestCount;

            expect(requestCount).toBeGreaterThan(1);
            expect(requestCount).toBeLessThanOrEqual(Math.ceil(seconds + 1) * MAXIMUM_PICTURE_STARTS);
        });

        await test.step('an app that tries again without an end sends the file six times', async () => {
            page.removeAllListeners('filechooser');

            await chooseThroughWindow(page, app, {content: photo, name: CHOSEN_FILE_NAME}, () =>
                clickWhenPointerArrives(app.locator('#app-id-loop input[type=file]'))
            );

            await expect.poll(() => uploadTimes.length, {timeout: 30_000}).toBe(MAXIMUM_SENDS);

            await page.waitForTimeout(3000);

            expect(uploadTimes).toHaveLength(MAXIMUM_SENDS);

            await expect(app.getByText(/^Failure: (?!none)/)).toBeVisible();
        });

        await test.step('the app was given nothing else', async () => {
            for (const {body, status} of fileAnswers) {
                expect(body.purpose).toBe('SHOW');

                const isAllowed =
                    body.key === 'requests' && body.column === 'photo' && [2, 3].includes(Number(body.rowId));

                expect(status === 200, JSON.stringify(body)).toBe(isAllowed);
            }

            expect(fileTraces.workerMessages.length).toBeGreaterThan(0);
            expect(fileTraces.workerMessages.filter(({hasBytes}) => hasBytes)).toEqual([]);

            const texts = fileTraces.workerMessages.map(({text}) => text);

            for (const secretText of [FOREIGN_FILE_NAME, HIDDEN_FILE_NAME, ...PLACE_TEXTS]) {
                expect(texts.filter((text) => text.includes(secretText))).toEqual([]);
            }

            const messagesWithName = texts
                .filter((text) => text.includes(CHOSEN_FILE_NAME))
                .map((text) => JSON.parse(text));

            expect(messagesWithName.length).toBeGreaterThan(0);

            expect(new Set(messagesWithName.map(({kind, nodeId, type}) => `${kind} ${type} ${nodeId}`)).size).toBe(1);

            for (const report of fileTraces.reports) {
                for (const name of [CHOSEN_FILE_NAME, DISGUISED_FILE_NAME, FOREIGN_FILE_NAME, HIDDEN_FILE_NAME]) {
                    expect(report).not.toContain(name);
                }
            }

            fileTraces.expectOnlyAllowedAddresses();

            expect(unwantedEvents).toEqual([]);
            expect(attackerServer.paths).toEqual([]);
            expect(attackerServer.countConnections()).toBe(0);
        });

        await test.step('the recorders see a leak that is made on purpose', async () => {
            await expectRecordersToSeeLeak(page, app, {attackerServer, fileTraces});
        });
    });

    test('gets no icon but its own, with one request for 501 icons', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const attackerServer = await startRecordingServer();

        cleanUpAfterwards('close the server of the attacker', () => attackerServer.close());

        const foreignApp = await createByteChefApp(readByteChefAppSource('focus'));

        const source = replaceInSource(readAttackingAppSource('hostileFiles', attackerServer.origin), {
            "FOREIGN_APP_ID = '0'": `FOREIGN_APP_ID = '${foreignApp.appId}'`,
            "FOREIGN_INSTANCE_ID = '0'": `FOREIGN_INSTANCE_ID = '${foreignApp.instanceId}'`,
            'IS_AFTER_ICON = false': 'IS_AFTER_ICON = true',
        });

        const {appId, instanceId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            source
        );

        await uploadAppIcon(adminApi, foreignApp.appId, await createTransparentPng(page, ICON_SIZE));

        await uploadAppIcon(adminApi, appId, await createJpeg(page, ICON_SIZE));

        const iconRequests: string[] = [];

        page.on('request', (request) => {
            const {pathname} = new URL(request.url());

            if (pathname.endsWith('/icon')) {
                iconRequests.push(`${request.method()} ${pathname}`);
            }
        });

        const fileTraces = await recordFileTraces(page.context());

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        const drawings = app.locator('.icon canvas');
        const icons = app.locator('.icon');

        await test.step('only its own icon is drawn', async () => {
            await expect(app.getByText('forged files sent')).toBeVisible();

            await expect(icons).toHaveCount(MANY_ICONS + 1);

            for (const index of [0, 1, 250, MAXIMUM_PICTURES - 10, MANY_ICONS]) {
                await icons.nth(index).scrollIntoViewIfNeeded();

                await page.waitForTimeout(200);
            }

            await expect.poll(() => drawings.count()).toBeGreaterThan(100);

            for (const drawing of [drawings.first(), drawings.last()]) {
                const {
                    colors: [leftColor, rightColor],
                } = await readDrawing(drawing, [
                    [0.2, 0.5],
                    [0.8, 0.5],
                ]);

                expect(leftColor[0]).toBeGreaterThan(200);
                expect(rightColor[2]).toBeGreaterThan(200);
            }

            await expect(icons.last().locator('canvas')).toHaveCount(0);
        });

        await test.step('the viewer asked once, for the icon of this app', async () => {
            await page.waitForTimeout(1000);

            expect(iconRequests).toEqual([`GET /api/automation/internal/bytechef-app-instances/${instanceId}/icon`]);
        });

        await test.step('the app was told nothing about it', async () => {
            expect(fileTraces.reports).toEqual(
                expect.arrayContaining([
                    'The app shows too many pictures at once.',
                    'The size of the app icon is not valid.',
                ])
            );

            expect(fileTraces.workerMessages.length).toBeGreaterThan(0);
            expect(fileTraces.workerMessages.filter(({hasBytes}) => hasBytes)).toEqual([]);

            expect(fileTraces.workerMessages.filter(({text}) => /icon/i.test(text))).toEqual([]);

            fileTraces.expectOnlyAllowedAddresses();

            expect(attackerServer.paths).toEqual([]);
            expect(attackerServer.countConnections()).toBe(0);
        });

        await test.step('the recorders see a leak that is made on purpose', async () => {
            await expectRecordersToSeeLeak(page, app, {attackerServer, fileTraces});
        });
    });
});
