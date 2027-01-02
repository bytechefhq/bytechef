import {expect} from '@playwright/test';
import {writeFileSync} from 'fs';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest, openViewer, readByteChefAppSource} from '../../fixtures/byteChefApp';
import {UPLOADS_ADDRESS, chooseThroughWindow, clickButton, createFileApp, getBox} from '../../utils/appFileUtils';
import {createJpeg} from '../../utils/pictureFiles';
import {recordFileTraces} from '../../utils/recordFileTraces';

const test = mergeTests(loginTest(), byteChefAppTest);

const PRIVACY_TEXT =
    "Your browser's privacy settings keep ByteChef from removing the place from photos, so pictures can't be uploaded here. Allow this site to read canvas data, or use another browser.";

test.use({launchOptions: {firefoxUserPrefs: {'privacy.resistFingerprinting': true}}});

test.describe('Files in a browser that hides what a page draws', () => {
    test.skip(({browserName}) => browserName !== 'firefox', 'Only Firefox has this setting');

    test('a photo is refused and never sent, and a PDF is uploaded', async ({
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

        const fileTraces = await recordFileTraces(page.context());
        const sentFileNames: string[] = [];

        page.on('request', (request) => {
            if (UPLOADS_ADDRESS.test(request.url())) {
                sentFileNames.push(request.headers()['x-bytechef-file-name']);
            }
        });

        await openViewer(page, instanceId, true);

        const app = page.frameLocator('iframe');

        await test.step('the browser hides what a page draws', async () => {
            const color = await page.evaluate(() => {
                const canvas = document.createElement('canvas');

                canvas.height = 100;
                canvas.width = 100;

                const drawing = canvas.getContext('2d')!;

                drawing.fillStyle = 'rgb(255 0 0)';
                drawing.fillRect(0, 0, canvas.width, canvas.height);

                return [...drawing.getImageData(0, 0, canvas.width, canvas.height).data];
            });

            expect(color.every((value, index) => value === [255, 0, 0, 255][index % 4])).toBe(false);
        });

        await test.step('a photo is refused', async () => {
            await chooseThroughWindow(page, app, {
                content: await createJpeg(page, {height: 300, width: 400}),
                name: 'garden.jpg',
            });

            await expect(app.getByText(PRIVACY_TEXT)).toBeVisible();

            await expect(app.getByRole('button', {name: 'Try again'})).toHaveCount(0);

            expect(sentFileNames).toEqual([]);
        });

        await test.step('a PDF is uploaded and saved', async () => {
            await openViewer(page, instanceId, true);

            await expect(getBox(app)).toHaveText('Choose a file');

            await chooseThroughWindow(page, app, {content: Buffer.from('%PDF-1.7\n'), name: 'manual.pdf'});

            await expect(app.getByRole('button', {name: 'Remove'})).toBeVisible();

            await clickButton(app, 'Insert');

            await expect(app.locator('p[role=status]')).toHaveText('1: Inserted');

            expect(sentFileNames).toEqual(['manual.pdf']);
        });

        fileTraces.expectOnlyAllowedAddresses();

        expect(fileTraces.workerMessages.filter(({hasBytes}) => hasBytes)).toEqual([]);
    });

    test('a photo is refused as the icon of an app and never sent', async ({
        adminApi,
        authenticatedPage: page,
        createByteChefApp,
    }) => {
        const {appId, projectId} = await createByteChefApp(readByteChefAppSource('focus'));

        const photoPath = test.info().outputPath('garden.jpg');

        writeFileSync(photoPath, await createJpeg(page, {height: 300, width: 400}));

        const sentAddresses: string[] = [];

        page.on('request', (request) => {
            if (request.method() === 'POST' && request.url().endsWith('/icon')) {
                sentAddresses.push(request.url());
            }
        });

        await page.goto(`/automation/projects/${projectId}/apps/${appId}`);

        await page.getByRole('button', {name: 'App actions'}).click();

        await page.getByRole('menuitem', {name: 'Edit'}).click();

        const dialog = page.getByRole('dialog', {name: 'Edit App'});

        await dialog.getByLabel('Icon file').setInputFiles(photoPath);

        await expect(dialog.getByRole('alert')).toContainText("Your browser's privacy settings");

        await dialog.getByRole('button', {name: 'Save'}).click();

        await expect(dialog).toBeHidden();

        expect(sentAddresses).toEqual([]);

        expect((await adminApi.get(`/api/automation/internal/apps/${appId}/icon`)).status()).toBe(404);
    });
});
