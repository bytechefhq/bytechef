import {expect, mergeTests} from '@playwright/test';

import {loginTest, projectTest, workflowDeploymentTest} from '../../fixtures';
import {ApiConnectorsPage} from '../../pages/apiConnectorsPage';
import {listConnections} from '../../utils/aiHubUtils';
import {
    createConnectorConnection,
    deleteApiConnectorsByName,
    enableApiConnector,
    findApiConnector,
    importApiConnector,
    toConnectorName,
    toConnectorWorkflow,
    toPetStoreSpecification,
} from '../../utils/apiConnectorUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import {deleteConnection} from '../../utils/deploymentUtils';
import {type RequestCatcherI, startRequestCatcher} from '../../utils/requestCatcher';

const test = mergeTests(loginTest(), projectTest, workflowDeploymentTest);

const ORDER_YAML = `paths:
  /orders/{orderId}:
    parameters:
      - name: orderId
        in: path
        schema:
          type: string
    get:
      operationId: getOrder
      summary: Get an order
      parameters:
        - name: expand
          in: query
          schema:
            type: boolean
      responses:
        '200':
          description: The order.
          content:
            application/json: {}
`;

const ORDER_SCHEMA = JSON.stringify({
    properties: {quantity: {type: 'integer'}, sku: {type: 'string'}},
    required: ['sku'],
    type: 'object',
});

test.describe('API connector editor', () => {
    let cleanups: Array<() => Promise<unknown>> = [];
    let name: string;
    let requestCatcher: RequestCatcherI;

    test.beforeEach(async ({authenticatedPage: page}) => {
        test.setTimeout(180000);

        requestCatcher = await startRequestCatcher();

        cleanups.push(requestCatcher.close);

        name = toConnectorName();

        cleanups.push(() => deleteApiConnectorsByName(page, [name]));
    });

    test.afterEach(async () => {
        for (const cleanup of cleanups.reverse()) {
            await cleanup();
        }

        cleanups = [];
    });

    test('an endpoint written as YAML runs in a deployed workflow', async ({authenticatedPage: page, deployer}) => {
        const apiConnectorsPage = new ApiConnectorsPage(page);

        const endpointDialog = await apiConnectorsPage.startManualConnector(name, requestCatcher.baseUrl);

        await test.step('Two endpoints are refused', async () => {
            await endpointDialog.getByRole('tab', {name: 'YAML'}).click();

            await apiConnectorsPage.fillEditor(
                endpointDialog,
                'paths:\n  /a: {get: {operationId: a}}\n  /b: {get: {operationId: b}}\n'
            );

            await endpointDialog.getByRole('button', {exact: true, name: 'Add'}).click();

            await expect(apiConnectorsPage.toasts.filter({hasText: 'More than one endpoint'})).toBeVisible();
            await expect(endpointDialog).toBeVisible();
        });

        await test.step('An endpoint without an operation ID is refused', async () => {
            await apiConnectorsPage.fillEditor(endpointDialog, 'paths:\n  /a: {get: {summary: No id}}\n');

            await endpointDialog.getByRole('button', {exact: true, name: 'Add'}).click();

            await expect(apiConnectorsPage.toasts.filter({hasText: 'Operation ID is missing'})).toContainText('GET /a');
            await expect(endpointDialog).toBeVisible();
        });

        await test.step('A document without an endpoint stays on the YAML tab', async () => {
            await apiConnectorsPage.fillEditor(endpointDialog, 'paths:\n  /a: {parameters: []}\n');

            await endpointDialog.getByRole('tab', {name: 'Form'}).click();

            await expect(apiConnectorsPage.toasts.filter({hasText: 'No methods found'})).toBeVisible();
            await expect(endpointDialog.getByRole('tab', {name: 'YAML'})).toHaveAttribute('data-state', 'active');
            await expect(endpointDialog.locator('.view-lines').first()).toContainText('parameters');
        });

        await test.step('One endpoint shows up in the form', async () => {
            await apiConnectorsPage.fillEditor(endpointDialog, ORDER_YAML);

            await endpointDialog.getByRole('tab', {name: 'Form'}).click();

            await expect(endpointDialog.getByLabel('Path')).toHaveValue('/orders/{orderId}');
            await expect(endpointDialog.getByLabel('Operation ID')).toHaveValue('getOrder');
            await expect(endpointDialog.getByText('orderId', {exact: true})).toBeVisible();
            await expect(endpointDialog.getByText('expand', {exact: true})).toBeVisible();
        });

        await endpointDialog.getByRole('tab', {name: 'YAML'}).click();

        await endpointDialog.getByRole('button', {exact: true, name: 'Add'}).click();

        await expect(endpointDialog).toBeHidden();

        await apiConnectorsPage.nextButton.click();
        await apiConnectorsPage.saveButton.click();

        await expect(apiConnectorsPage.row(name)).toBeVisible({timeout: 30000});

        const apiConnector = await findApiConnector(page, name);

        await enableApiConnector(page, apiConnector!.id);

        const connectionId = await createConnectorConnection({name, page, workspaceId: deployer.workspaceId});

        cleanups.push(() => deleteConnection(page, connectionId));

        const deployedProject = await deployer.deploy(
            [toConnectorWorkflow(name, 'getOrder', {expand: true, orderId: 'order-7'})],
            {connectionIds: {[name]: connectionId}}
        );

        await deployer.triggerWebhookAndWaitForJob(deployedProject);

        const caughtRequest = await requestCatcher.waitForRequest('/orders/order-7');

        expect(caughtRequest.path).toBe('/orders/order-7?expand=true');
    });

    test('a request body built in the form is sent as JSON', async ({authenticatedPage: page, deployer}) => {
        const apiConnectorsPage = new ApiConnectorsPage(page);

        const endpointDialog = await apiConnectorsPage.startManualConnector(name, requestCatcher.baseUrl);

        await endpointDialog.getByRole('combobox', {name: 'Method'}).click();
        await page.getByRole('option', {exact: true, name: 'POST'}).click();

        await endpointDialog.getByLabel('Path').fill('/orders');
        await endpointDialog.getByLabel('Operation ID').fill('placeOrder');

        await endpointDialog.getByRole('button', {exact: true, name: 'Add'}).nth(1).click();

        const bodyDialog = page.getByRole('dialog', {name: 'Add Request Body'});

        await apiConnectorsPage.fillEditor(bodyDialog, ORDER_SCHEMA);

        await bodyDialog.getByRole('button', {exact: true, name: 'Add'}).click();

        await expect(bodyDialog).toBeHidden();
        await expect(endpointDialog.getByRole('button', {name: 'Edit request body'})).toBeVisible();

        await endpointDialog.getByRole('button', {exact: true, name: 'Add'}).last().click();

        await expect(endpointDialog).toBeHidden();

        await apiConnectorsPage.nextButton.click();
        await apiConnectorsPage.saveButton.click();

        await expect(apiConnectorsPage.row(name)).toBeVisible({timeout: 30000});

        const apiConnector = await findApiConnector(page, name);

        await enableApiConnector(page, apiConnector!.id);

        const connectionId = await createConnectorConnection({name, page, workspaceId: deployer.workspaceId});

        cleanups.push(() => deleteConnection(page, connectionId));

        const deployedProject = await deployer.deploy(
            [toConnectorWorkflow(name, 'placeOrder', {quantity: 2, sku: 'bone'})],
            {connectionIds: {[name]: connectionId}}
        );

        await deployer.triggerWebhookAndWaitForJob(deployedProject);

        const caughtRequest = await requestCatcher.waitForRequest('/orders');

        expect(JSON.parse(caughtRequest.body)).toEqual({quantity: 2, sku: 'bone'});
    });

    test('a connection chooses between the servers of a document', async ({authenticatedPage: page, deployer}) => {
        const specification = toPetStoreSpecification('https://production.example.invalid').replace(
            '  - url: https://production.example.invalid\n',
            `  - url: https://production.example.invalid\n  - url: ${requestCatcher.baseUrl}\n`
        );

        await enableApiConnector(page, await importApiConnector(page, name, specification));

        const connectionDialog = await new ApiConnectorsPage(page).openConnectionDialog('Pet Store');

        await connectionDialog.getByLabel(/^Name/).fill(`playwright-${name}`);

        const serverSelect = connectionDialog
            .getByRole('combobox')
            .filter({hasText: 'https://production.example.invalid'});

        await serverSelect.click();

        await page.getByRole('option', {name: requestCatcher.baseUrl}).click();

        await connectionDialog.getByRole('button', {exact: true, name: 'Save'}).click();

        await expect(connectionDialog).toBeHidden({timeout: 30000});

        const [{id: connectionId}] = await listConnections(page, {
            componentName: name,
            environmentId: DEVELOPMENT_ENVIRONMENT_ID,
            workspaceId: deployer.workspaceId,
        });

        cleanups.push(() => deleteConnection(page, connectionId));

        const deployedProject = await deployer.deploy([toConnectorWorkflow(name, 'getPet', {petId: 'rex'})], {
            connectionIds: {[name]: connectionId},
        });

        await deployer.triggerWebhookAndWaitForJob(deployedProject);

        const caughtRequest = await requestCatcher.waitForRequest('/pets/rex');

        expect(caughtRequest.path).toBe('/pets/rex');
    });
});
