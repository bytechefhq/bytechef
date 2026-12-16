import {createHash} from 'node:crypto';
import {describe, expect, it} from 'vitest';

import {createFrameDocument, createFramePolicy} from '../frameDocument';

const SCRIPT = "(function(){document.body.append('ok');})();\n";

describe('createFrameDocument', () => {
    it('allows only the renderer by the hash of its exact text', () => {
        const frameDocument = createFrameDocument(SCRIPT, '.app-page{color:red}');

        const parsedDocument = new DOMParser().parseFromString(frameDocument, 'text/html');

        const scripts = parsedDocument.querySelectorAll('script');
        const policyMetas = parsedDocument.querySelectorAll('meta[http-equiv="Content-Security-Policy"]');

        expect(scripts).toHaveLength(1);
        expect(scripts[0].textContent).toBe(SCRIPT);
        expect(scripts[0].parentElement).toBe(parsedDocument.body);
        expect(policyMetas).toHaveLength(1);
        expect(policyMetas[0].parentElement).toBe(parsedDocument.head);
        expect(parsedDocument.querySelector('meta[charset]')!.compareDocumentPosition(policyMetas[0])).toBe(
            Node.DOCUMENT_POSITION_FOLLOWING
        );

        const hash = createHash('sha256').update(SCRIPT, 'utf8').digest('base64');

        expect(policyMetas[0].getAttribute('content')).toBe(createFramePolicy(`sha256-${hash}`));
    });

    it('has the policy of the design', () => {
        expect(createFramePolicy('sha256-abc')).toBe(
            "default-src 'none'; script-src 'sha256-abc'; worker-src blob:; style-src 'unsafe-inline'; " +
                "img-src data: blob:; font-src data:; connect-src 'none'; form-action 'none'; base-uri 'none'"
        );
    });

    it.each([
        ['an end tag', 'x</SCRIPT>'],
        ['a comment start', 'x<!--'],
        ['a carriage return', 'x\r\n'],
        ['a null character', 'x\0'],
        ['a character outside ASCII', 'xž'],
    ])('refuses a renderer with %s, since the browser would hash other text', (_, script) => {
        expect(() => createFrameDocument(script, '')).toThrow('The renderer script cannot be put in a page.');
    });

    it('refuses styles that could leave their element', () => {
        expect(() => createFrameDocument(SCRIPT, 'x</style>')).toThrow('The renderer styles cannot be put in a page.');
    });
});
