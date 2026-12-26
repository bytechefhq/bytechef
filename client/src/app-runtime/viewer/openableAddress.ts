import {parseLinkAddress} from '../shared/linkAddress';

export function toOpenableAddress(address: unknown, ownAddresses: (string | undefined)[]): URL | undefined {
    const url = parseLinkAddress(address);

    if (!url) {
        return undefined;
    }

    const hostName = toComparableHostName(url);

    const isOwnAddress = hostName !== '' && ownAddresses.some((ownAddress) => getHostName(ownAddress) === hostName);

    return isOwnAddress ? undefined : url;
}

function getHostName(address: string | undefined) {
    if (!address) {
        return undefined;
    }

    try {
        return toComparableHostName(new URL(address));
    } catch {
        return undefined;
    }
}

function toComparableHostName({hostname}: URL) {
    return hostname.replace(/\.$/, '');
}
