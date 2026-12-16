import {type Locator, type Page, expect} from '@playwright/test';

export class DataSyncPage {
    readonly addColumnButton: Locator;
    readonly addMappingButton: Locator;
    readonly autoMapButton: Locator;
    readonly deployButton: Locator;
    readonly nextButton: Locator;
    readonly page: Page;
    readonly previousButton: Locator;
    readonly publishButton: Locator;
    readonly saveStatus: Locator;
    readonly schemaInput: Locator;
    readonly tableInput: Locator;

    constructor(page: Page) {
        this.page = page;
        this.addColumnButton = page.getByRole('button', {name: 'Add item'});
        this.addMappingButton = page.getByRole('button', {name: 'Add mapping'});
        this.autoMapButton = page.getByRole('button', {name: 'Auto-map matching fields'});
        this.deployButton = page.getByRole('button', {exact: true, name: 'Deploy'});
        this.nextButton = page.getByRole('button', {exact: true, name: 'Next'});
        this.previousButton = page.getByRole('button', {exact: true, name: 'Previous'});
        this.publishButton = page.getByRole('button', {exact: true, name: 'Publish'});
        this.saveStatus = page.getByText('Not saved');
        this.schemaInput = page.getByRole('textbox', {name: 'Schema'});
        this.tableInput = page.getByRole('textbox', {name: 'Table'});
    }

    async goto(projectId: string, dataSyncId: string): Promise<void> {
        await this.page.goto(`/automation/projects/${projectId}/data-syncs/${dataSyncId}`);

        await expect(this.previousButton).toBeVisible({timeout: 30000});
    }

    async createInProject(title: string, projectName: string): Promise<string> {
        await this.page.goto('/automation/projects');

        const projectRow = this.page.getByLabel(`${projectName}_container`, {exact: true});
        const dataSyncsTab = this.page.getByRole('tab', {name: /^Data Syncs/});

        await projectRow.getByRole('button', {name: 'Toggle project'}).click();

        await dataSyncsTab.click();

        await this.page
            .getByRole('button', {name: /^(New|Create) Data Sync$/})
            .first()
            .click();

        const dialog = this.page.getByRole('dialog');

        await dialog.getByLabel('Title').fill(title);
        await dialog.getByRole('button', {name: 'Save'}).click();

        await this.page.waitForURL(/\/data-syncs\/\d+/);

        return new URL(this.page.url()).pathname.split('/').pop() as string;
    }

    async openStep(name: string): Promise<void> {
        await this.page
            .getByRole('button', {name: new RegExp(`^(\\d )?${name}$`)})
            .first()
            .click();
    }

    async pickDatabase({
        connectionName,
        schema,
        table,
    }: {
        connectionName: string;
        schema: string;
        table: string;
    }): Promise<void> {
        await this.pickOption('Component', 'PostgreSQL');

        await this.page.getByRole('combobox', {name: 'Connection'}).click();
        await this.page.getByRole('option', {name: new RegExp(connectionName)}).click();

        await this.schemaInput.fill(schema);
        await this.tableInput.fill(table);
    }

    async addColumn(index: number, name: string): Promise<void> {
        await this.addColumnButton.click();

        await this.page.getByRole('textbox', {name: 'Column Name'}).nth(index).fill(name);
    }

    async addMapping(index: number, sourceField: string, destinationField: string): Promise<void> {
        await this.addMappingButton.click();

        await this.pickOption(`Source field ${index + 1}`, sourceField);
        await this.pickOption(`Destination field ${index + 1}`, destinationField);
    }

    async publish(): Promise<void> {
        await this.publishButton.click();

        await this.page.getByRole('button', {name: 'Publish button'}).click();

        await expect(this.page.getByText('The project has been published.')).toBeVisible();
    }

    async runTest(): Promise<void> {
        await this.page.getByRole('button', {name: /^(Run test|Test again)$/}).click();
    }

    private async pickOption(label: string, option: string): Promise<void> {
        await this.page.getByRole('combobox', {name: label}).click();
        await this.page.getByRole('option', {exact: true, name: option}).click();
    }
}
