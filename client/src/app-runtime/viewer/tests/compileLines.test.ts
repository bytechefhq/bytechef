import {describe, expect, it} from 'vitest';

import {type CompiledI, compileSource} from '../compileSource';

function compile(source: string, withLines = true) {
    return compileSource({source, withLines}) as CompiledI;
}

describe('compileSource with lines', () => {
    it('notes the line of every element without moving a line', () => {
        const source = [
            "import {Button, Card} from '@bytechef/app';",
            '',
            'interface RowI {id: number}',
            'export default function App() {',
            '    const rows: RowI[] = [];',
            '    return (',
            '        <Card title="Requests">',
            '            {rows.map((row) => <Button key={row.id}>{row.id}</Button>)}',
            '        </Card>',
            '    );',
            '}',
        ].join('\n');

        const {code, elements} = compile(source);

        expect(elements).toEqual([
            {line: 7, name: 'Card'},
            {line: 8, name: 'Button', parent: 0},
        ]);

        const codeLines = code.split('\n');

        expect(codeLines[6]).toContain('createElement');
        expect(codeLines[7]).toContain('_app.Button');
        expect(code).toContain('lineNumber: 7');
        expect(code).toContain('lineNumber: 8');
    });

    it('leaves the code of a published app as it is', () => {
        const compiled = compile('export default () => <div><b>Total</b></div>;', false);

        expect(compiled).toEqual({code: expect.any(String)});
        expect(compiled.code).not.toContain('__source');
    });

    it.each([
        ['fragments are passed over', '<><b>1</b><i>2</i></>', [{name: 'b'}, {name: 'i'}]],
        ['members keep their path', '<Foo.Bar><b/></Foo.Bar>', [{name: 'Foo.Bar'}, {name: 'b', parent: 0}]],
        [
            'elements in attributes belong to their element',
            '<Card actions={<Button/>}><b/></Card>',
            [{name: 'Card'}, {name: 'Button', parent: 0}, {name: 'b', parent: 0}],
        ],
        ['conditions', '{}.a ? <b/> : <i/>', [{name: 'b'}, {name: 'i'}]],
    ])('%s', (_, content, elements) => {
        expect(compile(`export default () => ${content.startsWith('{') ? `(${content})` : content};`).elements).toEqual(
            elements.map((element) => ({...element, line: 1}))
        );
    });

    it('counts lines as the compiler does with other line separators', () => {
        const {code, elements} = compile(
            'const text = `\u2028`;\r\nconst other = 1;\rconst more = 2;\nexport default () => <b>{text}</b>;'
        );

        expect(code).toContain(`lineNumber: ${elements![0].line}`);
        expect(elements).toEqual([{line: 3, name: 'b'}]);
    });

    it('ignores comments and generics', () => {
        const {elements} = compile(
            'function pick<T,>(value: T) {return value;}\n// <Card/>\nexport default () => <b>{pick<string>("<i/>")}</b>;'
        );

        expect(elements).toEqual([{line: 3, name: 'b'}]);
    });
});
