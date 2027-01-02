import {type Locator, type Page, expect} from '@playwright/test';

import {clickAndExpectToBeVisible} from './clickAndExpectToBeVisible';
import {setCurrentEnvironment} from './promotionUtils';
import {ENVIRONMENT_IDS} from './rbacUtils';

export async function clickComboBoxOption(page: Page, comboBox: Locator, optionName: string): Promise<void> {
    await comboBox.click();

    await page.getByRole('option', {exact: true, name: optionName}).click();
}

export async function chooseComboBoxOption(page: Page, comboBox: Locator, optionName: string): Promise<void> {
    await clickComboBoxOption(page, comboBox, optionName);

    await expect(comboBox).toContainText(optionName);
}

async function waitForSignedInPage(page: Page): Promise<void> {
    const firstRunDialog = page.getByRole('dialog', {name: 'How will you use ByteChef?'});
    const userMenuButton = page.getByRole('button', {name: 'User menu'});

    await expect(userMenuButton.or(firstRunDialog).first()).toBeVisible();
}

export async function openProjectTab(page: Page, projectId: number, tabName: string): Promise<Locator> {
    const projectRow = page.locator(`[data-project-id="${projectId}"]`);

    await waitForSignedInPage(page);

    await page.goto(`/automation/projects?projectId=${projectId}`);

    await expect(projectRow).toBeVisible();

    const tab = projectRow.getByRole('tab', {name: new RegExp(`^${tabName}`)});

    if (!(await tab.isVisible())) {
        await projectRow.getByRole('button', {name: /^Toggle /}).click();
    }

    await tab.click();

    return projectRow;
}

export async function createAppInProject(
    page: Page,
    projectRow: Locator,
    app: {isShownInPortal?: boolean; kindLabel?: string; name: string}
): Promise<void> {
    await projectRow.getByRole('button', {name: /^(Create App|New App)$/}).click();

    const dialog = page.getByRole('dialog', {name: 'New App'});

    await dialog.getByLabel('Name', {exact: true}).fill(app.name);

    if (app.kindLabel) {
        await dialog.getByRole('radio', {name: app.kindLabel}).click();
    }

    if (app.isShownInPortal) {
        await dialog.getByRole('switch', {name: 'Show in App Portal'}).click();
    }

    await dialog.getByRole('button', {exact: true, name: 'Create'}).click();

    await expect(dialog).toBeHidden();
}

export async function openPublishDialog(page: Page, projectRow: Locator): Promise<Locator> {
    await projectRow.getByRole('button', {name: 'More Project Actions'}).click();

    await page.getByRole('menuitem', {name: /Publish/}).click();

    const dialog = page.getByRole('dialog', {name: /^Publish Project/});

    await expect(dialog).toBeVisible();

    return dialog;
}

export async function publishProjectInPage(page: Page, projectRow: Locator): Promise<void> {
    const dialog = await openPublishDialog(page, projectRow);

    await dialog.getByRole('button', {exact: true, name: 'Publish'}).click();

    await expect(dialog).toBeHidden();
}

export async function openDeployedApps(page: Page, projectId: number, environmentId: number): Promise<Locator> {
    await waitForSignedInPage(page);

    await setCurrentEnvironment(page, environmentId);

    await page.goto(
        environmentId === ENVIRONMENT_IDS.DEVELOPMENT
            ? `/automation/projects?projectId=${projectId}&tab=deployments`
            : `/automation/deployments?projectId=${projectId}`
    );

    const toggleButton = page.getByRole('button', {name: 'Toggle deployment'}).first();

    await expect(toggleButton).toBeVisible();

    const deploymentTabs = page.getByRole('tablist').filter({
        has: page.getByRole('tab', {name: /^Data Syncs/}),
        hasNot: page.getByRole('tab', {name: 'Deployments'}),
    });

    const appsTab = deploymentTabs.getByRole('tab', {name: /^Apps/});

    await clickAndExpectToBeVisible({target: appsTab, trigger: toggleButton});

    await appsTab.click();

    return page.getByRole('tabpanel', {name: /^Apps/}).last();
}
