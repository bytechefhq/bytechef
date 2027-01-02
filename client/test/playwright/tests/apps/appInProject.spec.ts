import {type APIRequestContext, type FrameLocator, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    chooseComboBoxOption,
    clickComboBoxOption,
    openDeployedApps,
    openProjectTab,
    openPublishDialog,
    publishProjectInPage,
} from '../../utils/appPageUtils';
import {
    type AppTableNeedInputI,
    acceptAppDraft,
    activateApp,
    addProjectWorkflow,
    buildCallableWorkflow,
    countDataTableRows,
    createApp,
    createDataTable,
    deleteAssetFile,
    deployAppProject,
    dropDataTables,
    enableProjectDeployment,
    findDataTableIds,
    getDeployedApps,
    getProjectDeploymentDetail,
    getProjectDeployments,
    promote,
    publishAppProject,
    saveAppNeeds,
    sendDeploy,
    sendEnableAppInstance,
    sendPublish,
    setAppSource,
    updateDraftWorkflow,
    uploadAssetFile,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {
    STAGING_LABEL,
    openPromotionDialog,
    promoteAndWaitForToast,
    setCurrentEnvironment,
} from '../../utils/promotionUtils';
import {
    ENVIRONMENT_IDS,
    type EnvironmentType,
    type RbacWorkspaceI,
    createRoleUser,
    createRoleUserApiContext,
    deleteRoleUser,
    openAsRoleUser,
    sendInternalApi,
} from '../../utils/rbacUtils';
import {expectNoGraphQlErrors, setProjectVisibility} from '../../utils/visibilityUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

function buildTableNeed(key: string, tableName: string): AppTableNeedInputI {
    return {
        columns: [{name: 'title', type: 'STRING'}],
        key,
        operations: ['READ', 'CREATE'],
        serverSetValues: [],
        tableName,
        writableColumns: ['title'],
    };
}

async function expectScreenAndAnswer(appFrame: FrameLocator, screenTitle: string, answer: string): Promise<void> {
    await expect(appFrame.getByRole('heading', {name: screenTitle})).toBeVisible();

    await clickWhenPointerArrives(appFrame.getByRole('button', {name: 'Ask'}));

    await expect(appFrame.getByText(`Answer: ${answer}`, {exact: true})).toBeVisible({timeout: 60000});

    await expect(appFrame.getByRole('alert')).toHaveCount(0);
}

async function deployVersion(
    apiContext: APIRequestContext,
    projectId: number,
    projectDeploymentId: number,
    environment: EnvironmentType,
    projectVersion: number
): Promise<void> {
    await deployAppProject({apiContext, environment, projectDeploymentId, projectId, projectVersion});
}

test.describe('An app that belongs to a project', () => {
    test('is previewed, published, deployed, taken back and promoted together with its workflow', async ({
        adminApi,
        authenticatedPage: page,
        baseURL,
        browser,
        cleanUpAfterwards,
        createProjectForApps,
        workspaceId,
    }) => {
        test.setTimeout(300000);

        const suffix = getRandomString().slice(0, 8);

        const appName = `Questions ${suffix}`;
        const archiveTableName = `archive_${suffix}`;
        const deploymentName = `Questions deployment ${suffix}`;
        const notesTableName = `notes_${suffix}`;
        const workflowLabel = `Answer ${suffix}`;

        const workspace = {id: Number(workspaceId)} as RbacWorkspaceI;

        for (const tableName of [notesTableName, archiveTableName]) {
            cleanUpAfterwards(`drop the data tables ${tableName}`, () =>
                dropDataTables(adminApi, workspaceId, tableName)
            );

            await createDataTable(adminApi, workspaceId, tableName, [{name: 'title', type: 'STRING'}]);
        }

        const uploadScreen = async (screenTitle: string) => {
            const fileName = `${screenTitle.toLowerCase().replaceAll(' ', '_')}_${suffix}.tsx`;

            const assetFileId = await uploadAssetFile(
                adminApi,
                workspaceId,
                fileName,
                readByteChefAppSource('askWorkflow').replace('SCREEN_TITLE', screenTitle)
            );

            cleanUpAfterwards(`delete the file ${fileName}`, () => deleteAssetFile(adminApi, assetFileId));

            return {assetFileId, fileName};
        };

        const firstScreen = await uploadScreen('First screen');
        const secondScreen = await uploadScreen('Second screen');
        const thirdScreen = await uploadScreen('Third screen');

        const project = await createProjectForApps(`Questions project ${suffix}`);

        const workflow = await addProjectWorkflow(
            adminApi,
            project.id,
            buildCallableWorkflow(workflowLabel, 'first answer')
        );

        const appId = await createApp(adminApi, project.id, appName);

        await setAppSource(adminApi, appId, firstScreen.assetFileId);

        const workflowNeeds = [{key: 'ask', projectUuid: project.uuid, workflowUuid: workflow.workflowUuid}];

        await saveAppNeeds(adminApi, appId, {
            tables: [buildTableNeed('notes', notesTableName)],
            workflows: workflowNeeds,
        });

        const appPagePath = `/automation/projects/${project.id}/apps/${appId}`;

        const developmentDeploymentId =
            await test.step('a never accepted app is left out, and its workflow is deployed without it', async () => {
                const projectRow = await openProjectTab(page, project.id, 'Apps');

                const publishDialog = await openPublishDialog(page, projectRow);

                await expect(publishDialog.getByRole('list', {name: 'Apps'})).toContainText(appName);

                await publishDialog.getByRole('button', {exact: true, name: 'Publish'}).click();

                await expect(publishDialog).toBeHidden();

                await expect(projectRow).toContainText(/V1\s*Published/i);

                expect(
                    await getProjectDeployments(adminApi, workspaceId, project.id, 'DEVELOPMENT'),
                    'publishing alone deploys nothing'
                ).toEqual([]);

                const projectDeploymentId = await deployAppProject({
                    apiContext: adminApi,
                    environment: 'DEVELOPMENT',
                    name: deploymentName,
                    projectId: project.id,
                    projectVersion: 1,
                });

                await enableProjectDeployment(adminApi, projectDeploymentId);

                expect(await getDeployedApps(adminApi, projectDeploymentId)).toEqual([]);

                return projectDeploymentId;
            });

        await test.step('the preview runs the accepted draft before the app is published', async () => {
            await page.goto(appPagePath);

            await page.getByRole('button', {exact: true, name: 'Accept'}).click();

            await expect(page.getByText(/^Accepted\. The preview uses the accepted draft/)).toBeVisible();

            await page.getByRole('tab', {name: 'Preview'}).click();

            await chooseComboBoxOption(
                page,
                page.getByRole('combobox', {name: 'Development deployment of this project'}),
                deploymentName
            );

            await chooseComboBoxOption(
                page,
                page.getByRole('combobox', {name: 'Data table for notes'}),
                notesTableName
            );

            await expect(page.getByText('The preview still misses:')).toBeVisible();

            const savedPreviewPromise = page.waitForResponse(
                (response) =>
                    response.url().endsWith('/graphql') &&
                    !!response.request().postData()?.includes('setAppPreviewChoices')
            );

            await page.getByRole('button', {name: 'Save choices'}).click();

            expect((await (await savedPreviewPromise).json()).errors).toBeUndefined();

            await expect(page.getByText('The preview still misses:')).toBeHidden();

            await page.getByRole('tab', {name: 'Draft'}).click();

            const previewPagePromise = page.context().waitForEvent('page');

            await page.getByRole('region', {name: 'Source'}).getByRole('button', {name: 'Preview'}).click();

            const previewPage = await previewPagePromise;

            const previewFrame = previewPage.frameLocator('iframe');

            await expectScreenAndAnswer(previewFrame, 'First screen', 'first answer');

            await expect(previewFrame.getByText('Notes: 0')).toBeVisible();

            await previewFrame.getByRole('button', {name: 'Add note'}).click();

            await expect(previewFrame.getByText('Notes: 1')).toBeVisible();

            await previewPage.close();
        });

        await test.step('publishing is refused while the changed draft is not accepted', async () => {
            await page.goto(appPagePath);

            await clickComboBoxOption(page, page.getByLabel('Source file'), secondScreen.fileName);

            await page.getByRole('alertdialog').getByRole('button', {name: 'Replace'}).click();

            await expect(page.getByText(/^Not accepted\. Review the source and the needs below/)).toBeVisible();

            const projectRow = await openProjectTab(page, project.id, 'Apps');

            await expect(projectRow).toContainText('not accepted');

            const publishDialog = await openPublishDialog(page, projectRow);

            await expect(publishDialog.getByRole('list', {name: 'Apps'})).toContainText(appName);

            await expect(
                publishDialog.getByRole('checkbox', {name: 'Publish with the last accepted version'})
            ).not.toBeChecked();

            await expect(publishDialog.getByRole('button', {exact: true, name: 'Publish'})).toBeDisabled();

            const refusal = await sendPublish(adminApi, project.id);

            expect(refusal.status(), await refusal.text()).toBe(409);

            expect((await refusal.json()).detail).toContain(appName);
        });

        let developmentInstanceId = '';

        await test.step('the accepted app is published, deployed to Development and switched on', async () => {
            await page.goto(appPagePath);

            await page.getByRole('button', {exact: true, name: 'Accept'}).click();

            await expect(page.getByText(/^Accepted\. The preview uses the accepted draft/)).toBeVisible();

            const projectRow = await openProjectTab(page, project.id, 'Apps');

            await publishProjectInPage(page, projectRow);

            await expect(projectRow).toContainText(/V2\s*Published/i);

            await deployVersion(adminApi, project.id, developmentDeploymentId, 'DEVELOPMENT', 2);

            const deployedApps = await openDeployedApps(page, project.id, ENVIRONMENT_IDS.DEVELOPMENT);

            const appRow = deployedApps.getByRole('listitem', {name: appName});

            await expect(appRow).toContainText('Off');

            await appRow.getByRole('switch', {name: `Enable app ${appName}`}).click();

            await expect(appRow).toContainText('v2 live');

            const [developmentInstance] = await getDeployedApps(adminApi, developmentDeploymentId);

            developmentInstanceId = developmentInstance.id;

            await activateApp(adminApi, appId);
        });

        const appPage = await page.context().newPage();

        const appFrame = appPage.frameLocator('iframe');

        await openViewer(appPage, developmentInstanceId);

        await expectScreenAndAnswer(appFrame, 'Second screen', 'first answer');

        await test.step('a new version brings the new screen together with the new answer', async () => {
            await updateDraftWorkflow(adminApi, project.id, buildCallableWorkflow(workflowLabel, 'second answer'));

            await setAppSource(adminApi, appId, thirdScreen.assetFileId);

            await acceptAppDraft(adminApi, appId);

            expect(await publishAppProject(adminApi, project.id)).toBe(3);

            await appPage.reload();

            await expectScreenAndAnswer(appFrame, 'Second screen', 'first answer');

            await deployVersion(adminApi, project.id, developmentDeploymentId, 'DEVELOPMENT', 3);

            await appPage.reload();

            await expectScreenAndAnswer(appFrame, 'Third screen', 'second answer');
        });

        await test.step('changing the deployment back brings the old screen together with the old answer', async () => {
            await deployVersion(adminApi, project.id, developmentDeploymentId, 'DEVELOPMENT', 2);

            await appPage.reload();

            await expectScreenAndAnswer(appFrame, 'Second screen', 'first answer');

            await deployVersion(adminApi, project.id, developmentDeploymentId, 'DEVELOPMENT', 3);

            await appPage.close();
        });

        const stagingDeploymentId =
            await test.step('promoted to Staging, the app is off until its table is confirmed there', async () => {
                const [developmentTableId] = await findDataTableIds(
                    adminApi,
                    workspaceId,
                    'DEVELOPMENT',
                    notesTableName
                );

                await promote(adminApi, 'DATA_TABLE', developmentTableId, 'STAGING');

                await setCurrentEnvironment(page, ENVIRONMENT_IDS.DEVELOPMENT);

                await page.goto(`/automation/projects?projectId=${project.id}&tab=deployments`);

                const promotionDialog = await openPromotionDialog(page, deploymentName);

                await promoteAndWaitForToast(page, promotionDialog, STAGING_LABEL);

                const [stagingDeployment] = await getProjectDeployments(adminApi, workspaceId, project.id, 'STAGING');

                await enableProjectDeployment(adminApi, stagingDeployment.id);

                const deployedApps = await openDeployedApps(page, project.id, ENVIRONMENT_IDS.STAGING);

                const appRow = deployedApps.getByRole('listitem', {name: appName});

                const appSwitch = appRow.getByRole('switch', {name: `Enable app ${appName}`});

                await expect(appRow).toContainText('Needs setup');

                await expect(appSwitch).not.toBeChecked();

                await expect(appSwitch).toBeDisabled();

                await appRow.getByRole('button', {name: 'Set up'}).click();

                const needsDialog = page.getByRole('dialog', {name: `What ${appName} needs`});

                const tableChoice = needsDialog.getByRole('combobox', {name: 'Data table for "notes"'});

                await chooseComboBoxOption(page, tableChoice, notesTableName);

                await needsDialog.getByRole('button', {name: 'Confirm'}).click();

                await expect(needsDialog).toBeHidden();

                await appSwitch.click();

                await expect(appRow).toContainText('v3 live');

                return stagingDeployment.id;
            });

        const [stagingInstance] = await getDeployedApps(adminApi, stagingDeploymentId);

        await test.step('a second user without access to the project opens the app in Staging', async () => {
            expectNoGraphQlErrors(await setProjectVisibility(adminApi, workspace.id, project.id, 'PRIVATE'));

            const viewer = await createRoleUser(adminApi, baseURL!, workspace, 'VIEWER');

            cleanUpAfterwards(`delete the user ${viewer.login}`, () => deleteRoleUser(adminApi, viewer));

            const viewerApi = await createRoleUserApiContext(baseURL!, viewer);

            const projectResponse = await sendInternalApi(
                viewerApi,
                'GET',
                `/api/automation/internal/projects/${project.id}`
            );

            expect([403, 404], 'the project is hidden from the second user').toContain(projectResponse.status());

            await viewerApi.dispose();

            const viewerSession = await openAsRoleUser(browser, baseURL!, viewer, workspace, 'STAGING');

            try {
                await openViewer(viewerSession.page, stagingInstance.id);

                const viewerFrame = viewerSession.page.frameLocator('iframe');

                await expectScreenAndAnswer(viewerFrame, 'Third screen', 'second answer');

                await expect(viewerFrame.getByText('Notes: 0')).toBeVisible();

                await viewerFrame.getByRole('button', {name: 'Add note'}).click();

                await expect(viewerFrame.getByText('Notes: 1')).toBeVisible();

                await expect(viewerFrame.getByRole('alert')).toHaveCount(0);

                expect(await countDataTableRows(adminApi, workspaceId, 'STAGING', notesTableName)).toBe(1);

                expect(
                    await countDataTableRows(adminApi, workspaceId, 'DEVELOPMENT', notesTableName),
                    'the Development table still has only the note of the preview'
                ).toBe(1);
            } finally {
                await viewerSession.context.close();

                expectNoGraphQlErrors(await setProjectVisibility(adminApi, workspace.id, project.id, 'WORKSPACE'));
            }
        });

        await test.step('an editor cannot deploy a version that needs another table to Staging', async () => {
            await saveAppNeeds(adminApi, appId, {
                tables: [buildTableNeed('notes', notesTableName), buildTableNeed('archive', archiveTableName)],
                workflows: workflowNeeds,
            });

            await acceptAppDraft(adminApi, appId);

            expect(await publishAppProject(adminApi, project.id)).toBe(4);

            const editor = await createRoleUser(adminApi, baseURL!, workspace, 'EDITOR');

            cleanUpAfterwards(`delete the user ${editor.login}`, () => deleteRoleUser(adminApi, editor));

            const editorApi = await createRoleUserApiContext(baseURL!, editor);

            const editorSession = await openAsRoleUser(browser, baseURL!, editor, workspace, 'STAGING');

            const deployFourthVersion = () =>
                sendDeploy({
                    apiContext: editorApi,
                    environment: 'STAGING',
                    projectDeploymentId: stagingDeploymentId,
                    projectId: project.id,
                    projectVersion: 4,
                });

            try {
                const editorPage = editorSession.page;

                await openDeployedApps(editorPage, project.id, ENVIRONMENT_IDS.STAGING);

                await editorPage.getByRole('button', {name: 'More Deployment Actions'}).first().click();

                await editorPage.getByRole('menuitem', {name: 'Change Project Version'}).click();

                const versionDialog = editorPage.getByRole('dialog', {name: 'Change Project Version'});

                await versionDialog.getByRole('combobox').first().click();

                await editorPage.getByRole('option', {name: /^V4/}).click();

                await versionDialog.getByRole('button', {name: 'Next'}).click();

                await expect(versionDialog.getByRole('region', {name: 'Apps'})).toContainText(
                    `${appName} needs what nobody confirmed in Staging yet`
                );

                await expect(versionDialog.getByRole('button', {name: 'Who can confirm'})).toBeVisible();

                await expect(versionDialog.getByRole('button', {exact: true, name: 'Save'})).toBeDisabled();

                await editorPage.keyboard.press('Escape');

                const refusedDeploy = await deployFourthVersion();

                expect(refusedDeploy.status(), await refusedDeploy.text()).toBe(409);

                expect((await refusedDeploy.json()).detail).toContain('archive');

                expect((await getProjectDeploymentDetail(adminApi, stagingDeploymentId)).projectVersion).toBe(3);

                const deployedApps = await openDeployedApps(editorPage, project.id, ENVIRONMENT_IDS.STAGING);

                const appRow = deployedApps.getByRole('listitem', {name: appName});

                const appSwitch = appRow.getByRole('switch', {name: `Enable app ${appName}`});

                await appSwitch.click();

                await expect(appSwitch).not.toBeChecked();

                const acceptedDeploy = await deployFourthVersion();

                expect(acceptedDeploy.ok(), await acceptedDeploy.text()).toBe(true);

                expect((await getProjectDeploymentDetail(adminApi, stagingDeploymentId)).projectVersion).toBe(4);

                await openDeployedApps(editorPage, project.id, ENVIRONMENT_IDS.STAGING);

                await expect(appRow).toContainText('Needs setup');

                await expect(appSwitch).toBeDisabled();

                const refusedSwitch = await sendEnableAppInstance(editorApi, stagingInstance.id, true);

                expect(refusedSwitch.errors?.[0].message).toContain('archive');

                const [switchedOffInstance] = await getDeployedApps(adminApi, stagingDeploymentId);

                expect(switchedOffInstance.enabled).toBe(false);
            } finally {
                await editorApi.dispose();

                await editorSession.context.close();
            }
        });
    });
});
