import {type Locator, type Page, expect} from '@playwright/test';

import {aiAgentPath} from '../utils/aiAgentUtils';

export class AiAgentPage {
    readonly addScheduleButton: Locator;
    readonly addToolButton: Locator;
    readonly deployButton: Locator;
    readonly instructionsEditor: Locator;
    readonly modelButton: Locator;
    readonly publishButton: Locator;
    readonly testMessageInput: Locator;

    private readonly page: Page;

    constructor(page: Page) {
        this.page = page;
        this.addScheduleButton = page.getByRole('button', {name: 'Add schedule'});
        this.addToolButton = page.getByRole('button', {name: 'Add tool'});
        this.deployButton = page.getByRole('button', {exact: true, name: 'Deploy'});
        this.instructionsEditor = page.getByRole('textbox', {name: 'Instructions'});
        this.modelButton = page.locator('#agent-model-summary');
        this.publishButton = page.getByRole('button', {exact: true, name: 'Publish'});
        this.testMessageInput = page.getByPlaceholder('Send a message...');
    }

    toolRow(componentName: string, toolName: string): Locator {
        return this.page.getByRole('listitem', {name: `${componentName} / ${toolName}`});
    }

    async goto(projectId: string, aiAgentId: string): Promise<void> {
        await this.page.goto(aiAgentPath(projectId, aiAgentId));

        await expect(this.instructionsEditor).toBeVisible({timeout: 30000});
    }

    async createInProject({
        description,
        projectName,
        title,
    }: {
        description: string;
        projectName: string;
        title: string;
    }): Promise<string> {
        await this.page.goto('/automation/projects');

        const projectRow = this.page.getByLabel(`${projectName}_container`, {exact: true});

        await projectRow.getByRole('button', {name: 'Toggle project'}).click();

        await this.page.getByRole('tab', {name: /^Agents/}).click();

        await this.page.getByRole('button', {name: 'Create Agent'}).first().click();

        const dialog = this.page.getByRole('dialog');

        await dialog.getByLabel('Title').fill(title);
        await dialog.getByLabel('Description').fill(description);
        await dialog.getByRole('button', {name: 'Save'}).click();

        await this.page.waitForURL(/\/agents\/\d+/);

        await expect(this.instructionsEditor).toBeVisible({timeout: 30000});

        return new URL(this.page.url()).pathname.split('/').pop() as string;
    }

    async turnOnSetting(name: string): Promise<void> {
        await this.page.getByRole('tab', {exact: true, name: 'Settings'}).click();

        const settingSwitch = this.page.getByRole('switch', {exact: true, name});

        await settingSwitch.click();

        await expect(settingSwitch).toBeChecked();
        await expect(settingSwitch).toBeEnabled();

        await this.page.getByRole('tab', {exact: true, name: 'Agent'}).click();
    }

    async writeInstructions(instructions: string): Promise<void> {
        await this.instructionsEditor.click();

        await this.page.keyboard.type(instructions);

        await this.instructionsEditor.blur();
    }

    async chooseModel({
        connectionName,
        model,
        providerLabel,
    }: {
        connectionName: string;
        model: string;
        providerLabel: string;
    }): Promise<void> {
        await this.modelButton.click();

        const dialog = this.page.getByRole('dialog', {name: 'Model'});

        await this.pickOption(dialog.getByRole('combobox', {name: 'Provider'}), providerLabel);

        await dialog.getByRole('textbox', {name: 'Model'}).fill(model);

        await this.pickConnection(dialog, connectionName);

        await dialog.getByRole('button', {name: 'Save'}).click();

        await expect(dialog).toBeHidden();
    }

    async addTool({componentLabel, toolLabel}: {componentLabel: string; toolLabel: string}): Promise<void> {
        await this.addToolButton.click();

        const dialog = this.page.getByRole('dialog', {name: 'Add Tool'});

        await this.pickOption(dialog.getByRole('combobox', {name: 'Component'}), componentLabel);
        await this.pickOption(dialog.getByRole('combobox', {name: 'Tool'}), toolLabel);

        await dialog.getByRole('button', {exact: true, name: 'Add'}).click();

        await expect(dialog).toBeHidden();
    }

    async openMcpServers(): Promise<Locator> {
        await this.addToolButton.click();

        const dialog = this.page.getByRole('dialog', {name: 'Add Tool'});

        await dialog.getByRole('tab', {name: 'MCP servers'}).click();

        return dialog;
    }

    async addDailySchedule({name, prompt, time}: {name: string; prompt: string; time: string}): Promise<void> {
        await this.addScheduleButton.click();

        const dialog = this.page.getByRole('dialog', {name: 'Add Schedule'});

        await dialog.getByLabel('Name').fill(name);
        await dialog.getByLabel('Time', {exact: true}).fill(time);
        await dialog.getByLabel('Prompt').fill(prompt);
        await dialog.getByRole('button', {exact: true, name: 'Add'}).click();

        await expect(dialog).toBeHidden();
    }

    async requireApproval(componentName: string, toolName: string): Promise<void> {
        const approvalSwitch = this.toolRow(componentName, toolName).getByRole('switch', {name: 'Requires approval'});

        await approvalSwitch.click();

        await expect(approvalSwitch).toBeChecked();
        await expect(approvalSwitch).toBeEnabled();
    }

    async sendTestMessage(message: string): Promise<void> {
        await this.testMessageInput.fill(message);

        await this.page.getByRole('button', {name: 'Send message'}).click();
    }

    async deploy(workflowLabel: string): Promise<void> {
        await this.deployButton.click();

        const dialog = this.page.getByRole('dialog', {name: /^New Deployment/});

        await dialog.getByRole('button', {exact: true, name: 'Next'}).click();
        await dialog.getByRole('switch', {name: workflowLabel}).click();
        await dialog.getByRole('button', {exact: true, name: 'Save'}).click();

        await expect(dialog).toBeHidden({timeout: 30000});
    }

    async publish(): Promise<void> {
        await this.publishButton.click();

        await this.page.locator('#publish-popover').getByRole('button', {name: 'Publish'}).click();

        await expect(this.page.getByText('The project has been published.')).toBeVisible({timeout: 30000});
    }

    private async pickConnection(dialog: Locator, connectionName: string): Promise<void> {
        const connectionSelect = dialog.getByRole('tabpanel', {name: 'Connection'}).getByRole('combobox');

        await connectionSelect.click();

        await this.page.getByRole('option', {name: connectionName}).click();

        await expect(connectionSelect).toHaveText(connectionName);
    }

    private async pickOption(combobox: Locator, label: string): Promise<void> {
        await combobox.click();

        await this.page
            .getByPlaceholder(/search/i)
            .last()
            .fill(label);

        await this.page.getByRole('option', {exact: true, name: label}).click();
    }
}
