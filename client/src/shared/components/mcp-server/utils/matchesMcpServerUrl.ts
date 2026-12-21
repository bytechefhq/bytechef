const URL_PARAMETER_PATTERN = /\{[^{}/]+}/g;

const normalizeServerUrl = (url: string) => {
    const trimmedUrl = url.trim().replace(/\/$/, '');
    const schemeSeparatorIndex = trimmedUrl.indexOf('://');

    if (schemeSeparatorIndex < 0) {
        return trimmedUrl;
    }

    const pathIndex = trimmedUrl.indexOf('/', schemeSeparatorIndex + 3);
    const schemeAndHostEndIndex = pathIndex < 0 ? trimmedUrl.length : pathIndex;

    return trimmedUrl.slice(0, schemeAndHostEndIndex).toLowerCase() + trimmedUrl.slice(schemeAndHostEndIndex);
};

const escapeRegExp = (value: string) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

const toServerUrlPattern = (catalogUrl: string) => {
    const literals = normalizeServerUrl(catalogUrl).split(URL_PARAMETER_PATTERN);

    return new RegExp(`^${literals.map(escapeRegExp).join('[^/]+')}$`);
};

export default function matchesMcpServerUrl(catalogUrl: string, connectionUrl: unknown): boolean {
    return typeof connectionUrl === 'string' && toServerUrlPattern(catalogUrl).test(normalizeServerUrl(connectionUrl));
}
