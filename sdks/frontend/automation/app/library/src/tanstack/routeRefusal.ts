import {isCrossSite, isOwnOrigin} from './sameOrigin';

export interface OriginCheckOptionsI {
    handlerName: string;
    refusalMessage: string;
    requestName: string;
}

export type OriginCheckType = (request: Request, appUrl: string | undefined) => void;

export class RouteRefusal extends Error {
    constructor(
        readonly status: number,
        readonly code: string | undefined,
        message: string,
        readonly retryAfterSeconds?: number
    ) {
        super(message);

        this.name = 'RouteRefusal';
    }
}

export const NO_STORE_HEADERS = {'cache-control': 'no-store', 'x-content-type-options': 'nosniff'};

const MAX_HINTS = 100;

const MAX_HINT_NAME_LENGTH = 100;

const givenHints = new Set<string>();

function isWebAddress(url: string): boolean {
    return URL.canParse(url) && ['http:', 'https:'].includes(new URL(url).protocol);
}

export function requireValidAppUrl(appUrl: string | undefined): void {
    if (appUrl !== undefined && !isWebAddress(appUrl)) {
        throw new Error('appUrl must be an absolute URL such as https://app.example.com');
    }
}

export function isProduction(): boolean {
    try {
        return process.env.NODE_ENV === 'production';
    } catch {
        return true;
    }
}

export function giveHint(hint: string): void {
    if (isProduction() || givenHints.has(hint) || givenHints.size >= MAX_HINTS) {
        return;
    }

    givenHints.add(hint);

    console.error(hint);
}

export function toHintName(name: unknown): string {
    const text = typeof name === 'string' ? name : '';

    return JSON.stringify(text.slice(0, MAX_HINT_NAME_LENGTH));
}

export function jsonResponse(body: unknown, status: number, retryAfterSeconds?: number): Response {
    const headers = new Headers(NO_STORE_HEADERS);

    if (retryAfterSeconds !== undefined) {
        headers.set('retry-after', String(retryAfterSeconds));
    }

    return Response.json(body, {headers, status});
}

export function requireContentType(request: Request, expected: string): void {
    const contentType = request.headers.get('content-type') ?? '';
    const [type = ''] = contentType.split(';');
    const trimmedType = type.trim();

    if (trimmedType.toLowerCase() !== expected) {
        throw new RouteRefusal(415, 'UNSUPPORTED_MEDIA_TYPE', `The Content-Type must be ${expected}`);
    }
}

export function createOriginCheck({handlerName, refusalMessage, requestName}: OriginCheckOptionsI): OriginCheckType {
    const help = `Set appUrl in the options of the ${handlerName} to the public URL of the app.`;
    const missingWarning = `A ${requestName} was refused because its origin is not the address of this app. ${help}`;
    const wrongWarning = `A ${requestName} was refused because appUrl is not the address people use. ${help}`;

    let hasWarned = false;

    const getWarning = (request: Request, appUrl: string | undefined): string | undefined => {
        if (appUrl === undefined) {
            return isCrossSite(request, appUrl) ? missingWarning : undefined;
        }

        const {headers} = request;
        const isSentByApp =
            headers.get('sec-fetch-site') === 'same-origin' && URL.canParse(headers.get('origin') ?? '');

        return isSentByApp ? wrongWarning : undefined;
    };

    return (request, appUrl) => {
        if (request.method === 'GET' ? !isCrossSite(request, appUrl) : isOwnOrigin(request, appUrl)) {
            return;
        }

        const warning = getWarning(request, appUrl);

        if (warning !== undefined && !hasWarned) {
            hasWarned = true;

            console.error(warning);
        }

        throw new RouteRefusal(403, 'ORIGIN_NOT_ALLOWED', refusalMessage);
    };
}
