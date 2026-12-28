import {
    type APIRequestContext,
    type APIResponse,
    type Browser,
    type BrowserContext,
    type FrameLocator,
    type Page,
    expect,
} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    type FileAppI,
    addFileRow,
    chooseThroughWindow,
    clickButton,
    createFileApp,
    createPhoto,
    getBox,
    readFile,
    sendFileRead,
    sendUpload,
} from '../../utils/appFileUtils';
import {chooseComboBoxOption, createAppInProject, openProjectTab, publishProjectInPage} from '../../utils/appPageUtils';
import {
    acceptAppDraft,
    activateApp,
    addProjectWorkflow,
    buildCallableWorkflow,
    confirmAppNeeds,
    createDataTable,
    deleteAssetFile,
    deployAppProject,
    dropDataTables,
    enableAppInstance,
    enableProjectDeployment,
    findDataTableIds,
    getAppNeeds,
    getDeployedApps,
    getProjectApps,
    promote,
    publishAppProject,
    saveAppNeeds,
    showAppInPortal,
    uploadAppIcon,
    uploadAssetFile,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {login} from '../../utils/login';
import {createJpeg} from '../../utils/pictureFiles';
import {
    ENVIRONMENT_IDS,
    type RbacWorkspaceI,
    createCustomRole,
    createCustomRoleUser,
    createRoleUser,
    createRoleUserApiContext,
    createUserApiContext,
    deleteCustomRole,
    deleteRoleUser,
    sendInternalApi,
} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const FOCUS_GUARD_TIME = 500;

const INSTANCES_PATH = '/api/automation/internal/bytechef-app-instances';

const SECOND_USER = {
    email: process.env.PLAYWRIGHT_SECOND_USER_EMAIL || 'user@localhost.com',
    password: process.env.PLAYWRIGHT_SECOND_USER_PASSWORD || 'user',
};

async function expectFieldToBeFree(app: FrameLocator): Promise<void> {
    await expect(getBox(app)).not.toContainText(/Getting ready|Uploading/);

    await clickButton(app, 'Cancel');

    await expect(app.getByRole('button', {name: 'Cancel'})).toHaveCount(0);

    await expect(getBox(app)).toHaveText(/^Choose a/);

    await getBox(app).page().waitForTimeout(FOCUS_GUARD_TIME);
}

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

async function releaseToProduction(
    adminApi: APIRequestContext,
    workspaceId: string,
    {appId, need, projectId, tableId}: FileAppI
): Promise<{developmentInstanceId: string; productionInstanceId: string}> {
    await addProjectWorkflow(adminApi, projectId, buildCallableWorkflow('Remind the desk', 'Reminded'));

    const projectVersion = await publishAppProject(adminApi, projectId);

    const developmentDeploymentId = await deployAppProject({
        apiContext: adminApi,
        environment: 'DEVELOPMENT',
        projectId,
        projectVersion,
    });

    const [developmentInstance] = await getDeployedApps(adminApi, developmentDeploymentId);

    await promote(adminApi, 'DATA_TABLE', tableId, 'PRODUCTION');

    const {targetId} = await promote(adminApi, 'PROJECT_DEPLOYMENT', developmentDeploymentId, 'PRODUCTION');

    const [productionInstance] = await getDeployedApps(adminApi, Number(targetId));

    const [productionTableId] = await findDataTableIds(adminApi, workspaceId, 'PRODUCTION', need.tableName);

    await confirmAppNeeds(adminApi, productionInstance.id, projectVersion, {
        tables: [{id: productionTableId, key: need.key}],
    });

    await enableAppInstance(adminApi, productionInstance.id, true);

    await enableProjectDeployment(adminApi, Number(targetId));

    await activateApp(adminApi, appId);

    return {developmentInstanceId: developmentInstance.id, productionInstanceId: productionInstance.id};
}

async function submitRequest(appFrame: FrameLocator, item: string, reason: string): Promise<void> {
    await appFrame.getByLabel('Item').fill(item);

    await appFrame.getByLabel('Reason').fill(reason);

    await clickWhenPointerArrives(appFrame.getByRole('button', {name: 'Submit request'}));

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
        createProjectForApps,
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

        const project = await createProjectForApps(`Equipment ${suffix}`);

        await addProjectWorkflow(adminApi, project.id, buildCallableWorkflow('Remind the desk', 'Reminded'));

        const page = authenticatedPage;

        await test.step('admin creates the app in a project', async () => {
            const projectRow = await openProjectTab(page, project.id, 'Apps');

            await createAppInProject(page, projectRow, {isShownInPortal: true, name: appName});
        });

        const [app] = await getProjectApps(adminApi, project.id);

        expect(app.name).toBe(appName);

        await page.goto(`/automation/projects/${project.id}/apps/${app.id}`);

        await test.step('admin picks the draft file, and the source waits for a review', async () => {
            const sourceSection = page.getByRole('region', {name: 'Source'});

            await chooseComboBoxOption(page, sourceSection.getByLabel('Source file'), sourceFileName);

            await expect(page.getByText(/^Not accepted\. Review the source and the needs below/)).toBeVisible();

            await expect(sourceSection.getByRole('button', {name: 'Preview'})).toBeDisabled();
        });

        await test.step('admin declares the need for requests with writable item and reason', async () => {
            await page.getByRole('tab', {name: 'Needs'}).click();

            await page.getByRole('button', {name: 'Add data table'}).click();

            const tableNeeds = page.getByRole('region', {name: 'Data table'});

            await tableNeeds.getByLabel('Key').fill('requests');

            await chooseComboBoxOption(page, tableNeeds.getByRole('combobox', {name: 'Data table'}), tableName);

            await tableNeeds.getByRole('checkbox', {exact: true, name: 'Read'}).check();

            await tableNeeds.getByRole('checkbox', {exact: true, name: 'Create'}).check();

            await chooseComboBoxOption(page, tableNeeds.getByRole('combobox', {name: 'Owner column'}), 'requester');

            await tableNeeds.getByRole('checkbox', {name: 'Writable item'}).check();

            await tableNeeds.getByRole('checkbox', {name: 'Writable reason'}).check();

            await page.getByRole('button', {name: 'Save and accept needs'}).click();

            await expect
                .poll(async () => (await getAppNeeds(adminApi, app.id)).tables.map((tableNeed) => tableNeed.key))
                .toEqual(['requests']);
        });

        await test.step('admin has the server set the status and the time, which the page only shows', async () => {
            const [tableNeed] = (await getAppNeeds(adminApi, app.id)).tables;

            await saveAppNeeds(adminApi, app.id, {
                tables: [
                    {
                        ...tableNeed,
                        serverSetValues: [
                            {column: 'status', type: 'CONSTANT', value: 'Waiting'},
                            {column: 'createdat', type: 'NOW'},
                        ],
                    },
                ],
            });

            await page.reload();

            await page.getByRole('tab', {name: 'Needs'}).click();

            await expect(page.getByText(/^Set by the server: (status, createdat|createdat, status)$/)).toBeVisible();
        });

        await test.step('admin accepts the draft', async () => {
            await page.getByRole('tab', {name: 'Draft'}).click();

            await page.getByRole('button', {exact: true, name: 'Accept'}).click();

            await expect(page.getByText(/^Accepted\. The preview uses the accepted draft/)).toBeVisible();

            await expect(
                page.getByRole('region', {name: 'Source'}).getByRole('button', {name: 'Preview'})
            ).toBeEnabled();
        });

        await test.step('admin publishes the project', async () => {
            const projectRow = await openProjectTab(page, project.id, 'Apps');

            await publishProjectInPage(page, projectRow);

            await expect(projectRow).toContainText(/V1\s*Published/i);
        });

        const developmentDeploymentId = await deployAppProject({
            apiContext: adminApi,
            environment: 'DEVELOPMENT',
            projectId: project.id,
            projectVersion: 1,
        });

        const [developmentInstance] = await getDeployedApps(adminApi, developmentDeploymentId);

        const developmentInstanceId = developmentInstance.id;

        let productionInstanceId = '';

        await test.step('admin promotes to Production, confirms the table there and switches the app on', async () => {
            await promote(adminApi, 'DATA_TABLE', dataTableId, 'PRODUCTION');

            const promotion = await promote(adminApi, 'PROJECT_DEPLOYMENT', developmentDeploymentId, 'PRODUCTION');

            expect(promotion.preview.changes).toContainEqual(
                expect.objectContaining({assetType: 'App', kind: 'CREATE', name: appName})
            );

            const [productionInstance] = await getDeployedApps(adminApi, Number(promotion.targetId));

            expect(productionInstance.enabled, 'a promoted app starts switched off').toBe(false);

            productionInstanceId = productionInstance.id;

            const [productionTableId] = await findDataTableIds(adminApi, workspaceId, 'PRODUCTION', tableName);

            await confirmAppNeeds(adminApi, productionInstanceId, 1, {
                tables: [{id: productionTableId, key: 'requests'}],
            });

            await enableAppInstance(adminApi, productionInstanceId, true);

            await enableProjectDeployment(adminApi, Number(promotion.targetId));

            await activateApp(adminApi, app.id);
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

test.describe('The icon of an app run by ByteChef used by people who may not manage apps', () => {
    const expectTitle = async (viewerPage: Page, hasIcon: boolean) => {
        const app = viewerPage.frameLocator('iframe');

        const title = app.getByRole('heading', {name: 'Requests: 0'});

        await expect(title).toBeVisible();

        await expect(app.locator('.icon')).toHaveCount(hasIcon ? 1 : 0);

        await expect(app.locator('.icon canvas')).toHaveCount(hasIcon ? 1 : 0);

        const textStart = await title.evaluate((element) => {
            const range = document.createRange();

            range.selectNode(element.lastChild!);

            return range.getBoundingClientRect().left - element.getBoundingClientRect().left;
        });

        expect(textStart, 'where the text of the title starts').toBeCloseTo(hasIcon ? 32 : 0, 0);
    };

    test('stands in the title of a published app, and an app without one has no gap', async ({
        adminApi,
        authenticatedPage: page,
        baseURL,
        browser,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        test.setTimeout(240_000);

        const workspace = {id: Number(workspaceId)} as RbacWorkspaceI;

        const createReleasedApp = async (hasIcon: boolean) => {
            const fileApp = await createFileApp(
                {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
                readByteChefAppSource('pictures')
            );

            const instanceIds = await releaseToProduction(adminApi, workspaceId, fileApp);

            await showAppInPortal(adminApi, fileApp.appId);

            const [{name}] = await getProjectApps(adminApi, fileApp.projectId);

            return {...fileApp, ...instanceIds, hasIcon, name};
        };

        const appWithIcon = await createReleasedApp(true);
        const apps = [appWithIcon, await createReleasedApp(false)];

        await uploadAppIcon(adminApi, appWithIcon.appId, await createJpeg(page, {height: 60, width: 120}));

        await test.step('a workspace viewer opens the apps from the portal', async () => {
            const viewer = await createRoleUser(adminApi, baseURL!, workspace, 'VIEWER');

            cleanUpAfterwards(`delete the user ${viewer.login}`, () => deleteRoleUser(adminApi, viewer));

            const viewerSession = await openInProduction(browser, baseURL!, workspaceId);

            try {
                await login(viewerSession.page, viewer.email, viewer.password);

                for (const {hasIcon, name, productionInstanceId} of apps) {
                    await viewerSession.page.goto('/automation/portal');

                    const viewerPagePromise = viewerSession.context.waitForEvent('page');

                    await viewerSession.page.getByRole('button', {name: `Open ${name}`}).click();

                    const viewerPage = await viewerPagePromise;

                    await expect(viewerPage).toHaveURL(new RegExp(`instance=${productionInstanceId}$`));

                    await expectTitle(viewerPage, hasIcon);
                }
            } finally {
                await viewerSession.context.close();
            }
        });

        const customRole = await createCustomRole(adminApi, ['APP_USE']);

        cleanUpAfterwards(`delete the role ${customRole.name}`, () => deleteCustomRole(adminApi, customRole));

        const appUser = await createCustomRoleUser(adminApi, baseURL!, workspace, customRole);

        cleanUpAfterwards(`delete the user ${appUser.login}`, () => deleteRoleUser(adminApi, appUser));

        await test.step('a person with APP_USE alone opens the apps by their address', async () => {
            const appUserSession = await openInProduction(browser, baseURL!, workspaceId);

            try {
                await login(appUserSession.page, appUser.email, appUser.password);

                for (const {hasIcon, productionInstanceId} of apps) {
                    await openViewer(appUserSession.page, productionInstanceId);

                    await expectTitle(appUserSession.page, hasIcon);
                }
            } finally {
                await appUserSession.context.close();
            }
        });

        await test.step('the icon is refused in Development like the one of an unknown app, and when the app is off', async () => {
            const appUserApi = await createRoleUserApiContext(baseURL!, appUser);

            const sendIconRead = (instanceId: string) =>
                sendInternalApi(appUserApi, 'GET', `${INSTANCES_PATH}/${instanceId}/icon`);

            try {
                const {developmentInstanceId, instanceId: previewInstanceId, productionInstanceId} = appWithIcon;

                const unknownRefusal = await readRefusal(await sendIconRead('999999999'));

                for (const instanceId of [previewInstanceId, developmentInstanceId]) {
                    expect(await readRefusal(await sendIconRead(instanceId))).toEqual(unknownRefusal);
                }

                expect((await sendIconRead(productionInstanceId)).status()).toBe(200);

                await enableAppInstance(adminApi, productionInstanceId, false);

                const disabledAnswer = await sendIconRead(productionInstanceId);

                expect(disabledAnswer.status()).toBe(409);

                expect(await disabledAnswer.json()).toMatchObject({errorCode: 'APP_DISABLED'});
            } finally {
                await appUserApi.dispose();
            }
        });
    });
});

test.describe('Files of an app run by ByteChef used by several people', () => {
    test('two people see only their own pictures, and a switched off app answers with its text', async ({
        adminApi,
        authenticatedPage: page,
        baseURL,
        browser,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        test.setTimeout(240_000);

        const fileApp = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('files'),
            {otherColumns: [{name: 'requester', type: 'STRING'}]}
        );

        await saveAppNeeds(adminApi, fileApp.appId, {
            tables: [
                {
                    ...fileApp.need,
                    columns: [...fileApp.need.columns, {name: 'requester', type: 'STRING'}],
                    ownerColumn: 'requester',
                },
            ],
        });

        await acceptAppDraft(adminApi, fileApp.appId);

        const {developmentInstanceId, productionInstanceId} = await releaseToProduction(adminApi, workspaceId, fileApp);

        const photo = await createPhoto(page);
        const secondUserApi = await createUserApiContext(baseURL!, SECOND_USER.email, SECOND_USER.password);
        const secondUserSession = await openInProduction(browser, baseURL!, workspaceId);

        try {
            const adminRowId = await addFileRow(adminApi, productionInstanceId, 'monitor', photo);
            const secondUserRowId = await addFileRow(secondUserApi, productionInstanceId, 'chair', photo);

            await test.step('each person reads only the files of their own rows', async () => {
                for (const [apiContext, ownRowId, otherRowId] of [
                    [adminApi, adminRowId, secondUserRowId],
                    [secondUserApi, secondUserRowId, adminRowId],
                ] as const) {
                    const ownFile = await readFile(apiContext, productionInstanceId, ownRowId);

                    expect(ownFile.equals(photo.content)).toBe(true);

                    const otherAnswer = await sendFileRead(apiContext, productionInstanceId, otherRowId);
                    const unknownAnswer = await sendFileRead(apiContext, productionInstanceId, '999999999');

                    expect(otherAnswer.status()).toBe(404);

                    expect(await otherAnswer.json()).toEqual(await unknownAnswer.json());
                }
            });

            const secondUserPage = secondUserSession.page;

            await login(secondUserPage, SECOND_USER.email, SECOND_USER.password);

            for (const [viewerPage, ownItem, otherItem] of [
                [page, 'monitor', 'chair'],
                [secondUserPage, 'chair', 'monitor'],
            ] as const) {
                await test.step(`a person sees only the picture of the ${ownItem}`, async () => {
                    await openViewer(viewerPage, productionInstanceId);

                    const app = viewerPage.frameLocator('iframe');

                    await expect(app.getByRole('img', {name: /^Photo of/})).toHaveCount(1);

                    await expect(app.locator('canvas')).toBeVisible();

                    await expect(
                        app.getByRole('button', {exact: true, name: `Save the photo of ${ownItem}`})
                    ).toBeVisible();

                    await expect(app.getByText(otherItem)).toHaveCount(0);
                });
            }

            await test.step('the app is switched off while the second person uses it', async () => {
                await enableAppInstance(adminApi, productionInstanceId, false);

                const app = secondUserPage.frameLocator('iframe');

                await clickButton(app, 'Save the photo of chair');

                await expect(app.getByText('App is disabled')).toHaveCount(1);

                await chooseThroughWindow(secondUserPage, app, photo);

                await expect(app.getByText('App is disabled')).toHaveCount(2);

                await expectFieldToBeFree(app);
            });
        } finally {
            await secondUserApi.dispose();

            await secondUserSession.context.close();
        }

        await test.step('a person without APP_MANAGE gets no file and no upload in Development', async () => {
            const viewer = await createRoleUser(
                adminApi,
                baseURL!,
                {id: Number(workspaceId)} as RbacWorkspaceI,
                'VIEWER'
            );

            cleanUpAfterwards(`delete the user ${viewer.login}`, () => deleteRoleUser(adminApi, viewer));

            const viewerApi = await createRoleUserApiContext(baseURL!, viewer);

            const previewRowId = await addFileRow(adminApi, fileApp.instanceId, 'lamp', photo);

            try {
                for (const instanceId of [fileApp.instanceId, developmentInstanceId]) {
                    expect(await readRefusal(await sendFileRead(viewerApi, instanceId, previewRowId))).toEqual(
                        await readRefusal(await sendFileRead(viewerApi, '999999999', previewRowId))
                    );

                    expect(
                        await readRefusal(await sendUpload(viewerApi, {column: 'photo', instanceId}, photo))
                    ).toEqual(
                        await readRefusal(
                            await sendUpload(viewerApi, {column: 'photo', instanceId: '999999999'}, photo)
                        )
                    );
                }
            } finally {
                await viewerApi.dispose();
            }
        });
    });

    test('a need that is withdrawn while the app is open is answered with its text', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {appId, instanceId, need} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('files')
        );

        const photo = await createPhoto(page);

        await addFileRow(adminApi, instanceId, 'chair', photo);

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        await expect(app.getByRole('img', {name: 'Photo of chair'})).toBeVisible();

        await test.step('the app may only read now', async () => {
            await saveAppNeeds(adminApi, appId, {tables: [{...need, operations: ['READ'], writableColumns: []}]});

            await acceptAppDraft(adminApi, appId);

            await chooseThroughWindow(page, app, photo);

            await expect(app.getByText("The app may not upload files for 'photo'")).toBeVisible();

            await expectFieldToBeFree(app);
        });

        await test.step('the app has no table now', async () => {
            await saveAppNeeds(adminApi, appId, {tables: []});

            await acceptAppDraft(adminApi, appId);

            await clickButton(app, 'Save the photo of chair');

            await expect(app.getByText("No data table is bound to the app under 'requests'")).toBeVisible();

            await chooseThroughWindow(page, app, photo);

            await expect(app.getByText("No data table is bound to the app under 'requests'")).toHaveCount(2);

            await expectFieldToBeFree(app);
        });
    });
});
