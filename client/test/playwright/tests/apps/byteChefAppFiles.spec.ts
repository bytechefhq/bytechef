import {type APIRequestContext, type FrameLocator, type Page, type Request, expect} from '@playwright/test';
import {writeFileSync} from 'fs';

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

const test = mergeTests(loginTest(), byteChefAppTest);

const BUSY_TEXT = /^(Getting ready\u2026|Uploading \d+%)$/;
const GUARD_TIME = 500;
const MEGABYTE = 1024 * 1024;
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
    source: string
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
                operations: ['READ', 'CREATE'],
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

async function openFileApp(page: Page, props: FileAppProps, isPictures = true) {
    const uploadRequests: Request[] = [];

    page.on('request', (request) => {
        if (UPLOADS_ADDRESS.test(request.url())) {
            uploadRequests.push(request);
        }
    });

    const source = readByteChefAppSource('files').replace('isPictures: true', `isPictures: ${isPictures}`);

    const {instanceId, tableId} = await createFileApp(props, source);

    await openViewer(page, instanceId, true);

    const app = page.frameLocator('iframe');

    await expect(getBox(app)).toHaveText(isPictures ? 'Choose a picture' : 'Choose a file');

    return {app, tableId, uploadRequests};
}

const chooseThroughWindow = async (page: Page, app: FrameLocator, {content, name}: TestFileI) => {
    const filePath = test.info().outputPath(name);

    writeFileSync(filePath, content);

    const windowPromise = page.waitForEvent('filechooser');

    await clickWhenPointerArrives(getField(app));

    const fileWindow = await windowPromise;

    expect(fileWindow.isMultiple()).toBe(false);

    await fileWindow.setFiles(filePath);
};

const clickButton = (app: FrameLocator, name: string) =>
    clickWhenPointerArrives(app.getByRole('button', {exact: true, name}));

const getBox = (app: FrameLocator) => app.locator('.file-field-box');

const getField = (app: FrameLocator) => app.locator('input[type=file]');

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

        let release = () => {};

        const releasePromise = new Promise<void>((resolve) => {
            release = resolve;
        });

        await page.route(UPLOADS_ADDRESS, async (route) => {
            await releasePromise;

            await route.continue();
        });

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
