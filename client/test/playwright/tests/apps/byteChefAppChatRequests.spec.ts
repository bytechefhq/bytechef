import {expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {type ByteChefAppChatI, byteChefAppChatTest} from '../../fixtures/byteChefAppChat';
import {QUESTION_PROMPT} from '../../utils/scriptedModel';

const test = mergeTests(loginTest(), byteChefAppChatTest);

test.use({chatRequiresApproval: true});

async function askFor({chat, messageBox}: ByteChefAppChatI, text: string, card: 'Approval' | 'Question') {
    await expect(async () => {
        await messageBox.fill(text);

        await messageBox.press('Enter');

        await expect(messageBox).toHaveValue('', {timeout: 5000});
    }).toPass({timeout: 30000});

    const requestCard = chat.getByRole('group', {name: card});

    await expect(requestCard).toBeVisible({timeout: 60000});

    return requestCard;
}

test.describe('The approvals and questions in the chat of an app', () => {
    test.beforeEach(() => {
        test.setTimeout(180000);
    });

    test('goes on after an approval, also after a reload', async ({chatApp, scriptedAgents}) => {
        const {chat, open} = chatApp;

        await askFor(chatApp, 'Add the numbers', 'Approval');

        await open();

        const approveButton = chat.getByRole('button', {name: 'Approve'});

        await expect(chat.getByRole('button', {name: 'Stop answer'})).toBeVisible();

        await expect(async () => {
            await approveButton.click({timeout: 5000});

            await expect(approveButton).toHaveCount(0, {timeout: 5000});
        }).toPass({timeout: 30000});

        await expect(chat.getByText(new RegExp(`The tool answered:.*${scriptedAgents.sum}`))).toBeVisible({
            timeout: 60000,
        });

        await expect(chat.getByText(/^Approved/)).toBeVisible();

        await expect(chat.getByRole('button', {name: 'Send'})).toBeVisible();
    });

    test('does not use the tool after a rejection', async ({chatApp, scriptedAgents}) => {
        const {chat} = chatApp;

        await askFor(chatApp, 'Add the numbers', 'Approval');

        const rejectButton = chat.getByRole('button', {name: 'Reject'});

        await expect(async () => {
            await rejectButton.click({timeout: 5000});

            await expect(rejectButton).toHaveCount(0, {timeout: 5000});
        }).toPass({timeout: 30000});

        await expect(chat.getByText(/^Rejected/)).toBeVisible();

        await expect(chat.getByText('The tool answered:')).toBeVisible({timeout: 60000});

        await expect(chat.getByText(String(scriptedAgents.sum))).toHaveCount(0);
    });

    test('sends the answer to a question', async ({chatApp}) => {
        const {chat} = chatApp;

        const questionCard = await askFor(chatApp, QUESTION_PROMPT, 'Question');

        const sendAnswerButton = questionCard.getByRole('button', {name: 'Send answer'});

        await expect(sendAnswerButton).toBeDisabled();

        await questionCard.getByRole('radio', {name: 'Red'}).check();

        await questionCard.getByRole('textbox', {name: 'Other answer'}).fill('Green');

        await expect(questionCard.getByRole('radio', {name: 'Red'})).not.toBeChecked();

        await expect(async () => {
            await sendAnswerButton.click({timeout: 5000});

            await expect(sendAnswerButton).toHaveCount(0, {timeout: 5000});
        }).toPass({timeout: 30000});

        await expect(chat.getByText(/The tool answered:.*Green/)).toBeVisible({timeout: 60000});
    });

    test('stops an answer that waits', async ({chatApp}) => {
        const {chat} = chatApp;

        const approvalCard = await askFor(chatApp, 'Add the numbers', 'Approval');

        await expect(async () => {
            await chat.getByRole('button', {name: 'Stop answer'}).click({timeout: 5000});

            await expect(approvalCard).toHaveCount(0, {timeout: 5000});
        }).toPass({timeout: 30000});

        await expect(chat.getByText('Stopped', {exact: true}).first()).toBeVisible({timeout: 60000});

        await askFor(chatApp, 'Add them again', 'Approval');
    });
});
