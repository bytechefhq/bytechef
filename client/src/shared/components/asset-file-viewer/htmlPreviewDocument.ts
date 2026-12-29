const POLICY =
    "default-src 'none'; img-src data:; media-src data:; font-src data:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'";

const POLICY_META = `<meta http-equiv="Content-Security-Policy" content="${POLICY}">`;

const FILE_START = '<meta http-equiv="x-dns-prefetch-control" content="off"><base target="_blank">';

const FILE_FRAME_STYLE = 'border:0;height:100%;left:0;position:fixed;top:0;width:100%';

const MAX_PASSES = 10;

const escapeAttribute = (value: string): string => value.replaceAll('&', '&amp;').replaceAll('"', '&quot;');

const removeConnectionHints = (root: Document | DocumentFragment): boolean => {
    let changed = false;

    root.querySelectorAll('link').forEach((link) => {
        link.remove();

        changed = true;
    });

    root.querySelectorAll('iframe[srcdoc]').forEach((frame) => {
        const frameHtml = frame.getAttribute('srcdoc') || '';
        const cleanFrameHtml = withoutConnectionHints(frameHtml);

        if (cleanFrameHtml !== frameHtml) {
            frame.setAttribute('srcdoc', cleanFrameHtml);

            changed = true;
        }
    });

    root.querySelectorAll('template').forEach((template) => {
        changed = removeConnectionHints(template.content) || changed;
    });

    return changed;
};

const withoutConnectionHints = (html: string): string => {
    let content = html.startsWith(FILE_START) ? html.slice(FILE_START.length) : html;

    for (let pass = 0; pass < MAX_PASSES; pass++) {
        const parsedDocument = new DOMParser().parseFromString(`<!DOCTYPE html>${FILE_START}${content}`, 'text/html');

        if (!removeConnectionHints(parsedDocument)) {
            return FILE_START + content;
        }

        content = parsedDocument.documentElement.outerHTML.replace(FILE_START, '');
    }

    return '';
};

export const toHtmlPreviewDocument = (html: string, name: string): string => {
    const fileHtml = escapeAttribute(withoutConnectionHints(html));

    return `${POLICY_META}<iframe sandbox="" srcdoc="${fileHtml}" style="${FILE_FRAME_STYLE}" title="${escapeAttribute(name)}"></iframe>`;
};
