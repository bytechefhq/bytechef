import {getCookie} from '@/shared/util/cookie-utils';

import {INSTANCES_URL} from './callSender';

import type {PreviewReportI} from './previewReports';

const REQUEST_TIMEOUT = 10_000;

export async function postPreviewReport(instanceId: string, report: PreviewReportI) {
    const abortController = new AbortController();

    const timeoutId = setTimeout(() => abortController.abort(), REQUEST_TIMEOUT);

    try {
        const {status} = await fetch(`${INSTANCES_URL}/${instanceId}/preview-reports`, {
            body: JSON.stringify(report),
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
            method: 'POST',
            signal: abortController.signal,
        });

        if (status >= 400) {
            console.warn(`The server refused a report of the preview with status ${status}.`);
        }

        return status < 500;
    } catch {
        return false;
    } finally {
        clearTimeout(timeoutId);
    }
}
