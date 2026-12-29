const POLICY =
    "default-src 'none'; img-src data:; media-src data:; font-src data:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'";

const POLICY_META = `<meta http-equiv="Content-Security-Policy" content="${POLICY}">`;

const FILE_START = '<meta http-equiv="x-dns-prefetch-control" content="off"><base target="_blank">';

const FILE_FRAME_STYLE = 'border:0;height:100%;left:0;position:fixed;top:0;width:100%';

const LOADING_ELEMENTS = 'embed, frame, iframe, link, object';

const MAX_PASSES = 10;

const escapeAttribute = (value: string): string => value.replaceAll('&', '&amp;').replaceAll('"', '&quot;');

const removeLoadingElements = (root: Document | DocumentFragment): boolean => {
    const elements = root.querySelectorAll(LOADING_ELEMENTS);

    let changed = elements.length > 0;

    elements.forEach((element) => element.remove());

    root.querySelectorAll('template').forEach((template) => {
        changed = removeLoadingElements(template.content) || changed;
    });

    return changed;
};

const withoutLoadingElements = (html: string): string | undefined => {
    let content = html;

    for (let pass = 0; pass < MAX_PASSES; pass++) {
        const parsedDocument = new DOMParser().parseFromString(`<!DOCTYPE html>${FILE_START}${content}`, 'text/html');

        if (!removeLoadingElements(parsedDocument)) {
            return FILE_START + content;
        }

        content = parsedDocument.documentElement.outerHTML.replace(FILE_START, '');
    }

    return undefined;
};

export const toHtmlPreviewDocument = (html: string, name: string): string | undefined => {
    const fileHtml = withoutLoadingElements(html);

    if (fileHtml === undefined) {
        return undefined;
    }

    return `${POLICY_META}<iframe sandbox="" srcdoc="${escapeAttribute(fileHtml)}" style="${FILE_FRAME_STYLE}" title="${escapeAttribute(name)}"></iframe>`;
};
