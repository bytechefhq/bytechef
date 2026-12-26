import {createSha256, toBase64} from './sha256';

const UNSAFE_SCRIPT_PATTERN = /[^\n\t\x20-\x7e]|<\/script|<!--/i;
const UNSAFE_STYLE_PATTERN = /<\/style/i;

export function createFramePolicy(scriptHash: string) {
    return (
        `default-src 'none'; script-src '${scriptHash}'; worker-src blob:; style-src 'unsafe-inline'; ` +
        "img-src data: blob:; font-src data:; connect-src 'none'; form-action 'none'; base-uri 'none'"
    );
}

export function createFrameDocument(script: string, style: string) {
    if (UNSAFE_SCRIPT_PATTERN.test(script)) {
        throw new Error('The renderer script cannot be put in a page.');
    }

    if (UNSAFE_STYLE_PATTERN.test(style)) {
        throw new Error('The renderer styles cannot be put in a page.');
    }

    const policy = createFramePolicy(`sha256-${toBase64(createSha256(script))}`);

    return (
        '<!doctype html><html lang="en"><head><meta charset="utf-8">' +
        `<meta http-equiv="Content-Security-Policy" content="${policy}">` +
        `<style>${style}</style></head><body><script>${script}</script></body></html>`
    );
}
