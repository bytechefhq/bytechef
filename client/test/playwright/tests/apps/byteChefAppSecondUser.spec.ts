import {type Browser, type BrowserContext, type FrameLocator, type Page, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {
    DEVELOPMENT_ENVIRONMENT_ID,
    PRODUCTION_ENVIRONMENT_ID,
    byteChefAppTest,
    createDataTable,
    createSignedInApiContext,
    deleteByteChefAppQuietly,
    deleteDataTableQuietly,
    getXsrfToken,
    promoteToProduction,
    readByteChefAppSource,
    toViewerPath,
    uploadAssetFile,
} from '../../fixtures/byteChefApp';
import getRandomString from '../../utils/getRandomString';
import {login} from '../../utils/login';
import {graphql} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const SECOND_USER = {
    email: process.env.PLAYWRIGHT_SECOND_USER_EMAIL || 'user@localhost.com',
    password: process.env.PLAYWRIGHT_SECOND_USER_PASSWORD || 'user',
};

interface AppListItemI {
    id: string;
    instances: {environmentId: string; id: string}[];
    name: string;
}

async function openInEnvironment(
    browser: Browser,
    baseURL: string,
    workspaceId: string,
    environmentId: string
): Promise<{context: BrowserContext; page: Page}> {
    const context = await browser.newContext({baseURL});

    await context.addInitScript(
        ({selectedEnvironmentId, selectedWorkspaceId}) => {
            window.localStorage.setItem(
                'bytechef.workspace',
                JSON.stringify({state: {currentWorkspaceId: selectedWorkspaceId}, version: 0})
            );

            window.localStorage.setItem(
                'bytechef.environment',
                JSON.stringify({state: {currentEnvironmentId: selectedEnvironmentId}, version: 0})
            );
        },
        {selectedEnvironmentId: Number(environmentId), selectedWorkspaceId: Number(workspaceId)}
    );

    return {context, page: await context.newPage()};
}

async function submitRequest(appFrame: FrameLocator, item: string, reason: string): Promise<void> {
    await appFrame.getByLabel('Item').fill(item);

    await appFrame.getByLabel('Reason').fill(reason);

    await appFrame.getByRole('button', {name: 'Submit request'}).click();

    await expect(appFrame.getByText('Your request was sent. It is now waiting for a decision.')).toBeVisible();

    await expect(appFrame.getByRole('cell', {exact: true, name: item})).toBeVisible();
}

test.describe('An app run by ByteChef used by a second person', () => {
    test('admin builds and publishes the equipment request app, and a second person sees only their own rows', async ({
        adminApi,
        authenticatedPage,
        baseURL,
        browser,
        workspaceId,
    }) => {
        test.setTimeout(240000);

        const suffix = getRandomString().slice(0, 8);

        const appName = `Equipment requests ${suffix}`;
        const sourceFileName = `equipment_requests_${suffix}.tsx`;
        const tableName = `requests_${suffix}`;

        const dataTableId = await createDataTable(adminApi, workspaceId, tableName, [
            {name: 'item', type: 'STRING'},
            {name: 'reason', type: 'STRING'},
            {name: 'status', type: 'STRING'},
            {name: 'createdat', type: 'DATE_TIME'},
            {name: 'requester', type: 'STRING'},
        ]);

        await uploadAssetFile(
            adminApi,
            workspaceId,
            DEVELOPMENT_ENVIRONMENT_ID,
            sourceFileName,
            readByteChefAppSource('equipmentRequests')
        );

        let appId: string | undefined;
        let productionDataTableId: string | undefined;

        try {
            const page = authenticatedPage;

            await test.step('admin creates the app with ByteChef as its hosting target', async () => {
                const dialog = page.getByRole('dialog');

                await expect(async () => {
                    await page.goto('/automation/apps');

                    await page.getByRole('button', {name: 'New App'}).first().click({timeout: 10000});

                    await expect(dialog.getByLabel('Name')).toBeVisible({timeout: 2000});
                }).toPass({timeout: 60000});

                await dialog.getByLabel('Name').fill(appName);

                await dialog.getByRole('combobox', {name: 'Hosting target'}).click();

                await page.getByRole('option', {name: 'ByteChef'}).click();

                await dialog.getByRole('switch', {name: 'Show in App Portal'}).click();

                await dialog.getByRole('button', {name: 'Create App'}).click();

                await expect(dialog).toBeHidden();
            });

            const {apps} = await graphql<{apps: AppListItemI[]}>(
                adminApi,
                'query apps($workspaceId: ID!) { apps(workspaceId: $workspaceId) { id name instances { id environmentId } } }',
                {workspaceId}
            );

            const app = apps.find((candidate) => candidate.name === appName);

            expect(app, `app ${appName}`).toBeTruthy();

            appId = app!.id;

            const developmentInstanceId = app!.instances[0].id;

            await page.goto(`/automation/apps/instances/${developmentInstanceId}`);

            await test.step('admin binds requests with writable item and reason', async () => {
                await page.getByRole('tab', {name: /Data Tables/}).click();

                await expect(page.getByText('No data tables bound')).toBeVisible();

                const dialog = page.getByRole('dialog');

                await expect(async () => {
                    await page.getByRole('button', {name: 'Bind Data Table'}).first().click();

                    await expect(dialog.getByLabel('Table key')).toBeVisible({timeout: 2000});
                }).toPass();

                await dialog.getByLabel('Table key').fill('requests');

                await dialog.getByLabel('Data table').click();

                await page.getByRole('option', {name: tableName}).click();

                await dialog.getByRole('checkbox', {exact: true, name: 'Read'}).check();

                await dialog.getByRole('checkbox', {exact: true, name: 'Create'}).check();

                await dialog.getByRole('combobox', {name: 'Owner column'}).click();

                await page.getByRole('option', {exact: true, name: 'requester'}).click();

                await dialog.getByRole('checkbox', {exact: true, name: 'item'}).check();

                await dialog.getByRole('checkbox', {exact: true, name: 'reason'}).check();

                await dialog.getByRole('button', {name: 'Add Server-set Value'}).click();

                await dialog.getByLabel('Column of server-set value 1').click();

                await page.getByRole('option', {exact: true, name: 'status'}).click();

                await dialog.getByLabel('Type of server-set value 1').click();

                await page.getByRole('option', {name: 'Fixed value'}).click();

                await dialog.getByLabel('Value of server-set value 1').fill('Waiting');

                await dialog.getByRole('button', {name: 'Add Server-set Value'}).click();

                await dialog.getByLabel('Column of server-set value 2').click();

                await page.getByRole('option', {exact: true, name: 'createdat'}).click();

                await dialog.getByLabel('Type of server-set value 2').click();

                await page.getByRole('option', {name: 'Time of the call'}).click();

                await dialog.getByRole('button', {exact: true, name: 'Bind'}).click();

                await expect(dialog).toBeHidden();

                await expect(page.getByRole('cell', {exact: true, name: 'requests'})).toBeVisible();
            });

            await test.step('admin picks the draft file and accepts it', async () => {
                const sourceSection = page.getByRole('region', {name: 'Source'});

                await sourceSection.getByLabel('Source file').click();

                await page.getByRole('option', {name: sourceFileName}).click();

                await sourceSection.getByRole('button', {name: 'Accept'}).click();

                await expect(sourceSection.getByRole('button', {name: 'Accept'})).toBeHidden();

                await expect(sourceSection.getByRole('button', {name: 'Publish'})).toBeEnabled();
            });

            await test.step('admin publishes a version', async () => {
                await page.getByRole('region', {name: 'Source'}).getByRole('button', {name: 'Publish'}).click();

                const dialog = page.getByRole('dialog');

                await dialog.getByLabel('Version name').fill('1.0.0');

                await expect(dialog.getByRole('region', {name: 'Bindings'})).toContainText(tableName);

                await dialog.getByRole('button', {exact: true, name: 'Publish'}).click();

                await expect(dialog).toBeHidden();
            });

            let productionInstanceId = '';

            await test.step('admin promotes to Production and activates the app', async () => {
                productionDataTableId = (await promoteToProduction(adminApi, 'DATA_TABLE', dataTableId)).targetId;

                const appPromotion = await promoteToProduction(adminApi, 'APP_INSTANCE', developmentInstanceId);

                expect(appPromotion.changes).toContainEqual(
                    expect.objectContaining({assetType: 'APP_DATA_TABLE', name: 'requests'})
                );

                productionInstanceId = appPromotion.targetId;

                await graphql(
                    adminApi,
                    'mutation updateAppInstanceStatus($id: ID!, $status: AppInstanceStatus!) { updateAppInstanceStatus(id: $id, status: $status) { id } }',
                    {id: productionInstanceId, status: 'ACTIVE'}
                );

                await graphql(
                    adminApi,
                    'mutation updateAppStatus($id: ID!, $status: AppStatus!) { updateAppStatus(id: $id, status: $status) { id } }',
                    {id: appId, status: 'ACTIVE'}
                );
            });

            await test.step('admin submits a request in the Production app', async () => {
                await page.goto(toViewerPath(productionInstanceId));

                await submitRequest(page.frameLocator('iframe'), `Admin monitor ${suffix}`, 'For the admin desk');
            });

            const secondUserSession = await openInEnvironment(
                browser,
                baseURL!,
                workspaceId,
                PRODUCTION_ENVIRONMENT_ID
            );

            try {
                const secondUserPage = secondUserSession.page;

                await test.step('the second person opens the app from the portal and submits a request', async () => {
                    await login(secondUserPage, SECOND_USER.email, SECOND_USER.password);

                    const openButton = secondUserPage.getByRole('button', {name: `Open ${appName}`});

                    await expect(async () => {
                        await secondUserPage.goto('/automation/portal');

                        await expect(openButton).toBeVisible({timeout: 5000});
                    }).toPass({timeout: 30000});

                    const viewerPagePromise = secondUserSession.context.waitForEvent('page');

                    await openButton.click();

                    const viewerPage = await viewerPagePromise;

                    await expect(viewerPage).toHaveURL(
                        new RegExp(`/app-viewer\\.html\\?instance=${productionInstanceId}$`)
                    );

                    const appFrame = viewerPage.frameLocator('iframe');

                    await submitRequest(appFrame, `User laptop stand ${suffix}`, 'For my desk');

                    await expect(appFrame.getByRole('cell', {exact: true, name: 'Waiting'})).toHaveCount(1);

                    await expect(appFrame.getByText(`Admin monitor ${suffix}`)).toHaveCount(0);
                });

                await test.step('a forged insert with status Approved through the call endpoint gets 400', async () => {
                    const secondUserApi = await createSignedInApiContext(
                        baseURL!,
                        SECOND_USER.email,
                        SECOND_USER.password
                    );

                    try {
                        const response = await secondUserApi.post(
                            `/api/automation/internal/bytechef-app-instances/${productionInstanceId}/calls`,
                            {
                                data: {
                                    key: 'requests',
                                    method: 'insert',
                                    values: {item: 'Forged', reason: 'Forged', status: 'Approved'},
                                },
                                headers: {'X-XSRF-TOKEN': await getXsrfToken(secondUserApi)},
                            }
                        );

                        expect(response.status(), await response.text()).toBe(400);

                        expect(await response.json()).toMatchObject({
                            detail: "The app may not write the column 'status'",
                        });
                    } finally {
                        await secondUserApi.dispose();
                    }
                });
            } finally {
                await secondUserSession.context.close();
            }
        } finally {
            if (appId) {
                await deleteByteChefAppQuietly(adminApi, appId);
            }

            if (productionDataTableId) {
                await deleteDataTableQuietly(adminApi, PRODUCTION_ENVIRONMENT_ID, productionDataTableId);
            }

            await deleteDataTableQuietly(adminApi, DEVELOPMENT_ENVIRONMENT_ID, dataTableId);
        }
    });
});
