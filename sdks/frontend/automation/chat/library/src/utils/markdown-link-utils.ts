const NEW_TAB = {rel: 'noopener noreferrer', target: '_blank'};

export function getLinkTarget(
    address: string | undefined,
    pageAddress: string
): {rel: string; target: string} | undefined {
    if (!address || address.trim().startsWith('#')) {
        return undefined;
    }

    try {
        const {protocol} = new URL(address, pageAddress);

        return protocol === 'http:' || protocol === 'https:' ? NEW_TAB : undefined;
    } catch {
        return undefined;
    }
}
