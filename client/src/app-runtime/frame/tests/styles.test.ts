import {afterEach, describe, expect, it} from 'vitest';

import {createTestRenderer} from './testRenderer';

const ADDRESS = 'http://127.0.0.1:8892/';

describe('styles', () => {
    afterEach(() => document.body.replaceChildren());

    const drawStyle = (style: unknown) => {
        const frame = createTestRenderer();

        const element = frame.drawElement('div', {style});

        return {errors: frame.getErrors(), frame, style: element.getAttribute('style')};
    };

    it.each([
        ['width', 5, 'width: 5px;'],
        ['width', '50%', 'width: 50%;'],
        ['width', 0, 'width: 0px;'],
        ['width', 'calc(100% - 20px)', 'width: calc(100% - 20px);'],
        ['maxWidth', 'min(520px, 100%)', 'max-width: min(520px, 100%);'],
        ['padding', '4px 8px', 'padding: 4px 8px;'],
        ['margin', '0 auto', 'margin: 0px auto;'],
        ['marginTop', -4, 'margin-top: -4px;'],
        ['color', 'tomato', 'color: tomato;'],
        ['color', '#FF0000', 'color: rgb(255, 0, 0);'],
        ['backgroundColor', 'rgba(0, 0, 0, 0.5)', 'background-color: rgba(0, 0, 0, 0.5);'],
        ['background', '#fff', 'background: rgb(255, 255, 255);'],
        ['border', '1px solid #ddd', 'border: 1px solid rgb(221, 221, 221);'],
        ['borderLeft', '4px solid rgb(1 2 3)', 'border-left: 4px solid rgb(1, 2, 3);'],
        ['fontWeight', 600, 'font-weight: 600;'],
        ['lineHeight', 1.5, 'line-height: 1.5;'],
        ['flex', '1 1 200px', 'flex: 1 1 200px;'],
        ['flexGrow', 2, 'flex-grow: 2;'],
        ['opacity', 0.5, 'opacity: 0.5;'],
        ['zIndex', 99999, 'z-index: 99999;'],
        ['fontSize', 24, 'font-size: 24px;'],
        ['fontSize', '0.9em', 'font-size: 0.9em;'],
        ['fontFamily', 'ui-monospace, monospace', 'font-family: ui-monospace, monospace;'],
        ['textAlign', 'right', 'text-align: right;'],
        ['textDecoration', 'line-through', 'text-decoration: line-through;'],
        ['whiteSpace', 'pre-wrap', 'white-space: pre-wrap;'],
        ['cursor', 'not-allowed', 'cursor: not-allowed;'],
        ['display', 'none', 'display: none;'],
        ['position', 'absolute', 'position: absolute;'],
    ])('draws %s %j', (name, value, text) => {
        const {errors, style} = drawStyle({[name]: value});

        expect(style).toBe(text);
        expect(errors).toEqual([]);
    });

    it.each([
        ['gridTemplateColumns', 'repeat(3, minmax(0, 1fr))'],
        ['gridTemplateColumns', 'repeat(auto-fit, minmax(200px, 1fr))'],
        ['gridTemplateColumns', 'repeat(auto-fill, minmax(min(200px, 100%), 1fr))'],
        ['gridTemplateColumns', '200px 1fr auto'],
        ['gridColumn', '1 / -1'],
        ['gridColumn', 'span 2'],
        ['display', 'contents'],
        ['display', 'inline'],
        ['textAlign', 'justify'],
        ['gridColumn', 'span 60'],
        ['gridTemplateColumns', 'repeat(60, 1fr)'],
        ['gridTemplateColumns', 'repeat(7, 1fr) 10px repeat(5, minmax(10px, 1fr) 20px)'],
        ['fontFamily', '"Courier New", Arial, sans-serif'],
        ['gap', 12],
        ['inset', 0],
        ['justifyContent', 'space-between'],
        ['overflowX', 'auto'],
        ['tableLayout', 'fixed'],
        ['borderRadius', '50%'],
        ['textOverflow', 'ellipsis'],
        ['accentColor', 'red'],
    ])('takes %s %j', (name, value) => {
        expect(drawStyle({[name]: value}).errors).toEqual([]);
    });

    const FORGED_VALUES = [
        `url(${ADDRESS}a)`,
        `URL(${ADDRESS}a)`,
        `red url(${ADDRESS}a)`,
        `url("${ADDRESS}a")`,
        `\\75rl(${ADDRESS}a)`,
        `u\\72l(${ADDRESS}a)`,
        `ur/**/l(${ADDRESS}a)`,
        `/**/url(${ADDRESS}a)`,
        `url (${ADDRESS}a)`,
        `image-set("${ADDRESS}a" 1x)`,
        `-webkit-image-set(url(${ADDRESS}a) 1x)`,
        `IMAGE-SET("${ADDRESS}a" 1x)`,
        `image("${ADDRESS}a")`,
        `src("${ADDRESS}a")`,
        `cross-fade(url(${ADDRESS}a), red)`,
        `linear-gradient(red, blue), url(${ADDRESS}a)`,
        `element(#root)`,
        `paint(x)`,
        `attr(title)`,
        `attr(title type(<url>))`,
        `env(x)`,
        `var(--x)`,
        `expression(alert(1))`,
        `@import "${ADDRESS}a"`,
        `red; background: url(${ADDRESS}a)`,
        `red} body {background: red`,
        'javascript:alert(1)',
        'data:image/png;base64,x',
        'red !important',
        'red\u0000',
        'red\\',
        '"unclosed',
        '<b>',
        'a'.repeat(100_000),
    ];

    it.each(
        FORGED_VALUES.flatMap((value) => ['background', 'width', 'fontFamily', 'cursor'].map((name) => [name, value]))
    )('refuses %s %j', (name, value) => {
        const {errors, style} = drawStyle({[name]: value});

        expect(style).toBeNull();
        expect(errors).toHaveLength(1);
        expect(errors[0].message.length).toBeLessThanOrEqual(300);
    });

    it.each([
        'cssText',
        'background-image',
        'backgroundImage',
        'BackgroundColor',
        'behavior',
        '-moz-binding',
        'MozBinding',
        'WebkitMaskImage',
        'maskImage',
        'listStyleImage',
        'borderImage',
        'clipPath',
        'content',
        'offsetPath',
        'shapeOutside',
        'src',
        'font',
        'all',
        '--x',
        'constructor',
        '__proto__',
        'setProperty',
        'length',
        'color ',
        'animation',
        'boxShadow',
        'filter',
        'transform',
        'transition',
    ])('refuses the property %j', (name) => {
        const {errors, style} = drawStyle(JSON.parse(`{${JSON.stringify(name)}: "red"}`));

        expect(style).toBeNull();
        expect(errors).toHaveLength(1);
    });

    it.each([
        ['width', NaN],
        ['width', Infinity],
        ['width', 1e9],
        ['width', '1e9px'],
        ['width', '999999999px'],
        ['width', 'calc(1px * 99999)'],
        ['width', {toString: 1}],
        ['width', ['5px']],
        ['width', true],
        ['fontSize', 5000],
        ['fontSize', '2em'],
        ['fontSize', '150%'],
        ['fontSize', 'larger'],
        ['fontSize', 'calc(100px * 100)'],
        ['gridTemplateColumns', 'repeat(100000, 1px)'],
        ['gridTemplateColumns', 'repeat(calc(100 * 1000), 1px)'],
        ['gridTemplateColumns', 'repeat(99, 1px) repeat(99, 1px)'],
        ['gridTemplateColumns', 'repeat(auto-fill, 1px)'],
        ['gridTemplateColumns', 'repeat(auto-fill, minmax(min(200px, 1px), 1fr))'],
        ['gridTemplateColumns', 'repeat(auto-fill, minmax(1px, 1fr))'],
        ['gridTemplateColumns', 'repeat(61, 1fr)'],
        ['gridTemplateColumns', 'repeat(31, 1px 1px)'],
        ['gridTemplateRows', 'repeat(40, 1px) repeat(21, 1px)'],
        ['gridTemplateRows', '0 '.repeat(61)],
        ['gridAutoFlow', 'dense'],
        ['gridAutoFlow', 'row dense'],
        ['gridAutoFlow', 'column dense'],
        ['gridColumn', 'span 61'],
        ['gridColumn', 'span 100000'],
        ['cursor', 'none'],
        ['color', 'constructor'],
        ['position', 'running(x)'],
    ])('refuses %s %j', (name, value) => {
        const {errors, style} = drawStyle({[name]: value});

        expect(style).toBeNull();
        expect(errors).toHaveLength(1);
    });

    it('draws the other properties of a style with a refused one', () => {
        const {errors, style} = drawStyle({backgroundImage: 'url(x)', color: 'red'});

        expect(style).toBe('color: red;');
        expect(errors).toHaveLength(1);
    });

    it.each(['background: red', ['color'], 5, true])('refuses the style %j', (style) => {
        const drawn = drawStyle(style);

        expect(drawn.style).toBeNull();
        expect(drawn.errors).toHaveLength(1);
    });

    it('takes no style, an empty style and empty values', () => {
        expect(drawStyle(null).errors).toEqual([]);
        expect(drawStyle({color: '', width: null}).errors).toEqual([]);
    });

    it.each([
        ['position', 'absolute', 100],
        ['position', 'fixed', 100],
        ['border', '1px dashed red', 100],
        ['opacity', 0.5, 250],
        ['overflow', 'auto', 250],
    ])('draws %s %j on a limited number of elements', (name, value, maximum) => {
        const frame = createTestRenderer();

        const count = maximum + 50;

        const elements = Array.from({length: count}, (_, index) => [
            ['create', index + 1, 'p'],
            ['attributes', index + 1, {style: {color: 'red', [name]: value}}],
            ['append', 0, index + 1],
        ]).flat();

        frame.draw(elements);

        const countStyled = () =>
            [...frame.root.children].filter((element) => element.getAttribute('style') !== 'color: red;').length;

        expect(countStyled()).toBe(maximum);
        expect(frame.root.children).toHaveLength(count);
        expect(frame.getErrors()).toHaveLength(1);
        expect(frame.getBudgets()).toEqual([]);

        frame.draw([
            ['remove', 1],
            ['attributes', 2, {}],
            ...[count - 1, count].map((nodeId) => ['attributes', nodeId, {style: {[name]: value}}]),
        ]);

        expect(countStyled() - 1).toBe(maximum);
    });

    it.each(
        ['inherit', 'initial', 'unset', 'revert', 'revert-layer', 'INHERIT'].flatMap((word) =>
            [
                'border',
                'borderStyle',
                'borderTop',
                'display',
                'flex',
                'flexBasis',
                'gridColumn',
                'gridTemplateColumns',
                'gridTemplateRows',
                'height',
                'maxHeight',
                'maxWidth',
                'minHeight',
                'minWidth',
                'opacity',
                'outline',
                'overflow',
                'overflowX',
                'position',
                'width',
            ].map((name) => [name, word])
        )
    )('refuses %s %j, which has a limit', (name, value) => {
        const {errors, style} = drawStyle({[name]: value});

        expect(style).toBeNull();
        expect(errors).toHaveLength(1);
    });

    it.each([
        ['color', 'inherit'],
        ['fontSize', 'inherit'],
        ['margin', 'initial'],
        ['textAlign', 'unset'],
    ])('draws %s %j, which has no limit', (name, value) => {
        const {errors, style} = drawStyle({[name]: value});

        expect(style).toContain(value);
        expect(errors).toEqual([]);
    });

    it.each([
        ['aspectRatio', 2],
        ['justifyItems', 'baseline'],
        ['justifySelf', 'baseline'],
        ['placeItems', 'baseline'],
        ['margin', '1%'],
        ['marginTop', 'calc(1% + 2px)'],
        ['padding', '4px 5%'],
        ['paddingLeft', '50%'],
    ])('refuses %s %j, which makes nested parts slow to draw', (name, value) => {
        const {errors, style} = drawStyle({[name]: value});

        expect(style).toBeNull();
        expect(errors).toHaveLength(1);
    });

    it('limits the classes that make layers', () => {
        const frame = createTestRenderer();

        frame.draw(
            Array.from({length: 150}, (_, index) => [
                ['create', index + 1, 'p'],
                ['attributes', index + 1, {className: 'app-backdrop app-card'}],
                ['append', 0, index + 1],
            ]).flat()
        );

        expect(frame.root.querySelectorAll('.app-backdrop')).toHaveLength(100);
        expect(frame.root.querySelectorAll('.app-card')).toHaveLength(150);
    });
});
