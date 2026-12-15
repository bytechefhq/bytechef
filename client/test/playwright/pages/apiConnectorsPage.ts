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
