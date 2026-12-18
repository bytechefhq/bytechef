import {expect, mergeTests} from '@playwright/test';

import {agentRulesTest, loginTest} from '../../fixtures';
import {AgentRulesPage} from '../../pages/agentRulesPage';
import {
    SAVE_AGENT_RULE_MUTATION,
    buildAgentRuleVariables,
    enableRedesignedLists,
    findAgentRulesByMarker,
    readAgentRuleSettings,
    uriContains,
} from '../../utils/agentRuleUtils';
import {type GraphqlResponseI} from '../../utils/apiUtils';
import {NON_ADMIN_USER, postGraphQl} from '../../utils/auditUtils';
import {login} from '../../utils/login';

const test = mergeTests(loginTest(), agentRulesTest);

test.describe('Agent Rules pages', () => {
    test.beforeEach(async ({page}) => {
        await enableRedesignedLists(page);
    });

    test('an admin creates, edits, disables and deletes an organization rule', async ({
        agentRules,
        authenticatedPage,
    }) => {
        const agentRulesPage = new AgentRulesPage(authenticatedPage, 'organization');
        const condition = uriContains(agentRules.marker);
        const editedCondition = uriContains(`${agentRules.marker}-edited`);

        await agentRulesPage.goto();

        await test.step('The new rule applies to every workspace', async () => {
            await agentRulesPage.writeRule({condition, description: 'No test orders', tool: 'post'});

            const ruleRow = agentRulesPage.ruleRow(condition);

            await expect(ruleRow).toContainText('HTTP Client');
            await expect(ruleRow).toContainText('post');
            await expect(ruleRow).toContainText('Block');
            await expect(ruleRow).toContainText('All workspaces');

            const [agentRule] = await findAgentRulesByMarker(authenticatedPage, agentRules.marker);

            expect(agentRule).toMatchObject({
                componentName: 'httpClient',
                description: 'No test orders',
                enabled: true,
                ruleAction: 'BLOCK',
                toolName: 'post',
                workspaceId: null,
            });
        });

        await test.step('Edit changes the condition of the same rule', async () => {
            await agentRulesPage.openRuleMenuItem(condition, 'Edit');
            await agentRulesPage.fillCondition(editedCondition);
            await agentRulesPage.saveRule();

            await expect(agentRulesPage.ruleRow(editedCondition)).toBeVisible();
            await expect(agentRulesPage.ruleRow(condition)).toBeHidden();

            expect(await findAgentRulesByMarker(authenticatedPage, agentRules.marker)).toHaveLength(1);
        });

        await test.step('The switch disables the rule', async () => {
            await agentRulesPage.enabledSwitch(editedCondition).click();

            await expect(async () => {
                const [agentRule] = await findAgentRulesByMarker(authenticatedPage, agentRules.marker);

                expect(agentRule.enabled).toBe(false);
            }).toPass();
        });

        await test.step('Delete asks first and removes the rule', async () => {
            await agentRulesPage.deleteRule(editedCondition);

            expect(await findAgentRulesByMarker(authenticatedPage, agentRules.marker)).toHaveLength(0);
        });
    });

    test('a workspace page shows its own rules and the organization rules read-only', async ({
        agentRules,
        authenticatedPage,
    }) => {
        const agentRulesPage = new AgentRulesPage(authenticatedPage, 'workspace');
        const organizationCondition = uriContains(`${agentRules.marker}-organization`);
        const otherWorkspaceCondition = uriContains(`${agentRules.marker}-other`);
        const workspaceCondition = uriContains(`${agentRules.marker}-workspace`);

        const workspaceId = await agentRules.createWorkspace();
        const otherWorkspaceId = await agentRules.createWorkspace();

        await agentRules.saveRule({condition: organizationCondition, ruleAction: 'TAG'});
        await agentRules.saveRule({
            condition: otherWorkspaceCondition,
            ruleAction: 'BLOCK',
            workspaceId: String(otherWorkspaceId),
        });

        await agentRulesPage.goto(workspaceId);

        await test.step('A rule written here belongs to this workspace', async () => {
            await agentRulesPage.writeRule({action: 'Require approval', condition: workspaceCondition});

            const ruleRow = agentRulesPage.ruleRow(workspaceCondition);

            await expect(ruleRow).toContainText('This workspace');
            await expect(ruleRow).toContainText('All tools');
            await expect(ruleRow).toContainText('Require approval');
            await expect(agentRulesPage.enabledSwitch(workspaceCondition)).toBeEnabled();

            const agentRule = (await findAgentRulesByMarker(authenticatedPage, agentRules.marker)).find(
                (candidate) => candidate.condition === workspaceCondition
            );

            expect(agentRule).toMatchObject({toolName: null, workspaceId: String(workspaceId)});
        });

        await test.step('The organization rule is listed but cannot be changed', async () => {
            await expect(agentRulesPage.ruleRow(organizationCondition)).toContainText('All workspaces');
            await expect(agentRulesPage.enabledSwitch(organizationCondition)).toBeDisabled();
            await expect(agentRulesPage.moreActionsButton(organizationCondition)).toHaveCount(0);
        });

        await test.step('The rule of another workspace is not listed', async () => {
            await expect(agentRulesPage.ruleRow(otherWorkspaceCondition)).toHaveCount(0);
        });

        await test.step('The organization page lists only the organization rule', async () => {
            const organizationPage = new AgentRulesPage(authenticatedPage, 'organization');

            await organizationPage.goto();

            await expect(organizationPage.ruleRow(organizationCondition)).toBeVisible();
            await expect(organizationPage.ruleRow(workspaceCondition)).toHaveCount(0);
            await expect(organizationPage.ruleRow(otherWorkspaceCondition)).toHaveCount(0);
        });
    });

    test('a condition with a Java method call is refused and the dialog keeps it', async ({
        agentRules,
        authenticatedPage,
    }) => {
        const agentRulesPage = new AgentRulesPage(authenticatedPage, 'workspace');
        const invalidCondition = `inputParameters['uri'].contains('${agentRules.marker}')`;

        await agentRulesPage.goto(await agentRules.createWorkspace());
        await agentRulesPage.writeRule({condition: invalidCondition});

        await expect(authenticatedPage.getByText(/not a valid|invalid/i).first()).toBeVisible();
        await expect(agentRulesPage.ruleDialog.getByRole('textbox', {name: 'Condition'})).toHaveValue(invalidCondition);

        expect(await findAgentRulesByMarker(authenticatedPage, agentRules.marker)).toHaveLength(0);
    });

    test('workspace settings override the organization default and can be reset', async ({
        agentRules,
        authenticatedPage,
    }) => {
        const agentRulesPage = new AgentRulesPage(authenticatedPage, 'workspace');
        const workspaceId = await agentRules.createWorkspace(null);

        await agentRulesPage.goto(workspaceId);

        await test.step('A new workspace follows the organization default', async () => {
            await agentRulesPage.openSettings();

            await expect(
                agentRulesPage.ruleSettingsDialog.getByText('Inherited from the organization default.')
            ).toBeVisible();
        });

        await test.step('Saving gives the workspace its own settings', async () => {
            await agentRulesPage.observeModeSwitch.click();

            const observeMode = (await agentRulesPage.observeModeSwitch.getAttribute('data-state')) === 'checked';

            await agentRulesPage.saveSettings();

            await expect(agentRulesPage.observeModeNotice).toBeVisible({visible: observeMode});

            expect(await readAgentRuleSettings(authenticatedPage, workspaceId)).toMatchObject({
                inherited: false,
                observeMode,
            });
        });

        await test.step('Reset follows the organization default again', async () => {
            await agentRulesPage.openSettings();
            await agentRulesPage.resetSettingsButton.click();

            await expect(async () => {
                expect((await readAgentRuleSettings(authenticatedPage, workspaceId)).inherited).toBe(true);
            }).toPass();
        });
    });

    test('a user who is not an admin can neither see nor change agent rules', async ({agentRules, browser}) => {
        const browserContext = await browser.newContext({baseURL: test.info().project.use.baseURL});

        const memberPage = await browserContext.newPage();

        await enableRedesignedLists(memberPage);
        await login(memberPage, NON_ADMIN_USER.email, NON_ADMIN_USER.password);

        await memberPage.goto('/automation/settings/ai/agents/rules');

        await expect(memberPage.getByRole('tab', {name: /^Agent Rules/})).toHaveCount(0);

        const response = await postGraphQl(
            memberPage,
            SAVE_AGENT_RULE_MUTATION,
            buildAgentRuleVariables({condition: uriContains(agentRules.marker), ruleAction: 'BLOCK'})
        );

        const body = (await response.json()) as GraphqlResponseI<{saveComponentRule: {id: string} | null}>;

        expect(body.errors?.length).toBeGreaterThan(0);
        expect(body.data?.saveComponentRule ?? null).toBeNull();

        await browserContext.close();
    });
});
