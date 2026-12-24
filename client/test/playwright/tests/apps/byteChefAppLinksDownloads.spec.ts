import {type Download, type FrameLocator, type Locator, type Page, expect} from '@playwright/test';
import {readFile} from 'node:fs/promises';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {acceptAppDraft, createDataTable, dropDataTables, saveAppNeeds} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {ENVIRONMENT_IDS, graphql} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const AFTER_EARLY_TIME_MILLISECONDS = 800;
const EARLY_TIME_MILLISECONDS = 500;
const QUIET_PERIOD_MILLISECONDS = 2000;
const TAP_INTERVAL_MILLISECONDS = 200;

const EXPECTED_PRICES =
    '\ufeffItem,Price\r\n"Desk, white",12.5\r\n"He said ""no""",-3\r\n"two\nlines",\r\ntrue,007\r\n';

const OUTER_PAGE_PATH = '/outer-page-of-the-viewer';
const OPEN_BUTTON_SELECTOR = '[role="alertdialog"] button:last-child';
const LARGE_LINK_ADDRESS = 'https://links.example/large';
const MAIL_ADDRESS = 'mailto:help@links.example';
const PAGE_ADDRESS = 'https://links.example/page?from=app';
const REFUSED_OPEN_MESSAGE = 'Move the pointer or wait a moment, then choose Open again.';
const REQUEST_COUNT = 201;
const SAVE_BUTTON_SELECTOR = 'button[aria-label^="Save "]';

type ViewerType = FrameLocator | Page;

interface PointI {
    x: number;
    y: number;
}

interface RecordingWindowI extends Window {
    openCalls: unknown[][];
    pressTimes: number[];
    touchEvents: string[];
}

interface WatchedPageI {
    downloads: Download[];
    openedPages: Page[];
    outsideRequests: {address: string; referer: string}[];
}

const getApp = (viewer: ViewerType) => viewer.frameLocator('iframe');

const getDialog = (viewer: ViewerType) => viewer.getByRole('alertdialog');

const getOpenButton = (viewer: ViewerType) => getDialog(viewer).getByRole('button', {name: 'Open'});

const getSaveButton = (viewer: ViewerType) => viewer.getByRole('button', {name: /^Save /});

async function watchPage(page: Page): Promise<WatchedPageI> {
    const watchedPage: WatchedPageI = {downloads: [], openedPages: [], outsideRequests: []};

    const context = page.context();

    context.on('page', (openedPage) => watchedPage.openedPages.push(openedPage));

    page.on('download', (download) => watchedPage.downloads.push(download));

    await context.route('https://links.example/**', async (route) => {
        const request = route.request();

        const {referer = ''} = await request.allHeaders();

        watchedPage.outsideRequests.push({address: request.url(), referer});

        await route.fulfill({
            body: '<!doctype html><title>Outside</title><p>outside page</p>',
            contentType: 'text/html',
        });
    });

    return watchedPage;
}

async function getCenter(locator: Locator): Promise<PointI> {
    const box = await locator.boundingBox();

    expect(box, 'the element is on the screen').not.toBeNull();

    return {x: box!.x + box!.width / 2, y: box!.y + box!.height / 2};
}

async function clickLikePerson(page: Page, button: Locator): Promise<void> {
    await expect(button).toBeVisible();

    await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

    const {x, y} = await getCenter(button);

    await page.mouse.move(x, y, {steps: 5});

    await page.mouse.click(x, y);
}

async function waitUntilShown(page: Page, selector: string): Promise<number> {
    const shownTimeHandle = await page.waitForFunction(
        (elementSelector) => document.querySelector(elementSelector) && performance.now(),
        selector
    );

    return Number(await shownTimeHandle.jsonValue());
}

async function expectEarlyInput(page: Page, shownTime: number): Promise<void> {
    const inputTime = await page.evaluate(() => performance.now());

    expect(inputTime - shownTime, 'the press is early enough for this test').toBeLessThan(EARLY_TIME_MILLISECONDS);
}

async function pressAsSoonAsShown(page: Page, selector: string, {x, y}: PointI): Promise<void> {
    const shownTime = await waitUntilShown(page, selector);

    await expect(async () => {
        await page.mouse.move(x - 1, y);

        await page.mouse.move(x, y);

        await expectState(page, `${selector}:hover`);
    }).toPass({intervals: [20], timeout: 5000});

    await page.mouse.down();

    await expectState(page, `${selector}:active`);

    await expectEarlyInput(page, shownTime);
}

async function expectState(page: Page, selector: string): Promise<void> {
    const elementCount = await page.evaluate(
        (stateSelector) => document.querySelectorAll(stateSelector).length,
        selector
    );

    expect(elementCount, `${selector} is on the page`).toBe(1);
}

async function expectOutsidePage({openedPages, outsideRequests}: WatchedPageI, address: string): Promise<void> {
    await expect.poll(() => openedPages.length, {message: 'one new tab'}).toBe(1);

    const [openedPage] = openedPages;

    await expect(openedPage.getByText('outside page')).toBeVisible();

    await expect(openedPage).toHaveURL(address);

    expect(await openedPage.evaluate(() => window.opener)).toBeNull();

    expect(await openedPage.evaluate(() => document.referrer)).toBe('');

    expect(outsideRequests.filter((request) => request.address === address)).toEqual([{address, referer: ''}]);
}

async function expectFocusInApp(page: Page): Promise<void> {
    await expect(page.locator('iframe')).toBeFocused();
}

async function expectSavedPrices(download: Download): Promise<void> {
    expect(download.suggestedFilename()).toBe('price list.csv');

    const savedFile = await readFile(await download.path());

    expect(savedFile.equals(Buffer.from(EXPECTED_PRICES, 'utf-8')), savedFile.toString('utf-8')).toBe(true);
}

test.describe('Links and downloads of apps run by ByteChef', () => {
    test('a click on a link asks first, and only Open opens one tab without opener and Referer', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await openViewer(page, instanceId, true);

        const link = getApp(page).getByRole('link', {name: 'Open the page'});

        await clickWhenPointerArrives(link);

        await expect(getDialog(page)).toContainText(PAGE_ADDRESS);

        const cancelButton = getDialog(page).getByRole('button', {name: 'Cancel'});

        await expect(cancelButton).toBeFocused();

        await clickLikePerson(page, cancelButton);

        await expect(getDialog(page)).toHaveCount(0);

        await expectFocusInApp(page);

        await page.waitForTimeout(QUIET_PERIOD_MILLISECONDS);

        expect(watchedPage.openedPages).toHaveLength(0);

        await link.click();

        await clickLikePerson(page, getOpenButton(page));

        await expect(getDialog(page)).toHaveCount(0);

        await expectOutsidePage(watchedPage, PAGE_ADDRESS);
    });

    test('Tab and Enter work on the link and in the question', async ({
        authenticatedPage: page,
        browserName,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await openViewer(page, instanceId, true);

        await clickWhenPointerArrives(getApp(page).getByLabel('Note'));

        await page.keyboard.press('Tab');

        await expect(getApp(page).getByRole('link', {name: 'Open the page'})).toBeFocused();

        await page.keyboard.press('Enter');

        await expect(getDialog(page).getByRole('button', {name: 'Cancel'})).toBeFocused();

        await page.keyboard.press(browserName === 'webkit' ? 'Alt+Tab' : 'Tab');

        await expect(getOpenButton(page)).toBeFocused();

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await page.keyboard.press('Enter');

        await expectOutsidePage(watchedPage, PAGE_ADDRESS);
    });

    test('Open works neither right away nor under a mouse that has not moved', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await openViewer(page, instanceId, true);

        await clickWhenPointerArrives(getApp(page).getByRole('link', {name: 'Open the page'}));

        const shownTime = await waitUntilShown(page, OPEN_BUTTON_SELECTOR);

        const openPoint = await getCenter(getOpenButton(page));

        await page.mouse.move(openPoint.x, openPoint.y, {steps: 5});

        await page.mouse.click(openPoint.x, openPoint.y);

        await expectEarlyInput(page, shownTime);

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await expect(getDialog(page)).toBeVisible();

        await clickLikePerson(page, getDialog(page).getByRole('button', {name: 'Cancel'}));

        await expect(getDialog(page)).toHaveCount(0);

        await getApp(page).getByRole('link', {name: 'Open the page'}).click();

        await expect(getOpenButton(page)).toBeVisible();

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await expect(getDialog(page).getByRole('status')).toBeEmpty();

        const boxBeforeMessage = await getOpenButton(page).boundingBox();

        await getOpenButton(page).click();

        await expect(getDialog(page).getByRole('status')).toHaveText(REFUSED_OPEN_MESSAGE);

        expect(await getOpenButton(page).boundingBox()).toEqual(boxBeforeMessage);

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await expect(getDialog(page)).toBeVisible();

        await page.keyboard.press('Escape');

        await expect(getDialog(page)).toHaveCount(0);

        await page.mouse.move(openPoint.x, openPoint.y);

        for (let clickIndex = 0; clickIndex < 5; clickIndex++) {
            await page.mouse.click(openPoint.x, openPoint.y);

            await page.waitForTimeout(300);
        }

        await page.waitForTimeout(QUIET_PERIOD_MILLISECONDS);

        expect(watchedPage.openedPages).toHaveLength(0);

        await expect(getDialog(page)).toContainText(LARGE_LINK_ADDRESS);

        await page.mouse.move(openPoint.x - 20, openPoint.y, {steps: 5});

        await page.mouse.move(openPoint.x, openPoint.y, {steps: 5});

        await page.mouse.click(openPoint.x, openPoint.y);

        await expectOutsidePage(watchedPage, LARGE_LINK_ADDRESS);
    });

    test('Escape closes the question after two quick clicks and after the app takes the focus', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        await openViewer(page, instanceId, true);

        const app = getApp(page);

        const cancelButton = getDialog(page).getByRole('button', {name: 'Cancel'});
        const link = app.getByRole('link', {name: 'Open the page'});

        const expectClosedByEscape = async () => {
            await expect.poll(() => app.locator('body').evaluate(() => document.hasFocus())).toBe(false);

            await page.keyboard.press('Escape');

            await expect(getDialog(page)).toHaveCount(0);
        };

        await clickWhenPointerArrives(app.getByLabel('Note'));

        const {x, y} = await getCenter(link);

        for (let round = 0; round < 12; round++) {
            await test.step(`two clicks, round ${round + 1}`, async () => {
                await page.mouse.click(x, y);

                await page.waitForTimeout(round % 4);

                await page.mouse.click(x, y);

                await expect(getDialog(page)).toBeVisible();

                await expectClosedByEscape();

                await expectFocusInApp(page);
            });
        }

        await test.step('the app takes the focus', async () => {
            await link.click();

            await expect(cancelButton).toBeFocused();

            await app.getByLabel('Note').evaluate((field) => field.focus());

            await expect(cancelButton).toBeFocused();

            await expectClosedByEscape();
        });
    });

    test('Enter held down on a link for a second leaves the question open', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await openViewer(page, instanceId, true);

        await clickWhenPointerArrives(getApp(page).getByLabel('Note'));

        await page.keyboard.press('Tab');

        const startTime = Date.now();

        while (Date.now() - startTime < 1200) {
            await page.keyboard.down('Enter');

            await page.waitForTimeout(40);
        }

        await page.keyboard.up('Enter');

        await expect(getDialog(page)).toBeVisible();

        await page.waitForTimeout(QUIET_PERIOD_MILLISECONDS);

        await expect(getDialog(page)).toBeVisible();

        expect(watchedPage.openedPages).toHaveLength(0);
    });

    test('Enter typed into a field opens nothing while the app moves the focus to a link', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await openViewer(page, instanceId, true);

        const app = getApp(page);

        await clickWhenPointerArrives(app.getByRole('button', {name: 'Keep focusing the plain link'}));

        await expect(app.getByRole('link', {name: 'Plain link'})).toBeFocused();

        for (let round = 0; round < 10; round++) {
            await app.getByLabel('Note').click();

            await page.keyboard.type('desk', {delay: 30});

            await page.keyboard.press('Enter');
        }

        await expect(app.getByText(/and [1-9]\d* times Enter/)).toBeVisible();

        await expect(getDialog(page)).toHaveCount(0);

        await app.getByRole('button', {name: 'Counted 0'}).click();

        await expect(app.getByRole('button', {name: 'Counted 1'})).toBeVisible();

        expect(watchedPage.openedPages).toHaveLength(0);
    });

    test('a click made by a script opens no question', async ({authenticatedPage: page, createByteChefApp}) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        await openViewer(page, instanceId, true);

        const app = getApp(page);

        const link = app.getByRole('link', {name: 'Plain link'});

        await link.dispatchEvent('click');

        await expect(app.getByText('Plain link got 1 clicks')).toBeVisible();

        await expect(getDialog(page)).toHaveCount(0);

        await clickWhenPointerArrives(link);

        await expect(getDialog(page)).toBeVisible();
    });

    test('Open calls the mail program once and leaves the app and its text in place', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        await page.addInitScript(() => {
            const recordingWindow = window as unknown as RecordingWindowI;

            const openWindow = window.open.bind(window);

            recordingWindow.openCalls = [];

            window.open = (...openArguments) => {
                recordingWindow.openCalls.push(openArguments);

                return openWindow(...openArguments);
            };
        });

        await openViewer(page, instanceId, true);

        const app = getApp(page);

        await clickWhenPointerArrives(app.getByLabel('Note'));

        await page.keyboard.type('typed before the mail');

        await app.getByRole('link', {name: 'Write to us'}).click();

        await expect(getDialog(page)).toContainText(MAIL_ADDRESS);

        const viewerUrl = page.url();

        await clickLikePerson(page, getOpenButton(page));

        await expect(getDialog(page)).toHaveCount(0);

        await page.waitForTimeout(QUIET_PERIOD_MILLISECONDS);

        const openCalls = await page.evaluate(() => (window as unknown as RecordingWindowI).openCalls);

        expect(openCalls.map(([address, target]) => [address, target])).toEqual([[MAIL_ADDRESS, '_blank']]);

        expect(page.url()).toBe(viewerUrl);

        await expect(app.getByLabel('Note')).toHaveValue('typed before the mail');

        await app.getByRole('button', {name: 'Counted 0'}).click();

        await expect(app.getByRole('button', {name: 'Counted 1'})).toBeVisible();
    });

    test('loadAll puts all 201 rows into the file', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const tableName = `links_${getRandomString().slice(0, 8)}`;

        cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));

        const tableId = await createDataTable(adminApi, workspaceId, tableName, [{name: 'item', type: 'STRING'}]);

        const items = Array.from(
            {length: REQUEST_COUNT},
            (_, index) => `Request ${String(index + 1).padStart(3, '0')}`
        );

        await graphql(
            adminApi,
            'mutation importDataTableCsv($input: ImportCsvInput!) { importDataTableCsv(input: $input) }',
            {input: {csv: ['item', ...items].join('\n'), environmentId: String(ENVIRONMENT_IDS.DEVELOPMENT), tableId}}
        );

        const {appId, instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        await saveAppNeeds(adminApi, appId, {
            tables: [
                {
                    columns: [{name: 'item', type: 'STRING'}],
                    key: 'requests',
                    operations: ['READ'],
                    serverSetValues: [],
                    tableName,
                    writableColumns: [],
                },
            ],
        });

        await acceptAppDraft(adminApi, appId);

        await graphql(
            adminApi,
            'mutation setAppPreviewChoices($appId: ID!, $choices: AppNeedChoicesInput!) { setAppPreviewChoices(appId: $appId, choices: $choices) { appInstance { id } } }',
            {appId, choices: {tables: [{id: tableId, key: 'requests'}]}}
        );

        await openViewer(page, instanceId, true);

        const app = getApp(page);

        await clickWhenPointerArrives(app.getByRole('button', {name: 'Show requests'}));

        await expect(app.getByText('Shown: 50 of 201')).toBeVisible();

        await app.getByRole('button', {name: 'Export requests'}).click();

        const downloadPromise = page.waitForEvent('download');

        await clickLikePerson(page, getSaveButton(page));

        const download = await downloadPromise;

        expect(download.suggestedFilename()).toBe('requests.csv');

        const savedText = await readFile(await download.path(), 'utf-8');

        expect(savedText).toBe(`\ufeffitem\r\n${items.map((item) => `${item}\r\n`).join('')}`);
    });

    test('a file is saved with its exact content, and only after Save', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await openViewer(page, instanceId, true);

        await clickWhenPointerArrives(getApp(page).getByRole('button', {name: 'Export prices'}));

        await expect(getSaveButton(page)).toBeVisible();

        await page.waitForTimeout(QUIET_PERIOD_MILLISECONDS);

        expect(watchedPage.downloads).toHaveLength(0);

        await clickLikePerson(page, getSaveButton(page));

        await expect.poll(() => watchedPage.downloads.length, {message: 'one file'}).toBe(1);

        await expectSavedPrices(watchedPage.downloads[0]);

        await expect(getSaveButton(page)).toHaveCount(0);

        await expectFocusInApp(page);
    });

    test('the button of a file keeps the focus while it prepares the file', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        await openViewer(page, instanceId, true);

        const app = getApp(page);

        const slowButton = app.getByRole('button', {name: 'Export slowly'});

        await clickWhenPointerArrives(app.getByLabel('Note'));

        await slowButton.focus();

        await page.keyboard.press('Enter');

        await expect(slowButton).toHaveAttribute('aria-disabled', 'true');

        await expect(slowButton).toHaveCSS('cursor', 'default');

        await expect(slowButton).toHaveCSS('opacity', '0.5');

        await expect(slowButton).toBeFocused();

        await page.keyboard.press('Enter');

        await expect(getSaveButton(page)).toBeVisible();

        await expect(slowButton).not.toHaveAttribute('aria-disabled');

        await expect(slowButton).toBeFocused();

        await expectFocusInApp(page);
    });

    test('a mouse press that began too early opens and saves nothing', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await openViewer(page, instanceId, true);

        const app = getApp(page);

        const releaseLate = async ({x, y}: PointI) => {
            await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

            await page.mouse.move(x - 12, y, {steps: 3});

            await page.mouse.move(x, y, {steps: 3});

            await page.mouse.up();

            await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);
        };

        await clickWhenPointerArrives(app.getByRole('link', {name: 'Open the page'}));

        await expect(getDialog(page)).toBeVisible();

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        const openPoint = await getCenter(getOpenButton(page));

        await test.step('press on the app before the question appears', async () => {
            await page.keyboard.press('Escape');

            await expect(getDialog(page)).toHaveCount(0);

            await page.mouse.move(openPoint.x, openPoint.y, {steps: 5});

            await page.mouse.down();

            await page.keyboard.press('Enter');

            await expect(getDialog(page)).toContainText(LARGE_LINK_ADDRESS);

            await releaseLate(openPoint);

            await expect(getDialog(page)).toBeVisible();
        });

        await test.step('press on Open as soon as the question appears', async () => {
            await page.keyboard.press('Escape');

            await expect(getDialog(page)).toHaveCount(0);

            await page.mouse.click(openPoint.x, openPoint.y);

            await pressAsSoonAsShown(page, OPEN_BUTTON_SELECTOR, openPoint);

            await releaseLate(openPoint);

            await expect(getDialog(page)).toBeVisible();

            expect(watchedPage.openedPages).toHaveLength(0);

            await page.keyboard.press('Escape');

            await expect(getDialog(page)).toHaveCount(0);
        });

        await app.getByRole('button', {name: 'Export prices'}).click();

        await expect(getSaveButton(page)).toBeVisible();

        const savePoint = await getCenter(getSaveButton(page));

        const dismissButton = page.getByRole('button', {name: 'Dismiss'});

        for (const pressTime of ['before the bar appears', 'as soon as the bar appears']) {
            await test.step(`press ${pressTime}`, async () => {
                await clickLikePerson(page, dismissButton);

                await expect(getSaveButton(page)).toHaveCount(0);

                await app.getByRole('button', {name: 'Export slowly'}).click();

                await page.mouse.move(savePoint.x, savePoint.y, {steps: 5});

                if (pressTime === 'before the bar appears') {
                    await page.mouse.down();
                }

                if (pressTime === 'as soon as the bar appears') {
                    await pressAsSoonAsShown(page, SAVE_BUTTON_SELECTOR, savePoint);
                }

                await expect(getSaveButton(page)).toBeVisible();

                await releaseLate(savePoint);

                await expect(getSaveButton(page)).toBeVisible();
            });
        }

        expect(watchedPage.downloads).toHaveLength(0);
    });

    test('an error of the app does not move the bar of a file', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        await openViewer(page, instanceId, true);

        const app = getApp(page);

        await clickWhenPointerArrives(app.getByRole('button', {name: 'Export prices'}));

        await expect(getSaveButton(page)).toBeVisible();

        const boxBeforeError = await getSaveButton(page).boundingBox();

        await app.getByRole('button', {name: 'Throw an error'}).click();

        await expect(page.getByText('The app failed on purpose')).toBeAttached();

        await expect(page.getByText('The app reported a problem')).toBeVisible();

        expect(await getSaveButton(page).boundingBox()).toEqual(boxBeforeError);
    });

    test('links and files work in the viewer inside a frame, as AI Hub shows it', async ({
        authenticatedPage: page,
        baseURL,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await page.route(`${baseURL}${OUTER_PAGE_PATH}`, (route) =>
            route.fulfill({
                body: `<!doctype html>
                    <title>Outer page</title>
                    <iframe
                        src="/app-viewer.html?instance=${instanceId}&mode=preview"
                        style="border: 0; height: 680px; width: 1200px"
                        title="Preview"
                    ></iframe>`,
                contentType: 'text/html',
            })
        );

        await page.goto(OUTER_PAGE_PATH);

        const viewer = page.frameLocator('iframe[title="Preview"]');

        await clickWhenPointerArrives(getApp(viewer).getByRole('link', {name: 'Open the page'}));

        await clickLikePerson(page, getOpenButton(viewer));

        await expectOutsidePage(watchedPage, PAGE_ADDRESS);

        await page.bringToFront();

        await getApp(viewer).getByRole('button', {name: 'Export prices'}).click();

        await clickLikePerson(page, getSaveButton(viewer));

        await expect.poll(() => watchedPage.downloads.length, {message: 'one file'}).toBe(1);

        await expectSavedPrices(watchedPage.downloads[0]);
    });
});

test.describe('Links of apps on a touch screen', () => {
    test.use({hasTouch: true});

    test('a run of taps on Open opens nothing, and one tap after a pause opens the page', async ({
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

        await page.addInitScript(() => {
            const recordingWindow = window as unknown as RecordingWindowI;

            recordingWindow.pressTimes = [];

            window.addEventListener(
                'pointerdown',
                ({pointerType, timeStamp}) => pointerType === 'touch' && recordingWindow.pressTimes.push(timeStamp),
                true
            );
        });

        await openViewer(page, instanceId, true);

        const largeLink = getApp(page).getByRole('link', {name: 'Large link'});

        await expect(async () => {
            await largeLink.tap();

            await expect(getDialog(page)).toBeVisible({timeout: 1000});
        }).toPass({timeout: 30000});

        const {x, y} = await getCenter(getOpenButton(page));

        await page.keyboard.press('Escape');

        await expect(getDialog(page)).toHaveCount(0);

        const startTime = Date.now();

        for (let tapIndex = 0; tapIndex < 15; tapIndex++) {
            await page.waitForTimeout(Math.max(0, startTime + tapIndex * TAP_INTERVAL_MILLISECONDS - Date.now()));

            await page.touchscreen.tap(x, y);
        }

        const pressTimes = await page.evaluate(() => (window as unknown as RecordingWindowI).pressTimes);

        const pauses = pressTimes.slice(1).map((pressTime, index) => pressTime - pressTimes[index]);

        expect(pressTimes.length, 'the question gets the taps').toBeGreaterThan(5);

        expect(Math.max(...pauses), 'the taps are quick enough for this test').toBeLessThan(EARLY_TIME_MILLISECONDS);

        await expect(getDialog(page)).toContainText(LARGE_LINK_ADDRESS);

        await expect(getDialog(page).getByRole('status')).toHaveText(REFUSED_OPEN_MESSAGE);

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        expect(watchedPage.openedPages).toHaveLength(0);

        await page.touchscreen.tap(x, y);

        await expectOutsidePage(watchedPage, LARGE_LINK_ADDRESS);
    });

    test('a finger that is down before the bar of a file appears saves nothing when it lifts', async ({
        authenticatedPage: page,
        browserName,
        createByteChefApp,
    }) => {
        test.skip(browserName !== 'chromium', 'Playwright can hold a touch only in Chromium');

        const {instanceId} = await createByteChefApp(readByteChefAppSource('linksAndDownloads'));

        const watchedPage = await watchPage(page);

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

        const app = getApp(page);

        await expect(async () => {
            await app.getByRole('button', {name: 'Export prices'}).tap();

            await expect(getSaveButton(page)).toBeVisible({timeout: 1000});
        }).toPass({timeout: 30000});

        const {x, y} = await getCenter(getSaveButton(page));

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await page.getByRole('button', {name: 'Dismiss'}).tap();

        await expect(getSaveButton(page)).toHaveCount(0);

        await app.getByRole('button', {name: 'Export slowly'}).tap();

        await page.evaluate(() => {
            (window as unknown as RecordingWindowI).touchEvents = [];
        });

        const devToolsSession = await page.context().newCDPSession(page);

        await devToolsSession.send('Input.dispatchTouchEvent', {touchPoints: [{x, y}], type: 'touchStart'});

        await expect(getSaveButton(page)).toHaveCount(0);

        await expect(getSaveButton(page)).toBeVisible();

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await devToolsSession.send('Input.dispatchTouchEvent', {touchPoints: [], type: 'touchEnd'});

        await expect
            .poll(() => page.evaluate(() => (window as unknown as RecordingWindowI).touchEvents), {
                message: 'the lifted finger clicks Save, and the page has not seen its press',
            })
            .toEqual(['click on Save']);

        await page.waitForTimeout(AFTER_EARLY_TIME_MILLISECONDS);

        await expect(getSaveButton(page)).toBeVisible();

        expect(watchedPage.downloads).toHaveLength(0);

        await page.touchscreen.tap(x, y);

        await expect.poll(() => watchedPage.downloads.length, {message: 'one file'}).toBe(1);

        await expect(getSaveButton(page)).toHaveCount(0);
    });
});
