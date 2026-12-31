import {UnreachableError, getCsrfHeader, getInstanceUrl, postJson, readError} from './callSender';
import {isRecord} from './frameCalls';

import type {SelectedPartI} from './selection';

const UNREADABLE_MESSAGE = 'The server sent an answer that cannot be read.';

export async function deleteSelection(instanceId: string) {
    let response: Response;

    try {
        response = await fetch(getSelectionUrl(instanceId), {
            credentials: 'same-origin',
            headers: getCsrfHeader(),
            method: 'DELETE',
        });
    } catch {
        throw new UnreachableError('The server could not be reached.');
    }

    if (!response.ok) {
        throw await readError(response);
    }
}

export async function loadSelection(instanceId: string): Promise<{part: SelectedPartI; sha256: string} | undefined> {
    const response = await fetch(getSelectionUrl(instanceId), {credentials: 'same-origin'});

    if (response.status !== 200) {
        return undefined;
    }

    const selection: unknown = await response.json();

    if (!isRecord(selection) || typeof selection.sha256 !== 'string') {
        throw new Error(UNREADABLE_MESSAGE);
    }

    return {part: toSelectedPart(selection), sha256: selection.sha256};
}

export async function saveSelection(instanceId: string, sha256: string, part: SelectedPartI) {
    const response = await postJson(getSelectionUrl(instanceId), JSON.stringify({...part, sha256}));

    if (!response.ok) {
        throw await readError(response);
    }

    return toSelectedPart(await response.json());
}

function getSelectionUrl(instanceId: string) {
    return `${getInstanceUrl(instanceId)}/preview-selection`;
}

function isTexts(value: unknown): value is string[] {
    return Array.isArray(value) && value.every((item) => typeof item === 'string');
}

function toSelectedPart(value: unknown): SelectedPartI {
    if (!isRecord(value) || typeof value.line !== 'number' || !isTexts(value.names) || !isTexts(value.parents)) {
        throw new Error(UNREADABLE_MESSAGE);
    }

    const {column, line, names, parents} = value;

    return {...(typeof column === 'string' && {column}), line, names, parents};
}
