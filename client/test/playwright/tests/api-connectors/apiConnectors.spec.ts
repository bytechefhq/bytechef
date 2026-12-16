import {expect, mergeTests} from '@playwright/test';

import {loginTest, projectTest, workflowDeploymentTest} from '../../fixtures';
import {ApiConnectorsPage} from '../../pages/apiConnectorsPage';
import {
    API_CONNECTORS_PATH,
    deleteApiConnectorsByName,
    enableApiConnector,
    findApiConnector,
    importApiConnector,
    listApiConnectors,
    toConnectorName,
    toPetStoreSpecification,
} from '../../utils/apiConnectorUtils';
import {
    AUTOMATION_API_PATH,
    DEVELOPMENT_ENVIRONMENT_ID,
    apiJson,
    graphqlData,
    graphqlRequest,
} from '../../utils/apiUtils';
import {deleteConnection} from '../../utils/deploymentUtils';
import getRandomString from '../../utils/getRandomString';
import {getTaskOutput} from '../../utils/jobUtils';
import {login} from '../../utils/login';
import {type RequestCatcherI, startRequestCatcher} from '../../utils/requestCatcher';

const test = mergeTests(loginTest(), projectTest, workflowDeploymentTest);

const NON_ADMIN_USER = {
    email: process.env.PLAYWRIGHT_NON_ADMIN_EMAIL || 'user@localhost.com',
    password: process.env.PLAYWRIGHT_NON_ADMIN_PASSWORD || 'user',
};

const ICON = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 8 8"><circle cx="4" cy="4" r="4"/></svg>';

const toSecuredDocument = (securityScheme: Record<string, string>) =>
    `${toPetStoreSpecification('https://api.example.com')}components: ${JSON.stringify({
        securitySchemes: {login: securityScheme},
    })}\n`;

test.describe('API connectors', () => {
    let connectionIds: number[] = [];
    let connectorNames: string[] = [];
    let requestCatcher: RequestCatcherI;

    test.beforeEach(async () => {
        requestCatcher = await startRequestCatcher();
    });

    test.afterEach(async ({authenticatedPage: page}) => {
        for (const connectionId of connectionIds) {
            await deleteConnection(page, connectionId).catch(() => undefined);
        }

        connectionIds = [];

        await deleteApiConnectorsByName(page, connectorNames);

        await requestCatcher.close();

        connectorNames = [];
    });

    test('an imported connector keeps its icon and refuses a second import under its name', async ({
        authenticatedPage: page,
    }) => {
        const apiConnectorsPage = new ApiConnectorsPage(page);
        const name = toConnectorName();

        connectorNames.push(name);

        await test.step('Import the document with an icon', async () => {
            await apiConnectorsPage.gotoWizard('import');

            await page.getByLabel('Name').fill(name);

            await apiConnectorsPage.upload(page, 0, {content: ICON, fileName: 'pets.svg'});
            await apiConnectorsPage.upload(page, 1, {
                content: toPetStoreSpecification(requestCatcher.baseUrl),
                fileName: 'pets.yaml',
            });

            await apiConnectorsPage.nextButton.click();

            await expect(page.getByText('createPet', {exact: true})).toBeVisible();
            await expect(page.getByText('getPet', {exact: true})).toBeVisible();

            await apiConnectorsPage.saveButton.click();

            await expect(apiConnectorsPage.row(name)).toBeVisible({timeout: 30000});
        });

        const importedApiConnector = await findApiConnector(page, name);

        expect(importedApiConnector?.icon).toBe(ICON);
        expect(importedApiConnector?.endpoints.map((endpoint) => endpoint.name).sort()).toEqual([
            'createPet',
            'getPet',
        ]);

        await test.step('Importing again under the same name is refused', async () => {
            await apiConnectorsPage.gotoWizard('import');

            await page.getByLabel('Name').fill(name);

            await apiConnectorsPage.upload(page, 1, {
                content: toPetStoreSpecification(requestCatcher.baseUrl, 'Another Store'),
                fileName: 'other.yaml',
            });

            await apiConnectorsPage.nextButton.click();

            await apiConnectorsPage.saveButton.click();

            await expect(apiConnectorsPage.toasts.filter({hasText: 'already exists'})).toContainText(
                'use Edit on that connector'
            );
        });

        const storedApiConnector = await findApiConnector(page, name);

        expect(storedApiConnector?.title).toBe('Pet Store');
        expect(storedApiConnector?.version).toBe(importedApiConnector?.version);
    });

    for (const {content, message, title} of [
        {
            content: "swagger: '2.0'\ninfo:\n  title: Old\n  version: '1'\npaths: {}\n",
            message: 'Swagger 2.0 documents are not supported',
            title: 'a Swagger 2.0 document',
        },
        {
            content:
                'openapi: 3.0.0\ninfo:\n  title: No id\n  version: 1.0.0\npaths:\n  /pets:\n    get:\n      responses:\n        200:\n          description: ok\n',
            message: 'it is missing for GET /pets',
            title: 'an operation without an operationId',
        },
        {
            content:
                "openapi: 3.0.0\ninfo:\n  title: Ref\n  version: 1.0.0\npaths: {}\ncomponents:\n  schemas:\n    Pet:\n      $ref: 'https://example.com/pet.yaml'\n",
            message: "refers to another file or address: 'https://example.com/pet.yaml'",
            title: 'a reference to another file',
        },
        {
            content: toSecuredDocument({scheme: 'digest', type: 'http'}),
            message: 'digest not supported',
            title: 'a digest login',
        },
        {
            content: toSecuredDocument({openIdConnectUrl: 'https://example.com/openid', type: 'openIdConnect'}),
            message: 'openIdConnect not supported',
            title: 'an OpenID Connect login',
        },
        {
            content: 'Just a note, not a document.',
            message: 'The file is not an OpenAPI document',
            title: 'a text file',
        },
    ]) {
        test(`importing ${title} says what is wrong`, async ({authenticatedPage: page}) => {
            const apiConnectorsPage = new ApiConnectorsPage(page);
            const name = toConnectorName();

            connectorNames.push(name);

            await apiConnectorsPage.gotoWizard('import');

            await page.getByLabel('Name').fill(name);

            await apiConnectorsPage.upload(page, 1, {content, fileName: 'document.yaml'});

            await apiConnectorsPage.nextButton.click();

            if (await apiConnectorsPage.saveButton.isEnabled()) {
                await apiConnectorsPage.saveButton.click();
            }

            await expect(apiConnectorsPage.toasts.filter({hasText: message})).toBeVisible();

            await expect(apiConnectorsPage.toasts).not.toContainText(/Exception|null|Cannot invoke/);

            expect(await findApiConnector(page, name)).toBeUndefined();
        });
    }

    test('a connector built by hand runs in a deployed workflow', async ({authenticatedPage: page, deployer}) => {
        const apiConnectorsPage = new ApiConnectorsPage(page);
        const name = toConnectorName();

        connectorNames.push(name);

        requestCatcher.respondWith('/stores/', 200, JSON.stringify({id: 42, status: 'placed'}));

        await test.step('Define one endpoint with a path parameter and a body', async () => {
            await apiConnectorsPage.gotoWizard('manual');

            await page.getByLabel('Name').fill(name);
            await page.getByLabel('Base URL').fill(requestCatcher.baseUrl);

            await apiConnectorsPage.nextButton.click();

            await page.getByRole('button', {name: 'Add Endpoint'}).click();

            const endpointDialog = page.getByRole('dialog', {name: 'Add Endpoint'});

            await endpointDialog.getByRole('combobox', {name: 'Method'}).click();
            await page.getByRole('option', {exact: true, name: 'POST'}).click();

            await endpointDialog.getByLabel('Path').fill('/stores/{storeId}/orders');
            await endpointDialog.getByLabel('Operation ID').fill('placeOrder');
            await endpointDialog.getByLabel('Summary').fill('Place an order');

            await endpointDialog.getByRole('button', {exact: true, name: 'Add'}).first().click();

            const parameterDialog = page.getByRole('dialog', {name: 'Add Parameter'});

            await parameterDialog.getByLabel('Name').fill('storeId');
            await parameterDialog.getByRole('combobox', {name: 'Location'}).click();
            await page.getByRole('option', {exact: true, name: 'Path'}).click();
            await parameterDialog.getByRole('button', {exact: true, name: 'Add'}).click();

            await expect(parameterDialog).toBeHidden();
            await expect(endpointDialog).toBeVisible();
            await expect(endpointDialog.getByText('storeId', {exact: true})).toBeVisible();

            await endpointDialog.getByRole('button', {exact: true, name: 'Add'}).last().click();

            await expect(endpointDialog).toBeHidden();
            await expect(page.getByRole('button', {name: 'Edit placeOrder endpoint'})).toBeVisible();

            await apiConnectorsPage.nextButton.click();

            await expect(page.getByText('/stores/{storeId}/orders', {exact: true})).toBeVisible();

            await apiConnectorsPage.saveButton.click();

            await expect(apiConnectorsPage.row(name)).toBeVisible({timeout: 30000});
        });

        await test.step('Enable the connector from its row', async () => {
            await apiConnectorsPage
                .row(name)
                .getByRole('switch', {name: `Enable ${name}`})
                .click();

            await expect.poll(async () => (await findApiConnector(page, name))?.enabled).toBe(true);
        });

        await test.step('Run it from a webhook workflow', async () => {
            const connectionId = await apiJson<number>({
                body: {
                    componentName: name,
                    connectionVersion: 1,
                    environmentId: DEVELOPMENT_ENVIRONMENT_ID,
                    name: `playwright-${name}`,
                    parameters: {},
                    workspaceId: deployer.workspaceId,
                },
                method: 'POST',
                page,
                path: `${AUTOMATION_API_PATH}/connections`,
            });

            connectionIds.push(connectionId);

            const deployedProject = await deployer.deploy(
                [
                    {
                        label: `api_connector_${getRandomString()}`,
                        tasks: [
                            {
                                name: 'placeOrder_1',
                                parameters: {storeId: 'store-7'},
                                type: `${name}/v1/placeOrder`,
                            },
                        ],
                        triggers: [{name: 'trigger_1', type: 'webhook/v1/autoRespondWithHTTP200'}],
                    },
                ],
                {connectionIds: {[name]: connectionId}}
            );

            const job = await deployer.triggerWebhookAndWaitForJob(deployedProject);

            await expect
                .poll(async () =>
                    (await page.request.get(`/api/automation/internal/workflow-executions/${job.id}`)).ok()
                )
                .toBe(true);

            const caughtRequest = await requestCatcher.waitForRequest('/stores/store-7/orders');

            expect(caughtRequest.path).toBe('/stores/store-7/orders');

            await expect
                .poll(async () => JSON.stringify(await getTaskOutput(page, job.id, 'placeOrder_1')), {timeout: 30000})
                .toContain('placed');
        });
    });

    test('the Edit dialog replaces the specification and the icon', async ({authenticatedPage: page}) => {
        const apiConnectorsPage = new ApiConnectorsPage(page);
        const name = toConnectorName();

        connectorNames.push(name);

        await importApiConnector(page, name, toPetStoreSpecification(requestCatcher.baseUrl));

        await apiConnectorsPage.goto();

        await apiConnectorsPage
            .row(name)
            .getByRole('button', {name: `More actions for ${name}`})
            .click();

        await page.getByRole('menuitem', {name: 'Edit'}).click();

        const editDialog = page.getByRole('dialog', {name: 'Edit API Connector'});

        await apiConnectorsPage.upload(editDialog, 0, {content: ICON, fileName: 'pets.svg'});
        await apiConnectorsPage.upload(editDialog, 1, {
            content: toPetStoreSpecification(requestCatcher.baseUrl, 'Renamed Store'),
            fileName: 'renamed.yaml',
        });

        await editDialog.getByRole('button', {exact: true, name: 'Save'}).click();

        await expect(editDialog).toBeHidden();

        await expect(apiConnectorsPage.row(name)).toContainText('Renamed Store');

        const storedApiConnector = await findApiConnector(page, name);

        expect(storedApiConnector?.icon).toBe(ICON);
        expect(storedApiConnector?.title).toBe('Renamed Store');
    });

    test('a disabled connector is not offered and an enabled one carries its title and icon', async ({
        authenticatedPage: page,
    }) => {
        const name = toConnectorName();

        connectorNames.push(name);

        const id = await importApiConnector(page, name, toPetStoreSpecification(requestCatcher.baseUrl));

        const readComponent = async () =>
            (await page.request.get(`/api/platform/internal/component-definitions/${name}/versions/1`)).json();

        const componentNames = async () => {
            const response = await page.request.get('/api/automation/internal/component-definitions');

            return ((await response.json()) as Array<{name: string}>).map((component) => component.name);
        };

        expect(await componentNames()).not.toContain(name);

        await enableApiConnector(page, id);

        await expect.poll(componentNames).toContain(name);

        expect((await listApiConnectors(page)).find((apiConnector) => apiConnector.id === id)?.enabled).toBe(true);

        const component = await readComponent();

        expect(component.title).toBe('Pet Store');
        expect(component.description).toBe('Manages pets.');

        await graphqlData(
            page,
            `mutation updateApiConnector($id: ID!, $input: UpdateApiConnectorInput!) {
                updateApiConnector(id: $id, input: $input) { id }
            }`,
            {id, input: {icon: ICON, title: 'Shelter'}}
        );

        const updatedComponent = await readComponent();

        expect(updatedComponent.title).toBe('Shelter');

        const iconResponse = await page.request.get(updatedComponent.icon);

        expect(await iconResponse.text()).toBe(ICON);
    });

    test('deleting a connector from its row removes it', async ({authenticatedPage: page}) => {
        const apiConnectorsPage = new ApiConnectorsPage(page);
        const name = toConnectorName();

        connectorNames.push(name);

        await importApiConnector(page, name, toPetStoreSpecification(requestCatcher.baseUrl));

        await apiConnectorsPage.goto();

        await apiConnectorsPage
            .row(name)
            .getByRole('button', {name: `More actions for ${name}`})
            .click();

        await page.getByRole('menuitem', {name: 'Delete'}).click();

        await page.getByRole('alertdialog').getByRole('button', {name: 'Delete'}).click();

        await expect(apiConnectorsPage.row(name)).toBeHidden();

        expect(await findApiConnector(page, name)).toBeUndefined();
    });

    test('a user without the admin role can neither open nor change API connectors', async ({
        authenticatedPage: page,
        browser,
    }) => {
        const name = toConnectorName();

        connectorNames.push(name);

        const id = await importApiConnector(page, name, toPetStoreSpecification(requestCatcher.baseUrl));

        const nonAdminContext = await browser.newContext();

        try {
            const nonAdminPage = await nonAdminContext.newPage();

            await login(nonAdminPage, NON_ADMIN_USER.email, NON_ADMIN_USER.password);

            const accountResponse = await nonAdminPage.request.get('/api/account');

            const account = accountResponse.ok() ? await accountResponse.json() : undefined;

            test.skip(
                !account || (account.authorities ?? []).includes('ROLE_ADMIN'),
                'Needs a non-admin user; set PLAYWRIGHT_NON_ADMIN_EMAIL and PLAYWRIGHT_NON_ADMIN_PASSWORD'
            );

            const deleteResult = await graphqlRequest(
                nonAdminPage,
                'mutation deleteApiConnector($id: ID!) { deleteApiConnector(id: $id) }',
                {id}
            );

            expect(deleteResult.errors?.length).toBeGreaterThan(0);

            const listResult = await graphqlRequest(nonAdminPage, 'query { apiConnectors { name } }');

            expect(JSON.stringify(listResult.data ?? {})).not.toContain(name);

            await nonAdminPage.goto(API_CONNECTORS_PATH);

            await expect(nonAdminPage.getByText('You are not authorized to access this page.')).toBeVisible({
                timeout: 30000,
            });
            await expect(nonAdminPage.getByText(name)).toHaveCount(0);
        } finally {
            await nonAdminContext.close();
        }

        expect(await findApiConnector(page, name)).toBeDefined();
    });
});
