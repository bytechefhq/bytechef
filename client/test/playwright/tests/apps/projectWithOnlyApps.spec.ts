import {expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, openViewer} from '../../fixtures/byteChefApp';
import {openDeployedApps, openProjectTab, openPublishDialog, publishProjectInPage} from '../../utils/appPageUtils';
import {
    acceptAppDraft,
    activateApp,
    createApp,
    deleteAssetFile,
    deployAppProject,
    getDeployedApps,
    getProjectDeployments,
    setAppSource,
    uploadAssetFile,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {ENVIRONMENT_IDS} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

function buildScreenSource(screenTitle: string): string {
    return `
        import {Page} from '@bytechef/app';

        export default function App() {
            return <Page title="${screenTitle}" />;
        }
    `;
}

test.describe('A project that has only an app', () => {
    test('is published, deployed and published again with the last accepted version of the app', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createProjectForApps,
        workspaceId,
    }) => {
        test.setTimeout(180000);

        const suffix = getRandomString().slice(0, 8);

        const appName = `Only app ${suffix}`;
        const projectName = `Only an app ${suffix}`;

        const project = await createProjectForApps(projectName);

        const setScreen = async (screenTitle: string) => {
            const assetFileId = await uploadAssetFile(
                adminApi,
                workspaceId,
                `${screenTitle.toLowerCase().replaceAll(' ', '_')}_${suffix}.tsx`,
                buildScreenSource(screenTitle)
            );

            cleanUpAfterwards(`delete the file of ${screenTitle}`, () => deleteAssetFile(adminApi, assetFileId));

            await setAppSource(adminApi, appId, assetFileId);
        };

        const appId = await createApp(adminApi, project.id, appName);

        await setScreen('Accepted screen');

        await acceptAppDraft(adminApi, appId);

        const projectRow = await openProjectTab(page, project.id, 'Apps');

        await test.step('the title of the project opens its app', async () => {
            await expect(projectRow.getByRole('link', {name: 'Project title link'})).toHaveAttribute(
                'href',
                new RegExp(`/automation/projects/${project.id}/apps/${appId}$`)
            );
        });

        await test.step('the project is published and deployed from its menu', async () => {
            await publishProjectInPage(page, projectRow);

            await expect(projectRow).toContainText(/V1\s*Published/i);

            await projectRow.getByRole('button', {name: 'More Project Actions'}).click();

            await page.getByRole('menuitem', {name: 'New Deployment'}).click();

            const deploymentDialog = page.getByRole('dialog', {name: /^New Deployment/});

            await deploymentDialog.getByRole('button', {exact: true, name: 'Next'}).click();

            await expect(deploymentDialog.getByText('This version has no workflows.')).toBeVisible();

            await deploymentDialog.getByRole('button', {exact: true, name: 'Save'}).click();

            await expect(deploymentDialog).toBeHidden();
        });

        const [projectDeployment] = await getProjectDeployments(adminApi, workspaceId, project.id, 'DEVELOPMENT');

        expect(projectDeployment.projectVersion).toBe(1);

        await test.step('the deployment with only an app is switched on in the page', async () => {
            await page.goto(`/automation/projects?projectId=${project.id}&tab=deployments`);

            const deploymentSwitch = page.getByRole('switch', {
                exact: true,
                name: `Enable ${projectDeployment.name}`,
            });

            await deploymentSwitch.click();

            await expect(deploymentSwitch).toBeChecked();
        });

        await activateApp(adminApi, appId);

        await test.step('the app is switched on and opened', async () => {
            const deployedApps = await openDeployedApps(page, project.id, ENVIRONMENT_IDS.DEVELOPMENT);

            const appRow = deployedApps.getByRole('listitem', {name: appName});

            await appRow.getByRole('switch', {name: `Enable app ${appName}`}).click();

            await expect(appRow).toContainText('v1 live');
        });

        await test.step('a changed draft is published with the last accepted version', async () => {
            await setScreen('Changed screen');

            const changedProjectRow = await openProjectTab(page, project.id, 'Apps');

            const publishDialog = await openPublishDialog(page, changedProjectRow);

            const publishButton = publishDialog.getByRole('button', {exact: true, name: 'Publish'});

            await expect(publishDialog.getByRole('list', {name: 'Apps'})).toContainText(appName);

            await expect(publishButton).toBeDisabled();

            await publishDialog.getByRole('checkbox', {name: 'Publish with the last accepted version'}).click();

            await publishButton.click();

            await expect(publishDialog).toBeHidden();

            await expect(changedProjectRow).toContainText(/V2\s*Published/i);
        });

        await test.step('the new version shows the accepted screen', async () => {
            const projectDeploymentId = await deployAppProject({
                apiContext: adminApi,
                environment: 'DEVELOPMENT',
                projectDeploymentId: projectDeployment.id,
                projectId: project.id,
                projectVersion: 2,
            });

            const [appInstance] = await getDeployedApps(adminApi, projectDeploymentId);

            expect(appInstance).toMatchObject({enabled: true, inVersion: true});

            await openViewer(page, appInstance.id);

            await expect(page.frameLocator('iframe').getByRole('heading', {name: 'Accepted screen'})).toBeVisible();
        });
    });
});
