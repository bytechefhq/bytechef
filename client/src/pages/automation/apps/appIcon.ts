import {
    MAXIMUM_PICTURE_BYTES,
    PictureError,
    type PictureStepsType,
    TOO_LARGE_MESSAGE,
    preparePicture,
} from '@/app-runtime/shared/preparePicture';
import {UNREADABLE_MESSAGE, readPictureFile} from '@/app-runtime/shared/readPictureFile';
import {runWithTimeLimit} from '@/app-runtime/shared/timeLimit';
import {getCookie} from '@/shared/util/cookie-utils';

export const APP_ICON_ACCEPTED_TYPES = ['image/png', 'image/jpeg', 'image/webp'];

const APP_ICON_MAX_BYTES = 256 * 1024;

const APP_ICON_PREPARATION_TIME = 60_000;

const APP_ICON_STEPS: PictureStepsType = [
    {maximumSide: 512, quality: 0.9},
    {maximumSide: 256, quality: 0.9},
];

export const getAppIconUrl = (appId: string) => `/api/automation/internal/apps/${encodeURIComponent(appId)}/icon`;

const appIconVersions = new Map<string, number>();

export const getAppIconPreviewUrl = (appId: string) => {
    const iconVersion = appIconVersions.get(appId);

    return `${import.meta.env.VITE_API_BASE_PATH || ''}${getAppIconUrl(appId)}${iconVersion ? `?v=${iconVersion}` : ''}`;
};

const redrawAppIcon = async (file: File, signal: AbortSignal): Promise<File> => {
    if (file.size > MAXIMUM_PICTURE_BYTES) {
        throw new PictureError(TOO_LARGE_MESSAGE);
    }

    const header = await readPictureFile(file, signal);

    if (!header || typeof header === 'string') {
        throw new PictureError('The icon must be a PNG, JPEG or WebP image.');
    }

    const preparedFile = await preparePicture(file, header, APP_ICON_MAX_BYTES, signal, APP_ICON_STEPS);

    if (preparedFile.size > APP_ICON_MAX_BYTES) {
        throw new PictureError('This picture is still too large for an icon. Choose a simpler one.');
    }

    return preparedFile;
};

export const prepareAppIcon = (file: File, signal: AbortSignal): Promise<File> =>
    runWithTimeLimit((limitedSignal) => redrawAppIcon(file, limitedSignal), {
        createError: () => new PictureError(UNREADABLE_MESSAGE),
        signal,
        time: APP_ICON_PREPARATION_TIME,
    });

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
