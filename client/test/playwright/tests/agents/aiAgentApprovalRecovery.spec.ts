import {expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {ChatsPage} from '../../pages/chatsPage';

const test = mergeTests(loginTest(), scriptedAgentsTest);

test.describe('AI agent approval in an AI Hub chat', () => {
    test('survives a reload', async ({authenticatedPage: page, scriptedAgents}) => {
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

        await test.step('The decision runs the tool', async () => {
            await chatsPage.approveButton.click();

            await expect(chatsPage.approvedStatus).toBeVisible();
            await expect(aiHubPage.assistantMessages.last()).toContainText(`"result":"${sum}.0"`, {timeout: 60000});
            await expect(pausedBadge).toBeHidden();
        });
    });
});
