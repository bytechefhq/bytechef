const ENCODED_PATH_CHARACTERS = /%(?:2f|5c|2e|25)/i;

const PICTURE_PATHS = [
    /^\/api\/automation\/internal\/asset-files\/[^/]+\/content$/,
    /^\/api\/automation\/asset-files\/public\/[^/]+$/,
    /^\/file-entries\/[^/]+\/content$/,
    /^\/icons\/[^/]+\.svg$/,
];

export function isByteChefPicture(address: string | undefined, byteChefOrigin: string, pageAddress: string): boolean {
    if (!address) {
        return false;
    }

    let url: URL;

    try {
        url = new URL(address, pageAddress);
    } catch {
        return false;
    }

    if (url.origin !== byteChefOrigin || ENCODED_PATH_CHARACTERS.test(url.pathname)) {
        return false;
    }

    return PICTURE_PATHS.some((picturePath) => picturePath.test(url.pathname));
}
