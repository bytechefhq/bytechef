import {type APIRequestContext, type FrameLocator, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {
    type ByteChefAppFixturesType,
    byteChefAppTest,
    openViewer,
    readByteChefAppSource,
} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {openDeployedApps} from '../../utils/appPageUtils';
import {
    acceptAppDraft,
    activateApp,
    chooseAppPreviewTables,
    confirmAppNeeds,
    createDataTable,
    deleteDataTableRow,
    deployAppProject,
    dropDataTables,
    enableAppInstance,
    enableProjectDeployment,
    getDataTableRows,
    getDeployedApps,
    importDataTableRows,
    publishAppProject,
    replaceDataTableColumn,
    saveAppNeeds,
    updateDataTableRow,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {ENVIRONMENT_IDS} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const FIRST_CHOICES = 50;

const LAST_CUSTOMER = 'zoe';

const SUPPLIER_NAME = 'supplier of the other table';

const UNAVAILABLE_MESSAGE = "The data table bound under 'requests' no longer fits its binding";

const CUSTOMER_LINES = [
    ...Array.from({length: 57}, (_, index) => `customer ${String(index + 1).padStart(2, '0')},rome`),
    'smith,berlin',
    'smith,paris',
    `${LAST_CUSTOMER},oslo`,
];

interface CustomerAppI {
    appId: string;
    customerIds: Record<string, string>;
    customersTableId: string;
    instanceId: string;
    projectId: number;
    requestsTableId: string;
    suppliersTableId: string;
}

interface CustomerAppProps extends Pick<ByteChefAppFixturesType, 'cleanUpAfterwards' | 'createByteChefApp'> {
    adminApi: APIRequestContext;
    workspaceId: string;
}

async function createCustomerApp({
    adminApi,
    cleanUpAfterwards,
    createByteChefApp,
    workspaceId,
}: CustomerAppProps): Promise<CustomerAppI> {
    const suffix = getRandomString().slice(0, 8);

    const customersTableName = `customers_${suffix}`;
    const requestsTableName = `requests_${suffix}`;
    const suppliersTableName = `suppliers_${suffix}`;

    for (const tableName of [customersTableName, suppliersTableName, requestsTableName]) {
        cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));
    }

    const customersTableId = await createDataTable(adminApi, workspaceId, customersTableName, [
        {name: 'name', type: 'STRING'},
        {name: 'city', type: 'STRING'},
    ]);

    const suppliersTableId = await createDataTable(adminApi, workspaceId, suppliersTableName, [
        {name: 'name', type: 'STRING'},
        {name: 'city', type: 'STRING'},
    ]);

    const requestsTableId = await createDataTable(adminApi, workspaceId, requestsTableName, [
        {name: 'item', type: 'STRING'},
        {name: 'amount', type: 'NUMBER'},
        {
            link: {displayColumnName: 'name', onDelete: 'BLOCK', targetDataTableId: customersTableId},
            name: 'customer',
            type: 'LINK',
        },
    ]);

    await importDataTableRows(adminApi, customersTableId, ['name,city', ...CUSTOMER_LINES]);

    await importDataTableRows(adminApi, suppliersTableId, ['name,city', `${SUPPLIER_NAME},hidden city`]);

    const customers = await getDataTableRows(adminApi, customersTableId);

    const customerIds = Object.fromEntries(customers.map(({id, values}) => [`${values.name},${values.city}`, id]));

    await importDataTableRows(adminApi, requestsTableId, [
        'item,amount,customer',
        `chair,1,${customerIds['smith,berlin']}`,
        `desk,2,${customerIds['smith,paris']}`,
        `lamp,3,${customerIds['smith,paris']}`,
    ]);

    const {appId, instanceId, projectId} = await createByteChefApp(readByteChefAppSource('links'));

    const customerColumns = [
        {name: 'name', type: 'STRING'},
        {name: 'city', type: 'STRING'},
    ];

    await saveAppNeeds(adminApi, appId, {
        tables: [
            {
                columns: customerColumns,
                key: 'customers',
                operations: ['READ', 'DELETE'],
                serverSetValues: [],
                tableName: customersTableName,
                writableColumns: [],
            },
            {
                columns: [
                    {name: 'item', type: 'STRING'},
                    {name: 'amount', type: 'NUMBER'},
                    {name: 'customer', type: 'LINK'},
                ],
                key: 'requests',
                links: [
                    {
                        column: 'customer',
                        columns: customerColumns,
                        labelColumn: 'name',
                        tableName: customersTableName,
                    },
                ],
                operations: ['READ', 'CREATE', 'UPDATE'],
                serverSetValues: [],
                tableName: requestsTableName,
                writableColumns: ['item', 'amount', 'customer'],
            },
        ],
    });

    await acceptAppDraft(adminApi, appId);

    await chooseAppPreviewTables(adminApi, appId, [
        {id: customersTableId, key: 'customers'},
        {id: requestsTableId, key: 'requests'},
    ]);

    return {appId, customerIds, customersTableId, instanceId, projectId, requestsTableId, suppliersTableId};
}

const getChartRows = (app: FrameLocator) =>
    app.getByRole('group', {exact: true, name: 'Requests per customer'}).getByRole('row');

const getCustomerSelect = (app: FrameLocator) => app.getByRole('combobox', {name: 'Customer'});

const getRequestRow = (app: FrameLocator, item: string) =>
    app.getByRole('row').filter({has: app.getByRole('button', {exact: true, name: `Edit ${item}`})});

const pointCustomerAtSuppliers = (
    apiContext: APIRequestContext,
    workspaceId: string,
    {requestsTableId, suppliersTableId}: CustomerAppI
) =>
    replaceDataTableColumn(apiContext, workspaceId, requestsTableId, {
        link: {displayColumnName: 'name', onDelete: 'BLOCK', targetDataTableId: suppliersTableId},
        name: 'customer',
        type: 'LINK',
    });

test.describe('Linked data tables in apps run by ByteChef', () => {
    test('a person finds the 60th customer by typing, saves it and keeps it while another field changes', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {customerIds, instanceId, requestsTableId} = await createCustomerApp({
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const lastCustomerId = customerIds[`${LAST_CUSTOMER},oslo`];

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        const choices = getCustomerSelect(app).locator('option:not([hidden])');
        const search = app.getByRole('searchbox', {name: 'Search'});
        const sentForms = (count: number) => app.getByText(`Sent forms${count}`, {exact: true});

        await test.step('two customers with one name stay apart in the table and in the chart', async () => {
            await expect(getRequestRow(app, 'chair')).toContainText('smithberlin');

            await expect(getRequestRow(app, 'desk')).toContainText('smithparis');

            await expect(getChartRows(app)).toHaveCount(3);

            await expect(getChartRows(app).filter({hasText: `smith (${customerIds['smith,berlin']})`})).toHaveText(
                `smith (${customerIds['smith,berlin']})1`
            );

            await expect(getChartRows(app).filter({hasText: `smith (${customerIds['smith,paris']})`})).toHaveText(
                `smith (${customerIds['smith,paris']})2`
            );
        });

        await test.step('Enter in the search does not send the form', async () => {
            await expect(choices).toHaveCount(FIRST_CHOICES);

            await expect(app.getByText('More entries exist. Type to find them.')).toBeVisible();

            await expect(choices.filter({hasText: LAST_CUSTOMER})).toHaveCount(0);

            await app.getByRole('textbox', {name: 'Item'}).fill('sofa');

            await search.fill('SMI');

            await expect(choices).toHaveText(['smith (berlin)', 'smith (paris)']);

            await getCustomerSelect(app).selectOption({label: 'smith (paris)'});

            await search.fill(LAST_CUSTOMER);

            await search.press('Enter');

            await expect(app.getByText('1 entry found. Choose it from the list.')).toBeVisible();

            await getCustomerSelect(app).selectOption({label: LAST_CUSTOMER});

            await search.press('Enter');

            await expect(sentForms(0)).toBeVisible();
        });

        await test.step('the saved customer is in the table and in the chart', async () => {
            await clickWhenPointerArrives(app.getByRole('button', {exact: true, name: 'Save'}));

            await expect(app.getByText('The request was saved')).toBeVisible();

            await expect(sentForms(1)).toBeVisible();

            await expect(getRequestRow(app, 'sofa')).toContainText(`${LAST_CUSTOMER}oslo`);

            await expect(getChartRows(app).filter({hasText: LAST_CUSTOMER})).toHaveText(`${LAST_CUSTOMER}1`);
        });

        await test.step('editing another field keeps a customer that is not among the first choices', async () => {
            await search.fill('');

            await expect(choices).toHaveCount(FIRST_CHOICES);

            await clickWhenPointerArrives(app.getByRole('button', {exact: true, name: 'Edit sofa'}));

            await expect(getCustomerSelect(app)).toHaveValue(lastCustomerId);

            await app.getByRole('textbox', {name: 'Item'}).fill('large sofa');

            await clickWhenPointerArrives(app.getByRole('button', {exact: true, name: 'Save'}));

            await expect(getRequestRow(app, 'large sofa')).toContainText(`${LAST_CUSTOMER}oslo`);

            const requests = await getDataTableRows(adminApi, requestsTableId);

            const editedRequest = requests.find(({values}) => values.item === 'large sofa');

            expect(String(editedRequest?.values.customer)).toBe(lastCustomerId);
        });

        await test.step('a filter by a customer finds only the rows of that one', async () => {
            await clickWhenPointerArrives(app.getByRole('button', {exact: true, name: 'Same customer as desk'}));

            await expect(app.getByText('Requests of smith')).toBeVisible();

            await expect(app.getByRole('button', {name: /^Edit /})).toHaveText(['Edit desk', 'Edit lamp']);
        });
    });

    test('a customer in use cannot be deleted, and a deleted one cannot be saved', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {customerIds, customersTableId, instanceId, requestsTableId} = await createCustomerApp({
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        await clickWhenPointerArrives(app.getByRole('button', {exact: true, name: 'Delete the customer of chair'}));

        await expect(
            app.getByText('This row is still used by other data and cannot be deleted.', {exact: true})
        ).toBeVisible();

        await expect(app.getByText('Customers60', {exact: true})).toBeVisible();

        expect(await getDataTableRows(adminApi, customersTableId)).toHaveLength(60);

        await app.getByRole('textbox', {name: 'Item'}).fill('sofa');

        await getCustomerSelect(app).selectOption({label: 'customer 07'});

        await deleteDataTableRow(adminApi, customersTableId, customerIds['customer 07,rome']);

        await clickWhenPointerArrives(app.getByRole('button', {exact: true, name: 'Save'}));

        await expect(app.getByText('The chosen entry no longer exists.', {exact: true})).toBeVisible();

        await expect(app.getByRole('textbox', {name: 'Item'})).toHaveValue('sofa');

        expect(await getDataTableRows(adminApi, requestsTableId)).toHaveLength(3);
    });

    test('a link that points at another table gives an error and nothing of that table', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const customerApp = await createCustomerApp({
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const {instanceId, requestsTableId, suppliersTableId} = customerApp;

        const callAnswers: Promise<string>[] = [];

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        await expect(getRequestRow(app, 'chair')).toContainText('smithberlin');

        await pointCustomerAtSuppliers(adminApi, workspaceId, customerApp);

        const [supplier] = await getDataTableRows(adminApi, suppliersTableId);

        for (const {id} of await getDataTableRows(adminApi, requestsTableId)) {
            await updateDataTableRow(adminApi, requestsTableId, {id, values: {customer: supplier.id}});
        }

        page.on('response', (response) => {
            if (response.url().endsWith('/calls')) {
                callAnswers.push(response.text());
            }
        });

        const expectOnlyTheError = async () => {
            await expect(app.getByText(`Requests: ${UNAVAILABLE_MESSAGE}`, {exact: true})).toBeVisible();

            await expect(app.locator('body')).not.toContainText(SUPPLIER_NAME);

            await expect(app.locator('body')).not.toContainText('hidden city');
        };

        await clickWhenPointerArrives(app.getByRole('button', {exact: true, name: 'Load requests again'}));

        await expectOnlyTheError();

        const answersOnTheOpenPage = await Promise.all(callAnswers.splice(0));

        await openViewer(page, instanceId, true);

        await expectOnlyTheError();

        await expect(app.getByRole('alert').filter({hasText: UNAVAILABLE_MESSAGE})).toBeVisible();

        await expect(
            app.getByText(UNAVAILABLE_MESSAGE, {exact: true}),
            'the picker and the chart show the error'
        ).toHaveCount(2);

        await expect(app.getByRole('button', {name: /^Edit /})).toHaveCount(0);

        await expect(getCustomerSelect(app).locator('option:not([hidden])')).toHaveCount(0);

        const answers = [...answersOnTheOpenPage, ...(await Promise.all(callAnswers))].join('\n');

        expect(answers).toContain(UNAVAILABLE_MESSAGE);

        expect(answers).not.toMatch(/supplier|hidden city/);
    });

    test('the deployment and the Preview tab name the link that points at another table', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const customerApp = await createCustomerApp({
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const {appId, customersTableId, projectId, requestsTableId} = customerApp;

        const projectVersion = await publishAppProject(adminApi, projectId);

        const projectDeploymentId = await deployAppProject({
            apiContext: adminApi,
            environment: 'DEVELOPMENT',
            projectId,
            projectVersion,
        });

        const [{id: deployedInstanceId}] = await getDeployedApps(adminApi, projectDeploymentId);

        await confirmAppNeeds(adminApi, deployedInstanceId, projectVersion, {
            tables: [
                {id: customersTableId, key: 'customers'},
                {id: requestsTableId, key: 'requests'},
            ],
        });

        await enableAppInstance(adminApi, deployedInstanceId, true);

        await enableProjectDeployment(adminApi, projectDeploymentId);

        await activateApp(adminApi, appId);

        const movedText = page.getByText(
            /^Table "requests": the column customer no longer links to the confirmed table\./
        );
        const movedSentence = page.getByText(
            /^The column 'customer' no longer links to the table it was confirmed for\./
        );
        const openedSentence = page.getByText(
            /of its entry in 'customers_|can search and see every entry in 'customers_/
        );

        const deployedApps = await openDeployedApps(page, projectId, ENVIRONMENT_IDS.DEVELOPMENT);

        const appRow = deployedApps.getByRole('listitem');

        await expect(appRow).toContainText(`v${projectVersion} live`);

        await expect(movedText).toHaveCount(0);

        await pointCustomerAtSuppliers(adminApi, workspaceId, customerApp);

        const deployedAppsAfterMove = await openDeployedApps(page, projectId, ENVIRONMENT_IDS.DEVELOPMENT);

        await expect(movedText).toContainText('The app cannot use the table until you confirm it again.');

        await expect(appRow).toContainText(`v${projectVersion} live`);

        await expect(deployedAppsAfterMove.getByRole('button', {name: 'Confirm again'})).toBeVisible();

        await appRow.getByRole('button', {name: /^e2e_app_/}).click();

        await expect(movedSentence).toBeVisible();

        await expect(openedSentence).toHaveCount(0);

        await page.goto(`/automation/projects/${projectId}/apps/${appId}`);

        await page.getByRole('tab', {name: 'Preview'}).click();

        await expect(movedSentence).toBeVisible();

        await expect(openedSentence).toHaveCount(0);
    });
});
