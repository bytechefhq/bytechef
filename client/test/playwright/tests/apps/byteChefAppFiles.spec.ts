import {type FrameLocator, type Page, type Request, expect} from '@playwright/test';
import {randomBytes} from 'crypto';
import {readFileSync, writeFileSync} from 'fs';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    FILES_ADDRESS,
    type FileAppProps,
    type TestFileI,
    UPLOADS_ADDRESS,
    addFileRow,
    chooseThroughWindow,
    clickButton,
    createFileApp,
    createPhoto,
    getBox,
    getField,
    readFile,
} from '../../utils/appFileUtils';
import {deleteAppIcon, getDataTableRows, uploadAppIcon} from '../../utils/appUtils';
import {countFileReads} from '../../utils/countFileReads';
import {
    PLACE_TEXTS,
    createDetailedPng,
    createJpeg,
    createMovingWebp,
    createPlainPng,
    createTransparentPng,
    hasPlace,
    readDrawing,
    readJpeg,
    readPixels,
    withPlace,
} from '../../utils/pictureFiles';
import {internalApi} from '../../utils/rbacUtils';
import {type FileTracesI, recordFileTraces} from '../../utils/recordFileTraces';

const test = mergeTests(loginTest(), byteChefAppTest).extend<{fileTraces: FileTracesI}>({
    fileTraces: [
        async ({authenticatedPage}, use) => {
            const fileTraces = await recordFileTraces(authenticatedPage.context());

            await use(fileTraces);

            fileTraces.expectOnlyAllowedAddresses();

            expect(fileTraces.workerMessages.filter(({hasBytes}) => hasBytes)).toEqual([]);
        },
        {auto: true},
    ],
});

const AFTER_EARLY_TIME = 800;
const BUSY_TEXT = /^(Getting ready\u2026|Uploading \d+%)$/;
const GUARD_TIME = 500;
const ICON_ADDRESS = /\/bytechef-app-instances\/\d+\/icon$/;
const ICON_PIXELS_ABOVE_LIMIT = {height: 4000, width: 4001};
const ICON_SIZE = {height: 60, width: 120};
const MEGABYTE = 1024 * 1024;
const MAXIMUM_ICON_BYTES = 256 * 1024;
const MAXIMUM_DRAWING_BYTES = 64 * MEGABYTE;
const MAXIMUM_PICTURE_READS = 3;
const LONG_LABEL = 'x'.repeat(200);
const NARROW_SIZE = {height: 640, width: 320};
const PHONE_SIZE = {height: 700, width: 375};
const PICTURE_ROWS = 60;
const READ_TIME = 150;
const RETRY_SECONDS = 3;
const SMALL_SIZE = {height: 400, width: 800};
const TURNED_RIGHT_EXIF = Buffer.from(
    'ffe1002245786966000049492a0008000000010012010300010000000600000000000000',
    'hex'
);
const UPLOAD_ANSWER = JSON.stringify({
    isPicture: true,
    name: 'garden.jpg',
    size: 5,
    type: 'image/jpeg',
    uploadId: 'garden',
});

const turnPhotoRight = (photo: Buffer) => Buffer.concat([photo.subarray(0, 2), TURNED_RIGHT_EXIF, photo.subarray(2)]);

async function openFileApp(page: Page, props: FileAppProps, isPictures = true) {
    const uploadRequests: Request[] = [];

    page.on('request', (request) => {
        if (UPLOADS_ADDRESS.test(request.url())) {
            uploadRequests.push(request);
        }
    });

    const source = readByteChefAppSource('fileField').replace('isPictures: true', `isPictures: ${isPictures}`);

    const {instanceId, tableId} = await createFileApp(props, source);

    await openViewer(page, instanceId, true);

    const app = page.frameLocator('iframe');

    await expect(getBox(app)).toHaveText(isPictures ? 'Choose a picture' : 'Choose a file');

    return {app, tableId, uploadRequests};
}

const countMissingPicturesInView = (app: FrameLocator) =>
    app.locator('.picture').evaluateAll(
        (pictures) =>
            pictures.filter((picture) => {
                const {bottom, top} = picture.getBoundingClientRect();

                return bottom > 0 && top < window.innerHeight && !picture.querySelector('canvas');
            }).length
    );

const holdUploads = async (page: Page, {content}: TestFileI) => {
    const browserName = page.context().browser()!.browserType().name();

    let release = () => {};

    const releasePromise = new Promise<void>((resolve) => {
        release = resolve;
    });

    await page.route(UPLOADS_ADDRESS, async (route) => {
        await releasePromise;

        await route.continue(browserName === 'webkit' ? {postData: content} : {});
    });

    return () => release();
};

const getOverflow = (app: FrameLocator) =>
    app.locator('html').evaluate((element) => element.scrollWidth - element.clientWidth);

const measureDrawings = (app: FrameLocator) =>
    app
        .locator('canvas')
        .evaluateAll((drawings) =>
            (drawings as HTMLCanvasElement[]).reduce((sum, {height, width}) => sum + height * width * 4, 0)
        );

const scrollThroughPictures = async (app: FrameLocator, indexes: number[]) => {
    for (const index of indexes) {
        await app.locator('.picture').nth(index).scrollIntoViewIfNeeded();
    }
};

const readValidationMessage = (app: FrameLocator) =>
    getField(app).evaluate((input) => (input as HTMLInputElement).validationMessage);

test.describe('File fields in apps run by ByteChef', () => {
    test('a person chooses a photo through the window, and the row is saved only with the uploaded file', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, tableId, uploadRequests} = await openFileApp(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        await test.step('the field covers its box and is named once', async () => {
            await expect(getField(app)).toHaveAccessibleName('Photo Choose a picture');

            await expect(getField(app)).toHaveAccessibleDescription('Up to 10 MB');

            const boxSize = await getBox(app).boundingBox();
            const columnSize = await app.locator('#app-id-photo-hint').boundingBox();
            const fieldSize = await getField(app).boundingBox();

            expect(boxSize!.height).toBeGreaterThanOrEqual(44);

            expect(boxSize!.width).toBeCloseTo(columnSize!.width, 0);

            expect(fieldSize).toEqual(boxSize);
        });

        await test.step('the form asks for the file', async () => {
            await clickButton(app, 'Save');

            await expect(app.getByText('Sent forms: 0')).toBeVisible();
        });

        const photo = await createPhoto(page);

        const release = await holdUploads(page, photo);

        await test.step('the form waits for the upload', async () => {
            await chooseThroughWindow(page, app, photo);

            await expect(getBox(app)).toHaveText(BUSY_TEXT);

            expect(await readValidationMessage(app)).toBe('Wait until the file for "Photo" is uploaded.');

            await clickButton(app, 'Save');

            await expect(app.getByText('Sent forms: 0')).toBeVisible();
        });

        await test.step('the uploaded photo is saved in the row', async () => {
            release();

            await expect(app.getByText('Uploaded: garden \u017eaba.jpg image/jpeg true')).toBeVisible();

            await expect(app.getByText('Events: preparing sending uploaded')).toBeVisible();

            await expect(getBox(app)).toHaveText('Choose another file');

            await clickButton(app, 'Save');

            await expect(app.getByText('The request was saved')).toBeVisible();

            const [row] = await getDataTableRows(adminApi, tableId);

            expect(JSON.stringify(row.values.photo)).toContain('garden \u017eaba.jpg');

            expect(uploadRequests).toHaveLength(1);
        });
    });

    test('Cancel ends the upload', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, uploadRequests} = await openFileApp(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        await page.route(UPLOADS_ADDRESS, () => {});

        await chooseThroughWindow(page, app, await createPhoto(page));

        await expect.poll(() => uploadRequests.length).toBe(1);

        const failurePromise = page.waitForEvent('requestfailed', (request) => UPLOADS_ADDRESS.test(request.url()));

        await clickButton(app, 'Cancel');

        await failurePromise;

        await expect(getBox(app)).toHaveText('Choose a picture');

        await expect(app.getByText('Events: preparing sending canceled', {exact: true})).toBeVisible();

        await clickButton(app, 'Try again');

        await expect(app.getByText('Events: preparing sending canceled canceled', {exact: true})).toBeVisible();

        expect(uploadRequests).toHaveLength(1);
    });

    test('Try again sends the same file after a broken connection', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, uploadRequests} = await openFileApp(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        await page.route(UPLOADS_ADDRESS, (route) => route.abort('connectionreset'), {times: 1});

        await chooseThroughWindow(page, app, await createPhoto(page));

        await expect(
            app.getByText('The file was not received completely. Please try again. (can be sent again)')
        ).toBeVisible();

        await expect(getBox(app)).toHaveText('Choose a picture');

        expect(await readValidationMessage(app)).toBe(
            'The file for "Photo" was not uploaded. Try again, or click Cancel to save without it.'
        );

        await clickButton(app, 'Save');

        await expect(app.getByText('Sent forms: 0')).toBeVisible();

        await clickButton(app, 'Try again');

        await expect(app.getByText('Uploaded: garden \u017eaba.jpg image/jpeg true')).toBeVisible();

        expect(await readValidationMessage(app)).toBe('');

        expect(uploadRequests).toHaveLength(2);
    });

    for (const {content, message, name} of [
        {content: () => Buffer.alloc(0), message: 'The file is empty', name: 'an empty file'},
        {
            content: () => Buffer.concat([Buffer.from('%PDF-1.7\n'), Buffer.alloc(10 * MEGABYTE)]),
            message: 'The file is larger than 10 MB',
            name: 'a file above the limit',
        },
    ]) {
        test(`${name} is refused without a request`, async ({
            adminApi,
            authenticatedPage: page,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        }) => {
            const {app, uploadRequests} = await openFileApp(
                page,
                {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
                false
            );

            await chooseThroughWindow(page, app, {
                content: content(),
                name: 'manual.pdf',
            });

            await expect(app.getByText(`${message} (cannot be sent again)`)).toBeVisible();

            expect(await readValidationMessage(app)).toBe(
                'The file for "Photo" was not uploaded. Choose another one, or click Cancel to save without it.'
            );

            expect(uploadRequests).toEqual([]);
        });
    }

    test('keys open the window, but not right after the app moved the focus to the field', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app} = await openFileApp(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId});

        let windowCount = 0;

        page.on('filechooser', () => windowCount++);

        const goToField = async () => {
            await app.getByRole('button', {name: 'Go to the photo'}).focus();

            await page.keyboard.down('Enter');

            await expect(getField(app)).toBeFocused();
        };

        await test.step('a key that stays down', async () => {
            await goToField();

            await page.waitForTimeout(GUARD_TIME * 2);

            await page.keyboard.down('Enter');
            await page.keyboard.up('Enter');

            await page.waitForTimeout(GUARD_TIME);

            expect(windowCount).toBe(0);
        });

        await test.step('a key pressed later', async () => {
            const windowPromise = page.waitForEvent('filechooser');

            await page.keyboard.press('Space');

            await windowPromise;
        });
    });
});

test.describe('Pictures and saved files in apps run by ByteChef', () => {
    test('a turned photo is drawn upright, and only a click offers the stored file', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {instanceId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('pictures')
        );

        const content = turnPhotoRight(await createJpeg(page, SMALL_SIZE));

        await addFileRow(adminApi, instanceId, 'chair', {content, name: 'garden \u017eaba.jpg'});

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        await test.step('the photo is upright and not stretched', async () => {
            const drawing = app.locator('canvas');

            await expect(drawing).toHaveAccessibleName('Photo of chair');

            const {bottomColor, height, topColor, width} = await drawing.evaluate((element) => {
                const canvas = element as HTMLCanvasElement;

                const context = canvas.getContext('2d')!;

                const readColor = (y: number) => [...context.getImageData(canvas.width / 2, y, 1, 1).data];

                return {
                    bottomColor: readColor(canvas.height - 20),
                    height: canvas.height,
                    topColor: readColor(20),
                    width: canvas.width,
                };
            });

            expect([width, height]).toEqual([160, 320]);

            expect(topColor[0]).toBeGreaterThan(200);
            expect(topColor[2]).toBeLessThan(50);

            expect(bottomColor[0]).toBeLessThan(50);
            expect(bottomColor[2]).toBeGreaterThan(200);

            const boxSize = await app.locator('.picture').boundingBox();

            expect([boxSize!.width, boxSize!.height]).toEqual([160, 160]);
        });

        await test.step('the button gives the stored file to the bar', async () => {
            await clickButton(app, 'Save the photo of chair');

            await expect(app.getByText('Events: busy ready')).toBeVisible();

            const saveButton = page.getByRole('button', {exact: true, name: 'Save garden \u017eaba.jpg'});

            await expect(saveButton).toBeVisible();

            await page.waitForTimeout(AFTER_EARLY_TIME);

            const downloadPromise = page.waitForEvent('download');

            await clickWhenPointerArrives(saveButton);

            const download = await downloadPromise;

            expect(readFileSync(await download.path()).equals(content)).toBe(true);
        });
    });

    test('the viewer asks for at most 3 pictures of 60 rows at once while a person scrolls, also when the server is busy', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        test.setTimeout(300_000);

        const {instanceId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('pictures')
        );

        const content = await createJpeg(page, SMALL_SIZE);

        for (let index = 1; index <= PICTURE_ROWS; index++) {
            await addFileRow(adminApi, instanceId, `item ${index}`, {content, name: `${index}.jpg`});
        }

        let busyAnswers = 0;

        const getHighestReads = await countFileReads(page, FILES_ADDRESS);

        await page.route(FILES_ADDRESS, async (route) => {
            if (busyAnswers > 0) {
                busyAnswers--;

                await route.fulfill({headers: {'Retry-After': '1'}, status: 429});

                return;
            }

            await page.waitForTimeout(READ_TIME);

            await route.continue();
        });

        const indexes = Array.from({length: PICTURE_ROWS}, (_, index) => index);

        for (const busyCount of [0, 5]) {
            await test.step(`with ${busyCount} busy answers`, async () => {
                busyAnswers = busyCount;

                await openViewer(page, instanceId, true);

                const app = page.frameLocator('iframe');

                await expect(app.getByText(`Requests: ${PICTURE_ROWS}`)).toBeVisible();

                await scrollThroughPictures(app, indexes);

                await expect.poll(() => countMissingPicturesInView(app), {timeout: 60_000}).toBe(0);

                await expect(app.locator('.picture').last().locator('canvas')).toBeVisible();

                await scrollThroughPictures(app, indexes.toReversed());

                await expect.poll(() => countMissingPicturesInView(app), {timeout: 60_000}).toBe(0);

                await expect(app.locator('.picture').first().locator('canvas')).toBeVisible();

                expect(busyAnswers).toBe(0);

                const highestReads = await getHighestReads();

                expect(highestReads).toBeGreaterThan(1);
                expect(highestReads).toBeLessThanOrEqual(MAXIMUM_PICTURE_READS);
            });
        }
    });

    test('a grid of 40 large pictures leaves no picture in view empty and nothing overflows on a phone', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        test.setTimeout(180_000);

        const source = readByteChefAppSource('pictures')
            .replace('COLUMNS = 1', 'COLUMNS = 4')
            .replace('COPIES = 1', 'COPIES = 10')
            .replace("'medium'", "'large'");

        const {instanceId} = await createFileApp({adminApi, cleanUpAfterwards, createByteChefApp, workspaceId}, source);

        const content = await createJpeg(page, SMALL_SIZE);

        for (let index = 1; index <= 4; index++) {
            await addFileRow(adminApi, instanceId, `item ${index}`, {content, name: `${index}.jpg`});
        }

        let body: Buffer;

        await page.route(FILES_ADDRESS, (route) => route.fulfill({body, contentType: 'application/octet-stream'}));

        const app = page.frameLocator('iframe');

        for (const [width, height] of [
            [1600, 1600],
            [1600, 1200],
        ]) {
            await test.step(`${width} x ${height}`, async () => {
                body = await createJpeg(page, {height, width});

                await openViewer(page, instanceId, true);

                await expect(app.getByText('Requests: 40')).toBeVisible();

                for (const index of [0, 4, 8, 12, 16, 20, 24, 28, 32, 36, 39, 20, 0]) {
                    await scrollThroughPictures(app, [index]);

                    await expect.poll(() => countMissingPicturesInView(app), {timeout: 30_000}).toBe(0);

                    expect(await measureDrawings(app)).toBeLessThanOrEqual(MAXIMUM_DRAWING_BYTES);
                }
            });
        }

        await test.step('a large picture shrinks in a row of a phone', async () => {
            await page.setViewportSize(PHONE_SIZE);

            const overflow = await app
                .locator('section')
                .first()
                .evaluate((section) => {
                    section.style.display = 'flex';
                    section.style.width = '343px';

                    return section.scrollWidth - section.clientWidth;
                });

            expect(overflow).toBe(0);
        });
    });
});

test.describe('The icon of an app run by ByteChef', () => {
    const expectPageToWork = async (app: FrameLocator) => {
        await expect(app.getByRole('img', {name: 'Photo of chair'})).toBeVisible();

        await clickButton(app, 'Save the photo of chair');

        await expect(app.getByText('Events: busy ready')).toBeVisible();

        await expect(app.getByRole('alert')).toHaveCount(0);
    };

    const measureTitleStart = (app: FrameLocator) =>
        app.getByRole('heading', {level: 1}).evaluate((title) => {
            const range = document.createRange();

            range.selectNode(title.lastChild!);

            return range.getBoundingClientRect().left - title.getBoundingClientRect().left;
        });

    const measureIconPlaces = (app: FrameLocator) =>
        app.getByRole('heading', {level: 1}).evaluate((title) => {
            const range = document.createRange();

            range.selectNode(title.lastChild!);

            return [title.querySelector('.icon')!, range, title, title.nextElementSibling!].map((part) => {
                const {height, width, x, y} = part.getBoundingClientRect();

                return {height, width, x, y};
            });
        });

    const openIconApp = async (page: Page, props: FileAppProps, source = readByteChefAppSource('pictures')) => {
        const iconAnswers: number[] = [];

        page.on('response', (response) => {
            if (ICON_ADDRESS.test(response.url())) {
                iconAnswers.push(response.status());
            }
        });

        const {appId, instanceId, projectId} = await createFileApp(props, source);

        await addFileRow(props.adminApi, instanceId, 'chair', {
            content: await createJpeg(page, ICON_SIZE),
            name: 'chair.jpg',
        });

        const app = page.frameLocator('iframe');

        const open = async () => {
            iconAnswers.length = 0;

            await openViewer(page, instanceId, true);

            await expect(app.getByRole('heading', {name: 'Requests: 1'})).toBeVisible();
        };

        return {app, appId, iconAnswers, open, projectId};
    };

    test('stands in the title only when the app has one, and a new one is seen when the app is opened again', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, appId, iconAnswers, open} = await openIconApp(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const drawings = app.locator('.icon canvas');

        const readIconColors = async () => {
            const {colors} = await readDrawing(drawings.first(), [
                [0.2, 0.5],
                [0.8, 0.5],
            ]);

            return colors;
        };

        await test.step('without an icon nothing is asked for and no gap is left', async () => {
            await open();

            await clickButton(app, 'Show the large icon');

            await expectPageToWork(app);

            await expect(app.locator('.icon')).toHaveCount(0);

            expect(await measureTitleStart(app)).toBeCloseTo(0, 0);

            expect(iconAnswers).toEqual([]);
        });

        await test.step('an uploaded icon is drawn, and a second one needs no other request', async () => {
            await uploadAppIcon(adminApi, appId, await createJpeg(page, ICON_SIZE));

            await open();

            await expect(drawings).toHaveCount(1);

            await clickButton(app, 'Show the large icon');

            await expect(drawings).toHaveCount(2);

            const [leftColor, rightColor] = await readIconColors();

            expect(leftColor[0]).toBeGreaterThan(200);
            expect(rightColor[2]).toBeGreaterThan(200);

            const boxes = await app
                .locator('.icon')
                .evaluateAll((icons) => icons.map((icon) => (icon as HTMLElement).offsetWidth));

            expect(boxes).toEqual([32, 128]);

            expect(await measureTitleStart(app)).toBeGreaterThanOrEqual(32);

            await expect(app.getByRole('img')).toHaveCount(1);

            await expectPageToWork(app);

            expect(iconAnswers).toEqual([200]);
        });

        await test.step('the new icon replaces the old one', async () => {
            await uploadAppIcon(adminApi, appId, await createTransparentPng(page, ICON_SIZE));

            await open();

            await expect(drawings).toHaveCount(1);

            const [leftColor, rightColor] = await readIconColors();

            expect(leftColor).toEqual([255, 0, 0, 255]);
            expect(rightColor[3]).toBe(0);

            expect(iconAnswers).toEqual([200]);
        });
    });

    for (const {answer, drawingCount, name, showsIcon} of [
        {answer: 200, drawingCount: 2, name: 'an icon that the page showed already stays', showsIcon: true},
        {answer: 404, drawingCount: 0, name: 'an icon that the page shows later stays empty', showsIcon: false},
    ]) {
        test(`${name} after the icon was removed`, async ({
            adminApi,
            authenticatedPage: page,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        }) => {
            const {app, appId, iconAnswers, open} = await openIconApp(
                page,
                {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
                readByteChefAppSource('pictures').replace('SHOWS_ICON = true', `SHOWS_ICON = ${showsIcon}`)
            );

            const drawings = app.locator('.icon canvas');

            await uploadAppIcon(adminApi, appId, await createJpeg(page, ICON_SIZE));

            await open();

            await expect(drawings).toHaveCount(showsIcon ? 1 : 0);

            await deleteAppIcon(adminApi, appId);

            await clickButton(app, 'Show the large icon');

            await expect.poll(() => iconAnswers).toEqual([answer]);

            await expect(app.locator('.icon-large')).toHaveCount(1);

            await expectPageToWork(app);

            await expect(drawings).toHaveCount(drawingCount);

            await open();

            await clickButton(app, 'Show the large icon');

            await expectPageToWork(app);

            await expect(app.locator('.icon')).toHaveCount(0);

            expect(iconAnswers).toEqual([]);
        });
    }

    test('an icon with too many pixels is not drawn, and the page works', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, appId, iconAnswers, open} = await openIconApp(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const icon = createPlainPng(ICON_PIXELS_ABOVE_LIMIT);

        expect(icon.length).toBeLessThan(MAXIMUM_ICON_BYTES);

        await uploadAppIcon(adminApi, appId, icon);

        await open();

        await expect.poll(() => iconAnswers).toEqual([200]);

        await clickButton(app, 'Show the large icon');

        await expectPageToWork(app);

        await expect(app.locator('.icon')).toHaveText(['', '']);

        await expect(app.locator('.icon canvas')).toHaveCount(0);

        expect(iconAnswers).toEqual([200]);
    });

    for (const {answer, drawingCount} of [
        {answer: 200, drawingCount: 1},
        {answer: 404, drawingCount: 0},
    ]) {
        test(`the icon keeps its place, and the title does not move after a ${answer}`, async ({
            adminApi,
            authenticatedPage: page,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        }) => {
            const {app, appId, iconAnswers, open} = await openIconApp(page, {
                adminApi,
                cleanUpAfterwards,
                createByteChefApp,
                workspaceId,
            });

            await uploadAppIcon(adminApi, appId, await createJpeg(page, ICON_SIZE));

            let release = () => {};

            const releasePromise = new Promise<void>((resolve) => {
                release = resolve;
            });

            const requestPromise = page.waitForRequest(ICON_ADDRESS);

            await page.route(ICON_ADDRESS, async (route) => {
                await releasePromise;

                await route.continue();
            });

            await open();

            await requestPromise;

            await expectPageToWork(app);

            const drawings = app.locator('.icon canvas');

            await expect(drawings).toHaveCount(0);

            const places = await measureIconPlaces(app);

            expect(places[0]).toMatchObject({height: 32, width: 32});
            expect(places[1].x).toBeGreaterThanOrEqual(places[0].x + 32);

            if (answer === 404) {
                await deleteAppIcon(adminApi, appId);
            }

            release();

            await expect.poll(() => iconAnswers).toEqual([answer]);

            await expect(drawings).toHaveCount(drawingCount);

            await page.waitForTimeout(AFTER_EARLY_TIME);

            await expect(drawings).toHaveCount(drawingCount);

            expect(await measureIconPlaces(app)).toEqual(places);
        });
    }

    test('a photo chosen in the dialog of the app is stored upright and without its place', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, appId, open, projectId} = await openIconApp(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const saveIcon = async ({content, name}: TestFileI) => {
            await page.goto(`/automation/projects/${projectId}/apps/${appId}`);

            await page.getByRole('button', {name: 'App actions'}).click();

            await page.getByRole('menuitem', {name: 'Edit'}).click();

            const dialog = page.getByRole('dialog', {name: 'Edit App'});

            const filePath = test.info().outputPath(name);

            writeFileSync(filePath, content);

            await dialog.getByLabel('Icon file').setInputFiles(filePath);

            await expect(dialog.getByRole('img', {name: 'Selected icon'})).toBeVisible();

            await dialog.getByRole('button', {name: 'Save'}).click();

            await expect(dialog).toBeHidden();

            const response = await adminApi.get(`/api/automation/internal/apps/${appId}/icon`);

            expect(response.status()).toBe(200);

            return response.body();
        };

        await test.step('a turned photo with a place', async () => {
            const photo = withPlace(await createJpeg(page, {height: 800, width: 1200}));

            expect(hasPlace(readJpeg(photo)), 'the chosen photo has a place').toBe(true);

            const icon = await saveIcon({content: photo, name: 'garden.jpg'});

            const storedIcon = readJpeg(icon);

            expect(hasPlace(storedIcon)).toBe(false);

            for (const text of PLACE_TEXTS) {
                expect(photo.includes(text), `the chosen photo has the text ${text}`).toBe(true);
                expect(icon.includes(text), `the stored icon has the text ${text}`).toBe(false);
            }

            expect(storedIcon).toMatchObject({height: 512, width: 341});

            await open();

            const drawing = app.locator('.icon canvas');

            await expect(drawing).toBeVisible();

            const points: [number, number][] = [
                [0.5, 0.1],
                [0.5, 0.9],
            ];

            for (const {colors} of [await readPixels(page, icon, points), await readDrawing(drawing, points)]) {
                const [topColor, bottomColor] = colors;

                expect(topColor[0]).toBeGreaterThan(200);
                expect(topColor[2]).toBeLessThan(50);

                expect(bottomColor[0]).toBeLessThan(50);
                expect(bottomColor[2]).toBeGreaterThan(200);
            }
        });

        await test.step('a see-through logo', async () => {
            const icon = await saveIcon({
                content: await createTransparentPng(page, {height: 800, width: 1200}),
                name: 'logo.png',
            });

            const {
                colors: [leftColor, rightColor],
                height,
                width,
            } = await readPixels(page, icon, [
                [0.1, 0.5],
                [0.9, 0.5],
            ]);

            expect(width).toBe(512);

            expect(Math.abs(height - 341)).toBeLessThanOrEqual(1);

            expect(leftColor).toEqual([255, 0, 0, 255]);
            expect(rightColor[3]).toBe(0);
        });

        await test.step('a picture with so much detail that 512 pixels are too large', async () => {
            const icon = await saveIcon({
                content: createDetailedPng({height: 600, width: 800}),
                name: 'carpet.png',
            });

            expect(icon.length).toBeLessThanOrEqual(MAXIMUM_ICON_BYTES);

            expect(await readPixels(page, icon, [])).toEqual({colors: [], height: 192, width: 256});
        });
    });
});

test.describe('The blocks for files in apps run by ByteChef', () => {
    const openBlocks = async (page: Page, props: FileAppProps) => {
        const {instanceId, tableId} = await createFileApp(props, readByteChefAppSource('files'));

        const app = page.frameLocator('iframe');

        const open = async () => {
            await openViewer(page, instanceId, true);

            await expect(app.getByLabel('Item')).toBeVisible();
        };

        await open();

        const readPhotos = async () =>
            (await getDataTableRows(props.adminApi, tableId)).map(({values}) => JSON.stringify(values.photo ?? null));

        return {app, open, readPhotos};
    };

    test('a person saves a photo with the form and a plain button, replaces it and clears it', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        test.setTimeout(180_000);

        const {app, open, readPhotos} = await openBlocks(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const photo = await createPhoto(page);

        await test.step('the form', async () => {
            const release = await holdUploads(page, photo);

            await app.getByLabel('Item').fill('chair');

            await chooseThroughWindow(page, app, photo);

            await expect(app.getByText(`Uploading ${photo.name}`)).toBeVisible();

            await clickButton(app, 'Save');

            expect(await readValidationMessage(app)).toBe('Wait until the file for "Photo" is uploaded.');

            release();

            await expect(app.getByRole('button', {name: 'Remove'})).toBeVisible();

            await clickButton(app, 'Save');

            await expect(app.getByText('The chair was saved')).toBeVisible();

            await expect(getBox(app)).toHaveText('Choose a picture');

            await expect(app.getByRole('img', {name: 'Photo of chair'}).and(app.locator('canvas'))).toBeVisible();
        });

        await test.step('a plain button waits for the upload', async () => {
            await open();

            const release = await holdUploads(page, photo);

            await app.getByLabel('Item').fill('desk');

            await chooseThroughWindow(page, app, photo);

            await expect(app.getByText(`Uploading ${photo.name}`)).toBeVisible();

            await clickButton(app, 'Save without the form');

            await expect(app.locator('p[role=status]')).toHaveText('Wait until the file for "Photo" is uploaded.');

            expect(await readPhotos()).toHaveLength(1);

            release();

            await expect(app.getByRole('button', {name: 'Remove'})).toBeVisible();

            await clickButton(app, 'Save without the form');

            await expect(app.getByText('The desk was saved')).toBeVisible();

            expect(await readPhotos()).toEqual([
                expect.stringContaining(photo.name),
                expect.stringContaining(photo.name),
            ]);
        });

        await test.step('another photo replaces the saved one', async () => {
            await open();

            await clickButton(app, 'Change desk');

            const changedField = app.getByLabel(/^New photo/);

            await chooseThroughWindow(page, app, {...photo, name: 'second.jpg'}, () =>
                clickWhenPointerArrives(changedField)
            );

            await expect(app.getByText(/^second\.jpg, /)).toBeVisible();

            await clickButton(app, 'Save the change');

            await expect(app.getByText('The change was saved')).toBeVisible();

            await expect.poll(async () => (await readPhotos()).join()).toContain('second.jpg');

            await expect(app.getByRole('img', {name: 'Photo of desk'}).and(app.locator('canvas'))).toBeVisible();
        });

        await test.step('Remove clears the cell', async () => {
            await clickButton(app, 'Change desk');

            await clickButton(app, 'Remove');

            await expect(app.getByLabel(/^New photo/)).toBeFocused();

            await clickButton(app, 'Save the change');

            await expect(app.getByRole('button', {name: 'Save the photo of desk'})).toHaveCount(0);

            expect((await readPhotos()).filter((value) => value !== 'null')).toHaveLength(1);
        });
    });

    test('Cancel is within reach right after Save was pressed during the upload', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, readPhotos} = await openBlocks(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const photo = await createPhoto(page);

        await holdUploads(page, photo);

        await app.getByLabel('Item').fill('chair');

        await chooseThroughWindow(page, app, photo);

        await expect(app.getByText('Wait until the file for "Photo" is uploaded.')).toBeVisible();

        await clickButton(app, 'Save');

        await expect(getField(app)).toBeFocused();

        await clickButton(app, 'Cancel');

        await expect(getBox(app)).toHaveText('Choose a picture');

        await expect(app.getByRole('button', {name: 'Cancel'})).toHaveCount(0);

        expect(await readPhotos()).toEqual([]);
    });

    for (const {name, operations} of [
        {name: 'an app that reads the column', operations: ['READ', 'CREATE', 'UPDATE']},
        {name: 'an app that cannot read the column', operations: ['CREATE', 'UPDATE']},
    ]) {
        test(`${name} saves a form that stays open again and again`, async ({
            adminApi,
            authenticatedPage: page,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        }) => {
            const {instanceId, tableId} = await createFileApp(
                {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
                readByteChefAppSource('openFileForm'),
                {operations}
            );

            await openViewer(page, instanceId, true);

            const app = page.frameLocator('iframe');

            const message = app.locator('p[role=status]');

            let saveCount = 0;

            const save = async (button: string, text: string) => {
                await clickButton(app, button);

                await expect(message).toHaveText(`${++saveCount}: ${text}`);
            };

            const readRow = async () => {
                const [{values}] = await getDataTableRows(adminApi, tableId);

                return {item: values.item, photo: JSON.stringify(values.photo ?? null)};
            };

            const photo = await createPhoto(page);

            await chooseThroughWindow(page, app, photo);

            await expect(app.getByRole('button', {name: 'Remove'})).toBeVisible();

            await save('Insert', 'Inserted');

            const {photo: insertedPhoto} = await readRow();

            expect(insertedPhoto).toContain(photo.name);

            await save('Update', 'Updated');
            await save('Update the photo', 'Updated the photo');

            expect(await readRow()).toEqual({item: 'second', photo: insertedPhoto});

            await chooseThroughWindow(page, app, {...photo, name: 'second.jpg'});

            await expect(app.getByText(/^second\.jpg, /)).toBeVisible();

            await save('Update', 'Updated');

            const {photo: updatedPhoto} = await readRow();

            expect(updatedPhoto).toContain('second.jpg');

            await save('Update the photo', 'Updated the photo');
            await save('Update', 'Updated');

            expect(await readRow()).toEqual({item: 'second', photo: updatedPhoto});

            await save('Clear the photo', 'Cleared');
            await save('Update', 'The file is no longer there. Please choose it again.');

            expect(await readRow()).toEqual({item: 'second', photo: 'null'});
        });
    }

    test('a form that shows another row stops the upload and says so', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {instanceId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('openFileForm')
        );

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        const photo = await createPhoto(page);

        const stoppedText = app.getByText(
            `The upload of "${photo.name}" was stopped because the form changed. Choose the file again if you still need it.`
        );

        const release = await holdUploads(page, photo);

        await chooseThroughWindow(page, app, photo);

        await expect(app.getByText(`Uploading ${photo.name}`)).toBeVisible();

        await clickButton(app, 'Show another row');

        await expect(stoppedText).toBeVisible();
        await expect(app.getByRole('button', {name: 'Cancel'})).toHaveCount(0);

        expect(await readValidationMessage(app)).toBe('');

        release();

        await chooseThroughWindow(page, app, photo);

        await expect(app.getByText(new RegExp(`^${photo.name}, `))).toBeVisible();
        await expect(stoppedText).toHaveCount(0);
    });

    test('a form that waits for a disabled field focuses its group, and a hidden field is reported', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {instanceId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('openFileForm')
        );

        const reports: string[] = [];

        await page.exposeFunction('receiveReport', (message: string) => reports.push(message));

        await page.addInitScript(() => {
            window.addEventListener('message', ({data}) => {
                if (data?.kind === 'renderError') {
                    (window as unknown as {receiveReport: (message: string) => void}).receiveReport(data.message);
                }
            });
        });

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        const group = app.getByRole('group', {name: 'Photo'});

        const photo = await createPhoto(page);

        await holdUploads(page, photo);

        await chooseThroughWindow(page, app, photo);

        await expect(group).toHaveAccessibleDescription('Wait until the file for "Photo" is uploaded.');

        await clickButton(app, 'Disable');

        await expect(getField(app)).toBeDisabled();

        await clickButton(app, 'Insert');

        await expect(group).toBeFocused();

        expect(reports).toEqual([]);

        await clickButton(app, 'Hide');

        await expect(group).toBeHidden();

        await clickButton(app, 'Insert');
        await clickButton(app, 'Insert');

        await expect
            .poll(() => reports)
            .toEqual(['The form waits for the file of a file field that is hidden or disabled.']);

        await expect(app.locator('p[role=status]')).toHaveText('No message');
    });

    test('Cancel in a disabled field gives the focus to its group', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {instanceId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('openFileForm')
        );

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        const photo = await createPhoto(page);

        await holdUploads(page, photo);

        await chooseThroughWindow(page, app, photo);

        await clickButton(app, 'Disable');

        await expect(getField(app)).toBeDisabled();

        await clickButton(app, 'Cancel');

        await expect(app.getByRole('group', {name: 'Photo'})).toBeFocused();
    });

    test('a long label without spaces scrolls nothing sideways on a narrow screen', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {instanceId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('openFileForm').replace("LABEL = 'Photo'", `LABEL = '${LONG_LABEL}'`)
        );

        await page.setViewportSize(NARROW_SIZE);

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        await page.route(UPLOADS_ADDRESS, (route) => route.abort('connectionreset'));

        await expect(app.getByText(LONG_LABEL)).toBeVisible();

        expect(await getOverflow(app)).toBeLessThanOrEqual(0);

        await chooseThroughWindow(page, app, await createPhoto(page));

        await expect(app.getByText(`The file for "${LONG_LABEL}" was not uploaded.`)).toBeVisible();

        expect(await getOverflow(app)).toBeLessThanOrEqual(0);
    });

    test('the keyboard alone saves a photo', async ({
        adminApi,
        authenticatedPage: page,
        browserName,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app} = await openBlocks(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId});

        const tabKey = browserName === 'webkit' ? 'Alt+Tab' : 'Tab';

        const photo = await createPhoto(page);

        const release = await holdUploads(page, photo);

        await clickWhenPointerArrives(app.getByLabel('Item'));

        await page.keyboard.type('lamp');
        await page.keyboard.press(tabKey);

        await expect(getField(app)).toBeFocused();

        await page.waitForTimeout(AFTER_EARLY_TIME);

        await chooseThroughWindow(page, app, photo, () => page.keyboard.press('Space'));

        await expect(app.getByRole('button', {name: 'Cancel'})).toBeVisible();

        await expect(getField(app)).toBeFocused();

        await page.keyboard.press(tabKey);

        await expect(app.getByRole('button', {name: 'Cancel'})).toBeFocused();

        release();

        await expect(getField(app)).toBeFocused();

        await page.keyboard.press(tabKey);

        await expect(app.getByRole('button', {name: 'Remove'})).toBeFocused();

        await page.keyboard.press(tabKey);

        await expect(app.getByRole('button', {exact: true, name: 'Save'})).toBeFocused();

        await page.keyboard.press('Enter');

        await expect(app.getByText('The lamp was saved')).toBeVisible();
    });

    test('a long name scrolls nothing sideways on a narrow phone with touch', async ({
        adminApi,
        authenticatedPage,
        browser,
        browserName,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const context = await browser.newContext({
            baseURL: test.info().project.use.baseURL,
            hasTouch: true,
            isMobile: browserName === 'firefox' ? undefined : true,
            storageState: await authenticatedPage.context().storageState(),
            viewport: NARROW_SIZE,
        });

        try {
            const page = await context.newPage();

            const {app} = await openBlocks(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId});

            const isTouched = await app.locator('body').evaluate(() => matchMedia('(pointer: coarse)').matches);

            await expect(app.getByLabel('Item')).toHaveCSS('font-size', isTouched ? '16px' : '14px');
            await expect(app.getByRole('button', {name: 'Save without the form'})).toHaveCSS(
                'color',
                'rgb(31, 35, 40)'
            );

            if (browserName !== 'firefox') {
                expect(isTouched).toBe(true);
            }

            const photo = {...(await createPhoto(page)), name: `${'garden'.repeat(30)}.jpg`};

            const release = await holdUploads(page, photo);

            await app.getByLabel('Item').fill('chair');

            await page.waitForTimeout(AFTER_EARLY_TIME);

            await chooseThroughWindow(page, app, photo, () => getField(app).tap());

            await expect(app.getByText(photo.name)).toBeVisible();

            expect(await getOverflow(app)).toBeLessThanOrEqual(0);

            for (const name of ['Cancel', 'Save']) {
                const size = await app.getByRole('button', {exact: true, name}).boundingBox();

                expect(size!.x + size!.width).toBeLessThanOrEqual(NARROW_SIZE.width);
            }

            release();

            await expect(app.getByRole('button', {name: 'Remove'})).toBeVisible();

            expect(await getOverflow(app)).toBeLessThanOrEqual(0);

            await app.getByRole('button', {exact: true, name: 'Save'}).tap();

            await expect(app.getByText('The chair was saved')).toBeVisible();

            await expect(app.getByRole('img', {name: 'Photo of chair'}).and(app.locator('canvas'))).toBeVisible();

            expect(await getOverflow(app)).toBeLessThanOrEqual(0);
        } finally {
            await context.close();
        }
    });

    test('a stored file above 5 MB is saved with equal bytes, can be canceled and gets a safe name', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        test.setTimeout(180_000);

        const {instanceId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('files')
        );

        const content = Buffer.concat([Buffer.from('%PDF-1.7\n'), randomBytes(6 * MEGABYTE)]);

        await addFileRow(adminApi, instanceId, 'chair', {content, name: 'manual.pdf\u202egnp.exe'});

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        const button = app.getByRole('button', {name: 'Save the photo of chair'});

        await expect(app.locator('.picture')).toHaveText('Photo of chair');

        await test.step('Cancel ends the load and frees the button', async () => {
            await page.route(FILES_ADDRESS, () => {}, {times: 1});

            await clickWhenPointerArrives(button);

            await expect(button).toHaveAttribute('aria-busy', 'true');

            await expect(page.getByText('Getting the file\u2026').first()).toBeVisible();

            await page.waitForTimeout(AFTER_EARLY_TIME);

            const failurePromise = page.waitForEvent('requestfailed', (request) => FILES_ADDRESS.test(request.url()));

            await clickWhenPointerArrives(page.getByRole('button', {exact: true, name: 'Cancel'}));

            await failurePromise;

            await expect(button).not.toHaveAttribute('aria-busy');

            await expect(app.getByRole('alert')).toHaveCount(0);
        });

        await test.step('the next click offers the whole file', async () => {
            await clickWhenPointerArrives(button);

            const saveButton = page.getByRole('button', {name: /^Save manual/});

            await expect(saveButton).toBeVisible();

            await expect(button).not.toHaveAttribute('aria-busy');

            await page.waitForTimeout(AFTER_EARLY_TIME);

            const downloadPromise = page.waitForEvent('download');

            await clickWhenPointerArrives(saveButton);

            const download = await downloadPromise;

            expect(download.suggestedFilename()).toBe('manual.pdfgnp.exe');

            expect(readFileSync(await download.path()).equals(content)).toBe(true);
        });
    });
});

test.describe('Photos and other files that a person gives to an app', () => {
    const openForm = async (page: Page, props: FileAppProps, isPictures = true) => {
        const {instanceId, tableId} = await createFileApp(
            props,
            readByteChefAppSource('openFileForm').replace(
                'label={LABEL}',
                isPictures ? 'label={LABEL} pictures' : 'label={LABEL}'
            )
        );

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        await expect(getBox(app)).toHaveText(isPictures ? 'Choose a picture' : 'Choose a file');

        const save = async (file: TestFileI) => {
            await chooseThroughWindow(page, app, file);

            await expect(app.getByRole('button', {name: 'Remove'})).toBeVisible({timeout: 60_000});

            await clickButton(app, 'Insert');

            await expect(app.locator('p[role=status]')).toHaveText('1: Inserted');

            const [{id, values}] = await getDataTableRows(props.adminApi, tableId);

            return {content: await readFile(props.adminApi, instanceId, id), description: JSON.stringify(values.photo)};
        };

        return {app, save};
    };

    for (const size of [
        {height: 3000, width: 4000},
        {height: 6048, width: 8064},
    ]) {
        test(`a photo of ${size.width} x ${size.height} pixels is stored with 2,048 pixels`, async ({
            adminApi,
            authenticatedPage: page,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        }) => {
            test.setTimeout(180_000);

            const {save} = await openForm(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId});

            const {content} = await save({content: await createJpeg(page, size), name: 'large.jpg'});

            const {height, width} = readJpeg(content);

            expect(width).toBe(2048);

            expect(Math.abs(height - 1536)).toBeLessThanOrEqual(1);
        });
    }

    test('a turned photo with a place is stored upright and without the place', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const photo = withPlace(await createJpeg(page, SMALL_SIZE));

        expect(hasPlace(readJpeg(photo)), 'the chosen photo has a place').toBe(true);

        const {save} = await openForm(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId});

        const {content} = await save({content: photo, name: 'garden.jpg'});

        const storedPhoto = readJpeg(content);

        expect(hasPlace(storedPhoto)).toBe(false);

        for (const text of PLACE_TEXTS) {
            expect(photo.includes(text), `the chosen photo has the text ${text}`).toBe(true);
            expect(content.includes(text), `the stored photo has the text ${text}`).toBe(false);
        }

        const {
            colors: [topColor, bottomColor],
            height,
            width,
        } = await readPixels(page, content, [
            [0.5, 0.1],
            [0.5, 0.9],
        ]);

        expect([width, height]).toEqual([SMALL_SIZE.height, SMALL_SIZE.width]);

        expect(topColor[0]).toBeGreaterThan(200);
        expect(topColor[2]).toBeLessThan(50);

        expect(bottomColor[0]).toBeLessThan(50);
        expect(bottomColor[2]).toBeGreaterThan(200);
    });

    test('a PNG keeps its transparent part', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {save} = await openForm(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId});

        const {content, description} = await save({
            content: await createTransparentPng(page, SMALL_SIZE),
            name: 'logo.png',
        });

        expect(description).toContain('image/png');

        const {
            colors: [leftColor, rightColor],
        } = await readPixels(page, content, [
            [0.1, 0.5],
            [0.9, 0.5],
        ]);

        expect(leftColor).toEqual([255, 0, 0, 255]);
        expect(rightColor[3]).toBe(0);
    });

    test('a moving WebP is stored as a still picture', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {save} = await openForm(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId});

        const {content, description} = await save({content: createMovingWebp(), name: 'moving.webp'});

        expect(description).toMatch(/moving\.(jpg|png)/);
        expect(description).toMatch(/image\/(jpeg|png)/);

        expect(content.includes('ANMF')).toBe(false);

        const {height, width} = await readPixels(page, content, []);

        expect([width, height]).toEqual([3, 2]);
    });

    for (const {content, message, name} of [
        {
            content: Buffer.concat([Buffer.from('\0\0\0\x18ftypheic\0\0\0\0mif1heic'), Buffer.alloc(200)]),
            message:
                "This photo format (HEIC) can't be used here. Choose the photo from your photo library, or a JPEG or PNG picture.",
            name: 'photo.heic',
        },
        {
            content: Buffer.from('R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==', 'base64'),
            message: 'Please choose a JPEG or PNG picture',
            name: 'moving.gif',
        },
        {content: Buffer.from('%PDF-1.7\n'), message: 'Please choose a JPEG or PNG picture', name: 'manual.pdf'},
    ]) {
        test(`${name} is refused by a field for pictures without a request`, async ({
            adminApi,
            authenticatedPage: page,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        }) => {
            const {app, uploadRequests} = await openFileApp(page, {
                adminApi,
                cleanUpAfterwards,
                createByteChefApp,
                workspaceId,
            });

            await chooseThroughWindow(page, app, {content, name});

            await expect(app.getByText(`${message} (cannot be sent again)`)).toBeVisible();

            expect(uploadRequests).toEqual([]);
        });
    }

    test('a PDF is stored as it is by a field for all files', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {save} = await openForm(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId}, false);

        const manual = Buffer.concat([Buffer.from('%PDF-1.7\n'), randomBytes(MEGABYTE)]);

        const {content, description} = await save({content: manual, name: 'manual.pdf'});

        expect(content.equals(manual)).toBe(true);
        expect(description).toContain('manual.pdf');
    });
});

test.describe('Trouble while an app of ByteChef uploads a file', () => {
    test('a file that the server did not receive in time can be sent again', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, uploadRequests} = await openFileApp(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        await page.route(UPLOADS_ADDRESS, (route) => route.fulfill({status: 408}), {times: 1});

        await chooseThroughWindow(page, app, await createPhoto(page));

        await expect(
            app.getByText('The file was not received completely. Please try again. (can be sent again)')
        ).toBeVisible();

        await clickButton(app, 'Try again');

        await expect(app.getByText(/^Uploaded: garden/)).toBeVisible();

        expect(uploadRequests).toHaveLength(2);
    });

    test('a busy server gets the file again after the time it asked for', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app} = await openFileApp(page, {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId});

        const sendTimes: number[] = [];

        await page.route(UPLOADS_ADDRESS, async (route) => {
            sendTimes.push(Date.now());

            if (sendTimes.length === 1) {
                await route.fulfill({headers: {'Retry-After': String(RETRY_SECONDS)}, status: 429});
            } else {
                await route.fulfill({body: UPLOAD_ANSWER, contentType: 'application/json', status: 201});
            }
        });

        await chooseThroughWindow(page, app, await createPhoto(page));

        await expect(app.getByText('Uploaded: garden.jpg image/jpeg true')).toBeVisible();

        await expect(app.getByText('Events: preparing sending uploaded', {exact: true})).toBeVisible();

        expect(sendTimes).toHaveLength(2);

        expect(sendTimes[1] - sendTimes[0]).toBeGreaterThanOrEqual(RETRY_SECONDS * 1000);
    });

    test('an upload ends when the field, the app or the page goes away', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {instanceId, tableId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('openFileForm').replace(
                "<div style={{display: isHidden ? 'none' : 'block'}}>",
                '<div key={String(isHidden)}>'
            )
        );

        const app = page.frameLocator('iframe');
        const photo = await createPhoto(page);

        await page.route(UPLOADS_ADDRESS, () => {});

        const leave = async (action: () => Promise<unknown>) => {
            const startPromise = page.waitForRequest(UPLOADS_ADDRESS);

            await chooseThroughWindow(page, app, photo);

            await startPromise;

            const endPromise = page.waitForEvent('requestfailed', (request) => UPLOADS_ADDRESS.test(request.url()));

            await action();

            await endPromise;
        };

        await openViewer(page, instanceId, true);

        await test.step('the field', async () => {
            await leave(() => clickButton(app, 'Hide'));

            await expect(getBox(app)).toHaveText('Choose a file');

            await clickButton(app, 'Insert');

            await expect(app.locator('p[role=status]')).toHaveText('1: Inserted');
        });

        await test.step('the app', async () => {
            await openViewer(page, instanceId, true);

            await leave(() => page.getByRole('button', {name: 'Stop'}).click());

            await expect(page.locator('iframe')).toHaveCount(0);

            await page.getByRole('button', {name: 'Start again'}).click();

            await expect(getBox(app)).toHaveText('Choose a file');
        });

        await test.step('the page', async () => {
            await openViewer(page, instanceId, true);

            await leave(() => page.goto('about:blank'));

            await openViewer(page, instanceId, true);

            await expect(getBox(app)).toHaveText('Choose a file');
        });

        const rows = await getDataTableRows(adminApi, tableId);

        expect(rows.map(({values}) => values.photo ?? null)).toEqual([null]);
    });

    test('a file that is gone before the save is asked for again, and a removed one is not saved', async ({
        adminApi,
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {instanceId, tableId} = await createFileApp(
            {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId},
            readByteChefAppSource('openFileForm')
        );

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');
        const message = app.locator('p[role=status]');
        const photo = await createPhoto(page);

        const answerPromise = page.waitForResponse(UPLOADS_ADDRESS);

        await chooseThroughWindow(page, app, photo);

        const {uploadId} = await (await answerPromise).json();

        await expect(app.getByRole('button', {name: 'Remove'})).toBeVisible();

        await test.step('the file was used up elsewhere', async () => {
            await internalApi(adminApi, 'POST', `/bytechef-app-instances/${instanceId}/calls`, {
                key: 'requests',
                method: 'insert',
                values: {item: 'other', photo: {uploadId}},
            });

            await clickButton(app, 'Insert');

            await expect(message).toHaveText('1: The file is no longer there. Please choose it again.');
        });

        await test.step('the person removes the file', async () => {
            await clickButton(app, 'Remove');

            await clickButton(app, 'Insert');

            await expect(message).toHaveText('2: Inserted');

            const rows = await getDataTableRows(adminApi, tableId);

            const savedRow = rows.find(({values}) => values.item === 'first');

            expect(savedRow!.values.photo ?? null).toBeNull();
        });
    });

    test('a file that is dropped or pasted, or put into the field by a script, is not taken', async ({
        adminApi,
        authenticatedPage: page,
        browserName,
        cleanUpAfterwards,
        createByteChefApp,
        workspaceId,
    }) => {
        const {app, uploadRequests} = await openFileApp(page, {
            adminApi,
            cleanUpAfterwards,
            createByteChefApp,
            workspaceId,
        });

        const photo = await createPhoto(page);

        for (const type of ['dragover', 'drop', 'paste', 'change']) {
            await test.step(type, async () => {
                const isPrevented = await getField(app).evaluate(
                    (element, {base64, eventType}) => {
                        const bytes = Uint8Array.from(atob(base64), (character) => character.charCodeAt(0));
                        const input = element as HTMLInputElement;
                        const transfer = new DataTransfer();

                        transfer.items.add(new File([bytes], 'dropped.jpg', {type: 'image/jpeg'}));

                        const options = {bubbles: true, cancelable: true};

                        if (eventType === 'change') {
                            input.files = transfer.files;

                            input.dispatchEvent(new Event(eventType, options));

                            return input.files!.length === 0;
                        }

                        const event =
                            eventType === 'paste'
                                ? new ClipboardEvent(eventType, {...options, clipboardData: transfer})
                                : new DragEvent(eventType, {...options, dataTransfer: transfer});

                        input.dispatchEvent(event);

                        return event.defaultPrevented;
                    },
                    {base64: photo.content.toString('base64'), eventType: type}
                );

                expect(isPrevented).toBe(true);
            });
        }

        if (browserName === 'chromium') {
            await test.step('a real file dragged onto the field', async () => {
                const filePath = test.info().outputPath('dragged.jpg');

                writeFileSync(filePath, photo.content);

                const place = await getField(app).boundingBox();
                const session = await page.context().newCDPSession(page);

                for (const type of ['dragEnter', 'dragOver', 'drop'] as const) {
                    await session.send('Input.dispatchDragEvent', {
                        data: {dragOperationsMask: 1, files: [filePath], items: []},
                        type,
                        x: place!.x + place!.width / 2,
                        y: place!.y + place!.height / 2,
                    });
                }

                await expect(page.locator('iframe')).toHaveCount(1);
            });
        }

        await page.waitForTimeout(AFTER_EARLY_TIME);

        await expect(getBox(app)).toHaveText('Choose a picture');

        await expect(app.getByText('Events: none')).toBeVisible();

        expect(uploadRequests).toEqual([]);
    });
});
