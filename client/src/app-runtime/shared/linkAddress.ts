export const WRONG_ADDRESS_MESSAGE =
    'A link needs a full address that starts with https:, http: or mailto:, has at most 2,000 characters and no user ' +
    'name or password.';

const LINK_PROTOCOLS = ['http:', 'https:', 'mailto:'];
const MAXIMUM_ADDRESS_LENGTH = 2000;

export function parseLinkAddress(address: unknown): URL | undefined {
    if (typeof address !== 'string' || address.length > MAXIMUM_ADDRESS_LENGTH) {
        return undefined;
    }

    let url: URL;

    try {
        url = new URL(address);
    } catch {
        return undefined;
    }

    const {href, password, pathname, protocol, username} = url;

    const isAllowed =
        LINK_PROTOCOLS.includes(protocol) &&
        href.length <= MAXIMUM_ADDRESS_LENGTH &&
        pathname !== '' &&
        password === '' &&
        username === '';

    return isAllowed ? url : undefined;
}
