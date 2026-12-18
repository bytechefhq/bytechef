import {expect, mergeTests} from '@playwright/test';

import {aiHubChatsTest, loginTest} from '../../fixtures';
import {AiHubPage} from '../../pages/aiHubPage';
import {
    AI_HUB_CHAT_URL,
    completedTurn,
    createAgUiGate,
    lastMessageOf,
    stubAgUiRun,
    textMessage,
    toolCall,
} from '../../utils/agUiStreamStub';
import {prepareAiHub} from '../../utils/aiHubUtils';
import {deleteConnection} from '../../utils/deploymentUtils';
import getRandomString from '../../utils/getRandomString';

const test = mergeTests(loginTest(), aiHubChatsTest);

const CONNECTIONS_API_PATTERN = /\/api\/automation\/internal\/connections(\?.*)?$/;

const createConnectionCard = (suggestedName: string) =>
    toolCall(
        'createConnection',
        {componentName: 'ollama', suggestedName},
        JSON.stringify({
            awaitingAnswer: true,
            componentLabel: 'Ollama',
            componentName: 'ollama',
            kind: 'create-connection',
            suggestedName,
        })
    );

test.describe('AI Hub new connections', () => {
    const connectionIds: number[] = [];

    test.afterEach(async ({authenticatedPage}) => {
        for (const connectionId of connectionIds.splice(0)) {
            await deleteConnection(authenticatedPage, connectionId);
        }
    });

    test('announces the connections made during one turn in one message', async ({authenticatedPage: page}) => {
        await prepareAiHub(page);

        const gate = createAgUiGate();

        const names = [`billing_${getRandomString()}`, `support_${getRandomString()}`];

        const hubRun = await stubAgUiRun(page, AI_HUB_CHAT_URL, [
            completedTurn(...names.map(createConnectionCard), gate),
            completedTurn(textMessage('Both connections are ready.')),
        ]);

        page.on('response', async (response) => {
            if (response.request().method() === 'POST' && CONNECTIONS_API_PATTERN.test(response.url())) {
                connectionIds.push(await response.json());
            }
        });

        const aiHubPage = new AiHubPage(page);

        await aiHubPage.goto();

        await aiHubPage.send('Connect both Ollama servers');

        for (const name of names) {
            await page.getByRole('button', {name: 'Connect Ollama'}).first().click();

            const dialog = page.getByRole('dialog');

            await expect(dialog.getByPlaceholder('My Connection')).toHaveValue(name);

            await dialog
                .locator('[aria-label$=" property"]')
                .getByRole('textbox')
                .first()
                .fill('http://127.0.0.1:11434');

            await dialog.getByRole('button', {name: 'Save'}).click();

            await expect(page.getByText(`Connection ready: ${name}`)).toBeVisible();
        }

        expect(hubRun.requests).toHaveLength(1);

        gate.release();

        const announcement = lastMessageOf(await hubRun.waitForRequest(1));

        await expect(page.getByText('Both connections are ready.')).toBeVisible();

        expect(announcement?.content).toBe(
            names.map((name, index) => `User connected: ${name} (ID: ${connectionIds[index]})`).join('\n')
        );
        expect(hubRun.requests).toHaveLength(2);
    });
});
