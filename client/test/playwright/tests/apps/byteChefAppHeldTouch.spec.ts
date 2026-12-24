import {type Download, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';

const test = mergeTests(loginTest(), byteChefAppTest);

const AFTER_EARLY_TIME_MILLISECONDS = 800;

interface RecordingWindowI extends Window {
    touchEvents: string[];
}

test.use({channel: 'chromium-headless-shell', hasTouch: true});

test.skip(({browserName}) => browserName !== 'chromium', 'Playwright can hold a touch only in Chromium');

test.describe('A held touch in apps run by ByteChef', () => {
    test('a finger that is down before the bar of a file appears saves nothing when it lifts', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const downloads: Download[] = [];

        page.on('download', (download) => downloads.push(download));

        await page.addInitScript(() => {
            const recordingWindow = window as unknown as RecordingWindowI;

            recordingWindow.touchEvents = [];

            for (const eventType of ['click', 'pointerdown']) {
                window.addEventListener(
                    eventType,
                    (event) => {
                        const {pointerType, target} = event as PointerEvent;

                        const button = target instanceof Element && target.closest('button');

                        if (pointerType === 'touch' && button) {
                            recordingWindow.touchEvents.push(`${eventType} on ${button.textContent}`);
                        }
                    },
                    true
                );
            }
        });

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');
        const saveButton = page.getByRole('button', {name: /^Save /});

        await expect(async () => {
            await app.getByRole('button', {name: 'Export prices'}).tap();

            await expect(saveButton).toBeVisible({timeout: 1000});
        }).toPass({timeout: 30000});

        const saveButtonBox = await saveButton.boundingBox();

        expect(saveButtonBox, 'the button is on the screen').not.toBeNull();

        const x = saveButtonBox!.x + saveButtonBox!.width / 2;
        const y = saveButtonBox!.y + saveButtonBox!.height / 2;

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await page.getByRole('button', {name: 'Dismiss'}).tap();

        await expect(saveButton).toHaveCount(0);

        await app.getByRole('button', {name: 'Export slowly'}).tap();

        await page.evaluate(() => {
            (window as unknown as RecordingWindowI).touchEvents = [];
        });

        const devToolsSession = await page.context().newCDPSession(page);

        await devToolsSession.send('Input.dispatchTouchEvent', {touchPoints: [{x, y}], type: 'touchStart'});

        await expect(saveButton).toHaveCount(0);

        await expect(saveButton).toBeVisible();

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await devToolsSession.send('Input.dispatchTouchEvent', {touchPoints: [], type: 'touchEnd'});

        await expect
            .poll(() => page.evaluate(() => (window as unknown as RecordingWindowI).touchEvents), {
                message: 'the lifted finger clicks Save, and the page has not seen its press',
            })
            .toEqual(['click on Save']);

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await expect(saveButton).toBeVisible();

        expect(downloads).toHaveLength(0);

        await page.touchscreen.tap(x, y);

        await expect.poll(() => downloads.length, {message: 'one file'}).toBe(1);

        await expect(saveButton).toHaveCount(0);
    });
});
