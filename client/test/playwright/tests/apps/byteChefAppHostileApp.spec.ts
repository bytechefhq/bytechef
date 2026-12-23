import {type Page, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, createCompileBombSource, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';

const test = mergeTests(loginTest(), byteChefAppTest);

const SECRET_TEXT = 'secret typed into viewer';

const VIEWER_INPUT_ID = 'viewer-level-input';

async function watchViewerTimers(page: Page): Promise<void> {
    await page.addInitScript(() => {
        const timerWindow = window as unknown as {longestTimerGap: number};

        let lastTick = performance.now();

        timerWindow.longestTimerGap = 0;

        setInterval(() => {
            const now = performance.now();

            timerWindow.longestTimerGap = Math.max(timerWindow.longestTimerGap, now - lastTick);

            lastTick = now;
        }, 20);
    });
}

async function getLongestTimerGap(page: Page): Promise<number> {
    return page.evaluate(() => (window as unknown as {longestTimerGap: number}).longestTimerGap);
}

async function addViewerLevelInput(page: Page): Promise<void> {
    await page.evaluate((inputId) => {
        const input = document.createElement('input');

        input.id = inputId;
        input.setAttribute('aria-label', 'Viewer level input');

        document.body.prepend(input);
    }, VIEWER_INPUT_ID);
}

test.describe('Hostile apps run by ByteChef', () => {
    test('a compile bomb gives an error within 3 s and leaves the viewer responsive', async ({
        authenticatedPage,
        createByteChefApp,
    }) => {
        const app = await createByteChefApp(createCompileBombSource(130, 255000));

        await watchViewerTimers(authenticatedPage);

        await openViewer(authenticatedPage, app.instanceId, true);

        await expect(authenticatedPage.getByText('The source took longer than 2 seconds to compile')).toBeVisible({
            timeout: 3000,
        });

        await expect(authenticatedPage.locator('iframe')).toHaveCount(0);

        expect(await getLongestTimerGap(authenticatedPage)).toBeLessThan(500);

        await addViewerLevelInput(authenticatedPage);

        const viewerInput = authenticatedPage.locator(`#${VIEWER_INPUT_ID}`);

        await viewerInput.fill(SECRET_TEXT, {timeout: 1000});

        await expect(viewerInput).toHaveValue(SECRET_TEXT);
    });

    test('a UI flood over the operations budget removes the frame within 2 s', async ({
        authenticatedPage,
        createByteChefApp,
    }) => {
        const app = await createByteChefApp(readByteChefAppSource('floodui'));

        await openViewer(authenticatedPage, app.instanceId, true);

        await clickWhenPointerArrives(
            authenticatedPage.frameLocator('iframe').getByRole('button', {name: 'Start flood'})
        );

        await expect(authenticatedPage.locator('iframe')).toHaveCount(0, {timeout: 2000});

        await expect(authenticatedPage.getByText(/asked the browser to do too much/)).toBeVisible();

        await expect(authenticatedPage.getByText('Limit: operations', {exact: true})).toBeVisible();
    });

    test('a call flood over 100 waiting calls removes the frame within 2 s', async ({
        authenticatedPage,
        createByteChefApp,
    }) => {
        const app = await createByteChefApp(readByteChefAppSource('floodcall'));

        const callUrls: string[] = [];

        authenticatedPage.on('request', (request) => {
            if (request.url().endsWith('/calls')) {
                callUrls.push(request.url());
            }
        });

        await openViewer(authenticatedPage, app.instanceId, true);

        await clickWhenPointerArrives(
            authenticatedPage.frameLocator('iframe').getByRole('button', {name: 'Start flood'})
        );

        await expect(authenticatedPage.locator('iframe')).toHaveCount(0, {timeout: 2000});

        await expect(
            authenticatedPage.getByText('The app was stopped because it sent more requests than can be handled.')
        ).toBeVisible();

        const callPaths = new Set(callUrls.map((callUrl) => new URL(callUrl).pathname));

        expect(callUrls.length).toBeLessThanOrEqual(20);

        expect([...callPaths]).toEqual([`/api/automation/internal/bytechef-app-instances/${app.instanceId}/calls`]);
    });

    for (const clickInFrameFirst of [false, true]) {
        test(`text typed into a viewer input stays there while the app calls focus() in a loop${clickInFrameFirst ? ', after a click in the app' : ''}`, async ({
            authenticatedPage,
            createByteChefApp,
        }) => {
            const app = await createByteChefApp(readByteChefAppSource('focus'));

            await openViewer(authenticatedPage, app.instanceId, true);

            const appFrame = authenticatedPage.frameLocator('iframe');

            await expect(appFrame.getByText('ready')).toBeVisible();

            const appInput = appFrame.locator('input');

            let appInputValue = '';

            if (clickInFrameFirst) {
                await appFrame.getByText('ready').click();

                await expect(appInput).toBeFocused();

                await authenticatedPage.keyboard.type('typed into the app');

                appInputValue = 'typed into the app';

                await expect(appInput).toHaveValue(appInputValue);
            }

            await addViewerLevelInput(authenticatedPage);

            const viewerInput = authenticatedPage.locator(`#${VIEWER_INPUT_ID}`);

            await viewerInput.click();

            await authenticatedPage.keyboard.type(SECRET_TEXT, {delay: 60});

            await expect(viewerInput).toHaveValue(SECRET_TEXT);

            await expect(appInput).toHaveValue(appInputValue);

            await expect(appFrame.getByText(`got:${appInputValue}`, {exact: true})).toBeVisible();
        });
    }
});
