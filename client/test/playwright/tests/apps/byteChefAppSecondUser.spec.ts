import {
    type APIResponse,
    type Browser,
    type BrowserContext,
    type FrameLocator,
    type Page,
    expect,
} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {
    byteChefAppTest,
    createDataTable,
    deleteApps,
    deleteAssetFile,
    dropDataTables,
    findApps,
    openViewer,
    promoteToProduction,
    readByteChefAppSource,
    updateAppInstanceStatus,
    uploadAssetFile,
} from '../../fixtures/byteChefApp';
import getRandomString from '../../utils/getRandomString';
import {login} from '../../utils/login';
import {
    ENVIRONMENT_IDS,
    type RbacWorkspaceI,
    createRoleUser,
    createRoleUserApiContext,
    createUserApiContext,
    deleteRoleUser,
    graphql,
    sendInternalApi,
} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const INSTANCES_PATH = '/api/automation/internal/bytechef-app-instances';

const SECOND_USER = {
    email: process.env.PLAYWRIGHT_SECOND_USER_EMAIL || 'user@localhost.com',
    password: process.env.PLAYWRIGHT_SECOND_USER_PASSWORD || 'user',
};

async function openInProduction(
    browser: Browser,
    baseURL: string,
    workspaceId: string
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
        {selectedEnvironmentId: ENVIRONMENT_IDS.PRODUCTION, selectedWorkspaceId: Number(workspaceId)}
    );

    return {context, page: await context.newPage()};
}

async function readRefusal(response: APIResponse): Promise<{detail: unknown; errorCode: unknown}> {
    expect(response.status(), await response.text()).toBe(403);

    const {detail, errorCode} = await response.json();

    return {detail, errorCode};
}

async function submitRequest(appFrame: FrameLocator, item: string, reason: string): Promise<void> {
    await appFrame.getByLabel('Item').fill(item);

    await appFrame.getByLabel('Reason').fill(reason);

    await appFrame.getByRole('button', {name: 'Submit request'}).click();

    await expect(appFrame.getByText('Your request was sent. It is now waiting for a decision.')).toBeVisible();

    const requestRow = appFrame.getByRole('row').filter({has: appFrame.getByRole('cell', {exact: true, name: item})});

    const requestedCell = requestRow.getByRole('cell').last();

    await expect(requestedCell).toHaveText(/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/);

    const requestedAt = Date.parse(`${(await requestedCell.innerText()).replace(' ', 'T')}Z`);

    expect(Math.abs(Date.now() - requestedAt), 'age of the request in milliseconds').toBeLessThan(5 * 60 * 1000);
}

test.describe('An app run by ByteChef used by a second person', () => {
    test('admin builds and publishes the equipment request app, and a second person sees only their own rows', async ({
        adminApi,
        authenticatedPage,
        baseURL,
        browser,
        cleanUpAfterwards,
        workspaceId,
    }) => {
        test.setTimeout(240000);

        const suffix = getRandomString().slice(0, 8);

        const appName = `Equipment requests ${suffix}`;
        const sourceFileName = `equipment_requests_${suffix}.tsx`;
        const tableName = `requests_${suffix}`;

        cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));

        const dataTableId = await createDataTable(adminApi, workspaceId, tableName, [
            {name: 'item', type: 'STRING'},
            {name: 'reason', type: 'STRING'},
            {name: 'status', type: 'STRING'},
            {name: 'createdAt', type: 'DATE_TIME'},
            {name: 'requester', type: 'STRING'},
        ]);

        const assetFileId = await uploadAssetFile(
            adminApi,
            workspaceId,
            sourceFileName,
            readByteChefAppSource('equipmentRequests')
        );

        cleanUpAfterwards(`delete the file ${sourceFileName}`, () => deleteAssetFile(adminApi, assetFileId));
        cleanUpAfterwards(`delete the app ${appName}`, () => deleteApps(adminApi, workspaceId, appName));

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

        const apps = await findApps(adminApi, workspaceId, appName);

        expect(apps, `apps named ${appName}`).toHaveLength(1);

        const appId = apps[0].id;

        const developmentInstanceId = apps[0].instances[0].id;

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
            await promoteToProduction(adminApi, 'DATA_TABLE', dataTableId);

            const appPromotion = await promoteToProduction(adminApi, 'APP_INSTANCE', developmentInstanceId);

            expect(appPromotion.changes).toContainEqual(
                expect.objectContaining({assetType: 'APP_DATA_TABLE', name: 'requests'})
            );

            productionInstanceId = appPromotion.targetId;

            await updateAppInstanceStatus(adminApi, productionInstanceId, 'ACTIVE');

            await graphql(
                adminApi,
                'mutation updateAppStatus($id: ID!, $status: AppStatus!) { updateAppStatus(id: $id, status: $status) { id } }',
                {id: appId, status: 'ACTIVE'}
            );
        });

        await test.step('admin submits a request in the Production app', async () => {
            await openViewer(page, productionInstanceId);

            await submitRequest(page.frameLocator('iframe'), `Admin monitor ${suffix}`, 'For the admin desk');
        });

        const secondUserSession = await openInProduction(browser, baseURL!, workspaceId);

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

            const secondUserApi = await createUserApiContext(baseURL!, SECOND_USER.email, SECOND_USER.password);

            const callsPath = `${INSTANCES_PATH}/${productionInstanceId}/calls`;

            try {
                await test.step('a forged insert with status Approved through the call endpoint gets 400', async () => {
                    const response = await sendInternalApi(secondUserApi, 'POST', callsPath, {
                        key: 'requests',
                        method: 'insert',
                        values: {item: 'Forged', reason: 'Forged', status: 'Approved'},
                    });

                    expect(response.status(), await response.text()).toBe(400);

                    expect(await response.json()).toMatchObject({
                        detail: "The app may not write the column 'status'",
                    });
                });

                await test.step('a sort by a column name in another case gets 400 with the stored name', async () => {
                    const response = await sendInternalApi(secondUserApi, 'POST', callsPath, {
                        key: 'requests',
                        method: 'list',
                        query: {sorts: [{column: 'createdAt', direction: 'DESC'}]},
                    });

                    expect(response.status(), await response.text()).toBe(400);

                    expect(await response.json()).toMatchObject({
                        detail: "The column 'createdAt' doesn't exist, use 'createdat'",
                    });
                });
            } finally {
                await secondUserApi.dispose();
            }
        } finally {
            await secondUserSession.context.close();
        }

        await test.step('a workspace viewer, with APP_USE but not APP_MANAGE in Development, is refused the Development app like an unknown one', async () => {
            const viewer = await createRoleUser(
                adminApi,
                baseURL!,
                {id: Number(workspaceId)} as RbacWorkspaceI,
                'VIEWER'
            );

            cleanUpAfterwards(`delete the user ${viewer.login}`, () => deleteRoleUser(adminApi, viewer));

            const viewerApi = await createRoleUserApiContext(baseURL!, viewer);

            const viewerSession = await openInProduction(browser, baseURL!, workspaceId);

            try {
                const unknownRefusal = await readRefusal(
                    await sendInternalApi(viewerApi, 'GET', `${INSTANCES_PATH}/999999999/published-source`)
                );

                for (const path of ['published-source', 'source']) {
                    expect(
                        await readRefusal(
                            await sendInternalApi(
                                viewerApi,
                                'GET',
                                `${INSTANCES_PATH}/${developmentInstanceId}/${path}`
                            )
                        ),
                        path
                    ).toEqual(unknownRefusal);
                }

                expect(
                    await readRefusal(
                        await sendInternalApi(viewerApi, 'POST', `${INSTANCES_PATH}/${developmentInstanceId}/calls`, {
                            key: 'requests',
                            method: 'list',
                        })
                    )
                ).toEqual(unknownRefusal);

                const productionCall = await sendInternalApi(
                    viewerApi,
                    'POST',
                    `${INSTANCES_PATH}/${productionInstanceId}/calls`,
                    {key: 'requests', method: 'list'}
                );

                expect(productionCall.status(), await productionCall.text()).toBe(200);

                const viewerPage = viewerSession.page;

                await login(viewerPage, viewer.email, viewer.password);

                for (const isPreview of [false, true]) {
                    await openViewer(viewerPage, developmentInstanceId, isPreview);

                    await expect(viewerPage.getByText('You may not open this app.')).toBeVisible();

                    await expect(viewerPage.locator('iframe')).toHaveCount(0);
                }
            } finally {
                await viewerApi.dispose();

                await viewerSession.context.close();
            }
        });
    });
});
