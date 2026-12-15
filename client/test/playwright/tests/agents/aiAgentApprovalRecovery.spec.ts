import {type Page, type Route, expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {ChatsPage} from '../../pages/chatsPage';
import {AI_HUB_ATTACH_URL, customEvent, runError, runStarted} from '../../utils/agUiStreamStub';
import {stubAiHubAttach} from '../../utils/aiHubUtils';
import {readGraphQlOperationName} from '../../utils/copilotUtils';

const test = mergeTests(loginTest(), scriptedAgentsTest);

const DECISION_NOT_SUBMITTED_MESSAGE = 'Failed to submit your decision. Please try again.';

async function loseFirstDecision(page: Page): Promise<void> {
    let decisionLost = false;

    await page.route('**/graphql', async (route: Route) => {
        const request = route.request();

        if (
            decisionLost ||
            request.method() !== 'POST' ||
            readGraphQlOperationName(request) !== 'decideAiHubWorkflowChatApproval'
        ) {
            await route.fallback();

            return;
        }

        decisionLost = true;

        const {variables} = request.postDataJSON() as {variables: {resumeId: string}};

        await stubAiHubAttach(page, [
            [
                runStarted(),
                customEvent('approval-decision-not-submitted', {resumeId: variables.resumeId}),
                runError(DECISION_NOT_SUBMITTED_MESSAGE),
            ],
        ]);

        await route.fulfill({json: {data: {decideAiHubWorkflowChatApproval: 'lost-decision-run'}}});
    });
}

test.describe('AI agent approval in an AI Hub chat', () => {
    test('survives a reload and a decision that never arrives', async ({authenticatedPage: page, scriptedAgents}) => {
        test.setTimeout(180000);

        const {project, sum} = scriptedAgents;

        const aiHubPage = new AiHubPage(page);
        const chatsPage = new ChatsPage(page);

        const pausedBadge = page.getByRole('img', {name: 'Chat is waiting for your answer or approval'});

        await scriptedAgents.createAdder({requiresApproval: true, title: 'Adder'});

        await scriptedAgents.deploy();

        await test.step('The chat waits for the approval', async () => {
            await aiHubPage.startWorkflowChat(`${project.name} - Adder`);

            await aiHubPage.send('Add the numbers');

            await expect(chatsPage.approveButton).toBeVisible({timeout: 60000});
            await expect(pausedBadge).toBeVisible();
        });

        await test.step('It still waits after a reload', async () => {
            await page.reload();

            await expect(chatsPage.approveButton).toBeVisible({timeout: 30000});
            await expect(pausedBadge).toBeVisible();
        });

        await test.step('A lost decision opens the card again', async () => {
            await loseFirstDecision(page);

            await chatsPage.approveButton.click();

            await expect(page.getByText(DECISION_NOT_SUBMITTED_MESSAGE)).toBeVisible();
            await expect(chatsPage.approveButton).toBeEnabled();
            await expect(chatsPage.approvedStatus).toBeHidden();
            await expect(pausedBadge).toBeVisible();
        });

        await test.step('The second decision runs the tool', async () => {
            await page.unroute(AI_HUB_ATTACH_URL);

            await chatsPage.approveButton.click();

            await expect(chatsPage.approvedStatus).toBeVisible();
            await expect(aiHubPage.assistantMessages.last()).toContainText(`"result":"${sum}.0"`, {timeout: 60000});
            await expect(pausedBadge).toBeHidden();
        });
    });
});
