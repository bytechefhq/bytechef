import {describe, expect, it} from 'vitest';

import {toHtmlPreviewDocument} from '../htmlPreviewDocument';

const POLICY =
    "default-src 'none'; img-src data:; media-src data:; font-src data:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'";
const FILE_START = '<meta http-equiv="x-dns-prefetch-control" content="off"><base target="_blank">';
const HINT = '<link rel="preconnect" href="https://secret.attacker.example">';

const parse = (html: string) => new DOMParser().parseFromString(html, 'text/html');

const getFrame = (html: string, name = 'page.html') =>
    parse(toHtmlPreviewDocument(html, name)).querySelector('iframe') as HTMLIFrameElement;

const getFile = (html: string) => getFrame(html).getAttribute('srcdoc') as string;

describe('toHtmlPreviewDocument', () => {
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
        const frames = parse(toHtmlPreviewDocument(content, 'page.html')).body.children;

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

    it('removes link elements inside nested frames', () => {
        const inner = `<p>Deep</p>${HINT}`.replaceAll('"', '&quot;');
        const middle = `<iframe srcdoc="${inner}"></iframe>`.replaceAll('&', '&amp;').replaceAll('"', '&quot;');

        const middleHtml = parse(getFile(`<iframe srcdoc="${middle}"></iframe>`))
            .querySelector('iframe')
            ?.getAttribute('srcdoc') as string;
        const innerHtml = parse(middleHtml).querySelector('iframe')?.getAttribute('srcdoc') as string;

        expect(middleHtml.startsWith(FILE_START)).toBe(true);
        expect(innerHtml.startsWith(FILE_START)).toBe(true);
        expect(innerHtml).toContain('<p>Deep</p>');
        expect(innerHtml).not.toContain('<link');
    });

    it('removes link elements inside templates', () => {
        const html = getFile(
            `<div><template shadowrootmode="open"><p>Shadow</p>${HINT}<template>${HINT}</template></template></div>`
        );

        expect(html).toContain('<p>Shadow</p>');
        expect(html).not.toContain('<link');
    });

    it('removes a link element that appears only after the file is written out and read again', () => {
        const html = getFile(
            `<link><form><math><mtext></form><form><mglyph><style></math>${HINT}</style></mglyph></form>`
        );

        expect(parse(`<!DOCTYPE html>${html}`).querySelector('link')).toBeNull();
    });
});
