import {expect, mergeTests} from '@playwright/test';

import {agentRulesTest, loginTest} from '../../fixtures';
import {findAgentRulesByMarker, updateAgentRuleSettings, uriContains} from '../../utils/agentRuleUtils';
import {readDefaultGatedToolNames} from '../../utils/aiHubUtils';
import getRandomString from '../../utils/getRandomString';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';

const test = mergeTests(loginTest(), agentRulesTest);

interface ListedAgentRulesI {
    componentRules: Array<{condition: string; enabled: boolean; id: number}>;
    observeMode: boolean;
}

interface SavedAgentRuleI {
    appliesTo: string;
    componentRuleId: number;
    observeMode: boolean;
}

test.describe('Agent Rules tools', () => {
    test('AI Hub asks for an approval before it changes agent rules', async ({authenticatedPage}) => {
        const gatedToolNames = await readDefaultGatedToolNames(authenticatedPage);

        expect(gatedToolNames).toContain('createComponentRule');
        expect(gatedToolNames).toContain('updateComponentRule');
        expect(gatedToolNames).not.toContain('listComponentRules');
    });

    test('the management MCP tools manage a workspace rule and report observe mode', async ({
        agentRules,
        authenticatedPage,
        request,
    }) => {
        const apiKeyName = `agent-rules-${getRandomString()}`;
        const workspaceId = await agentRules.createWorkspace({observeMode: true});
        const condition = uriContains(agentRules.marker);

        try {
            const mcpClient = await connectManagementMcp(authenticatedPage, request, apiKeyName);

            const createdAgentRule = await test.step('Creating says the rule is only recorded for now', async () => {
                const savedAgentRule = readStructuredResult<SavedAgentRuleI>(
                    await mcpClient.callTool('createComponentRule', {
                        componentName: 'httpClient',
                        condition,
                        environment: 'DEVELOPMENT',
                        phase: 'BEFORE',
                        ruleAction: 'BLOCK',
                        toolName: 'post',
                        workspaceId,
                    })
                );

                expect(savedAgentRule.observeMode).toBe(true);

                const [agentRule] = await findAgentRulesByMarker(authenticatedPage, agentRules.marker);

                expect(agentRule).toMatchObject({ruleAction: 'BLOCK', workspaceId: String(workspaceId)});

                return savedAgentRule;
            });

            await updateAgentRuleSettings(authenticatedPage, workspaceId, {
                approvalExpiresInHours: 24,
                observeMode: false,
            });

            await test.step('Updating and listing follow the changed setting', async () => {
                const updatedAgentRule = readStructuredResult<SavedAgentRuleI>(
                    await mcpClient.callTool('updateComponentRule', {
                        componentRuleId: createdAgentRule.componentRuleId,
                        enabled: false,
                        environment: 'DEVELOPMENT',
                        workspaceId,
                    })
                );

                expect(updatedAgentRule.observeMode).toBe(false);

                const listedAgentRules = readStructuredResult<ListedAgentRulesI>(
                    await mcpClient.callTool('listComponentRules', {environment: 'DEVELOPMENT', workspaceId})
                );

                expect(listedAgentRules.observeMode).toBe(false);
                expect(listedAgentRules.componentRules).toContainEqual(
                    expect.objectContaining({condition, enabled: false, id: createdAgentRule.componentRuleId})
                );
            });
        } finally {
            await deleteAdminApiKey(authenticatedPage, apiKeyName);
        }
    });
});
