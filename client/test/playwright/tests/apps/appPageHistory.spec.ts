import {expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest} from '../../fixtures/byteChefApp';
import {createApp, publishAppProject} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';

const test = mergeTests(loginTest(), byteChefAppTest);

const SOURCE = 'export default function App() { return <h1>First text</h1>; }\n';

test.describe('The project history on the page of an app', () => {
    test('applies an older version, also when the app is not in it', async ({
        adminApi,
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {appId, projectId} = await createByteChefApp(SOURCE);

        await publishAppProject(adminApi, projectId);

        const newAppName = `never_published_${getRandomString().slice(0, 8)}`;

        const newAppId = await createApp(adminApi, projectId, newAppName);

        const applyFirstVersion = async () => {
            await page.getByRole('button', {name: 'Project History'}).click();

            const history = page.getByRole('dialog', {name: 'Project Version History'});

            await expect(history).toBeVisible();

            await history.getByRole('option', {name: 'Version 1'}).click();

            await history.getByRole('button', {name: 'Apply selected version'}).click();

            const confirmation = page.getByRole('alertdialog');

            await expect(confirmation).toContainText(newAppName);

            await confirmation.getByRole('button', {name: 'Apply'}).click();

            await expect(page.getByText('Version V1 applied to the draft.')).toBeVisible();

            await expect(history).toBeHidden();
        };

        await page.goto(`/automation/projects/${projectId}/apps/${newAppId}`);

        await applyFirstVersion();

        await expect(page).toHaveURL(/\/automation\/projects$/);

        await page.goto(`/automation/projects/${projectId}/apps/${appId}`);

        await expect(page.getByRole('tab', {name: 'Draft'})).toBeVisible();

        await page.getByRole('button', {name: 'Project History'}).click();

        await page.getByRole('option', {name: 'Version 1'}).click();

        await page.getByRole('button', {name: 'Apply selected version'}).click();

        await page.getByRole('alertdialog').getByRole('button', {name: 'Apply'}).click();

        await expect(page.getByText('Version V1 applied to the draft.')).toBeVisible();

        await expect(page.getByRole('tab', {name: 'Draft'})).toBeVisible();
    });
});
