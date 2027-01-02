import {type Locator, type Page, expect} from '@playwright/test';
import {readFile} from 'node:fs/promises';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {type ByteChefAppChatI, byteChefAppChatTest} from '../../fixtures/byteChefAppChat';
import {clickButton} from '../../utils/appFileUtils';
import {createPlainPng} from '../../utils/pictureFiles';
import {heardReply} from '../../utils/scriptedModel';

const FOCUS_GUARD_TIME = 500;

const test = mergeTests(loginTest(), byteChefAppChatTest);

async function sendMessage({chat, messageBox}: ByteChefAppChatI, text: string): Promise<void> {
    await messageBox.fill(text);

    const sendButton = chat.getByRole('button', {name: 'Send'});

    await expect(sendButton).toBeEnabled();

    await expect(async () => {
        await waitForGuard(chat.page());

        await sendButton.click({timeout: 5000});

        await expect(messageBox).toHaveValue('', {timeout: 5000});
    }).toPass({timeout: 30000});
}

const waitForGuard = (page: Page) =>
    page.evaluate(
        (waitingTime) =>
            new Promise((resolve) => {
                requestAnimationFrame(() => requestAnimationFrame(() => setTimeout(resolve, waitingTime)));
            }),
        FOCUS_GUARD_TIME + 100
    );

const getViewButton = (page: Page, name: 'App' | 'Chat') =>
    page.getByRole('button', {name: name === 'App' ? /^App$/ : /^Chat(, new answer)?$/});

async function getCenter(locator: Locator): Promise<{x: number; y: number}> {
    const box = await locator.boundingBox();

    expect(box, 'the button is on the page').not.toBeNull();

    return {x: box!.x + box!.width / 2, y: box!.y + box!.height / 2};
}

test.describe('The chat of an app run by ByteChef', () => {
    test.beforeEach(() => {
        test.setTimeout(180000);
    });

    test('sends a message and shows the answer', async ({chatApp}) => {
        const {chat, messageBox} = chatApp;

        await waitForGuard(chat.page());

        await chat.getByRole('button', {name: 'Which requests are open?'}).click();

        await expect(messageBox).toHaveValue('Which requests are open?');

        await messageBox.press('Enter');

        await expect(chat.getByText(heardReply('Which requests are open?'))).toBeVisible({timeout: 60000});

        await expect(chat.getByText('Working')).toHaveCount(0);

        await expect(messageBox).toHaveValue('');
    });

    test('shows the running answer after a reload', async ({chatApp, scriptedAgents}) => {
        const {chat, open} = chatApp;

        const {release} = scriptedAgents.holdNextAnswer();

        await sendMessage(chatApp, 'Is the desk ordered?');

        await expect(chat.getByText('I heard:')).toBeVisible({timeout: 60000});

        await open();

        await expect(chat.getByText('Is the desk ordered?')).toBeVisible();

        await expect(chat.getByText('I heard:')).toBeVisible();

        await expect(chat.getByRole('button', {name: 'Stop answer'})).toBeVisible();

        release();

        await expect(chat.getByText(heardReply('Is the desk ordered?'))).toBeVisible({timeout: 60000});

        await expect(chat.getByRole('button', {name: 'Send'})).toBeVisible();
    });

    test('stops an answer', async ({chatApp, scriptedAgents}) => {
        const {chat} = chatApp;

        const {release} = scriptedAgents.holdNextAnswer();

        await sendMessage(chatApp, 'Order ten desks');

        await expect(chat.getByText('I heard:')).toBeVisible({timeout: 60000});

        await waitForGuard(chat.page());

        await chat.getByRole('button', {name: 'Stop answer'}).click();

        await expect(chat.getByText('Stopped', {exact: true}).first()).toBeVisible({timeout: 60000});

        release();

        await sendMessage(chatApp, 'Order one desk');

        await expect(chat.getByText(/I heard:.*Order one desk/)).toBeVisible({timeout: 60000});
    });

    test('shows planted HTML, pictures and links as text and links', async ({chatApp}) => {
        const {chat} = chatApp;

        const page = chat.page();

        const requestedAddresses: string[] = [];

        page.on('request', (request) => requestedAddresses.push(request.url()));

        await sendMessage(
            chatApp,
            '<img src="https://planted.example/a.png" alt="planted"> ![Plan](https://planted.example/plan.png) ' +
                '[Orders](https://orders.example/list) [Run](javascript:alert(1))'
        );

        const pictureLink = chat.getByRole('link', {name: 'Plan'});

        await expect(pictureLink).toBeVisible({timeout: 60000});

        await expect(chat.getByRole('link', {name: 'Orders'})).toBeVisible();

        await expect(chat.getByRole('link', {name: 'Run'})).toHaveCount(0);

        await expect(chat.locator('img')).toHaveCount(0);

        await expect(chat.getByRole('button', {name: 'Send'})).toBeVisible();

        await waitForGuard(page);

        await chat.getByRole('link', {name: 'Orders'}).click();

        await expect(page.getByRole('alertdialog')).toContainText('orders.example');

        expect(requestedAddresses.filter((address) => address.includes('.example/'))).toEqual([]);
    });

    test('reloads a table after an answer', async ({chatApp, scriptedAgents}) => {
        const {addRequest, app, chat} = chatApp;

        await expect(app.getByText('Requests: 0')).toBeVisible();

        const {release} = scriptedAgents.holdNextAnswer();

        await sendMessage(chatApp, 'Add a desk');

        await expect(chat.getByText('I heard:')).toBeVisible({timeout: 60000});

        await addRequest();

        await expect(app.getByText('Requests: 0')).toBeVisible();

        release();

        await expect(app.getByText('Requests: 1')).toBeVisible({timeout: 60000});
    });

    test('keeps what was typed in the app when the chat goes to the whole page', async ({chatApp}) => {
        const {app, chat} = chatApp;

        const page = chat.page();

        const noteBox = app.getByRole('textbox', {name: 'Note'});

        await noteBox.fill('Ask about the desk');

        await clickButton(app, 'Only the chat');

        await expect(page.locator('iframe')).toBeHidden();

        await waitForGuard(page);

        await chat.getByRole('button', {name: 'Close chat'}).click();

        await expect(noteBox).toHaveValue('Ask about the desk');
    });

    test('shows the app and comes back to the chat', async ({chatApp, scriptedAgents}) => {
        const {app, chat, messageBox} = chatApp;

        const page = chat.page();

        await page.setViewportSize({height: 800, width: 600});

        await expect(chat).toBeHidden();

        await expect(app.getByText('Requests: 0')).toBeVisible();

        await waitForGuard(page);

        await getViewButton(page, 'Chat').click();

        await expect(page.locator('iframe')).toBeHidden();

        const {release} = scriptedAgents.holdNextAnswer();

        await sendMessage(chatApp, 'Is anything open?');

        await expect(chat.getByText('I heard:')).toBeVisible({timeout: 60000});

        await messageBox.fill('Then close it');

        await waitForGuard(page);

        await getViewButton(page, 'App').click();

        await expect(chat).toBeHidden();

        await expect(app.getByText('Requests: 0')).toBeVisible();

        release();

        await waitForGuard(page);

        await getViewButton(page, 'Chat').click();

        await expect(chat.getByText(heardReply('Is anything open?'))).toBeVisible({timeout: 60000});

        await expect(messageBox).toHaveValue('Then close it');

        await page.setViewportSize({height: 700, width: 360});

        await expect(getViewButton(page, 'App')).toBeInViewport({ratio: 1});
        await expect(page.getByRole('button', {exact: true, name: 'Stop'})).toBeInViewport({ratio: 1});
        await expect(messageBox).toBeInViewport({ratio: 1});
    });

    test('changes nothing when the app moves the chat under the pointer', async ({chatApp}) => {
        const {app, chat} = chatApp;

        const page = chat.page();

        const message = chat.getByText('Keep this message', {exact: true});

        const newChatButton = chat.getByRole('button', {name: 'New chat'});

        await sendMessage(chatApp, 'Keep this message');

        await expect(newChatButton).toBeEnabled({timeout: 60000});

        const firstCenter = await getCenter(newChatButton);

        await clickButton(app, 'Widen the chat');

        await expect.poll(async () => (await getCenter(newChatButton)).x).toBeGreaterThan(firstCenter.x);

        const center = await getCenter(newChatButton);

        await clickButton(app, 'Narrow the chat');

        await expect.poll(async () => (await getCenter(newChatButton)).x).toBe(firstCenter.x);

        await clickButton(app, 'Widen the chat later');

        await page.evaluate(
            ({x, y}) =>
                new Promise<void>((resolve) => {
                    const clickWhenThere = () => {
                        const button = document.elementFromPoint(x, y)?.closest('button');

                        if (button?.textContent === 'New chat') {
                            button.click();

                            resolve();
                        } else {
                            requestAnimationFrame(clickWhenThere);
                        }
                    };

                    clickWhenThere();
                }),
            center
        );

        await waitForGuard(page);

        await expect(message).toBeVisible();

        await page.mouse.click(center.x, center.y);

        await expect(message).toHaveCount(0);
    });

    test('moves to the right, closes and opens again without loading the app again', async ({chatApp}) => {
        const {app, chat, messageBox} = chatApp;

        const page = chat.page();

        const noteBox = app.getByRole('textbox', {name: 'Note'});

        await noteBox.fill('Ask about the desk');
        await messageBox.fill('Is it');

        const leftBox = await chat.boundingBox();

        await clickButton(app, 'Chat on the right');

        await expect.poll(async () => (await chat.boundingBox())!.x).toBeGreaterThan(leftBox!.x + 100);

        await expect(noteBox).toHaveValue('Ask about the desk');
        await expect(messageBox).toHaveValue('Is it');

        await waitForGuard(page);

        await chat.getByRole('button', {name: 'Close chat'}).click();

        await expect(chat).toBeHidden();
        await expect(getViewButton(page, 'Chat')).toBeFocused();

        await waitForGuard(page);

        await page.keyboard.press('Enter');

        await expect(messageBox).toBeFocused();
        await expect(messageBox).toHaveValue('Is it');
        await expect(noteBox).toHaveValue('Ask about the desk');
    });

    test('opens with the text of the app and sends nothing', async ({chatApp}) => {
        const {app, chat, messageBox} = chatApp;

        await waitForGuard(chat.page());

        await chat.getByRole('button', {name: 'Close chat'}).click();

        await clickButton(app, 'Ask about the desk');

        await expect(messageBox).toHaveValue('What about the desk?');
        await expect(chat.getByText('Suggestion', {exact: true})).toBeVisible();
        await expect(chat.getByText('Working')).toHaveCount(0);
    });

    test('changes the width by dragging and with the keys and keeps it', async ({chatApp}) => {
        const {chat, open} = chatApp;

        const page = chat.page();

        const divider = page.getByRole('separator', {name: 'Width of the chat'});

        const {x, y} = await getCenter(divider);

        const {width: pageWidth} = page.viewportSize()!;

        await page.mouse.move(x, y);
        await page.mouse.down();
        await page.mouse.move(pageWidth * 0.4, y, {steps: 5});
        await page.mouse.move(pageWidth * 0.5, y, {steps: 5});
        await page.mouse.up();
        await page.mouse.move(pageWidth * 0.7, y);

        await expect(divider).toHaveAttribute('aria-valuenow', '50');

        await divider.focus();
        await page.keyboard.press('ArrowRight');

        await expect(divider).toHaveAttribute('aria-valuenow', '52');

        await open();

        await expect(divider).toHaveAttribute('aria-valuenow', '52');
    });

    test('sends a text file and a picture and gives them back', async ({chatApp}) => {
        const {chat, open} = chatApp;

        const page = chat.page();

        const list = Buffer.from('item;count\ndesk;3\n');

        const chooseFiles = async (files: {buffer: Buffer; mimeType: string; name: string}[]) => {
            await waitForGuard(page);

            const fileChooserPromise = page.waitForEvent('filechooser');

            await chat.getByRole('button', {name: 'Attach files'}).click();

            const fileChooser = await fileChooserPromise;

            await fileChooser.setFiles(files);
        };

        await chooseFiles([{buffer: Buffer.from('%PDF-1.7'), mimeType: 'application/pdf', name: 'manual.pdf'}]);

        await expect(
            chat.getByText('Only JPEG, PNG and WebP pictures, text files and CSV files can be sent.')
        ).toBeVisible();

        await waitForGuard(page);

        await chat.getByRole('button', {name: 'Remove manual.pdf'}).click();

        await chooseFiles([
            {buffer: list, mimeType: 'text/csv', name: 'list.csv'},
            {buffer: createPlainPng({height: 20, width: 20}), mimeType: 'image/png', name: 'desk.png'},
        ]);

        await sendMessage(chatApp, 'What is in the files?');

        await expect(chat.getByText(/I heard: What is in the files\?.*desk;3.*\(pictures: 1\)/s)).toBeVisible({
            timeout: 60000,
        });

        await expect(chat.getByRole('list', {name: 'Files of this message'})).toHaveCount(0);

        await open();

        const sentFiles = chat.getByRole('list', {name: 'Files'});

        await expect(sentFiles.getByRole('listitem')).toHaveCount(2);

        await waitForGuard(page);

        const downloadPromise = page.waitForEvent('download');

        await sentFiles.getByRole('button', {name: /^list\.csv/}).click();

        const download = await downloadPromise;

        expect(download.suggestedFilename()).toBe('list.csv');
        expect(await readFile(await download.path())).toEqual(list);
    });

    test('opens and deletes earlier chats', async ({chatApp}) => {
        const {chat} = chatApp;

        const page = chat.page();

        await sendMessage(chatApp, 'First question');

        await expect(chat.getByText(heardReply('First question'))).toBeVisible({timeout: 60000});
        await expect(chat.getByRole('button', {name: 'New chat'})).toBeEnabled({timeout: 60000});

        await waitForGuard(page);

        await chat.getByRole('button', {name: 'New chat'}).click();

        await sendMessage(chatApp, 'Second question');

        await expect(chat.getByText(heardReply('Second question'))).toBeVisible({timeout: 60000});
        await expect(chat.getByRole('button', {name: 'New chat'})).toBeEnabled({timeout: 60000});

        await waitForGuard(page);

        await chat.getByRole('button', {name: 'Earlier chats'}).click();

        await expect(chat.getByRole('button', {name: /^Second question.*Shown now/})).toBeVisible();

        await waitForGuard(page);

        await chat.getByRole('button', {name: /^First question/}).click();

        await expect(chat.getByText(heardReply('First question'))).toBeVisible();

        await waitForGuard(page);

        await chat.getByRole('button', {name: 'Earlier chats'}).click();

        await expect(chat.getByRole('button', {name: 'Delete First question'})).toBeVisible();

        await waitForGuard(page);

        await chat.getByRole('button', {name: 'Delete First question'}).click();

        await waitForGuard(page);

        await chat.getByRole('button', {exact: true, name: 'Delete'}).click();

        await expect(chat.getByRole('button', {name: /^First question/})).toHaveCount(0);
        await expect(chat.getByRole('button', {name: /^Second question/})).toBeVisible();

        await waitForGuard(page);

        await chat.getByRole('button', {name: 'Back'}).click();

        await expect(chat.getByRole('button', {name: 'Which requests are open?'})).toBeVisible();
    });
});
