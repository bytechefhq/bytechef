import {afterEach, describe, expect, it, vi} from 'vitest';

import {toHtmlPreviewDocument} from '../htmlPreviewDocument';

const POLICY =
    "default-src 'none'; img-src data:; media-src data:; font-src data:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'";
const FILE_START = '<meta http-equiv="x-dns-prefetch-control" content="off"><base target="_blank">';
const HINT = '<link rel="preconnect" href="https://secret.attacker.example">';

const parse = (html: string) => new DOMParser().parseFromString(html, 'text/html');

const getFrame = (html: string, name = 'page.html') =>
    parse(toHtmlPreviewDocument(html, name) as string).querySelector('iframe') as HTMLIFrameElement;

const getFile = (html: string) => getFrame(html).getAttribute('srcdoc') as string;

describe('toHtmlPreviewDocument', () => {
    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('starts with the policy that loads nothing by address', () => {
        expect(toHtmlPreviewDocument('<h1>hi</h1>', 'page.html')).toMatch(
            new RegExp(`^<meta http-equiv="Content-Security-Policy" content="${POLICY}"><iframe `)
        );
    });

    it('puts the file in its own sandboxed frame with the title of the file', () => {
        const frame = getFrame('<h1>hi</h1>', 'a "quoted" & <odd> name.html');

        expect(frame.getAttribute('sandbox')).toBe('');
        expect(frame.getAttribute('title')).toBe('a "quoted" & <odd> name.html');
    });

    it.each([
        ['a fragment', '<h1>hi</h1>'],
        ['quotes and entities', `<p title="a &quot;b&quot; &amp;amp; 'c'">x &lt;link&gt; &amp;lt;</p>`],
        [
            'a whole document',
            '<!DOCTYPE html><html lang="en"><!-- c --><head><style>p{}</style></head><body>x</body></html>',
        ],
        [
            'pictures with srcset',
            '<picture><source srcset="https://a.example/x"><img srcset="https://a.example/y 1x"></picture>',
        ],
        ['its own policy', '<meta http-equiv="Content-Security-Policy" content="default-src *">x'],
        ['a noscript element', '<noscript><p>no scripts</p></noscript>'],
        ['an attempt to leave the attribute', `"></iframe><img src="https://attacker.example/a.png">`],
    ])('keeps %s as it is, after a start that turns off name lookups and following links', (_, content) => {
        const frames = parse(toHtmlPreviewDocument(content, 'page.html') as string).body.children;

        expect(frames).toHaveLength(1);
        expect(getFile(content)).toBe(FILE_START + content);
    });

    it('removes link elements and keeps the rest', () => {
        const file = parse(
            getFile(
                `<!DOCTYPE html><html lang="en"><head>${HINT}<title>T</title><style>h1 > b{color:red}</style></head>` +
                    `<body class="c">${HINT}<h1 style="color:green">Text</h1><noscript><p>None</p></noscript></body></html>`
            )
        );

        expect(file.querySelector('link')).toBeNull();
        expect(file.documentElement.getAttribute('lang')).toBe('en');
        expect(file.body.getAttribute('class')).toBe('c');
        expect(file.querySelector('style')?.textContent).toBe('h1 > b{color:red}');
        expect(file.querySelector('h1')?.getAttribute('style')).toBe('color:green');
        expect(file.body.textContent).toContain('Text');
        expect(file.body.textContent).toContain('None');
        expect(file.head.innerHTML.startsWith(FILE_START)).toBe(true);
        expect(file.querySelectorAll('meta, base')).toHaveLength(2);
    });

    it.each([
        ['iframe', '<iframe srcdoc="<p>Inner</p>">Fallback</iframe>'],
        ['object', '<object data="https://attacker.example/a.svg"><p>Fallback</p></object>'],
        ['embed', '<embed src="https://attacker.example/a.svg">'],
    ])('removes %s elements and keeps the rest', (_, element) => {
        const file = parse(getFile(`<h1>Before</h1>${element}<p>After</p>`));

        expect(file.head.innerHTML).toBe(FILE_START);
        expect(file.body.innerHTML).toBe('<h1>Before</h1><p>After</p>');
    });

    it('removes frame elements', () => {
        const html = getFile('<frameset cols="50%,50%"><frame src="https://attacker.example/a"><frame></frameset>');

        expect(html).toContain('<frameset cols="50%,50%"></frameset>');
        expect(html).not.toContain('<frame ');
        expect(html).not.toContain('<frame>');
    });

    it('removes a long chain of nested frames as one element', () => {
        let chain = HINT;

        for (let depth = 0; depth < 200; depth++) {
            chain = `<iframe srcdoc="${chain.replaceAll('&', '&amp;').replaceAll('"', '&quot;')}"></iframe>`;
        }

        expect(parse(getFile(`<h1>Before</h1>${chain}<p>After</p>`)).body.innerHTML).toBe(
            '<h1>Before</h1><p>After</p>'
        );
    });

    it('removes link elements and nested frames inside templates', () => {
        const nested = `${HINT}<iframe srcdoc="x"></iframe><object></object><embed>`;
        const html = getFile(
            `<div><template shadowrootmode="open"><p>Shadow</p>${nested}<template>${nested}</template></template></div>`
        );

        expect(html).toContain('<p>Shadow</p><template></template>');
    });

    it('removes a link element that appears only after the file is written out and read again', () => {
        const html = getFile(
            `<link><h1>Text</h1><form><math><mtext></form><form><mglyph><style></math>${HINT}</style></mglyph></form>`
        );

        expect(html.startsWith(FILE_START)).toBe(true);
        expect(html).toContain('<h1>Text</h1>');
        expect(parse(`<!DOCTYPE html>${html}`).querySelector('link')).toBeNull();
    });

    it('gives no document when the file still changes after the last pass', () => {
        const parseFromString = vi.spyOn(DOMParser.prototype, 'parseFromString').mockImplementation(() => {
            const changingDocument = document.implementation.createHTMLDocument();

            changingDocument.body.innerHTML = HINT;

            return changingDocument;
        });

        expect(toHtmlPreviewDocument('<h1>hi</h1>', 'page.html')).toBeUndefined();
        expect(parseFromString).toHaveBeenCalledTimes(10);
    });
});
