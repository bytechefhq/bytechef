import {NOT_RECEIVED_MESSAGE, TOO_SLOW_MESSAGE} from '../generated/pictures/fileChecks';
import {notReceivedError, readRefusal} from './fileErrors';

const CONTENT_TYPE = 'application/octet-stream';

const RECENT_PROGRESS_TIME = 30_000;

const SENDING_TIME = 130_000;

const SLOW_SENDING_TIME = 110_000;

function encodeName(name: string): string {
    return encodeURIComponent(name.replace(/\p{Cs}/gu, '\ufffd'));
}

export function postFile(
    url: string,
    file: File,
    onProgress: (percent: number) => void,
    signal: AbortSignal
): Promise<Response> {
    return new Promise((resolve, reject) => {
        const request = new XMLHttpRequest();
        const startTime = performance.now();

        let progressTime = startTime;
        let sentPercent = 0;

        const cancel = () => request.abort();

        const end = () => signal.removeEventListener('abort', cancel);

        const createNotReceivedError = () => {
            const now = performance.now();

            const isTooSlow = now - startTime >= SLOW_SENDING_TIME && now - progressTime <= RECENT_PROGRESS_TIME;

            return notReceivedError(isTooSlow ? TOO_SLOW_MESSAGE : NOT_RECEIVED_MESSAGE);
        };

        const fail = () => {
            end();

            reject(signal.aborted ? signal.reason : createNotReceivedError());
        };

        const receiveAnswer = async () => {
            end();

            const response = toResponse(request);
            const {code} = await readRefusal(response);

            if (response.status === 408 || code === 'APP_FILE_NOT_RECEIVED') {
                throw createNotReceivedError();
            }

            return response;
        };

        request.addEventListener('abort', fail);
        request.addEventListener('error', fail);
        request.addEventListener('timeout', fail);
        request.addEventListener('load', () => {
            receiveAnswer().then(resolve, reject);
        });

        request.upload.addEventListener('progress', ({loaded, total}) => {
            const percent = total > 0 ? Math.floor((loaded / total) * 100) : 0;

            progressTime = performance.now();

            if (percent !== sentPercent) {
                sentPercent = percent;

                onProgress(percent);
            }
        });

        signal.addEventListener('abort', cancel, {once: true});

        request.open('POST', url);

        request.timeout = SENDING_TIME;

        request.setRequestHeader('Content-Type', CONTENT_TYPE);
        request.setRequestHeader('X-ByteChef-File-Name', encodeName(file.name));

        onProgress(sentPercent);

        request.send(new Blob([file], {type: CONTENT_TYPE}));
    });
}

function toResponse(request: XMLHttpRequest): Response {
    const retryAfter = request.getResponseHeader('Retry-After');

    return new Response(request.responseText || null, {
        headers: retryAfter === null ? {} : {'Retry-After': retryAfter},
        status: request.status,
    });
}
