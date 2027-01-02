import {type APIRequestContext, type APIResponse, type FrameLocator, type Page, expect, test} from '@playwright/test';
import {writeFileSync} from 'fs';

import {clickWhenPointerArrives} from '../pages/byteChefAppBuilderPage';
import {
    type AppTableNeedInputI,
    type DataTableColumnI,
    acceptAppDraft,
    chooseAppPreviewTables,
    createDataTable,
    dropDataTables,
    saveAppNeeds,
} from './appUtils';
import getRandomString from './getRandomString';
import {getXsrfToken, internalApi, sendInternalApi} from './rbacUtils';

import type {ByteChefAppFixturesType} from '../fixtures/byteChefApp';

export const FILES_ADDRESS = /\/files$/;
export const UPLOADS_ADDRESS = /\/uploads\?/;

const APP_INSTANCES_PATH = '/api/automation/internal/bytechef-app-instances';

export interface FileAppI {
    appId: string;
    instanceId: string;
    need: AppTableNeedInputI;
    projectId: number;
    tableId: string;
}

export interface FileAppProps extends Pick<ByteChefAppFixturesType, 'cleanUpAfterwards' | 'createByteChefApp'> {
    adminApi: APIRequestContext;
    workspaceId: string;
}

export interface TestFileI {
    content: Buffer;
    name: string;
}

interface FileAppOptionsI {
    operations?: string[];
    otherColumns?: DataTableColumnI[];
}

interface UploadPlaceI {
    column: string;
    instanceId: string;
}

const keepWindowIntercepted = () => undefined;

export async function addFileRow(
    apiContext: APIRequestContext,
    instanceId: string,
    item: string,
    file: TestFileI,
    column = 'photo'
): Promise<string> {
    const uploadId = await uploadFile(apiContext, {column, instanceId}, file);

    const values = {[column]: {uploadId}, item};

    const row = await internalApi<{id: number | string}>(
        apiContext,
        'POST',
        `/bytechef-app-instances/${instanceId}/calls`,
        {
            key: 'requests',
            method: 'insert',
            values,
        }
    );

    return String(row.id);
}

export async function chooseThroughWindow(
    page: Page,
    app: FrameLocator,
    {content, name}: TestFileI,
    open = () => clickWhenPointerArrives(getField(app))
): Promise<void> {
    const filePath = test.info().outputPath(name);

    writeFileSync(filePath, content);

    page.on('filechooser', keepWindowIntercepted);

    const windowPromise = page.waitForEvent('filechooser');

    await open();

    const fileWindow = await windowPromise;

    expect(fileWindow.isMultiple()).toBe(false);

    await fileWindow.setFiles(filePath);
}

export async function clickButton(app: FrameLocator, name: string): Promise<void> {
    await clickWhenPointerArrives(app.getByRole('button', {exact: true, name}));
}

export async function createFileApp(
    {adminApi, cleanUpAfterwards, createByteChefApp, workspaceId}: FileAppProps,
    source: string,
    {operations = ['READ', 'CREATE', 'UPDATE'], otherColumns = []}: FileAppOptionsI = {}
): Promise<FileAppI> {
    const tableName = `requests_${getRandomString().slice(0, 8)}`;

    cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));

    const tableId = await createDataTable(adminApi, workspaceId, tableName, [
        {name: 'item', type: 'STRING'},
        {name: 'photo', type: 'FILE'},
        ...otherColumns,
    ]);

    const {appId, instanceId, projectId} = await createByteChefApp(source);

    const need: AppTableNeedInputI = {
        columns: [
            {name: 'item', type: 'STRING'},
            {name: 'photo', type: 'FILE'},
        ],
        key: 'requests',
        operations,
        serverSetValues: [],
        tableName,
        writableColumns: ['item', 'photo'],
    };

    await saveAppNeeds(adminApi, appId, {tables: [need]});

    await acceptAppDraft(adminApi, appId);

    await chooseAppPreviewTables(adminApi, appId, [{id: tableId, key: 'requests'}]);

    return {appId, instanceId, need, projectId, tableId};
}

export async function createPhoto(page: Page): Promise<TestFileI> {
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

export function getBox(app: FrameLocator) {
    return app.locator('.file-field-box');
}

export function getField(app: FrameLocator) {
    return app.locator('input[type=file]');
}

export async function readFile(
    apiContext: APIRequestContext,
    instanceId: string,
    rowId: string,
    column = 'photo'
): Promise<Buffer> {
    const response = await sendFileRead(apiContext, instanceId, rowId, column);

    expect(response.status(), `reading a stored file answered ${response.status()}`).toBe(200);

    return response.body();
}

export async function sendFileRead(
    apiContext: APIRequestContext,
    instanceId: string,
    rowId: string,
    column = 'photo'
): Promise<APIResponse> {
    return sendInternalApi(apiContext, 'POST', `${APP_INSTANCES_PATH}/${instanceId}/files`, {
        column,
        key: 'requests',
        purpose: 'SAVE',
        rowId,
    });
}

export async function sendUpload(
    apiContext: APIRequestContext,
    {column, instanceId}: UploadPlaceI,
    {content, name}: TestFileI
): Promise<APIResponse> {
    const xsrfToken = await getXsrfToken(apiContext);

    return apiContext.post(`${APP_INSTANCES_PATH}/${instanceId}/uploads?key=requests&column=${column}`, {
        data: content,
        headers: {
            'Content-Type': 'application/octet-stream',
            'X-ByteChef-File-Name': encodeURIComponent(name),
            'X-XSRF-TOKEN': xsrfToken,
        },
    });
}

async function uploadFile(apiContext: APIRequestContext, place: UploadPlaceI, file: TestFileI): Promise<string> {
    let uploadId = '';

    await expect(async () => {
        const response = await sendUpload(apiContext, place, file);

        expect(response.status(), await response.text()).toBe(201);

        uploadId = (await response.json()).uploadId;
    }).toPass({intervals: [2000], timeout: 90_000});

    return uploadId;
}
