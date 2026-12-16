import {type Locator, type Page, expect} from '@playwright/test';

import {API_CONNECTORS_PATH} from '../utils/apiConnectorUtils';

interface UploadI {
    content: string;
    fileName: string;
}

export class ApiConnectorsPage {
    readonly dialog: Locator;
    readonly nextButton: Locator;
    readonly page: Page;
    readonly saveButton: Locator;
    readonly toasts: Locator;

    constructor(page: Page) {
        this.page = page;
        this.dialog = page.getByRole('dialog');
        this.nextButton = page.getByRole('button', {exact: true, name: 'Next'});
        this.saveButton = page.getByRole('button', {exact: true, name: 'Save'});
        this.toasts = page.locator('[data-sonner-toast]');
    }

    async goto(): Promise<void> {
        await this.page.goto(API_CONNECTORS_PATH);

        await expect(this.page.getByRole('button', {name: 'New Component'})).toBeVisible({timeout: 30000});
    }

    async gotoWizard(mode: 'ai' | 'import' | 'manual'): Promise<void> {
        await this.page.goto(`${API_CONNECTORS_PATH}/new/${mode}`);

        await expect(this.page.getByLabel('Name')).toBeVisible({timeout: 30000});
    }

    async openEndpoint(name: string, endpointName: string): Promise<Locator> {
        const row = this.row(name);

        await row.getByRole('button', {name: /endpoints?$/}).click();

        await row.getByRole('button', {name: new RegExp(`\\b${endpointName}\\b`)}).click();

        const endpointPanel = this.page.getByRole('dialog').filter({hasText: endpointName});

        await expect(endpointPanel).toBeVisible();

        return endpointPanel;
    }

    async startManualConnector(name: string, baseUrl: string): Promise<Locator> {
        await this.gotoWizard('manual');

        await this.page.getByLabel('Name').fill(name);
        await this.page.getByLabel('Base URL').fill(baseUrl);

        await this.nextButton.click();

        await this.page.getByRole('button', {name: 'Add Endpoint'}).click();

        return this.page.getByRole('dialog', {name: 'Add Endpoint'});
    }

    async openConnectionDialog(componentTitle: string): Promise<Locator> {
        await this.page.goto('/automation/connections');

        await this.page
            .getByRole('button', {name: /^(New|Create) Connection$/})
            .first()
            .click();

        const connectionDialog = this.page.getByRole('dialog', {name: 'Create Connection'});

        await connectionDialog.getByRole('combobox').first().click();
        await this.page.getByPlaceholder('Search').last().fill(componentTitle);
        await this.page.getByRole('option', {name: componentTitle}).first().click();

        return connectionDialog;
    }

    async fillEditor(scope: Locator, text: string): Promise<void> {
        const editor = scope.locator('.monaco-editor').first();
        const editorLines = editor.locator('.view-lines');

        await expect(editorLines).toContainText(/\S/, {timeout: 30000});

        await expect(async () => {
            await editorLines.click();

            await this.page.keyboard.press('Control+A');
            await this.page.keyboard.press('Delete');

            await expect(editorLines).toHaveText(/^\s*$/, {timeout: 1000});
        }).toPass({timeout: 15000});

        await this.page.evaluate((clipboardText) => {
            const clipboardData = new DataTransfer();

            clipboardData.setData('text/plain', clipboardText);

            document.activeElement?.dispatchEvent(
                new ClipboardEvent('paste', {bubbles: true, cancelable: true, clipboardData})
            );
        }, text);
    }

    row(name: string): Locator {
        return this.page.getByRole('group', {exact: true, name});
    }

    async upload(scope: Locator | Page, buttonIndex: number, {content, fileName}: UploadI): Promise<void> {
        const fileChooserPromise = this.page.waitForEvent('filechooser');

        await scope
            .getByRole('button', {name: /Upload|Choose|Select|Replace|Change/})
            .nth(buttonIndex)
            .click();

        const fileChooser = await fileChooserPromise;

        await fileChooser.setFiles({buffer: Buffer.from(content), mimeType: 'text/plain', name: fileName});
    }
}
