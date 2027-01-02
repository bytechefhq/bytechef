import {INSTANCES_URL, isInstanceId, readProblem} from './callSender';
import {isRecord} from './frameCalls';
import {createSha256, toHex} from './sha256';

import type {AppUserI} from '../worker/workerSource';

export type ViewerModeType = 'preview' | 'published';

export interface LoadedAppI {
    appName: string;
    environment: string;
    hasIcon: boolean;
    maxFileSizeBytes: number;
    ownerName?: string;
    publicUrl?: string;
    sha256: string;
    source: string;
    user: AppUserI;
}

export interface SourceStateI {
    isRefused: boolean;
    sha256?: string | null;
}

const UNLOADED_MESSAGE = 'The app could not be loaded.';

export async function loadApp(instanceId: string, mode: ViewerModeType): Promise<LoadedAppI> {
    if (!isInstanceId(instanceId)) {
        throw new Error('The address of the app is not valid.');
    }

    const user = toUser(await getJson('/api/account'));

    const app = await getJson(`${INSTANCES_URL}/${instanceId}/${mode === 'preview' ? 'source' : 'published-source'}`);

    const {appName, environment, hasIcon, maxFileSizeBytes, ownerName, publicUrl, sha256, source} = app;

    if (
        typeof appName !== 'string' ||
        typeof environment !== 'string' ||
        typeof sha256 !== 'string' ||
        typeof source !== 'string'
    ) {
        throw new Error(UNLOADED_MESSAGE);
    }

    if (toHex(createSha256(source)) !== sha256) {
        throw new Error('The source of the app does not match its checksum, so it was not started.');
    }

    return {
        appName,
        environment,
        hasIcon: hasIcon === true,
        maxFileSizeBytes: toMaxFileSizeBytes(maxFileSizeBytes),
        ...(typeof ownerName === 'string' && {ownerName}),
        ...(typeof publicUrl === 'string' && {publicUrl}),
        sha256,
        source,
        user,
    };
}

export async function loadSourceState(instanceId: string): Promise<SourceStateI> {
    const response = await fetch(`${INSTANCES_URL}/${instanceId}/source-state`, {
        credentials: 'same-origin',
        method: 'GET',
    });

    if (response.status === 401 || response.status === 403) {
        return {isRefused: true};
    }

    if (!response.ok) {
        return {isRefused: false};
    }

    const value: unknown = await response.json();

    if (!isRecord(value)) {
        return {isRefused: false};
    }

    return {isRefused: false, sha256: typeof value.sha256 === 'string' ? value.sha256 : null};
}

async function getJson(url: string): Promise<Record<string, unknown>> {
    let response: Response;

    try {
        response = await fetch(url, {credentials: 'same-origin', method: 'GET'});
    } catch {
        throw new Error('The server could not be reached.');
    }

    if (response.status === 401) {
        throw new Error('Sign in to ByteChef to open this app.');
    }

    if (response.status === 403) {
        throw new Error('You may not open this app.');
    }

    if (!response.ok) {
        const {detail} = await readProblem(response);

        throw new Error((response.status < 500 && detail) || UNLOADED_MESSAGE);
    }

    try {
        const value: unknown = await response.json();

        if (isRecord(value)) {
            return value;
        }
    } catch {
        throw new Error(UNLOADED_MESSAGE);
    }

    throw new Error(UNLOADED_MESSAGE);
}

function toMaxFileSizeBytes(value: unknown): number {
    return typeof value === 'number' && Number.isInteger(value) && value > 0 ? value : 0;
}

function toUser({firstName, id, lastName, login}: Record<string, unknown>): AppUserI {
    if ((typeof id !== 'number' && typeof id !== 'string') || typeof login !== 'string') {
        throw new Error(UNLOADED_MESSAGE);
    }

    const name = [firstName, lastName]
        .filter((part): part is string => typeof part === 'string' && part.trim() !== '')
        .join(' ');

    return {id, login, name: name || login};
}
