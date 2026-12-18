import {type Page, expect} from '@playwright/test';

import {postGraphQl, readXsrfToken} from './aiHubUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from './apiUtils';

const ASSET_FILE_UPLOAD_PATH = '/api/automation/internal/asset-files/upload';

export async function uploadAssetFile(
    page: Page,
    workspaceId: number,
    {content, name}: {content: string; name: string}
): Promise<number> {
    const response = await page.request.post(ASSET_FILE_UPLOAD_PATH, {
        headers: {'X-XSRF-TOKEN': await readXsrfToken(page)},
        multipart: {
            environment: DEVELOPMENT_ENVIRONMENT_ID,
            file: {buffer: Buffer.from(content), mimeType: 'text/markdown', name},
            workspaceId,
        },
    });

    expect(response.ok(), `uploading ${name} answered ${response.status()}`).toBe(true);

    const {id} = (await response.json()) as {id: number};

    return Number(id);
}

export async function deleteAssetFile(page: Page, assetFileId: number): Promise<void> {
    await postGraphQl(page, 'mutation deleteAssetFile($id: ID!) { deleteAssetFile(id: $id) }', {
        id: String(assetFileId),
    });
}
