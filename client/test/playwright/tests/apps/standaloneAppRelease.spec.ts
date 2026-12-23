import {expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest} from '../../fixtures/byteChefApp';
import {
    chooseComboBoxOption,
    createAppInProject,
    openDeployedApps,
    openProjectTab,
    publishProjectInPage,
} from '../../utils/appPageUtils';
import {
    acceptAppDraft,
    addProjectWorkflow,
    buildCallableWorkflow,
    deployAppProject,
    enableProjectDeployment,
    getDeployedApps,
    getProjectApps,
    getProjectDeploymentDetail,
    getVersionWorkflows,
    publishAppProject,
    setAppCommit,
    updateDraftWorkflow,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {ENVIRONMENT_IDS} from '../../utils/rbacUtils';
import {startRequestCatcher} from '../../utils/requestCatcher';
import {createConnection, deleteConnectionResponse} from '../../utils/visibilityUtils';

const FAILED_BUILD_MESSAGE = 'The build of the app failed';
const GIT_COMMIT_SHA = 'c0ffee'.padEnd(40, '0');
const NEW_GIT_COMMIT_SHA = 'decade'.padEnd(40, '0');

const test = mergeTests(loginTest(), byteChefAppTest);

test.describe('A standalone app of a project', () => {
    test('is deployed through a hook, fails, is retried and comes online', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createProjectForApps,
        workspaceId,
    }) => {
        test.setTimeout(180000);

        const suffix = getRandomString().slice(0, 8);

        const appName = `Standalone ${suffix}`;
        const connectionName = `Deploy hook ${suffix}`;
        const workflowLabel = `Answer ${suffix}`;

        const deployHook = await startRequestCatcher();

        cleanUpAfterwards('close the deploy hook', () => deployHook.close());

        const appUrl = `${deployHook.baseUrl}/online-app`;
        const deployPath = '/deployments';

        deployHook.respondWith(`${deployPath}/first`, 200, JSON.stringify({status: 'BUILDING'}));
        deployHook.respondWith(`${deployPath}/second`, 200, JSON.stringify({status: 'BUILDING'}));
        deployHook.respondWith(`${deployPath}/third`, 200, JSON.stringify({status: 'BUILDING'}));
        deployHook.respondWith(deployPath, 202, JSON.stringify({id: 'first'}));

        const connectionId = await createConnection(adminApi, Number(workspaceId), {name: connectionName});

        cleanUpAfterwards('delete the connection', async () =>
            expect((await deleteConnectionResponse(adminApi, connectionId)).ok()).toBe(true)
        );

        const project = await createProjectForApps(`Standalone project ${suffix}`);

        await addProjectWorkflow(adminApi, project.id, buildCallableWorkflow(workflowLabel, 'answer'));

        await test.step('the app is created with a commit and published with the project', async () => {
            const projectRow = await openProjectTab(page, project.id, 'Apps');

            await createAppInProject(page, projectRow, {kindLabel: 'Runs on its own host', name: appName});

            const [app] = await getProjectApps(adminApi, project.id);

            await page.goto(`/automation/projects/${project.id}/apps/${app.id}`);

            const commitSection = page.getByRole('region', {name: 'Commit'});

            await commitSection.getByLabel('Ref').fill('main');

            await commitSection.getByRole('textbox', {name: 'Commit'}).fill(GIT_COMMIT_SHA);

            await commitSection.getByRole('button', {name: 'Save commit'}).click();

            await expect(commitSection.getByText(`Draft: main @ ${GIT_COMMIT_SHA}`)).toBeVisible();

            await page.getByRole('checkbox', {name: 'I have reviewed the changed draft'}).check();

            await page.getByRole('button', {exact: true, name: 'Accept'}).click();

            await expect(commitSection.getByText(`Accepted: main @ ${GIT_COMMIT_SHA}`)).toBeVisible();

            await publishProjectInPage(page, await openProjectTab(page, project.id, 'Apps'));
        });

        const projectDeploymentId = await deployAppProject({
            apiContext: adminApi,
            environment: 'DEVELOPMENT',
            projectId: project.id,
            projectVersion: 1,
        });

        const deployedApps = await openDeployedApps(page, project.id, ENVIRONMENT_IDS.DEVELOPMENT);

        const appRow = deployedApps.getByRole('listitem', {name: appName});

        await test.step('the deploy hook is configured and the app is switched on', async () => {
            await appRow.getByRole('button', {name: appName}).click();

            const appPanel = page.getByRole('dialog', {name: appName});

            await appPanel.getByRole('button', {name: 'Deployment settings'}).click();

            const settingsDialog = page.getByRole('dialog', {name: /^Deployment of /});

            await chooseComboBoxOption(
                page,
                settingsDialog.getByRole('combobox', {name: 'Connection'}),
                connectionName
            );

            await settingsDialog.getByLabel('Deploy URL').fill(`${deployHook.baseUrl}${deployPath}`);

            await settingsDialog.getByRole('button', {name: 'Save'}).click();

            await expect(settingsDialog).toBeHidden();

            await page.keyboard.press('Escape');

            await expect(appPanel).toBeHidden();

            await appRow.getByRole('switch', {name: `Enable app ${appName}`}).click();
        });

        await test.step('the release fails and shows why', async () => {
            const deployRequest = await deployHook.waitForRequest(deployPath);

            expect(JSON.parse(deployRequest.body)).toMatchObject({
                environment: 'DEVELOPMENT',
                gitCommitSha: GIT_COMMIT_SHA,
                gitRef: 'main',
            });

            await deployHook.waitForRequest(`${deployPath}/first`);

            deployHook.respondWith(
                `${deployPath}/first`,
                200,
                JSON.stringify({errorMessage: FAILED_BUILD_MESSAGE, status: 'FAILED'})
            );

            await expect(appRow).toContainText('v1 failed', {timeout: 30000});

            await expect(appRow).toContainText(FAILED_BUILD_MESSAGE);
        });

        await test.step('a retry brings the app online', async () => {
            deployHook.respondWith(deployPath, 202, JSON.stringify({id: 'second'}));

            await appRow.getByRole('button', {name: 'Retry'}).click();

            await deployHook.waitForRequest(`${deployPath}/second`);

            deployHook.respondWith(`${deployPath}/second`, 200, JSON.stringify({status: 'READY', url: appUrl}));

            await expect(appRow.getByRole('button', {name: 'Retry'})).toHaveCount(0, {timeout: 30000});

            await enableProjectDeployment(adminApi, projectDeploymentId);

            await openDeployedApps(page, project.id, ENVIRONMENT_IDS.DEVELOPMENT);

            await expect(appRow).toContainText('v1 online', {timeout: 30000});

            const [appInstance] = await getDeployedApps(adminApi, projectDeploymentId);

            expect(appInstance.currentDeployment).toMatchObject({
                appVersion: {projectVersion: 1},
                status: 'READY',
                url: appUrl,
            });
        });

        await test.step('a new version runs its workflows while the release of its app fails', async () => {
            await updateDraftWorkflow(adminApi, project.id, buildCallableWorkflow(workflowLabel, 'new answer'));

            const [app] = await getProjectApps(adminApi, project.id);

            await setAppCommit(adminApi, app.id, NEW_GIT_COMMIT_SHA);

            await acceptAppDraft(adminApi, app.id);

            expect(await publishAppProject(adminApi, project.id)).toBe(2);

            deployHook.respondWith(
                `${deployPath}/third`,
                200,
                JSON.stringify({errorMessage: FAILED_BUILD_MESSAGE, status: 'FAILED'})
            );
            deployHook.respondWith(deployPath, 202, JSON.stringify({id: 'third'}));

            await deployAppProject({
                apiContext: adminApi,
                environment: 'DEVELOPMENT',
                projectDeploymentId,
                projectId: project.id,
                projectVersion: 2,
            });

            await deployHook.waitForRequest(`${deployPath}/third`);

            await openDeployedApps(page, project.id, ENVIRONMENT_IDS.DEVELOPMENT);

            await expect(appRow).toContainText('v2 failed', {timeout: 30000});

            const newVersionWorkflows = await getVersionWorkflows(adminApi, project.id, 2);

            const projectDeployment = await getProjectDeploymentDetail(adminApi, projectDeploymentId);

            expect(projectDeployment.projectVersion).toBe(2);

            expect(projectDeployment.projectDeploymentWorkflows).toEqual([
                expect.objectContaining({enabled: true, workflowId: newVersionWorkflows[0].id}),
            ]);

            const [appInstance] = await getDeployedApps(adminApi, projectDeploymentId);

            expect(appInstance.currentDeployment).toMatchObject({
                appVersion: {projectVersion: 1},
                status: 'READY',
                url: appUrl,
            });
        });
    });
});
