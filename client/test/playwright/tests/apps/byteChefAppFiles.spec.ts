import {type APIRequestContext, type FrameLocator, type Page, type Request, expect} from '@playwright/test';
import {randomBytes} from 'crypto';
import {readFileSync, writeFileSync} from 'fs';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {
    type ByteChefAppFixturesType,
    byteChefAppTest,
    openViewer,
    readByteChefAppSource,
} from '../../fixtures/byteChefApp';
import {clickWhenPointerArrives} from '../../pages/byteChefAppBuilderPage';
import {
    acceptAppDraft,
    chooseAppPreviewTables,
    createDataTable,
    dropDataTables,
    getDataTableRows,
    saveAppNeeds,
} from '../../utils/appUtils';
import getRandomString from '../../utils/getRandomString';
import {getXsrfToken, internalApi} from '../../utils/rbacUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const AFTER_EARLY_TIME = 800;
const APP_INSTANCES_PATH = '/api/automation/internal/bytechef-app-instances';
const BUSY_TEXT = /^(Getting ready\u2026|Uploading \d+%)$/;
const FILES_ADDRESS = /\/files$/;
const GUARD_TIME = 500;
const MAXIMUM_READS = 4;
const MEGABYTE = 1024 * 1024;
const MAXIMUM_DRAWING_BYTES = 64 * MEGABYTE;
const LONG_LABEL = 'x'.repeat(200);
const NARROW_SIZE = {height: 640, width: 320};
const PHONE_SIZE = {height: 700, width: 375};
const PICTURE_ROWS = 60;
const READ_TIME = 150;
const TURNED_RIGHT_EXIF = Buffer.from(
    'ffe1002245786966000049492a0008000000010012010300010000000600000000000000',
    'hex'
);
const UPLOADS_ADDRESS = /\/uploads\?/;

interface FileAppProps extends Pick<ByteChefAppFixturesType, 'cleanUpAfterwards' | 'createByteChefApp'> {
    adminApi: APIRequestContext;
    workspaceId: string;
}

interface TestFileI {
    content: Buffer;
    name: string;
}

async function createFileApp(
    {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId}: FileAppProps,
    source: string,
    operations = ['READ', 'CREATE', 'UPDATE']
) {
    const tableName = `requests_${getRandomString().slice(0, 8)}`;

    cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));

    const tableId = await createDataTable(adminApi, workspaceId, tableName, [
        {name: 'item', type: 'STRING'},
        {name: 'photo', type: 'FILE'},
    ]);

    const {appId, instanceId} = await createByteChefApp(source);

    await saveAppNeeds(adminApi, appId, {
        tables: [
            {
                columns: [
                    {name: 'item', type: 'STRING'},
                    {name: 'photo', type: 'FILE'},
                ],
                key: 'requests',
                operations,
                serverSetValues: [],
                tableName,
                writableColumns: ['item', 'photo'],
            },
        ],
    });

    await acceptAppDraft(adminApi, appId);

    await chooseAppPreviewTables(adminApi, appId, [{id: tableId, key: 'requests'}]);

    return {instanceId, tableId};
}

async function createPhoto(page: Page): Promise<TestFileI> {
    const dataUrl = await page.evaluate(() => {
        const canvas = document.createElement('canvas');

        canvas.width = 2400;
        canvas.height = 1800;

        const context = canvas.getContext('2d')!;

        const gradient = context.createLinearGradient(0, 0, canvas.width, canvas.height);

        gradient.addColorStop(0, 'skyblue');
        gradient.addColorStop(1, 'darkgreen');

        context.fillStyle = gradient;
        context.fillRect(0, 0, canvas.width, canvas.height);

        for (let index = 0; index < 5000; index++) {
            context.fillStyle = `hsl(${(index * 47) % 360} 60% 50%)`;
            context.fillRect((index * 193) % canvas.width, (index * 389) % canvas.height, 24, 16);
        }

        return canvas.toDataURL('image/jpeg', 0.9);
    });

    return {
        content: Buffer.from(dataUrl.slice(dataUrl.indexOf(',') + 1), 'base64'),
        name: 'garden \u017eaba.jpg',
    };
}

async function addPictureRow(
    adminApi: APIRequestContext,
    instanceId: string,
    item: string,
    {content, name}: TestFileI
): Promise<void> {
    const xsrfToken = await getXsrfToken(adminApi);

    let upload: {uploadId: string} | undefined;

    await expect(async () => {
        const response = await adminApi.post(`${APP_INSTANCES_PATH}/${instanceId}/uploads?key=requests&column=photo`, {
            data: content,
            headers: {
                'Content-Type': 'application/octet-stream',
                'X-ByteChef-File-Name': encodeURIComponent(name),
                'X-XSRF-TOKEN': xsrfToken,
            },
        });

        expect(response.status(), await response.text()).toBe(201);

        upload = await response.json();
    }).toPass({intervals: [2000], timeout: 90_000});

    await internalApi(adminApi, 'POST', `/bytechef-app-instances/${instanceId}/calls`, {
        key: 'requests',
        method: 'insert',
        values: {item, photo: {uploadId: upload!.uploadId}},
    });
}

async function createTwoColorPhoto(page: Page, width = 800, height = 400): Promise<Buffer> {
    const dataUrl = await page.evaluate(
        (size) => {
            const canvas = document.createElement('canvas');

            canvas.width = size.width;
            canvas.height = size.height;

            const context = canvas.getContext('2d')!;

            context.fillStyle = 'rgb(255 0 0)';
            context.fillRect(0, 0, size.width / 2, size.height);
            context.fillStyle = 'rgb(0 0 255)';
            context.fillRect(size.width / 2, 0, size.width / 2, size.height);

            return canvas.toDataURL('image/jpeg', 0.9);
        },
        {height, width}
    );

    return Buffer.from(dataUrl.slice(dataUrl.indexOf(',') + 1), 'base64');
}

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

const chooseThroughWindow = async (
    page: Page,
    app: FrameLocator,
    {content, name}: TestFileI,
    open = () => clickWhenPointerArrives(getField(app))
) => {
    const filePath = test.info().outputPath(name);

    writeFileSync(filePath, content);

    const windowPromise = page.waitForEvent('filechooser');

    await open();

    const fileWindow = await windowPromise;

    expect(fileWindow.isMultiple()).toBe(false);

    await fileWindow.setFiles(filePath);
};

const clickButton = (app: FrameLocator, name: string) =>
    clickWhenPointerArrives(app.getByRole('button', {exact: true, name}));

const getBox = (app: FrameLocator) => app.locator('.file-field-box');

const getField = (app: FrameLocator) => app.locator('input[type=file]');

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

        await expect(app.getByText('Events: preparing sending canceled', {exact: true})).toBeVisible();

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

        const content = turnPhotoRight(await createTwoColorPhoto(page));

        await addPictureRow(adminApi, instanceId, 'chair', {content, name: 'garden \u017eaba.jpg'});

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

    test('pictures of 60 rows load while a person scrolls, also when the server is busy at first', async ({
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

        const content = await createTwoColorPhoto(page);

        for (let index = 1; index <= PICTURE_ROWS; index++) {
            await addPictureRow(adminApi, instanceId, `item ${index}`, {content, name: `${index}.jpg`});
        }

        let busyAnswers = 0;
        let highestReads = 0;

        const runningReads = new Set<Request>();

        page.on('request', (request) => {
            if (FILES_ADDRESS.test(request.url())) {
                runningReads.add(request);

                highestReads = Math.max(highestReads, runningReads.size);
            }
        });

        page.on('requestfailed', (request) => runningReads.delete(request));
        page.on('requestfinished', (request) => runningReads.delete(request));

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
                highestReads = 0;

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
                expect(highestReads).toBeGreaterThan(1);
                expect(highestReads).toBeLessThanOrEqual(MAXIMUM_READS);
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

        const content = await createTwoColorPhoto(page);

        for (let index = 1; index <= 4; index++) {
            await addPictureRow(adminApi, instanceId, `item ${index}`, {content, name: `${index}.jpg`});
        }

        let body: Buffer;

        await page.route(FILES_ADDRESS, (route) => route.fulfill({body, contentType: 'application/octet-stream'}));

        const app = page.frameLocator('iframe');

        for (const [width, height] of [
            [1600, 1600],
            [1600, 1200],
        ]) {
            await test.step(`${width} x ${height}`, async () => {
                body = await createTwoColorPhoto(page, width, height);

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
                operations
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

        await addPictureRow(adminApi, instanceId, 'chair', {content, name: 'manual.pdf\u202egnp.exe'});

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
