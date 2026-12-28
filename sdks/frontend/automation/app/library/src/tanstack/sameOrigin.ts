export function isCrossSite(request: Request, appUrl: string | undefined): boolean {
    const fetchSite = request.headers.get('sec-fetch-site');

    if (fetchSite !== null && fetchSite !== 'same-origin' && fetchSite !== 'none') {
        return true;
    }

    const origin = request.headers.get('origin');

    if (origin === null) {
        return false;
    }

    try {
        return new URL(origin).host !== new URL(appUrl ?? request.url).host;
    } catch {
        return true;
    }
}

/** Stricter than {@link isCrossSite}: a request that says nothing about its origin is not from the app. */
export function isOwnOrigin(request: Request, appUrl: string | undefined): boolean {
    const {headers} = request;

    return (headers.has('sec-fetch-site') || headers.has('origin')) && !isCrossSite(request, appUrl);
}
