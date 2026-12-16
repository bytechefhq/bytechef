import {expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAssistantTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {
    type AiHubChatRefI,
    createAiHubChatThroughApi,
    deleteAiHubChatThroughApi,
    updateAiHubChatThroughApi,
    waitForHubWorkspaceId,
} from '../../utils/aiHubUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../../utils/apiUtils';
import getRandomString from '../../utils/getRandomString';

const test = mergeTests(loginTest(), scriptedAssistantTest);

interface ParallelChatI {
    message: string;
    release: () => void;
    title: string;
}

test.describe('AI Hub chats that work in parallel', () => {
    test('every running chat shows its spinner until its own turn ends', async ({
        authenticatedPage: page,
        scriptedAssistant,
    }) => {
        test.setTimeout(180000);

        const aiHubPage = new AiHubPage(page);

        const workspaceIdPromise = waitForHubWorkspaceId(page);

        await aiHubPage.goto();

        const workspaceId = await workspaceIdPromise;

        const chatRefs: AiHubChatRefI[] = [];
        const parallelChats: ParallelChatI[] = [];

        const expectRunning = async (runningChats: ParallelChatI[]) => {
            for (const {title} of parallelChats) {
                await expect(aiHubPage.chatSpinner(title), title).toHaveCount(
                    runningChats.some((runningChat) => runningChat.title === title) ? 1 : 0,
                    {timeout: 15000}
                );
            }
        };

        try {
            for (const name of ['first', 'second', 'third']) {
                const title = `${name}_${getRandomString()}`;

                const chatRef = await createAiHubChatThroughApi(page, {
                    environment: DEVELOPMENT_ENVIRONMENT_ID,
                    workspaceId,
                });

                chatRefs.push(chatRef);

                await updateAiHubChatThroughApi(page, chatRef, {title});

                const message = `Work on ${title}`;

                parallelChats.push({message, release: scriptedAssistant.holdAnswer(message), title});
            }

            const [firstChat, secondChat, thirdChat] = parallelChats;

            await aiHubPage.goto();

            await test.step('Start a turn in every chat', async () => {
                for (const {message, title} of parallelChats) {
                    await aiHubPage.openChat(title);

                    await aiHubPage.send(message);

                    await expect(aiHubPage.userMessage(message)).toBeVisible();

                    await expect(aiHubPage.stopGeneratingButton).toBeVisible();
                }

                await expectRunning(parallelChats);
            });

            await test.step('Go back to the first chat', async () => {
                await aiHubPage.openChat(firstChat.title);

                await expect(aiHubPage.stopGeneratingButton).toBeVisible();

                await expectRunning(parallelChats);
            });

            await test.step('Reload the page', async () => {
                await page.reload();

                await expectRunning(parallelChats);
            });

            await test.step('Finish a chat in the background', async () => {
                secondChat.release();

                await expectRunning([firstChat, thirdChat]);
            });

            await test.step('Finish the open chat', async () => {
                firstChat.release();

                await aiHubPage.waitForTurnEnd(30000);

                await expect(aiHubPage.assistantMessages.last()).toContainText('Done.');

                await expectRunning([thirdChat]);
            });

            await test.step('Finish the last chat and read its answer', async () => {
                thirdChat.release();

                await expectRunning([]);

                await aiHubPage.openChat(thirdChat.title);

                await expect(aiHubPage.assistantMessages.last()).toContainText('Done.');
            });
        } finally {
            parallelChats.forEach(({release}) => release());

            for (const chatRef of chatRefs) {
                await deleteAiHubChatThroughApi(page, chatRef);
            }
        }
    });
});
