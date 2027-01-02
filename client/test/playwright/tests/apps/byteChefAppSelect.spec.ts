import {type Page, expect} from '@playwright/test';

import {mergeTests} from '../../fixtures';
import {loginTest} from '../../fixtures/authenticated';
import {byteChefAppTest} from '../../fixtures/byteChefApp';
import getRandomString from '../../utils/getRandomString';
import {connectManagementMcp, deleteAdminApiKey, readStructuredResult} from '../../utils/managementMcpUtils';

const test = mergeTests(loginTest(), byteChefAppTest);

const SOURCE = `import {Button, Card} from '@bytechef/app';
import {useState} from 'react';

export default function App() {
    const [count, setCount] = useState(0);

    return (
        <Card>
            <h1>Pressed {count} times</h1>
            <Button onClick={() => setCount(count + 1)}>Press me</Button>
            <p>Last line</p>
        </Card>
    );
}
`;

const FORGING_SOURCE = SOURCE.replace(
    'export default',
    `for (let requestId = 0; requestId < 20; requestId++) {
    try {
        (globalThis as any).postMessage({kind: 'located', line: 1, requestId, version: 1});
    } catch {}
}

export default`
);

interface SelectionI {
    selected: boolean;
    selection?: {line: number; part: string; sourceLines: string[]};
}

const getLine = (source: string, text: string) => source.split('\n').findIndex((line) => line.includes(text)) + 1;

const openPreview = async (page: Page, instanceId: string) => {
    await page.goto(`/app-viewer.html?instance=${instanceId}&mode=preview`);

    const app = page.frameLocator('iframe');

    await expect(app.getByRole('button', {name: 'Press me'})).toBeVisible();

    return app;
};

const getSelectionBar = (page: Page, part: string) =>
    page.getByText(`Selected: ${part}. Now say in the AI Hub what should change.`);

const pointAt = (page: Page, {x, y}: {x: number; y: number}) =>
    expect(async () => {
        await page.mouse.move(x - 1, y);
        await page.mouse.move(x, y);

        await expect(page.getByTestId('select-outline')).toBeVisible({timeout: 500});
    }).toPass({timeout: 10000});

test.describe('Select a part of an app in its preview', () => {
    test('tells the connected assistant which part was selected', async ({
        authenticatedPage: page,
        cleanUpAfterwards,
        createByteChefApp,
        request,
        workspaceId,
    }) => {
        test.setTimeout(120000);

        const {appId, instanceId} = await createByteChefApp(SOURCE);

        const apiKeyName = `e2e_app_select_${getRandomString().slice(0, 8)}`;

        cleanUpAfterwards('delete the API key', () => deleteAdminApiKey(page, apiKeyName));

        const mcpClient = await connectManagementMcp(page, request, apiKeyName);

        const readSelection = async () =>
            readStructuredResult<SelectionI>(
                await mcpClient.callTool('getAppSelection', {
                    appId: Number(appId),
                    environment: 'DEVELOPMENT',
                    workspaceId: Number(workspaceId),
                })
            );

        const app = await openPreview(page, instanceId);

        expect((await readSelection()).selected).toBe(false);

        await page.getByRole('button', {name: 'Select'}).click();

        const layer = page.getByRole('application', {name: 'Select a part of the app'});

        await expect(layer).toBeVisible();

        const buttonBox = (await app.getByRole('button', {name: 'Press me'}).boundingBox())!;

        const buttonCenter = {x: buttonBox.x + buttonBox.width / 2, y: buttonBox.y + buttonBox.height / 2};

        await pointAt(page, buttonCenter);

        await page.mouse.click(buttonCenter.x, buttonCenter.y);

        await expect(getSelectionBar(page, 'Button in Card')).toBeVisible();
        await expect(layer).toBeHidden();
        await expect(app.getByRole('heading', {name: 'Pressed 0 times'})).toBeVisible();

        const {selected, selection} = await readSelection();

        expect(selected).toBe(true);
        expect(selection).toMatchObject({line: getLine(SOURCE, '<Button'), part: 'Button in Card'});
        expect(selection!.sourceLines[0]).toContain('Press me');

        await page.reload();

        await expect(getSelectionBar(page, 'Button in Card')).toBeVisible();
        await expect(app.getByRole('button', {name: 'Press me'})).toBeVisible();

        await page.getByRole('button', {name: 'Clear'}).click();

        await expect(getSelectionBar(page, 'Button in Card')).toBeHidden();
        await expect.poll(async () => (await readSelection()).selected).toBe(false);

        await app.getByRole('button', {name: 'Press me'}).click();

        await expect(app.getByRole('heading', {name: 'Pressed 1 times'})).toBeVisible();
    });

    test('selects with the keyboard and leaves with Escape', async ({authenticatedPage: page, createByteChefApp}) => {
        const {instanceId} = await createByteChefApp(SOURCE);

        await openPreview(page, instanceId);

        const selectButton = page.getByRole('button', {name: 'Select'});

        await selectButton.focus();
        await page.keyboard.press('Enter');

        const layer = page.getByRole('application', {name: 'Select a part of the app'});

        await expect(layer).toBeFocused();

        await page.keyboard.press('End');

        await expect(layer.getByRole('status')).toHaveText(`p in Card, line ${getLine(SOURCE, '<p>')}`);

        await page.keyboard.press('ArrowUp');

        await expect(layer.getByRole('status')).toHaveText(`Button in Card, line ${getLine(SOURCE, '<Button')}`);

        await page.keyboard.press('Escape');

        await expect(layer).toBeHidden();
        await expect(selectButton).toBeFocused();
        await expect(page.getByText('Selected:')).toBeHidden();

        await page.keyboard.press('Enter');

        await expect(layer).toBeFocused();

        await page.keyboard.press('End');

        await expect(layer.getByRole('status')).toHaveText(/^p in Card/);

        await page.keyboard.press('Enter');

        await expect(getSelectionBar(page, 'p in Card')).toBeVisible();
    });

    test('does not believe answers that nobody asked for', async ({authenticatedPage: page, createByteChefApp}) => {
        const {instanceId} = await createByteChefApp(FORGING_SOURCE);

        const app = await openPreview(page, instanceId);

        await page.getByRole('button', {name: 'Select'}).click();

        await expect(page.getByRole('application', {name: 'Select a part of the app'})).toBeVisible();

        const buttonBox = (await app.getByRole('button', {name: 'Press me'}).boundingBox())!;

        const buttonCenter = {x: buttonBox.x + buttonBox.width / 2, y: buttonBox.y + buttonBox.height / 2};

        await pointAt(page, buttonCenter);

        await page.mouse.click(buttonCenter.x, buttonCenter.y);

        await expect(getSelectionBar(page, 'Button in Card')).toBeVisible();
    });
});
