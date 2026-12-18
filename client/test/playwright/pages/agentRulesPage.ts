import {type Locator, type Page, expect} from '@playwright/test';

export type AgentRulesLevelType = 'organization' | 'workspace';

const AGENT_RULES_PATHS: Record<AgentRulesLevelType, string> = {
    organization: '/settings/ai/rules',
    workspace: '/automation/settings/ai/agents/rules',
};

const OBSERVE_MODE_LABELS: Record<AgentRulesLevelType, string> = {
    organization: 'Observe mode by default',
    workspace: 'Observe mode',
};

interface WriteRuleProps {
    action?: 'Block' | 'Require approval' | 'Tag';
    condition: string;
    description?: string;
    tool?: string;
}

export class AgentRulesPage {
    readonly deleteDialog: Locator;
    readonly level: AgentRulesLevelType;
    readonly observeModeNotice: Locator;
    readonly observeModeSwitch: Locator;
    readonly resetSettingsButton: Locator;
    readonly ruleDialog: Locator;
    readonly ruleSettingsDialog: Locator;
    readonly searchInput: Locator;

    private readonly page: Page;

    constructor(page: Page, level: AgentRulesLevelType) {
        this.page = page;
        this.level = level;
        this.deleteDialog = page.getByRole('alertdialog', {name: 'Delete this rule?'});
        this.observeModeNotice = page.getByText('Observe mode is on.');
        this.ruleDialog = page.getByRole('dialog', {name: /^(Add|Edit) Rule$/});
        this.ruleSettingsDialog = page.getByRole('dialog', {name: 'Rule Settings'});
        this.observeModeSwitch = this.ruleSettingsDialog.getByRole('switch', {name: OBSERVE_MODE_LABELS[level]});
        this.resetSettingsButton = this.ruleSettingsDialog.getByRole('button', {name: 'Reset to organization default'});
        this.searchInput = page.getByRole('textbox', {name: 'Search agent rules'});
    }

    async goto(workspaceId?: number): Promise<void> {
        if (workspaceId !== undefined) {
            await this.page.evaluate((currentWorkspaceId) => {
                localStorage.setItem('bytechef.workspace', JSON.stringify({state: {currentWorkspaceId}, version: 0}));
            }, workspaceId);
        }

        await this.page.goto(AGENT_RULES_PATHS[this.level]);

        await expect(this.page.getByRole('tab', {name: /^Agent Rules/})).toBeVisible();
        await expect(this.page.getByRole('button', {name: 'New Rule'})).toBeVisible();
    }

    ruleRow(condition: string): Locator {
        return this.page.getByRole('listitem').filter({has: this.page.getByText(condition, {exact: true})});
    }

    enabledSwitch(condition: string): Locator {
        return this.ruleRow(condition).getByRole('switch');
    }

    moreActionsButton(condition: string): Locator {
        return this.ruleRow(condition).getByRole('button', {name: /^More actions for /});
    }

    async fillCondition(condition: string): Promise<void> {
        await this.ruleDialog.getByRole('textbox', {name: 'Condition'}).fill(condition);
    }

    async saveRule(): Promise<void> {
        await this.ruleDialog.getByRole('button', {exact: true, name: 'Save'}).click();
    }

    async writeRule({action = 'Block', condition, description, tool}: WriteRuleProps): Promise<void> {
        const writeRuleItem = this.page.getByRole('menuitem', {name: /^Write Rule/});

        await this.page.getByRole('button', {name: 'New Rule'}).click();

        await writeRuleItem.or(this.ruleDialog).first().waitFor();

        if (await writeRuleItem.isVisible()) {
            await writeRuleItem.click();
        }

        await this.selectOption('Component', 'HTTP Client');

        if (tool) {
            await this.selectOption('Tool', new RegExp(`^${tool}\\b`));
        }

        await this.ruleDialog.getByRole('radio', {exact: true, name: action}).click();

        if (description) {
            await this.ruleDialog.getByRole('textbox', {name: 'Description'}).fill(description);
        }

        await this.fillCondition(condition);
        await this.saveRule();
    }

    async openRuleMenuItem(condition: string, label: 'Delete' | 'Edit'): Promise<void> {
        await this.moreActionsButton(condition).click();

        await this.page.getByRole('menuitem', {name: label}).click();
    }

    async deleteRule(condition: string): Promise<void> {
        await this.openRuleMenuItem(condition, 'Delete');

        await this.deleteDialog.getByRole('button', {name: 'Delete'}).click();

        await expect(this.deleteDialog).toBeHidden();
        await expect(this.ruleRow(condition)).toBeHidden();
    }

    async openSettings(): Promise<void> {
        await this.page.getByRole('button', {name: 'Rule Settings'}).click();

        await expect(this.observeModeSwitch).toBeEnabled();
    }

    async saveSettings(): Promise<void> {
        await this.ruleSettingsDialog.getByRole('button', {exact: true, name: 'Save'}).click();

        await expect(this.ruleSettingsDialog).toBeHidden();
    }

    private async selectOption(label: 'Component' | 'Tool', optionName: RegExp | string): Promise<void> {
        await this.ruleDialog.getByRole('combobox', {name: label}).click();

        await this.page.getByRole('option', {exact: true, name: optionName}).click();
    }
}
