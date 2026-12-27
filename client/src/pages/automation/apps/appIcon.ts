import {readPictureHeader} from '@/app-runtime/shared/pictureHeader';
import {MAXIMUM_PICTURE_BYTES, PictureError, preparePicture} from '@/app-runtime/shared/preparePicture';
import {getCookie} from '@/shared/util/cookie-utils';

export const APP_ICON_ACCEPTED_TYPES = ['image/png', 'image/jpeg', 'image/webp'];

const APP_ICON_MAX_BYTES = 256 * 1024;

const APP_ICON_STEPS = [
    {maximumSide: 512, quality: 0.9},
    {maximumSide: 256, quality: 0.9},
];

export const getAppIconUrl = (appId: string) => `/api/automation/internal/apps/${encodeURIComponent(appId)}/icon`;

const appIconVersions = new Map<string, number>();

export const getAppIconPreviewUrl = (appId: string) => {
    const iconVersion = appIconVersions.get(appId);

    return `${import.meta.env.VITE_API_BASE_PATH || ''}${getAppIconUrl(appId)}${iconVersion ? `?v=${iconVersion}` : ''}`;
};

export const prepareAppIcon = async (file: File, signal: AbortSignal): Promise<File> => {
    const bytes = await readPictureBytes(file);

    signal.throwIfAborted();

    const header = readPictureHeader(bytes);

    if (!header || typeof header === 'string') {
        throw new PictureError('The icon must be a PNG, JPEG or WebP image.');
    }

    const preparedFile = await preparePicture(file, header, APP_ICON_MAX_BYTES, signal, APP_ICON_STEPS);

    if (preparedFile.size > APP_ICON_MAX_BYTES) {
        throw new PictureError('The icon cannot be larger than 256 KB.');
    }

    return preparedFile;
};

const readPictureBytes = async (file: File) => {
    try {
        const content = await file.slice(0, MAXIMUM_PICTURE_BYTES).arrayBuffer();

        return new Uint8Array(content);
    } catch {
        throw new PictureError('The file could not be read. Please choose it again.');
    }
};

const readErrorMessage = async (response: Response) => {
    try {
        const problemDetail = (await response.json()) as {detail?: string; title?: string};

        return problemDetail.detail || problemDetail.title || `Request failed with status ${response.status}`;
    } catch {
        return `Request failed with status ${response.status}`;
    }
};

const sendAppIconRequest = async (appId: string, init: RequestInit) => {
    const response = await fetch(getAppIconUrl(appId), {
        ...init,
        headers: {
            'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || '',
        },
    });

    if (!response.ok) {
        throw new Error(await readErrorMessage(response));
    }

    appIconVersions.set(appId, Date.now());
};

export const uploadAppIcon = (appId: string, file: File) => {
    const formData = new FormData();

    formData.append('file', file);

    return sendAppIconRequest(appId, {body: formData, method: 'POST'});
};

export const deleteAppIcon = (appId: string) => sendAppIconRequest(appId, {method: 'DELETE'});
