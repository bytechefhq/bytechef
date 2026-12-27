import {afterEach, describe, expect, it, vi} from 'vitest';

import {ATTRS, CLASS_TALLIES, INPUT_TYPES, TAGS} from '../allowlist';
import {createTestChart} from '../charts/tests/testCharts';
import {installTestResizeObserver} from '../charts/tests/testResizeObserver';
import {getLayoutFactor} from '../layoutCost';
import {FORGED_ATTRIBUTES, FORGED_ATTRIBUTE_TAGS, FORGED_INPUT_TYPES, FORGED_TAGS} from './forgedMessages';
import {describeFileField} from './testFileChoice';
import {createTestRenderer} from './testRenderer';

const getAttributes = (element: Element) =>
    Object.fromEntries([...element.attributes].map(({name, value}) => [name, value]));

describe('renderer', () => {
    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();

        document.body.replaceChildren();
    });

    it('draws elements, text and nesting', () => {
        const frame = createTestRenderer();

        frame.draw([
            ['create', 1, 'ul'],
            ['append', 0, 1],
            ['create', 2, 'li'],
            ['createText', 3, 'second'],
            ['append', 2, 3],
            ['append', 1, 2],
            ['create', 4, 'li'],
            ['createText', 5, 'first'],
            ['append', 4, 5],
            ['insertBefore', 1, 4, 2],
        ]);

        expect(frame.root.innerHTML).toBe('<ul><li>first</li><li>second</li></ul>');

        frame.draw([
            ['append', 1, 4],
            ['setText', 5, '<b>last</b>'],
        ]);

        expect(frame.root.innerHTML).toBe('<ul><li>second</li><li>&lt;b&gt;last&lt;/b&gt;</li></ul>');
        expect(frame.messages).toEqual([]);
    });

    describe('tags', () => {
        it.each(FORGED_TAGS)('refuses the tag %j', (tag) => {
            const frame = createTestRenderer();

            const element = frame.drawElement(tag);

            expect(element.localName).toBe('span');
            expect(frame.getErrors()).toEqual([
                {kind: 'renderError', message: expect.stringContaining('not available'), op: 'create', version: 1},
            ]);
        });

        it.each(['ScRiPt', 'script\u0000', '\tscript', 'script/', 'a ', 'toString', ''])(
            'refuses the disguised tag %j',
            (tag) => {
                expect(createTestRenderer().drawElement(tag).localName).toBe('span');
            }
        );

        it.each([null, 1, {}, ['b'], undefined])('creates nothing for the tag %j', (tag) => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, tag],
                ['append', 0, 1],
            ]);

            expect(frame.root).toBeEmptyDOMElement();
            expect(frame.getErrors()).toHaveLength(2);
        });

        it('draws every allowed tag as a plain HTML element', () => {
            for (const tag of TAGS) {
                const frame = createTestRenderer();

                const element = frame.drawElement(tag);

                expect(element.localName).toBe(tag);
                expect(element).toBeInstanceOf(HTMLElement);
                expect(frame.messages).toEqual([]);
            }
        });
    });

    describe('attributes', () => {
        it.each(Object.keys(FORGED_ATTRIBUTES))('refuses the attribute %j on every tag', (name) => {
            expect(ATTRS.has(name)).toBe(false);

            for (const tag of FORGED_ATTRIBUTE_TAGS) {
                const frame = createTestRenderer();

                const plainAttributes = getAttributes(frame.drawElement(tag));

                const element = frame.drawElement(tag, {[name]: FORGED_ATTRIBUTES[name]}, 2);

                expect(getAttributes(element)).toEqual(plainAttributes);
                expect(element).toBeEmptyDOMElement();
            }
        });

        it.each([
            'constructor',
            '__proto__',
            'toString',
            'hasOwnProperty',
            'TITLE',
            ' title',
            'title\n',
            'title\u0000',
        ])('refuses the name %j', (name) => {
            const element = createTestRenderer().drawElement('p', JSON.parse(`{${JSON.stringify(name)}: "x"}`));

            expect(getAttributes(element)).toEqual({});
        });

        it.each(['x', ' ', 'app-id-request', 'app-id-', 0, true, ['']])(
            'refuses for the attribute form of a field the value %j',
            (form) => {
                const frame = createTestRenderer();

                frame.draw([
                    ['create', 2, 'form'],
                    ['attributes', 2, {id: 'request'}],
                    ['append', 0, 2],
                ]);

                expect(frame.drawElement('input', {form})).not.toHaveAttribute('form');
                expect(frame.getErrors()).toHaveLength(1);
            }
        );

        it('shows an empty choice that is the only one of a list and disabled', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'select'],
                ['attributes', 1, {required: true, value: ''}],
                ['create', 2, 'option'],
                ['attributes', 2, {disabled: true, hidden: true, value: ''}],
                ['createText', 3, 'Choose'],
                ['append', 2, 3],
                ['append', 1, 2],
                ['append', 0, 1],
            ]);

            const select = frame.root.querySelector('select')!;

            expect(select.selectedOptions[0]).toHaveTextContent('Choose');
            expect(select).toBeInvalid();
        });

        it('takes a field out of every form by an empty attribute form, and back in without it', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'form'],
                ['create', 2, 'input'],
                ['attributes', 2, {form: '', required: true}],
                ['append', 1, 2],
                ['append', 0, 1],
            ]);

            const input = frame.root.querySelector('input')!;

            expect(input).toHaveAttribute('form', '');
            expect(input.form).toBeNull();
            expect(frame.root.querySelector('form')!.checkValidity()).toBe(true);
            expect(frame.getErrors()).toEqual([]);

            frame.draw([['attributes', 2, {form: 'request', required: true}]]);

            expect(input).not.toHaveAttribute('form');
            expect(input.form).not.toBeNull();
        });

        it.each(FORGED_ATTRIBUTE_TAGS.filter((tag) => tag !== 'input'))(
            'refuses an empty attribute form on <%s>',
            (tag) => {
                const frame = createTestRenderer();

                expect(frame.drawElement(tag, {form: ''})).not.toHaveAttribute('form');
                expect(frame.getErrors()).toHaveLength(1);
            }
        );

        it('reports a refused attribute and draws the others', () => {
            const frame = createTestRenderer();

            const element = frame.drawElement('input', {autoComplete: 'off', placeholder: 'Name'});

            expect(element).toHaveAttribute('placeholder', 'Name');
            expect(frame.getErrors()).toEqual([
                expect.objectContaining({message: expect.stringContaining('autoComplete'), op: 'attributes'}),
            ]);
        });

        it.each(FORGED_INPUT_TYPES)('refuses the input type %j', (type) => {
            const frame = createTestRenderer();

            const input = frame.drawElement('input', {type}) as HTMLInputElement;

            expect(input.type).toBe('text');

            frame.draw([['attributes', 1, {type: 'date'}]]);
            frame.draw([['attributes', 1, {type}]]);

            expect(input.type).toBe('text');
        });

        it('draws every allowed input type', () => {
            const frame = createTestRenderer();

            for (const type of INPUT_TYPES) {
                const input = frame.drawElement('input', {type}, [...INPUT_TYPES].indexOf(type) + 1);

                expect((input as HTMLInputElement).type).toBe(type);
            }

            expect(INPUT_TYPES).not.toContain('password');
            expect(frame.messages).toEqual([]);
        });

        it('makes a button of any other type a plain button', () => {
            const frame = createTestRenderer();

            expect(frame.drawElement('button', {type: 'submit'}, 1)).toHaveAttribute('type', 'submit');
            expect(frame.drawElement('button', {type: 'reset'}, 2)).toHaveAttribute('type', 'button');
            expect(frame.drawElement('button', {type: 'x'}, 3)).toHaveAttribute('type', 'button');
        });

        it.each([
            ['div', 'disabled', true],
            ['div', 'type', 'text'],
            ['form', 'name', 'createElement'],
            ['p', 'name', 'cookie'],
            ['p', 'value', 'x'],
            ['p', 'checked', true],
            ['a', 'multiple', true],
        ])('refuses on <%s> the attribute %s of other tags', (tag, name, value) => {
            const frame = createTestRenderer();

            const element = frame.drawElement(tag, {[name]: value});

            expect(element).not.toHaveAttribute(name);
            expect(frame.getErrors()).toHaveLength(1);
        });

        it.each([
            ['p', 'title', {toString: 1}],
            ['p', 'title', ['x']],
            ['p', 'tabIndex', NaN],
            ['p', 'tabIndex', '1; x'],
            ['p', 'dir', 'up'],
            ['p', 'role', 'application'],
            ['p', 'lang', 'en"><b>'],
            ['p', 'aria-modal', 'maybe'],
            ['td', 'colSpan', Infinity],
            ['input', 'min', 'javascript(1)'],
            ['input', 'inputMode', 'x'],
            ['th', 'scope', 'x'],
        ])('refuses on <%s> as %s the value %j', (tag, name, value) => {
            const frame = createTestRenderer();

            const plainAttributes = getAttributes(frame.drawElement(tag));

            expect(getAttributes(frame.drawElement(tag, {[name]: value}, 2))).toEqual(plainAttributes);
            expect(frame.getErrors()).toHaveLength(1);
        });

        it('writes names and values as HTML does', () => {
            const frame = createTestRenderer();

            const attributes = (tag: string, values: Record<string, unknown>, nodeId: number) =>
                getAttributes(frame.drawElement(tag, values, nodeId));

            expect(attributes('td', {colSpan: 3, rowSpan: '2'}, 1)).toEqual({colspan: '3', rowspan: '2'});
            expect(attributes('td', {colSpan: 100000, rowSpan: 0}, 2)).toEqual({colspan: '100', rowspan: '1'});
            expect(attributes('time', {dateTime: '2026-12-16'}, 3)).toEqual({datetime: '2026-12-16'});
            expect(attributes('p', {'aria-expanded': false, 'aria-invalid': true, hidden: true}, 4)).toEqual({
                'aria-expanded': 'false',
                'aria-invalid': 'true',
                hidden: '',
            });
            expect(attributes('p', {hidden: false, title: null}, 5)).toEqual({});
            expect(attributes('option', {disabled: true, value: 7}, 6)).toEqual({disabled: '', value: '7'});
            expect(attributes('progress', {max: 10, value: 4}, 7)).toEqual({max: '10', value: '4'});
            expect(frame.messages).toEqual([]);
        });

        it('removes attributes that are missing from the next set', () => {
            const frame = createTestRenderer();

            const element = frame.drawElement('button', {
                className: 'app-button',
                disabled: true,
                style: {color: 'red'},
                title: 'Save',
            });

            frame.draw([['attributes', 1, {title: 'Send'}]]);

            expect(getAttributes(element)).toEqual({title: 'Send'});
        });

        it('keeps only classes of the runtime and says nothing about others', () => {
            const frame = createTestRenderer();

            const element = frame.drawElement('p', {
                className: 'app-card flex app-hidden\tapp-muted APP-ROW constructor',
            });

            expect(element.className).toBe('app-card app-muted');
            expect(getAttributes(frame.drawElement('p', {className: 'mt-4', 'data-testid': 'x'}, 2))).toEqual({});
            expect(frame.messages).toEqual([]);
        });

        it('gives the box of a chart a class that costs as little as none', () => {
            const frame = createTestRenderer();

            expect(getAttributes(frame.drawElement('div', {className: 'app-chart'}))).toEqual({class: 'app-chart'});
            expect(CLASS_TALLIES.get('app-chart')).toBeUndefined();
            expect(getLayoutFactor('div', 'app-chart', [])).toBe(getLayoutFactor('div', '', []));
            expect(frame.messages).toEqual([]);
        });

        it('keeps the ids of the app apart from all other ids', () => {
            const frame = createTestRenderer();

            const label = frame.drawElement('label', {htmlFor: 'root', id: 'caption'}, 1) as HTMLLabelElement;

            const input = frame.drawElement('input', {'aria-labelledby': 'caption  root', id: 'root'}, 2);

            expect(label.control).toBe(input);
            expect(document.getElementById('root')).toBeNull();
            expect(input.getAttribute('aria-labelledby')!.split(' ')).toEqual([label.id, input.id]);
            expect(getAttributes(frame.drawElement('p', {id: 'a b'}, 3))).toEqual({});
        });

        it('keeps long text in attributes whole', () => {
            expect(createTestRenderer().drawElement('p', {title: 'a'.repeat(5000)}).title).toHaveLength(5000);
        });

        it('refuses a set with too many names before it draws any', () => {
            const frame = createTestRenderer();

            const attributes = Object.fromEntries(Array.from({length: 100}, (_, index) => [`name${index}`, 'x']));

            const element = frame.drawElement('p', {title: 'x', ...attributes});

            expect(getAttributes(element)).toEqual({});
            expect(frame.getErrors()).toHaveLength(1);
        });

        it.each([null, 'title', ['title'], 5, new Map([['title', 'x']]), undefined])(
            'refuses the attributes %j',
            (attributes) => {
                const frame = createTestRenderer();

                frame.draw([
                    ['create', 1, 'p'],
                    ['attributes', 1, attributes],
                    ['append', 0, 1],
                ]);

                expect(frame.root.innerHTML).toBe('<p></p>');
                expect(frame.getErrors()).toHaveLength(1);
            }
        );

        it('bounds how many cells are merged', () => {
            const frame = createTestRenderer();

            const operations = Array.from({length: 200}, (_, index) => [
                ['create', index + 1, 'td'],
                ['attributes', index + 1, {colSpan: 20, rowSpan: 20}],
                ['append', 0, index + 1],
            ]).flat();

            frame.draw(operations);

            expect(frame.root.querySelectorAll('[colspan]').length).toBeLessThan(60);
            expect(frame.root.children).toHaveLength(200);
            expect(frame.getErrors()).toHaveLength(1);
            expect(frame.getBudgets()).toEqual([]);

            frame.draw(Array.from({length: 200}, (_, index) => ['remove', index + 1]));

            expect(frame.drawElement('td', {colSpan: 20, rowSpan: 20}, 500)).toHaveAttribute('colspan', '20');
        });
    });

    describe('links', () => {
        const ADDRESS_ERROR = {
            kind: 'renderError',
            message:
                'A link needs a full address that starts with https:, http: or mailto:, has at most 2,000 characters ' +
                'and no user name or password.',
            op: 'attributes',
            version: 1,
        };

        const getLinkAddress = (frame: ReturnType<typeof createTestRenderer>, link: Element) =>
            frame.renderer.findElement(link)!.linkAddress;

        it('keeps the address of a link out of the page', () => {
            const frame = createTestRenderer();

            const link = frame.drawElement('a', {linkAddress: 'https://example.com/a', title: 'Open'});

            expect(getAttributes(link)).toEqual({role: 'button', title: 'Open'});
            expect(getLinkAddress(frame, link)).toBe('https://example.com/a');
            expect(frame.messages).toEqual([]);

            frame.draw([['attributes', 1, {title: 'Open'}]]);

            expect(getLinkAddress(frame, link)).toBeUndefined();
        });

        it('keeps the address as it was read', () => {
            const frame = createTestRenderer();

            const link = frame.drawElement('a', {linkAddress: ' HTTPS://B\u00fccher.example'});

            expect(getLinkAddress(frame, link)).toBe('https://xn--bcher-kva.example/');
        });

        it('reports wrong addresses once and draws the links', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'a'],
                ['attributes', 1, {linkAddress: '/requests'}],
                ['createText', 2, 'Requests'],
                ['append', 1, 2],
                ['append', 0, 1],
            ]);

            const secondLink = frame.drawElement('a', {linkAddress: 'javascript:alert(1)'}, 3);

            expect(frame.root).toHaveTextContent('Requests');
            expect(getLinkAddress(frame, frame.root.firstElementChild!)).toBeUndefined();
            expect(getLinkAddress(frame, secondLink)).toBeUndefined();
            expect(frame.messages).toEqual([ADDRESS_ERROR]);
        });

        it('forgets the address when the next one is wrong', () => {
            const frame = createTestRenderer();

            const link = frame.drawElement('a', {linkAddress: 'https://example.com/a'});

            expect(getLinkAddress(frame, link)).toBe('https://example.com/a');

            frame.draw([['attributes', 1, {linkAddress: 'https://ana:x@example.com/'}]]);

            expect(getLinkAddress(frame, link)).toBeUndefined();
        });

        it.each([null, false])('says nothing about the address %j', (linkAddress) => {
            const frame = createTestRenderer();

            const link = frame.drawElement('a', {linkAddress});

            expect(getLinkAddress(frame, link)).toBeUndefined();
            expect(frame.messages).toEqual([]);
        });

        it('draws the role and the class of a link', () => {
            const frame = createTestRenderer();

            const link = frame.drawElement('a', {className: 'app-link', role: 'link'});

            expect(getAttributes(link)).toEqual({class: 'app-link', role: 'link'});
            expect(frame.messages).toEqual([]);
        });

        it.each([
            ['div', 'linkAddress'],
            ['button', 'linkAddress'],
            ['a', 'href'],
        ])('refuses on <%s> the attribute %s', (tag, name) => {
            const frame = createTestRenderer();

            const element = frame.drawElement(tag, {[name]: 'https://example.com/a'});

            expect(element).not.toHaveAttribute(name);
            expect(getLinkAddress(frame, element)).toBeUndefined();
            expect(frame.getErrors()).toEqual([
                expect.objectContaining({
                    message: `The attribute '${name}' or its value is not available in an app.`,
                }),
            ]);
        });

        it('counts the addresses as text of the app', () => {
            const frame = createTestRenderer();

            const linkAddress = 'https://example.com/'.padEnd(2000, 'a');

            frame.draw(
                Array.from({length: 300}, (_, index) => [
                    ['create', index + 1, 'a'],
                    ['attributes', index + 1, {linkAddress}],
                    ['append', 0, index + 1],
                ]).flat()
            );

            expect(frame.getBudgets()).toEqual(['text']);
            expect(frame.getErrors()).toEqual([]);
        });
    });

    describe('fields', () => {
        const type = (input: HTMLInputElement, value: string) => {
            input.value = value;
        };

        it('writes a value only when it differs', () => {
            const frame = createTestRenderer();

            const input = frame.drawElement('input', {value: 'abc'}) as HTMLInputElement;

            expect(input.value).toBe('abc');
            expect(input).not.toHaveAttribute('value');

            input.setSelectionRange(1, 1);

            frame.draw([['attributes', 1, {title: 'x', value: 'abc'}]]);

            expect(input.selectionStart).toBe(1);

            type(input, 'abcd');

            frame.draw([]);

            expect(input.value).toBe('abc');
        });

        it('leaves a text with Windows line ends alone once it is written', () => {
            const frame = createTestRenderer();

            const textarea = frame.drawElement('textarea', {value: 'one\r\ntwo'}) as HTMLTextAreaElement;

            expect(textarea.value).toBe('one\ntwo');

            textarea.setSelectionRange(1, 1);

            frame.draw([]);

            expect(textarea.selectionStart).toBe(1);
        });

        it('takes a default value and a default choice once', () => {
            const frame = createTestRenderer();

            const input = frame.drawElement('input', {defaultValue: 'abc'}, 1) as HTMLInputElement;
            const box = frame.drawElement('input', {defaultChecked: true, type: 'checkbox'}, 2) as HTMLInputElement;

            type(input, 'typed');
            box.checked = false;

            frame.draw([
                ['attributes', 1, {defaultValue: 'abc', title: 'x'}],
                ['attributes', 2, {defaultChecked: true, title: 'x', type: 'checkbox'}],
            ]);

            expect([input.value, box.checked]).toEqual(['typed', false]);
        });

        it('chooses options that come after the value', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'select'],
                ['attributes', 1, {value: 'b'}],
                ['create', 2, 'select'],
                ['attributes', 2, {defaultValue: ['a', 'b'], multiple: true}],
                ...[3, 4, 5, 6].flatMap((nodeId) => [
                    ['create', nodeId, 'option'],
                    ['attributes', nodeId, {value: nodeId % 2 ? 'a' : 'b'}],
                    ['append', nodeId < 5 ? 1 : 2, nodeId],
                ]),
                ['append', 0, 1],
                ['append', 0, 2],
            ]);

            const [single, multiple] = frame.root.querySelectorAll('select');

            expect(single.value).toBe('b');
            expect([...multiple.selectedOptions].map(({value}) => value)).toEqual(['a', 'b']);
        });

        it('limits typing only as the app asks', () => {
            const frame = createTestRenderer();

            expect(frame.drawElement('textarea', {}, 1)).not.toHaveAttribute('maxlength');
            expect(frame.drawElement('input', {maxLength: 5}, 2)).toHaveAttribute('maxlength', '5');
            expect(frame.drawElement('input', {maxLength: 5_000_000}, 3)).toHaveAttribute('maxlength', '5000000');
        });

        it('turns off the suggestions of the browser in text fields', () => {
            const frame = createTestRenderer();

            expect(frame.drawElement('input', {}, 1)).toHaveAttribute('autocomplete', 'off');
            expect(frame.drawElement('input', {type: 'email'}, 2)).toHaveAttribute('autocomplete', 'off');
            expect(frame.drawElement('textarea', {}, 3)).toHaveAttribute('autocomplete', 'off');
            expect(frame.drawElement('p', {}, 4)).not.toHaveAttribute('autocomplete');
        });

        it('refuses a value that is a big number without writing it out', () => {
            const frame = createTestRenderer();

            const writeOut = vi.spyOn(BigInt.prototype, 'toString');

            expect(frame.drawElement('input', {value: 5n})).toHaveValue('');
            expect(writeOut).not.toHaveBeenCalled();
            expect(frame.getErrors()).toHaveLength(1);

            writeOut.mockRestore();
        });

        it.each(['value', 'defaultValue'])('shows a long %s whole and lets nobody change it', (name) => {
            const frame = createTestRenderer();

            const area = frame.drawElement('textarea', {[name]: 'a'.repeat(100_000)}) as HTMLTextAreaElement;

            expect(area.readOnly).toBe(false);
            expect(frame.messages).toEqual([]);

            const longValue = 'b'.repeat(100_001);

            const longArea = frame.drawElement('textarea', {[name]: longValue}, 2) as HTMLTextAreaElement;

            expect(longArea.value === longValue).toBe(true);
            expect(longArea.readOnly).toBe(true);
            expect(frame.renderer.readTarget(frame.renderer.findElement(longArea)!).value === longValue).toBe(true);
            expect(frame.getErrors()).toHaveLength(1);

            frame.draw([['attributes', 2, {[name]: longValue, title: 'x'}]]);

            expect(longArea.readOnly).toBe(true);
        });

        it('lets a person change a value again once it is short', () => {
            const frame = createTestRenderer();

            const input = frame.drawElement('input', {value: 'b'.repeat(100_001)}) as HTMLInputElement;

            frame.draw([['attributes', 1, {value: 'b'}]]);

            expect(input).toHaveValue('b');
            expect(input.readOnly).toBe(false);
        });

        it('counts the texts inside a textarea as its value, also when they change', () => {
            const {draw, getErrors, root} = createTestRenderer();

            draw([
                ['create', 1, 'textarea'],
                ['attributes', 1, {}],
                ['createText', 2, 'a'.repeat(100_000)],
                ['createText', 3, 'b'],
                ['append', 1, 2],
                ['append', 0, 1],
            ]);

            const area = root.querySelector('textarea')!;

            expect(area.readOnly).toBe(false);

            for (const [operation, isReadOnly] of [
                [['append', 1, 3], true],
                [['setText', 3, ''], false],
                [['setText', 3, 'c'], true],
                [['attributes', 1, {rows: 3}], true],
                [['attributes', 1, {value: 'short'}], false],
                [['attributes', 1, {}], true],
                [['remove', 3], false],
                [['attributes', 1, {readOnly: true}], true],
                [['setText', 2, 'short'], true],
                [['attributes', 1, {}], false],
            ] as const) {
                draw([operation]);

                expect(area.readOnly).toBe(isReadOnly);
            }

            expect(getErrors()).toHaveLength(1);
        });

        it('chooses and sends every option whole', () => {
            const frame = createTestRenderer();

            const values = Array.from({length: 1200}, (_, index) => `${index}`);

            values[0] = 'y'.repeat(3000);

            const select = frame.drawElement('select', {multiple: true, value: values}) as HTMLSelectElement;

            frame.draw(
                values.flatMap((value, index) => [
                    ['create', index + 10, 'option'],
                    ['attributes', index + 10, {value}],
                    ['append', 1, index + 10],
                ])
            );

            expect(select.selectedOptions).toHaveLength(1200);
            expect(frame.renderer.readTarget(frame.renderer.findElement(select)!).value).toEqual(values);
        });
    });

    describe('limits of one kind of element', () => {
        const tooManyNames = Object.fromEntries(Array.from({length: 61}, (_, index) => [`name${index}`, 1]));

        it.each([
            ['attributes', tooManyNames],
            ['styles', {style: tooManyNames}],
            ['a value that is no object', null],
        ])('counts an element further after a refused change with %s', (_, refusedAttributes) => {
            const frame = createTestRenderer();

            const style = {position: 'absolute'};

            frame.draw(
                Array.from({length: 100}, (_unused, index) => [
                    ['create', index + 1, 'p'],
                    ['attributes', index + 1, {style}],
                    ['append', 0, index + 1],
                ]).flat()
            );

            frame.draw([['attributes', 1, refusedAttributes]]);

            expect(frame.drawElement('p', {style}, 101)).not.toHaveAttribute('style');
            expect(frame.root.querySelectorAll('[style]')).toHaveLength(100);

            frame.draw([['remove', 1]]);

            expect(frame.drawElement('p', {style}, 102)).toHaveAttribute('style', 'position: absolute;');
        });
    });

    describe('operations', () => {
        it('reports an operation that throws and applies the rest', () => {
            const frame = createTestRenderer();

            vi.spyOn(Element.prototype, 'setAttribute').mockImplementationOnce(() => {
                throw new Error('Broken attribute');
            });

            const {draw, getErrors, root} = createTestRenderer();

            draw([
                ['create', 1, 'p'],
                ['attributes', 1, {title: 'x'}],
                ['append', 0, 1],
                ['createText', 2, 'drawn'],
                ['append', 1, 2],
            ]);

            expect(root).toHaveTextContent('drawn');
            expect(getErrors()).toEqual([
                {kind: 'renderError', message: 'Broken attribute', op: 'attributes', version: 1},
            ]);
            expect(frame.messages).toEqual([]);
        });

        it.each([
            [['append', 0, 99]],
            [['append', 99, 1]],
            [['append', 0, 0]],
            [['append', 2, 1]],
            [['append', 1, 1]],
            [['append', 3, 1]],
            [['append', '0', '1']],
            [['append', 0, NaN]],
            [['append', 0]],
            [['attributes', 0, {title: 'x'}]],
            [['attributes', 2, {title: 'x'}]],
            [['create', 0, 'b']],
            [['create', 1, 'b']],
            [['create', 2, 'b']],
            [['create', -1, 'b']],
            [['create', 1.5, 'b']],
            [['create', Infinity, 'b']],
            [['create', '7', 'b']],
            [['create', null, 'b']],
            [['createText', 1, 'x']],
            [['createText', 7, {}]],
            [['createText', 7]],
            [['focus', 0]],
            [['focus', 2]],
            [['focus', 99]],
            [['insertBefore', 0, 3, 99]],
            [['insertBefore', 0, 3, 2]],
            [['insertBefore', 0, 3, null]],
            [['insertBefore', 0, 3, 3]],
            [['remove', 0]],
            [['remove', 99]],
            [['remove']],
            [['scrollIntoView', 0]],
            [['setText', 1, 'x']],
            [['setText', 2, 5]],
            [['constructor', 1]],
            [['__proto__', 1]],
            [['hide', 1, true]],
            [[]],
            [[['create'], 7, 'b']],
            [[null, null]],
            [null],
            [undefined],
            ['create'],
            [{0: 'create', 1: 7, 2: 'b'}],
        ])('refuses %j and changes nothing', (operation) => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'p'],
                ['createText', 2, 'text'],
                ['append', 1, 2],
                ['append', 0, 1],
                ['create', 3, 'i'],
                ['append', 1, 3],
            ]);

            const before = frame.root.innerHTML;

            frame.draw([operation, ['setText', 2, 'next']]);

            expect(frame.root.innerHTML).toBe(before.replace('text', 'next'));
            expect(frame.getErrors()).toHaveLength(1);
        });

        it('refuses a node inside itself', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'div'],
                ['create', 2, 'div'],
                ['create', 3, 'div'],
                ['append', 1, 2],
                ['append', 2, 3],
                ['append', 0, 1],
                ['append', 3, 1],
                ['append', 3, 2],
            ]);

            expect(frame.root.innerHTML).toBe('<div><div><div></div></div></div>');
            expect(frame.getErrors()).not.toHaveLength(0);
        });

        it('forgets a removed node with everything in it', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'div'],
                ['create', 2, 'p'],
                ['createText', 3, 'x'],
                ['append', 2, 3],
                ['append', 1, 2],
                ['append', 0, 1],
                ['remove', 1],
            ]);

            expect(frame.root).toBeEmptyDOMElement();
            expect(frame.messages).toEqual([]);

            for (const operation of [
                ['append', 0, 2],
                ['setText', 3, 'y'],
                ['remove', 2],
            ]) {
                frame.draw([operation]);
            }

            expect(frame.getErrors().map(({op}) => op)).toEqual(['append', 'setText', 'remove']);
        });

        it('lets a deep part take the place of another one', () => {
            const frame = createTestRenderer();

            const nest = (firstId: number, depth: number) =>
                Array.from({length: depth}, (_, index) => [
                    ['create', firstId + index, 'div'],
                    ['append', index === 0 ? 1 : firstId + index - 1, firstId + index],
                ]).flat();

            frame.draw([['create', 1, 'div'], ...nest(100, 50), ['remove', 100]]);
            frame.draw([...nest(200, 50), ['create', 2, 'div'], ['append', 2, 200]]);
            frame.draw([
                ...Array.from({length: 20}, (_, index) => ['create', index + 10, 'div']),
                ...Array.from({length: 19}, (_, index) => ['append', index + 10, index + 11]),
                ['append', 0, 10],
                ['append', 29, 1],
            ]);

            expect(frame.messages).toEqual([]);
            expect(frame.root.querySelectorAll('div')).toHaveLength(21);
        });

        it('keeps the height of a parent that loses one of two deep parts', () => {
            const frame = createTestRenderer();

            frame.draw([
                ...Array.from({length: 200}, (_, index) => ['create', index + 1, 'div']),
                ...Array.from({length: 49}, (_, index) => ['append', index + 1, index + 2]),
                ...Array.from({length: 49}, (_, index) => ['append', index + 51, index + 52]),
                ['append', 101, 1],
                ['append', 101, 51],
                ['remove', 51],
                ...Array.from({length: 20}, (_, index) => ['append', index + 102, index + 103]),
                ['append', 0, 102],
            ]);

            expect(frame.messages).toEqual([]);

            frame.draw([['append', 122, 101]]);

            expect(frame.getErrors()).toHaveLength(1);
        });

        it('refuses a list inside a list, however it gets there', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'select'],
                ['create', 2, 'select'],
                ['append', 1, 2],
                ['create', 3, 'optgroup'],
                ['append', 1, 3],
                ['append', 3, 2],
                ['create', 4, 'div'],
                ['append', 4, 2],
                ['append', 3, 4],
                ['append', 0, 1],
                ['append', 0, 4],
            ]);

            expect(frame.root.querySelectorAll('select')).toHaveLength(2);
            expect(frame.root.querySelector('select select')).toBeNull();
            expect(frame.getErrors()).toHaveLength(1);
        });

        it('refuses an option inside an option', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'option'],
                ['create', 2, 'option'],
                ['create', 3, 'span'],
                ['append', 3, 2],
                ['append', 1, 3],
                ['append', 0, 1],
            ]);

            expect(frame.root.innerHTML).toBe('<option></option>');
            expect(frame.getErrors()).toHaveLength(1);
        });

        it('bounds the depth of the tree, however it is built', () => {
            const frame = createTestRenderer();

            frame.draw([
                ...Array.from({length: 300}, (_, index) => ['create', index + 1, 'div']),
                ...Array.from({length: 299}, (_, index) => ['append', index + 1, index + 2]),
                ['append', 0, 1],
            ]);
            frame.draw([
                ...Array.from({length: 299}, (_, index) => ['append', 300 - index - 1, 300 - index]),
                ['append', 0, 1],
            ]);

            const getDepth = (element: Element): number =>
                1 + Math.max(0, ...[...element.children].map((child) => getDepth(child)));

            expect(getDepth(frame.root)).toBeLessThanOrEqual(65);
            expect(frame.getErrors()).not.toHaveLength(0);
        });

        it.each([
            null,
            undefined,
            'x',
            5,
            [],
            {},
            {kind: 'ui'},
            {kind: 'ui', operations: [], version: 2},
            {kind: 'ui', operations: 'create', version: 1},
            {kind: 'ui', operations: {length: 3}, version: 1},
            {kind: 'call', operations: [], version: 1},
        ])('survives the message %j', (message) => {
            const frame = createTestRenderer();

            frame.renderer.apply(message as never);

            expect(frame.getErrors()).toHaveLength(1);

            frame.drawElement('p');

            expect(frame.root.innerHTML).toBe('<p></p>');
        });

        it.each([NaN, Infinity, -1, '5', null, undefined, {}])('survives the acknowledgement %j', (acknowledgement) => {
            const frame = createTestRenderer();

            frame.draw(
                [
                    ['create', 1, 'p'],
                    ['append', 0, 1],
                ],
                acknowledgement
            );

            expect(frame.root.innerHTML).toBe('<p></p>');
        });

        it('reads a sparse list', () => {
            const frame = createTestRenderer();

            const operations: unknown[] = [];

            operations[1000] = ['create', 1, 'p'];
            operations[2000] = ['append', 0, 1];

            frame.draw(operations);

            expect(frame.root.innerHTML).toBe('<p></p>');
            expect(frame.getErrors()).toHaveLength(1);
        });

        it('limits reports in number and length', () => {
            vi.useFakeTimers({toFake: ['performance']});

            const frame = createTestRenderer();

            const createTags = (prefix: string) =>
                Array.from({length: 100}, (_, index) => [
                    'create',
                    `${prefix}${index}`.length + index * 1000,
                    `${prefix}${index}-${'x'.repeat(50_000)}`,
                ]);

            frame.draw(createTags('tag'));
            frame.draw(Array(500).fill(['remove', 999_999]));

            expect(frame.getErrors()).toHaveLength(10);
            expect(Math.max(...frame.getErrors().map(({message}) => message.length))).toBeLessThanOrEqual(300);

            vi.advanceTimersByTime(60_001);

            frame.draw(Array(500).fill(['remove', 999_999]));

            expect(frame.getErrors()).toHaveLength(11);
        });
    });

    describe('names on elements', () => {
        const NAMES = [
            'createElement',
            'createTextNode',
            'hasFocus',
            'getElementById',
            'body',
            'parentNode',
            'appendChild',
            'insertBefore',
            'removeChild',
            'remove',
            'setAttribute',
            'removeAttribute',
            'style',
            'id',
            'elements',
            'contains',
        ];

        it('goes on after a form takes the name of a function of the document', () => {
            const frame = createTestRenderer();

            const forms = NAMES.map(() => document.createElement('form'));

            NAMES.forEach((name, index) => forms[index].setAttribute('name', name));

            frame.root.after(...forms);

            expect(Reflect.get(document, 'createElement')).toBe(forms[0]);

            frame.draw([
                ['create', 1, 'p'],
                ['createText', 2, 'drawn'],
                ['append', 1, 2],
                ['append', 0, 1],
                ['focus', 1],
                ['scrollIntoView', 1],
            ]);

            forms.forEach((form) => form.remove());

            expect(frame.root.innerHTML).toBe('<p>drawn</p>');
            expect(frame.messages).toEqual([]);
        });

        it('goes on after fields in a form take the names of its functions', () => {
            const frame = createTestRenderer();

            const form = frame.drawElement('form', {}, 1);

            frame.draw(
                NAMES.flatMap((name, index) => [
                    ['create', index + 10, 'input'],
                    ['attributes', index + 10, {id: name, name}],
                    ['append', 1, index + 10],
                ])
            );

            const fields = form.querySelectorAll('input');

            NAMES.forEach((name, index) => Object.defineProperty(form, name, {value: fields[index]}));

            frame.draw([
                ['attributes', 1, {style: {color: 'red'}, title: 'x'}],
                ['create', 2, 'p'],
                ['insertBefore', 1, 2, 10],
                ['append', 0, 1],
            ]);

            expect(form.getAttribute('style')).toBe('color: red;');
            expect(form.firstElementChild!.localName).toBe('p');

            frame.draw([['remove', 1]]);

            expect(frame.root).toBeEmptyDOMElement();
            expect(frame.messages).toEqual([]);
        });
    });

    describe('focus and scrolling', () => {
        const prepare = (hasFocus: boolean) => {
            const hasFocusMock = vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(hasFocus);
            const focusMock = vi.spyOn(HTMLElement.prototype, 'focus');

            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'input'],
                ['append', 0, 1],
                ['create', 2, 'button'],
                ['append', 0, 2],
            ]);

            return {focusMock, frame, hasFocusMock};
        };

        it('moves the focus only while the document has it, without scrolling the page around the frame', () => {
            const {focusMock, frame, hasFocusMock} = prepare(false);

            frame.draw([['focus', 1]]);

            expect(focusMock).not.toHaveBeenCalled();
            expect(document.body).toHaveFocus();

            hasFocusMock.mockReturnValue(true);

            frame.draw([]);

            expect(focusMock).not.toHaveBeenCalled();

            frame.draw([['focus', 1]]);

            expect(frame.root.querySelector('input')).toHaveFocus();
            expect(focusMock.mock.calls).toEqual([[{preventScroll: true}]]);
        });

        it('moves the focus once, after all other operations', () => {
            const {focusMock, frame} = prepare(true);

            frame.draw([...Array.from({length: 100}, (_, index) => ['focus', (index % 2) + 1]), ['setText', 99, 'x']]);

            expect(focusMock).toHaveBeenCalledTimes(1);
            expect(frame.root.querySelector('button')).toHaveFocus();

            frame.draw([
                ['focus', 1],
                ['remove', 1],
            ]);

            expect(focusMock).toHaveBeenCalledTimes(1);
        });

        it('moves the focus of a file field to its input', () => {
            const {frame} = prepare(true);

            const container = frame.drawElement('filefield', {fileField: describeFileField()}, 3);

            frame.draw([['focus', 3]]);

            const input = container.querySelector('input')!;

            expect(input).toHaveFocus();
            expect(frame.renderer.wasFocusedByApp(frame.renderer.findElement(input)!, performance.now())).toBe(true);
        });

        it('knows for half a second that the app moved the focus to an element', () => {
            vi.useFakeTimers({toFake: ['performance']});

            const {frame, hasFocusMock} = prepare(false);

            const button = frame.renderer.findElement(frame.root.querySelector('button'))!;
            const input = frame.renderer.findElement(frame.root.querySelector('input'))!;

            frame.draw([['focus', 1]]);

            const focusedAt = performance.now();

            expect(frame.renderer.wasFocusedByApp(input, focusedAt)).toBe(false);

            hasFocusMock.mockReturnValue(true);

            frame.draw([['focus', 1]]);

            vi.advanceTimersByTime(4000);

            expect(frame.renderer.wasFocusedByApp(input, focusedAt - 100)).toBe(true);
            expect(frame.renderer.wasFocusedByApp(input, focusedAt + 499)).toBe(true);
            expect(frame.renderer.wasFocusedByApp(input, focusedAt + 500)).toBe(false);
            expect(frame.renderer.wasFocusedByApp(button, focusedAt)).toBe(false);
        });

        it('still knows it after the app tried to focus another element', () => {
            const {frame} = prepare(true);

            const input = frame.root.querySelector('input')!;

            frame.draw([['focus', 1]]);
            frame.draw([['attributes', 2, {disabled: true}]]);
            frame.draw([['focus', 2]]);

            expect(input).toHaveFocus();
            expect(frame.renderer.wasFocusedByApp(frame.renderer.findElement(input)!, performance.now())).toBe(true);
        });

        it('scrolls only while the document has the focus, and only inside the frame', () => {
            const scrollIntoView = vi.fn();

            HTMLElement.prototype.scrollIntoView = scrollIntoView;

            vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(function (this: Element) {
                return {bottom: 520, left: 0, right: 0, top: this.localName === 'button' ? 500 : 0} as DOMRect;
            });

            const {frame, hasFocusMock} = prepare(false);

            frame.draw([['scrollIntoView', 2]]);

            expect(frame.root.scrollTop).toBe(0);

            hasFocusMock.mockReturnValue(true);

            frame.draw([['scrollIntoView', 2]]);

            expect(frame.root.scrollTop).toBe(500);
            expect(scrollIntoView).not.toHaveBeenCalled();
        });
    });

    describe('charts', () => {
        const HOSTILE_LABEL = '<img src=x onerror=alert(1)>';

        const readShownText = (element: Element | null) => element?.textContent;

        const drawChart = (changes: Parameters<typeof createTestChart>[0] = {}, width = 600) => {
            const sizes = installTestResizeObserver(width);

            const frame = createTestRenderer();

            const container = frame.drawElement('chart', {chart: JSON.stringify(createTestChart(changes))});

            return {container, frame, sizes};
        };

        it('draws the title, the shapes, a legend and the note', () => {
            const {container, frame} = drawChart({note: 'Not all groups are shown', seriesCount: 2});

            expect(container.localName).toBe('div');
            expect(readShownText(container.querySelector('.chart-title'))).toBe('Requests');
            expect(container.querySelectorAll('.chart-plot svg path')).toHaveLength(6);
            expect(container.querySelectorAll('.chart-legend-item')).toHaveLength(2);
            expect(readShownText(container.querySelector('.chart-note'))).toBe('Not all groups are shown');
            expect(frame.messages).toEqual([]);
        });

        it('has no legend for one series', () => {
            expect(drawChart().container.querySelector('.chart-legend')).toBeNull();
        });

        it.each(['bar', 'line', 'pie'] as const)('shows hostile texts of a %s only as text', (type) => {
            const {container, frame} = drawChart({
                categories: type === 'pie' ? [HOSTILE_LABEL] : [HOSTILE_LABEL, HOSTILE_LABEL],
                note: HOSTILE_LABEL,
                series: [0, 1].map((color) => ({
                    color,
                    label: HOSTILE_LABEL,
                    values: type === 'pie' ? [1] : [1, 2],
                })),
                title: HOSTILE_LABEL,
                type,
            });

            container.querySelector<HTMLElement>('.chart-plot')!.focus();

            for (const selector of [
                '.chart-title',
                '.chart-legend-item',
                '.chart-note',
                '.chart-box [dir=auto]',
                'th[scope=row]',
            ]) {
                expect(readShownText(container.querySelector(selector))).toBe(HOSTILE_LABEL);
            }

            const elements = [container, ...container.querySelectorAll('*')];

            const names = new Set(elements.map(({localName}) => localName));

            expect(
                [...names].filter(
                    (name) =>
                        !'circle div g line path rect span svg table tbody td th thead tr'.split(' ').includes(name)
                )
            ).toEqual([]);

            for (const {attributes} of elements) {
                for (const {name, value} of attributes) {
                    expect(name === 'aria-label' || !/img|onerror|</.test(value)).toBe(true);
                    expect(name).not.toMatch(/^on|href|src/);
                }
            }

            expect(frame.messages).toEqual([]);
        });

        it('does not depend on labels being different', () => {
            const {container} = drawChart({
                categories: ['Ann', 'Ann'],
                series: [0, 1].map((color) => ({color, label: 'Total', values: [1, 2]})),
            });

            expect(container.querySelectorAll('path')).toHaveLength(4);
            expect(container.querySelectorAll('.chart-label')).toHaveLength(2);
            expect(container.querySelectorAll('.chart-legend-item')).toHaveLength(2);
        });

        it.each([
            ['a class', {className: 'app-card'}],
            ['a style', {style: {display: 'none'}}],
            ['another attribute', {id: 'a'}],
            ['an attribute no element has', {onclick: 'alert(1)'}],
            ['an attribute for data', {'data-x': 'a'}],
        ])('refuses %s and keeps the chart', (_, attributes) => {
            const {container, frame} = drawChart();

            const description = JSON.stringify(createTestChart({title: 'Costs'}));

            frame.draw([['attributes', 1, {...attributes, chart: description}]]);

            expect(getAttributes(container)).toEqual({class: 'chart'});
            expect(readShownText(container.querySelector('.chart-title'))).toBe('Costs');
            expect(frame.getErrors()).toEqual([
                {
                    kind: 'renderError',
                    message: `The attribute '${Object.keys(attributes)[0]}' is not available in a chart.`,
                    op: 'attributes',
                    version: 1,
                },
            ]);
        });

        it('refuses a child', () => {
            const {container, frame} = drawChart();

            const {innerHTML} = container;

            frame.draw([
                ['create', 2, 'p'],
                ['createText', 3, 'a'],
                ['append', 1, 2],
                ['append', 1, 3],
            ]);

            expect(container.innerHTML).toBe(innerHTML);
            expect(frame.getErrors()).toEqual([
                {kind: 'renderError', message: 'A chart cannot have children.', op: 'append', version: 1},
            ]);
        });

        it.each(['select', 'option', 'textarea'])('refuses a chart inside the element %s', (tag) => {
            const {container, frame} = drawChart();

            frame.draw([
                ['create', 2, tag],
                ['append', 0, 2],
                ['append', 2, 1],
                ['create', 3, 'div'],
                ['append', 3, 1],
                ['append', 2, 3],
            ]);

            const list = frame.root.querySelector(tag)!;

            expect(list.contains(container)).toBe(false);
            expect(list.querySelector('div')).toBeNull();
            expect(frame.getErrors()).toEqual([
                {
                    kind: 'renderError',
                    message: `A chart cannot be inside the element '${tag}'.`,
                    op: 'append',
                    version: 1,
                },
            ]);
        });

        it('has no attribute chart on another element', () => {
            const frame = createTestRenderer();

            const element = frame.drawElement('p', {chart: JSON.stringify(createTestChart())});

            expect(element).toBeEmptyDOMElement();
            expect(frame.getErrors()).toHaveLength(1);
        });

        it('reports an invalid description once and keeps the last valid chart', () => {
            const {container, frame, sizes} = drawChart();

            const {innerHTML} = container;

            for (const chart of ['{', '[]', 3, JSON.stringify(createTestChart({format: 'x'})), undefined]) {
                frame.draw([['attributes', 1, {chart}]]);
            }

            expect(container.innerHTML).toBe(innerHTML);
            expect(sizes.countDrawings()).toBe(1);
            expect(frame.getErrors()).toEqual([
                {
                    kind: 'renderError',
                    message: 'The description of the chart is not valid.',
                    op: 'attributes',
                    version: 1,
                },
            ]);
        });

        it('shows a sentence for a text that is too long and keeps nothing of that text', () => {
            const {container, frame} = drawChart();

            for (let count = 0; count < 5; count++) {
                frame.draw([['attributes', 1, {chart: `${count}`.repeat(600_000)}]]);
            }

            expect(container.textContent).toBe('This chart has too many points to show');
            expect(frame.messages).toEqual([]);
        });

        it('tells the elements of a chart apart from the elements of the app', () => {
            const {container, frame} = drawChart();

            const chartElement = frame.renderer.findElement(container.querySelector('path'));

            expect(chartElement?.node).toBe(container);
            expect(frame.renderer.readTarget(chartElement!)).toEqual({id: '', name: '', type: '', value: undefined});
        });

        it('draws nothing when the description is the same', () => {
            const {frame, sizes} = drawChart();

            frame.draw([['attributes', 1, {chart: JSON.stringify(createTestChart())}]]);

            expect(sizes.countDrawings()).toBe(1);

            frame.draw([['attributes', 1, {chart: JSON.stringify(createTestChart({title: 'Costs'}))}]]);

            expect(sizes.countDrawings()).toBe(2);
        });

        it('draws only once for many descriptions in one message', () => {
            const {container, frame, sizes} = drawChart();

            frame.draw(
                Array.from({length: 60}, (_, index) => [
                    'attributes',
                    1,
                    {chart: JSON.stringify(createTestChart({title: `Title ${index}`}))},
                ])
            );

            expect(sizes.countDrawings()).toBe(2);
            expect(readShownText(container.querySelector('.chart-title'))).toBe('Title 59');
        });

        it('never draws a chart that is removed in the same message', () => {
            const sizes = installTestResizeObserver(600);

            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'chart'],
                ['attributes', 1, {chart: JSON.stringify(createTestChart())}],
                ['append', 0, 1],
                ['remove', 1],
            ]);

            expect(sizes.countDrawings()).toBe(0);
            expect(sizes.countObserved()).toBe(0);
            expect(frame.messages).toEqual([]);
        });

        it('observes nothing after a part with a chart is removed', () => {
            const {frame, sizes} = drawChart();

            frame.draw([
                ['create', 2, 'div'],
                ['append', 2, 1],
                ['append', 0, 2],
            ]);

            expect(sizes.countObserved()).toBe(1);

            frame.draw([['remove', 2]]);

            expect(sizes.countObserved()).toBe(0);
            expect(frame.root).toBeEmptyDOMElement();
        });

        it('draws a chart before it moves the focus', () => {
            const {frame} = drawChart();

            const shapeCounts: number[] = [];

            vi.spyOn(document, 'hasFocus').mockReturnValue(true);

            frame.draw([
                ['create', 2, 'button'],
                ['append', 0, 2],
            ]);

            frame.root
                .querySelector('button')!
                .addEventListener('focus', () => shapeCounts.push(frame.root.querySelectorAll('path').length));

            frame.draw([
                ['attributes', 1, {chart: JSON.stringify(createTestChart({categoryCount: 9}))}],
                ['focus', 2],
            ]);

            expect(shapeCounts).toEqual([9]);
        });
    });
});
