import {expect, mergeTests} from '@playwright/test';

import {agentRulesTest, loginTest} from '../../fixtures';
import {AgentRulesPage} from '../../pages/agentRulesPage';
import {ApprovalFormPage} from '../../pages/approvalFormPage';
import {ApprovalTasksPage} from '../../pages/approvalTasksPage';
import {
    AGENT_TASK_NAME,
    ORDER_TOOL_NAME,
    enableRedesignedLists,
    expectRuleAuditEvent,
    readAgentRuleSettings,
    updateAgentRuleSettings,
    uriContains,
} from '../../utils/agentRuleUtils';
import {getApprovalTokenForJob, resumeJob} from '../../utils/approvalUtils';
import {getTaskOutput, waitForJobStatus} from '../../utils/jobUtils';

const test = mergeTests(loginTest(), agentRulesTest);

const APPROVAL_TITLE = `Approve tool call: ${ORDER_TOOL_NAME}`;

test.describe('Agent Rules enforcement', () => {
    test.beforeEach(() => {
        test.setTimeout(3 * 60 * 1000);
    });

    test('an organization rule blocks the tool call in every workspace', async ({agentRules, authenticatedPage}) => {
        const firstAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());
        const secondAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());

        await test.step('Without a rule the agent places the order', async () => {
            await waitForJobStatus(authenticatedPage, await firstAgent.runAnonymously(), 'COMPLETED');

            expect(firstAgent.countOrders()).toBe(1);
        });

        const agentRule = await agentRules.saveRule({condition: uriContains(agentRules.marker), ruleAction: 'BLOCK'});

        for (const [index, orderAgent] of [firstAgent, secondAgent].entries()) {
            await test.step(`Workspace ${index + 1} is blocked and the match is audited`, async () => {
                const orderCount = orderAgent.countOrders();
                const jobId = await orderAgent.runAnonymously();

                await waitForJobStatus(authenticatedPage, jobId, 'COMPLETED');

                expect(orderAgent.countOrders()).toBe(orderCount);
                expect(JSON.stringify(await getTaskOutput(authenticatedPage, jobId, AGENT_TASK_NAME))).toContain(
                    'was blocked by an administrator rule'
                );

                await expectRuleAuditEvent(authenticatedPage, jobId, {
                    componentName: 'httpClient',
                    outcome: 'BLOCKED',
                    phase: 'BEFORE',
                    ruleIds: agentRule.id,
                    toolCallName: ORDER_TOOL_NAME,
                    toolName: 'post',
                });
            });
        }
    });

    test('a workspace rule blocks only the agents of its workspace', async ({agentRules, authenticatedPage}) => {
        const governedAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());
        const otherAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());

        await agentRules.saveRule({
            condition: uriContains(agentRules.marker),
            ruleAction: 'BLOCK',
            workspaceId: String(governedAgent.workspaceId),
        });

        await waitForJobStatus(authenticatedPage, await governedAgent.runAnonymously(), 'COMPLETED');
        await waitForJobStatus(authenticatedPage, await otherAgent.runAnonymously(), 'COMPLETED');

        expect(governedAgent.countOrders()).toBe(0);
        expect(otherAgent.countOrders()).toBe(1);
    });

    test('a workspace block wins over an organization approval', async ({agentRules, authenticatedPage}) => {
        const orderAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());

        await agentRules.saveRule({condition: uriContains(agentRules.marker), ruleAction: 'REQUIRE_APPROVAL'});

        const blockRule = await agentRules.saveRule({
            condition: uriContains(agentRules.marker),
            ruleAction: 'BLOCK',
            workspaceId: String(orderAgent.workspaceId),
        });

        const jobId = await orderAgent.runAnonymously();

        await waitForJobStatus(authenticatedPage, jobId, 'COMPLETED');

        expect(orderAgent.countOrders()).toBe(0);
        await expectRuleAuditEvent(authenticatedPage, jobId, {
            outcome: 'BLOCKED',
            ruleIds: blockRule.id,
        });
    });

    test('a tag rule lets the call run and records it', async ({agentRules, authenticatedPage}) => {
        const orderAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());

        await agentRules.saveRule({
            condition: uriContains(agentRules.marker),
            phase: 'AFTER',
            ruleAction: 'TAG',
            workspaceId: String(orderAgent.workspaceId),
        });

        const jobId = await orderAgent.runAnonymously();

        await waitForJobStatus(authenticatedPage, jobId, 'COMPLETED');

        expect(orderAgent.countOrders()).toBe(1);
        await expectRuleAuditEvent(authenticatedPage, jobId, {
            outcome: 'TAGGED',
            phase: 'AFTER',
        });
    });

    test('a condition that gives no yes or no blocks only when the rule fails closed', async ({
        agentRules,
        authenticatedPage,
    }) => {
        const unusableCondition = `concat(inputParameters['uri'], '${agentRules.marker}')`;

        const lenientAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());
        const strictAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());

        await agentRules.saveRule({
            condition: unusableCondition,
            ruleAction: 'BLOCK',
            workspaceId: String(lenientAgent.workspaceId),
        });

        await agentRules.saveRule({
            condition: unusableCondition,
            ruleAction: 'BLOCK',
            strict: true,
            workspaceId: String(strictAgent.workspaceId),
        });

        await waitForJobStatus(authenticatedPage, await lenientAgent.runAnonymously(), 'COMPLETED');
        await waitForJobStatus(authenticatedPage, await strictAgent.runAnonymously(), 'COMPLETED');

        expect(lenientAgent.countOrders()).toBe(1);
        expect(strictAgent.countOrders()).toBe(0);
    });

    test('an approval rule pauses the run until an admin approves it', async ({agentRules, authenticatedPage}) => {
        const orderAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());
        const description = `Orders need approval ${agentRules.marker}`;

        await agentRules.saveRule({
            condition: uriContains(agentRules.marker),
            description,
            ruleAction: 'REQUIRE_APPROVAL',
            workspaceId: String(orderAgent.workspaceId),
        });

        const jobId = await orderAgent.runAnonymously();

        await waitForJobStatus(authenticatedPage, jobId, 'STOPPED');

        expect(orderAgent.countOrders()).toBe(0);

        await test.step('An anonymous link cannot approve it', async () => {
            const token = await getApprovalTokenForJob(authenticatedPage, jobId);

            const response = await resumeJob({body: {approved: true}, request: authenticatedPage.request, token});

            expect(response.status()).toBe(403);
            expect(orderAgent.countOrders()).toBe(0);
        });

        await test.step('An admin approves it under Approval Tasks', async () => {
            const approvalTasksPage = new ApprovalTasksPage(authenticatedPage);

            await approvalTasksPage.goto();
            await approvalTasksPage.search(agentRules.marker);
            await approvalTasksPage.taskCard(APPROVAL_TITLE).click();
            await new ApprovalFormPage(authenticatedPage).approveButton.click();

            await waitForJobStatus(authenticatedPage, jobId, 'COMPLETED');

            expect(orderAgent.countOrders()).toBe(1);
            await expectRuleAuditEvent(
                authenticatedPage,
                jobId,
                {decision: 'APPROVED'},
                'COMPONENT_RULE_APPROVAL_DECIDED'
            );
        });
    });

    test('the person who started the run can discard the call but not approve it', async ({
        agentRules,
        authenticatedPage,
    }) => {
        const orderAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace());

        await agentRules.saveRule({
            condition: uriContains(agentRules.marker),
            description: agentRules.marker,
            ruleAction: 'REQUIRE_APPROVAL',
            workspaceId: String(orderAgent.workspaceId),
        });

        const jobId = await orderAgent.runAsCurrentUser();

        await waitForJobStatus(authenticatedPage, jobId, 'STOPPED');

        const approvalTasksPage = new ApprovalTasksPage(authenticatedPage);
        const approvalFormPage = new ApprovalFormPage(authenticatedPage);

        await approvalTasksPage.goto();
        await approvalTasksPage.search(agentRules.marker);
        await approvalTasksPage.taskCard(APPROVAL_TITLE).click();

        await expect(approvalFormPage.approveButton).toBeDisabled();

        await approvalFormPage.discardButton.click();

        await waitForJobStatus(authenticatedPage, jobId, 'COMPLETED');

        expect(orderAgent.countOrders()).toBe(0);
        await expectRuleAuditEvent(
            authenticatedPage,
            jobId,
            {
                decision: 'REJECTED',
            },
            'COMPONENT_RULE_APPROVAL_DECIDED'
        );
    });

    test('workspace observe mode records a block without enforcing it', async ({agentRules, authenticatedPage}) => {
        const workspaceId = await agentRules.createWorkspace({observeMode: true});

        const orderAgent = await agentRules.deployOrderAgent(workspaceId);

        await agentRules.saveRule({condition: uriContains(agentRules.marker), ruleAction: 'BLOCK'});

        const observedJobId = await orderAgent.runAnonymously();

        await waitForJobStatus(authenticatedPage, observedJobId, 'COMPLETED');

        expect(orderAgent.countOrders()).toBe(1);
        await expectRuleAuditEvent(authenticatedPage, observedJobId, {
            outcome: 'OBSERVED',
            wouldHave: 'BLOCK',
        });

        await updateAgentRuleSettings(authenticatedPage, workspaceId, {
            approvalExpiresInHours: 24,
            observeMode: false,
        });

        await waitForJobStatus(authenticatedPage, await orderAgent.runAnonymously(), 'COMPLETED');

        expect(orderAgent.countOrders()).toBe(1);
    });

    test('a workspace without its own settings follows the organization observe mode', async ({
        agentRules,
        authenticatedPage,
    }) => {
        const organizationSettings = await readAgentRuleSettings(authenticatedPage, null);

        const followingAgent = await agentRules.deployOrderAgent(await agentRules.createWorkspace(null));
        const overridingAgent = await agentRules.deployOrderAgent(
            await agentRules.createWorkspace({observeMode: false})
        );

        await agentRules.saveRule({condition: uriContains(agentRules.marker), ruleAction: 'BLOCK'});

        await updateAgentRuleSettings(authenticatedPage, null, {...organizationSettings, observeMode: false});

        try {
            await enableRedesignedLists(authenticatedPage);

            const agentRulesPage = new AgentRulesPage(authenticatedPage, 'organization');

            await agentRulesPage.goto();
            await agentRulesPage.openSettings();
            await agentRulesPage.observeModeSwitch.click();
            await agentRulesPage.saveSettings();

            await expect(agentRulesPage.observeModeNotice).toBeVisible();

            await waitForJobStatus(authenticatedPage, await followingAgent.runAnonymously(), 'COMPLETED');
            await waitForJobStatus(authenticatedPage, await overridingAgent.runAnonymously(), 'COMPLETED');

            expect(followingAgent.countOrders()).toBe(1);
            expect(overridingAgent.countOrders()).toBe(0);

            await updateAgentRuleSettings(authenticatedPage, null, {...organizationSettings, observeMode: false});

            await waitForJobStatus(authenticatedPage, await followingAgent.runAnonymously(), 'COMPLETED');

            expect(followingAgent.countOrders()).toBe(1);
        } finally {
            await updateAgentRuleSettings(authenticatedPage, null, organizationSettings);
        }
    });
});
