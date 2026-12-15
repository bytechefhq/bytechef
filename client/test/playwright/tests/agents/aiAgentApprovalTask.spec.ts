import {type Page, expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest} from '../../fixtures';
import {ApprovalFormPage} from '../../pages/approvalFormPage';
import {ApprovalTasksPage} from '../../pages/approvalTasksPage';
import {importWorkflowDefinition} from '../../utils/deploymentUtils';
import {getTaskOutput, postWebhook, waitForJobStatus, waitForNewProjectJob} from '../../utils/jobUtils';

const test = mergeTests(loginTest(), scriptedAgentsTest);

const APPROVAL_TASK_TITLE = 'Requires approval: approve tool call MATHHELPER_ADDITION';

const PROMPT = 'Add the numbers';

async function approveInApprovalTasks(page: Page, toolArguments: string): Promise<void> {
    const approvalFormPage = new ApprovalFormPage(page);
    const approvalTasksPage = new ApprovalTasksPage(page);

    await approvalTasksPage.goto();

    const approvalTaskCard = page
        .getByRole('button')
        .filter({has: approvalTasksPage.taskCard(APPROVAL_TASK_TITLE), hasText: toolArguments});

    await expect(async () => {
        await page.reload();

        await expect(approvalTaskCard).toBeVisible({timeout: 5000});
    }).toPass({timeout: 60000});

    await approvalTaskCard.click();

    await approvalFormPage.approveButton.click();

    await expect(approvalTaskCard).toBeHidden();
}

test.describe('Approval for an agent nobody is chatting with', () => {
    test.beforeEach(() => {
        test.setTimeout(240000);
    });

    test('lands in Approval Tasks when a workflow calls the agent, and approving it returns the reply', async ({
        authenticatedPage: page,
        scriptedAgents,
    }) => {
        const aiAgent = await scriptedAgents.createAdder({
            requiresApproval: true,
            title: `Adder ${scriptedAgents.project.name}`,
        });

        await importWorkflowDefinition(page, scriptedAgents.project.id, {
            label: 'Caller',
            tasks: [
                {
                    name: 'callAiAgent_1',
                    parameters: {agentUuid: aiAgent.uuid, message: PROMPT},
                    type: 'callAiAgent/v1',
                },
            ],
            triggers: [{name: 'trigger_1', parameters: {}, type: 'webhook/v1/autoRespondWithHTTP200'}],
        });

        const deployedProject = await scriptedAgents.deploy();

        const caller = deployedProject.workflows.find((workflow) => workflow.label === 'Caller')!;

        await postWebhook(page.request, caller.webhookUrl, {});

        const callerJobId = await waitForNewProjectJob({
            knownJobIds: [],
            page,
            projectId: scriptedAgents.project.id,
            workspaceId: scriptedAgents.workspaceId,
        });

        await approveInApprovalTasks(page, scriptedAgents.toolArguments);

        await waitForJobStatus(page, callerJobId, 'COMPLETED');

        expect(JSON.stringify(await getTaskOutput(page, callerJobId, 'callAiAgent_1'))).toContain(
            `${scriptedAgents.sum}.0`
        );
    });

    test('lands in Approval Tasks when the agent runs on a schedule', async ({
        authenticatedPage: page,
        scriptedAgents,
    }) => {
        await scriptedAgents.createAdder({
            requiresApproval: true,
            schedulePrompt: PROMPT,
            title: `Scheduled ${scriptedAgents.project.name}`,
        });

        await scriptedAgents.deploy();

        const scheduledJobId = await waitForNewProjectJob({
            knownJobIds: [],
            page,
            projectId: scriptedAgents.project.id,
            timeout: 90000,
            workspaceId: scriptedAgents.workspaceId,
        });

        await approveInApprovalTasks(page, scriptedAgents.toolArguments);

        await waitForJobStatus(page, scheduledJobId, 'COMPLETED');
    });
});
