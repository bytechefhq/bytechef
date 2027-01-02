import {expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest} from '../../fixtures/byteChefApp';
import {createAppInProject, openProjectTab, publishProjectInPage} from '../../utils/appPageUtils';
import {
    addProjectWorkflow,
    buildCallableWorkflow,
    deployAppProject,
    getDeployedApps,
    getProjectDeploymentDetail,
    publishAppProject,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';

const test = mergeTests(loginTest(), byteChefAppTest);

test.describe('The Apps tab of a project', () => {
    test('shows a created, renamed and deleted app without reloading the page', async ({
        authenticatedPage: page,
        createProjectForApps,
    }) => {
        const suffix = getRandomString().slice(0, 8);

        const appName = `Listed ${suffix}`;
        const newAppName = `Renamed ${suffix}`;

        const project = await createProjectForApps(`Listed project ${suffix}`);

        const projectRow = await openProjectTab(page, project.id, 'Apps');

        await expect(projectRow.getByRole('tab', {name: 'Apps (0)'})).toBeVisible();

        const returnToAppsTab = async () => {
            await page.getByRole('link', {exact: true, name: 'Projects'}).first().click();

            await projectRow.getByRole('button', {name: 'Toggle project'}).click();

            await projectRow.getByRole('tab', {name: /^Apps/}).click();
        };

        await createAppInProject(page, projectRow, {name: appName});

        await expect(page.getByRole('button', {name: 'App actions'})).toBeVisible();

        await returnToAppsTab();

        await expect(projectRow.getByRole('tab', {name: 'Apps (1)'})).toBeVisible();

        await expect(projectRow.getByRole('link', {name: appName})).toBeVisible();

        const editApp = async (actionName: string) => {
            await page.getByRole('button', {name: 'App actions'}).click();

            await page.getByRole('menuitem', {name: actionName}).click();
        };

        await projectRow.getByRole('link', {name: appName}).click();

        await editApp('Edit');

        const editDialog = page.getByRole('dialog', {name: 'Edit App'});

        await editDialog.getByLabel('Name').fill(newAppName);

        await editDialog.getByRole('button', {name: 'Save'}).click();

        await expect(editDialog).toBeHidden();

        await returnToAppsTab();

        await expect(projectRow.getByRole('link', {name: newAppName})).toBeVisible();

        await expect(projectRow.getByRole('link', {name: appName})).toHaveCount(0);

        await projectRow.getByRole('link', {name: newAppName}).click();

        await editApp('Delete');

        await page.getByRole('alertdialog').getByRole('button', {name: 'Delete'}).click();

        await expect(page.getByRole('button', {name: 'App actions'})).toHaveCount(0);

        await returnToAppsTab();

        await expect(projectRow.getByRole('tab', {name: 'Apps (0)'})).toBeVisible();

        await expect(projectRow.getByRole('link', {name: newAppName})).toHaveCount(0);
    });

    test('leaves publishing and deploying a project without apps as they were', async ({
        adminApi,
        authenticatedPage: page,
        createProjectForApps,
    }) => {
        const suffix = getRandomString().slice(0, 8);

        const project = await createProjectForApps(`Without apps ${suffix}`);

        await addProjectWorkflow(adminApi, project.id, buildCallableWorkflow(`Answer ${suffix}`, 'answer'));

        const projectRow = await openProjectTab(page, project.id, 'Workflows');

        await publishProjectInPage(page, projectRow);

        await expect(projectRow).toContainText(/V1\s*Published/i);

        const projectDeploymentId = await deployAppProject({
            apiContext: adminApi,
            environment: 'DEVELOPMENT',
            projectId: project.id,
            projectVersion: 1,
        });

        expect(await publishAppProject(adminApi, project.id)).toBe(2);

        await deployAppProject({
            apiContext: adminApi,
            environment: 'DEVELOPMENT',
            projectDeploymentId,
            projectId: project.id,
            projectVersion: 2,
        });

        expect((await getProjectDeploymentDetail(adminApi, projectDeploymentId)).projectVersion).toBe(2);

        expect(await getDeployedApps(adminApi, projectDeploymentId)).toEqual([]);
    });
});
