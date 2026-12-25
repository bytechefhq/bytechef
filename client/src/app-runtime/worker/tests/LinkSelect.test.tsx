import {act, cleanup, fireEvent, render, screen, within} from '@testing-library/react';
import {StrictMode, useEffect, useState} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {LinkSelectProps} from '../LinkSelect';
import type {LinkValueI} from '../links';
import type {CallMessageI} from '../protocol';

const MORE_ENTRIES = 'More entries exist. Type to find them.';

const toOption = (id: number | string, label: string, values: Record<string, unknown> = {}): LinkValueI => ({
    id,
    label,
    values: {name: label, ...values},
});

const ADAMS = toOption(4, 'adams');
const SMITH = toOption(1, 'smith');

describe('LinkSelect', () => {
    let LinkSelect: (typeof import('../LinkSelect'))['LinkSelect'];
    let calls: CallMessageI[];
    let refreshAfterWrite: (typeof import('../tableWrites'))['refreshAfterWrite'];
    let settleRequest: (typeof import('../calls'))['settleRequest'];

    const answer = async (call: CallMessageI, options: LinkValueI[], isTruncated = false) => {
        await act(async () =>
            settleRequest({id: call.id, kind: 'result', value: structuredClone({isTruncated, options}), version: 1})
        );
    };

    const refuse = async (call: CallMessageI, error: string) => {
        await act(async () => settleRequest({error, id: call.id, kind: 'result', version: 1}));
    };

    const advance = async (milliseconds: number) => {
        await act(async () => {
            await vi.advanceTimersByTimeAsync(milliseconds);
        });
    };

    const write = async (key: string, count = 1) => {
        await act(async () => {
            await Promise.all(Array.from({length: count}, () => refreshAfterWrite(key, Promise.resolve())));
        });
    };

    const createElement = (props: Partial<LinkSelectProps> = {}) => (
        <LinkSelect
            column="customer"
            label="Customer"
            onChange={() => undefined}
            tableKey="requests"
            value={null}
            {...props}
        />
    );

    const renderPicker = (props: Partial<LinkSelectProps> = {}) => {
        const onChange = vi.fn();

        const {rerender, ...view} = render(createElement({onChange, ...props}));

        return {
            ...view,
            onChange,
            update: (nextProps: Partial<LinkSelectProps>) => rerender(createElement({onChange, ...nextProps})),
        };
    };

    const renderForm = (initialValue: LinkSelectProps['value'] = null, props: Partial<LinkSelectProps> = {}) => {
        const changes = vi.fn();

        const TestForm = () => {
            const [value, setValue] = useState(initialValue);

            return createElement({
                ...props,
                onChange: (id, option) => {
                    changes(id, option);

                    setValue(id);
                },
                value,
            });
        };

        render(<TestForm />);

        return changes;
    };

    const getSelect = () => screen.getByRole<HTMLSelectElement>('combobox');
    const getSearch = () => screen.getByRole<HTMLInputElement>('searchbox');
    const getShownTexts = () => [...getSelect().options].map(({text}) => text);
    const getChosenText = () => getSelect().selectedOptions[0]?.text;
    const choose = (value: string) => fireEvent.change(getSelect(), {target: {value}});
    const type = (value: string) => fireEvent.change(getSearch(), {target: {value}});

    beforeEach(async () => {
        vi.resetModules();
        vi.useFakeTimers();

        calls = [];

        vi.spyOn(self, 'postMessage').mockImplementation((message: unknown) => {
            calls.push(structuredClone(message) as CallMessageI);
        });

        ({LinkSelect} = await import('../LinkSelect'));
        ({refreshAfterWrite} = await import('../tableWrites'));
        ({settleRequest} = await import('../calls'));
    });

    afterEach(() => {
        cleanup();

        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    describe('loading', () => {
        it('asks for 50 choices at once, in a form that the viewer takes', async () => {
            const {toCallRequest} = await import('../../viewer/frameCalls');

            renderPicker();

            const call = {column: 'customer', key: 'requests', limit: 50, method: 'options', offset: 0, search: ''};

            expect(calls).toEqual([{...call, id: expect.any(Number), kind: 'call', version: 1}]);
            expect(toCallRequest({...calls[0]})).toEqual(call);
        });

        it('shows the choices in the order of the server', async () => {
            renderPicker();

            expect(getShownTexts()).toEqual(['No entry']);
            expect(screen.getByRole('status')).toHaveTextContent('Loading…');

            await answer(calls[0], [ADAMS, SMITH]);

            expect(getShownTexts()).toEqual(['No entry', 'adams', 'smith']);
            expect(screen.getByRole('status')).toBeEmptyDOMElement();
            expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();
        });

        it('says that there are no entries', async () => {
            renderPicker();

            await answer(calls[0], []);

            expect(screen.getByRole('status')).toHaveTextContent('No entries found');
        });

        it('shows the error of a failed first load', async () => {
            renderPicker({value: SMITH});

            await refuse(calls[0], 'The app may not do this');

            expect(screen.getByRole('alert')).toHaveTextContent('The app may not do this');
            expect(screen.getByRole('status')).toBeEmptyDOMElement();
            expect(getChosenText()).toBe('smith');
        });

        it.each([
            ['nothing', null],
            ['no list', {isTruncated: false}],
            ['an entry without an id', {isTruncated: false, options: [{label: 'x', values: {}}]}],
        ])('shows an error for an answer with %s', async (_, value) => {
            renderPicker();

            await act(async () => settleRequest({id: calls[0].id, kind: 'result', value, version: 1}));

            expect(screen.getByRole('alert')).toHaveTextContent('The server sent an answer the app cannot read.');
        });

        it.each([{column: ''}, {tableKey: undefined}])(
            'names what is missing with %j and asks nothing',
            async (props) => {
                renderPicker(props as Partial<LinkSelectProps>);

                await advance(0);

                expect(screen.getByRole('alert')).toHaveTextContent("LinkSelect needs 'tableKey' and 'column'");
                expect(calls).toEqual([]);
            }
        );

        it('works in strict mode', async () => {
            render(<StrictMode>{createElement()}</StrictMode>);

            for (const call of [...calls]) {
                await answer(call, [SMITH]);
            }

            expect(getShownTexts()).toEqual(['No entry', 'smith']);
        });
    });

    describe('trying again', () => {
        const getButton = () => screen.getByRole('button', {name: 'Try again'});

        it('loads the choices after a failed first load, without submitting the form around it', async () => {
            const onClick = vi.fn();
            const onKeyDown = vi.fn();
            const onSubmit = vi.fn();

            render(
                <form onClick={onClick} onKeyDown={onKeyDown} onSubmit={onSubmit}>
                    {createElement({required: true})}
                </form>
            );

            expect(screen.queryByRole('button')).not.toBeInTheDocument();

            await refuse(calls[0], 'The server could not be reached');

            expect(getButton()).toHaveAttribute('type', 'button');
            expect(getButton()).toHaveAccessibleDescription('Customer The server could not be reached');

            fireEvent.keyDown(getButton(), {key: 'Enter'});
            fireEvent.click(getButton());

            expect(calls).toHaveLength(2);
            expect(calls[1]).toMatchObject({column: 'customer', key: 'requests', method: 'options', search: ''});

            await answer(calls[1], [ADAMS, SMITH]);

            expect(getShownTexts()).toEqual(['Choose…', 'adams', 'smith']);
            expect(screen.queryByRole('button')).not.toBeInTheDocument();
            expect(screen.queryByRole('alert')).not.toBeInTheDocument();
            expect([onClick, onKeyDown, onSubmit].map(({mock}) => mock.calls.length)).toEqual([0, 0, 0]);
        });

        it('announces the loading and the next error, and sends one call at a time', async () => {
            renderPicker();

            await refuse(calls[0], 'Busy');

            const button = getButton();

            button.focus();

            fireEvent.click(button);

            expect(screen.getByRole('status')).toHaveTextContent('Loading…');
            expect(screen.queryByRole('alert')).not.toBeInTheDocument();
            expect(getButton()).toBe(button);
            expect(button).toHaveFocus();

            fireEvent.click(button);
            fireEvent.click(button);

            await refuse(calls[1], 'Busy');

            expect(screen.getByRole('alert')).toHaveTextContent('Busy');
            expect(screen.getByRole('status')).toBeEmptyDOMElement();
            expect(button).toHaveFocus();
            expect(calls).toHaveLength(2);
        });

        it('moves the focus from the button to the list', async () => {
            renderPicker();

            await refuse(calls[0], 'Busy');

            getButton().focus();

            fireEvent.click(getButton());

            await answer(calls[1], [ADAMS]);

            expect(getSelect()).toHaveFocus();
        });

        it('leaves the focus where the person went meanwhile', async () => {
            render(
                <>
                    {createElement()}
                    <input aria-label="Note" />
                </>
            );

            await refuse(calls[0], 'Busy');

            getButton().focus();

            fireEvent.click(getButton());

            screen.getByLabelText('Note').focus();

            await answer(calls[1], [ADAMS]);

            expect(screen.getByLabelText('Note')).toHaveFocus();
        });

        it('shows the error of the app and that of the load', async () => {
            const {update} = renderPicker({error: 'Choose a customer'});

            await refuse(calls[0], 'Busy');

            expect(screen.getAllByRole('alert').map(({textContent}) => textContent)).toEqual([
                'Choose a customer',
                'Busy',
            ]);
            expect(getSelect()).toHaveAccessibleDescription(expect.stringContaining('Choose a customer Busy'));

            update({});

            expect(screen.getByRole('alert')).toHaveTextContent('Busy');
        });

        it('serves every picker that shares the load', async () => {
            render(
                <>
                    {createElement()}
                    {createElement()}
                </>
            );

            await refuse(calls[0], 'Busy');

            fireEvent.click(screen.getAllByRole('button')[1]);

            expect(screen.getAllByRole('status').map(({textContent}) => textContent)).toEqual(['Loading…', 'Loading…']);

            await answer(calls[1], [ADAMS]);

            expect(screen.getAllByRole('option', {name: 'adams'})).toHaveLength(2);
            expect(screen.queryByRole('button')).not.toBeInTheDocument();
        });

        it('loads the search that failed', async () => {
            renderPicker();

            await answer(calls[0], [ADAMS], true);

            type('smi');

            await advance(300);
            await refuse(calls[1], 'Busy');

            fireEvent.click(getButton());

            expect(calls[2].search).toBe('smi');

            await answer(calls[2], [SMITH]);

            expect(getShownTexts()).toEqual(['No entry', 'smith']);
        });
    });

    describe('the value', () => {
        it('is always an option, also before the choices come and when it is not among them', async () => {
            const {update} = renderPicker({value: SMITH});

            expect(getChosenText()).toBe('smith');

            await answer(calls[0], [ADAMS], true);

            expect(getChosenText()).toBe('smith');
            expect(getShownTexts()).toEqual(['No entry', 'smith', 'adams']);

            update({value: ADAMS});

            expect(getShownTexts()).toEqual(['No entry', 'adams']);
            expect(getChosenText()).toBe('adams');
        });

        it('has a name when it is only an id', async () => {
            renderPicker({value: 12});

            expect(getChosenText()).toBe('Entry 12');

            await answer(calls[0], [toOption(12, 'clark')]);

            expect(getChosenText()).toBe('clark');
        });

        it('keeps the name of an earlier choice when only its id is left', async () => {
            const changes = renderForm();

            await answer(calls[0], [ADAMS, SMITH], true);

            choose('1');

            expect(changes).toHaveBeenCalledExactlyOnceWith(1, SMITH);

            type('ada');

            await advance(300);
            await answer(calls[1], [ADAMS]);

            expect(getChosenText()).toBe('smith');
            expect(changes).toHaveBeenCalledTimes(1);
        });

        it('stays when its row is removed', async () => {
            const changes = renderForm(1);

            await answer(calls[0], [ADAMS, SMITH]);
            await write('customers');
            await answer(calls[1], [ADAMS]);

            expect(getChosenText()).toBe('smith');
            expect(changes).not.toHaveBeenCalled();
        });

        it.each([undefined, ''])('counts as none when it is %j', (value) => {
            renderPicker({value: value as unknown as null});

            expect(getSelect()).toHaveValue('');
        });

        it('is given back in the form it came', async () => {
            const big = toOption('9007199254740993', 'big');

            const {onChange} = renderPicker();

            await answer(calls[0], [big, SMITH]);

            choose('9007199254740993');
            choose('1');

            expect(onChange.mock.calls).toEqual([
                ['9007199254740993', big],
                [1, SMITH],
            ]);
        });

        it('stays on screen when the app does not take a choice', async () => {
            const {onChange} = renderPicker({value: ADAMS});

            await answer(calls[0], [ADAMS, SMITH]);

            choose('1');

            expect(onChange).toHaveBeenCalledTimes(1);
            expect(getChosenText()).toBe('adams');
        });

        it('outside of the choices can be taken back until new choices come', async () => {
            const changes = renderForm(toOption(9, 'young'));

            await answer(calls[0], [ADAMS], true);

            choose('4');

            expect(getShownTexts()).toEqual(['No entry', 'young', 'adams']);
            expect(getChosenText()).toBe('adams');

            choose('9');

            expect(getChosenText()).toBe('young');
            expect(changes).toHaveBeenLastCalledWith(9, toOption(9, 'young'));

            choose('4');

            await write('customers');
            await answer(calls[1], [ADAMS, SMITH], true);

            expect(getShownTexts()).toEqual(['No entry', 'adams', 'smith']);
        });

        it('ignores a choice that nobody was shown', async () => {
            const {onChange} = renderPicker();

            await answer(calls[0], [ADAMS]);

            const unknown = document.createElement('option');

            unknown.value = '77';

            getSelect().append(unknown);

            choose('77');

            expect(onChange).not.toHaveBeenCalled();
        });
    });

    describe('no value', () => {
        it('stops a required field, and nobody sees an entry nobody chose', async () => {
            const {update} = renderPicker({required: true});

            const checkEmpty = () => {
                const [firstOption] = getSelect().options;

                expect(getSelect()).toBeRequired();
                expect(getSelect()).toBeInvalid();
                expect(getSelect()).toHaveValue('');
                expect(getChosenText()).toBe('Choose…');
                expect(firstOption).toBeDisabled();
                expect(firstOption.hidden).toBe(true);
            };

            checkEmpty();

            await answer(calls[0], [ADAMS, SMITH]);

            checkEmpty();

            update({required: true, value: 1});

            expect(getShownTexts()).toEqual(['adams', 'smith']);
            expect(getSelect()).toBeValid();
        });

        it('can be chosen without required', async () => {
            const {onChange} = renderPicker({value: SMITH});

            await answer(calls[0], [SMITH]);

            choose('');

            expect(onChange).toHaveBeenCalledExactlyOnceWith(null, null);
        });
    });

    describe('equal labels', () => {
        const getTexts = async (options: LinkValueI[]) => {
            renderPicker({required: true, value: options[0]});

            await answer(calls[0], options);

            return getShownTexts();
        };

        it('show the first other value that differs', async () => {
            await expect(
                getTexts([
                    toOption(1, 'smith', {city: 'berlin', country: 'x', zip: '1'}),
                    toOption(3, 'smith', {city: 'graz', country: 'x', zip: '2'}),
                    toOption(5, 'adams', {city: 'berlin'}),
                ])
            ).resolves.toEqual(['smith (berlin)', 'smith (graz)', 'adams']);
        });

        it('show another value where the first one is the same or missing', async () => {
            await expect(
                getTexts([
                    toOption(1, 'smith', {city: 'berlin', isActive: true}),
                    toOption(3, 'smith', {city: 'berlin', isActive: false}),
                    toOption(5, 'smith', {city: 'graz'}),
                    toOption(7, 'smith', {city: ' '}),
                ])
            ).resolves.toEqual(['smith (true)', 'smith (false)', 'smith (graz)', 'smith (7)']);
        });

        it('show the id when nothing else differs, also for the value outside of the choices', async () => {
            renderPicker({value: toOption(9, 'smith')});

            await answer(calls[0], [SMITH, toOption(3, 'smith')], true);

            expect(getShownTexts()).toEqual(['No entry', 'smith (9)', 'smith (1)', 'smith (3)']);
        });

        it('are also those that differ only in spaces', async () => {
            await expect(
                getTexts([toOption(1, 'ana maria', {city: 'berlin'}), toOption(2, ' ana  maria ', {city: 'graz'})])
            ).resolves.toEqual(['ana maria (berlin)', 'ana maria (graz)']);
        });

        it('are not made by cutting long labels, and blank ones get a name', async () => {
            const long = 'x'.repeat(20_000);

            const texts = await getTexts([toOption(1, `${long}a`), toOption(2, `${long}b`), toOption(3, '  ')]);

            expect(texts).toEqual([`${'x'.repeat(200)} (1)`, `${'x'.repeat(200)} (2)`, 'Entry 3']);
        });
    });

    describe('search', () => {
        it('appears once there are more entries and then stays', async () => {
            renderPicker();

            await answer(calls[0], [ADAMS, SMITH], true);

            expect(screen.getByRole('status')).toHaveTextContent(MORE_ENTRIES);

            type('smi');

            await advance(300);
            await answer(calls[1], [SMITH]);

            expect(getSearch()).toHaveValue('smi');
        });

        it('waits 300 ms after the last letter and keeps the old choices until the answer', async () => {
            const {onChange} = renderPicker();

            await answer(calls[0], [ADAMS, SMITH], true);

            for (const text of ['s', 'sm', 'smi']) {
                type(text);

                await advance(299);
            }

            expect(calls).toHaveLength(1);

            await advance(1);

            expect(calls[1]).toMatchObject({method: 'options', search: 'smi'});
            expect(getShownTexts()).toEqual(['No entry', 'adams', 'smith']);
            expect(screen.getByRole('status')).toHaveTextContent('Loading…');

            await answer(calls[1], [SMITH]);

            expect(getShownTexts()).toEqual(['No entry', 'smith']);
            expect(getChosenText()).toBe('No entry');
            expect(screen.getByRole('status')).toHaveTextContent('1 entry found. Choose it from the list.');
            expect(onChange).not.toHaveBeenCalled();
        });

        it('says how many entries were found', async () => {
            renderPicker();

            await answer(calls[0], [ADAMS], true);

            type('a');

            await advance(300);
            await answer(calls[1], [ADAMS, SMITH]);

            expect(screen.getByRole('status')).toHaveTextContent('2 entries found');

            type('b');

            await advance(300);
            await answer(calls[2], []);

            expect(screen.getByRole('status')).toHaveTextContent('No entries found');
        });

        it('ignores spaces around the text and a text that is the same again', async () => {
            renderPicker();

            await answer(calls[0], [ADAMS], true);

            type('  ');

            await advance(300);

            type('a');
            type('');

            await advance(300);

            expect(calls).toHaveLength(1);

            type(' ana maria ');

            await advance(300);

            expect(calls[1].search).toBe('ana maria');
        });

        it('shows the newest answer only', async () => {
            renderPicker();

            await answer(calls[0], [ADAMS], true);

            type('a');

            await advance(300);

            type('s');

            await advance(300);
            await answer(calls[2], [SMITH]);
            await answer(calls[1], [ADAMS]);

            expect(getShownTexts()).toEqual(['No entry', 'smith']);
        });

        it('keeps the old choices usable after an error and searches again', async () => {
            const {onChange} = renderPicker();

            await answer(calls[0], [ADAMS, SMITH], true);

            type('x');

            await advance(300);
            await refuse(calls[1], 'The server is busy, try again later');

            expect(screen.getByRole('alert')).toHaveTextContent('The server is busy, try again later');

            choose('1');

            expect(onChange).toHaveBeenCalledExactlyOnceWith(1, SMITH);

            type('sm');

            await advance(300);

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();

            await answer(calls[2], [SMITH]);

            expect(getShownTexts()).toEqual(['No entry', 'smith']);
        });

        it('says that searching is not available and keeps the entries selectable', async () => {
            const {onChange} = renderPicker();

            await answer(calls[0], [ADAMS, SMITH], true);

            type('ad');

            await advance(300);
            await refuse(calls[1], 'Searching is not available right now.');

            expect(screen.getByRole('alert')).toHaveTextContent('Searching is not available right now.');
            expect(screen.queryByText('No entries found')).not.toBeInTheDocument();
            expect(getShownTexts()).toEqual(['No entry', 'adams', 'smith']);

            choose('1');

            expect(onChange).toHaveBeenCalledExactlyOnceWith(1, SMITH);
        });

        it('belongs to no form, and tells the elements around it nothing about its text and the Enter key', async () => {
            const onChange = vi.fn();
            const onKeyDown = vi.fn();

            render(
                <form onChange={onChange} onKeyDown={onKeyDown}>
                    {createElement()}
                </form>
            );

            await answer(calls[0], [ADAMS], true);

            type('a');

            fireEvent.keyDown(getSearch(), {key: 'Enter'});

            expect(onChange).not.toHaveBeenCalled();
            expect(onKeyDown).not.toHaveBeenCalled();
            expect(getSearch()).toHaveAttribute('form', '');
            expect(getSearch()).toHaveAttribute('maxlength', '200');

            fireEvent.keyDown(getSearch(), {key: 'Escape'});

            expect(onKeyDown).toHaveBeenCalledTimes(1);
        });
    });

    describe('names', () => {
        it('are the legend for the list and "Search" for the search field in it', async () => {
            renderPicker({error: 'Choose one', hint: 'Who pays'});

            await answer(calls[0], [ADAMS], true);

            const group = within(screen.getByRole('group', {name: 'Customer'}));

            expect(group.getByRole('combobox', {name: 'Customer'})).toHaveAccessibleDescription(
                `${MORE_ENTRIES} Who pays Choose one`
            );
            expect(group.getByRole('combobox')).toHaveAttribute('aria-invalid', 'true');
            expect(group.getByRole('searchbox', {name: 'Search'})).toBeInTheDocument();
            expect(group.getByRole('status')).toHaveAttribute('aria-live', 'polite');
            expect(group.getByRole('alert')).toHaveTextContent('Choose one');
        });

        it('are of disabled fields when the picker is disabled', async () => {
            renderPicker({disabled: true});

            await answer(calls[0], [ADAMS], true);

            expect(getSelect()).toBeDisabled();
            expect(getSearch()).toBeDisabled();
        });
    });

    describe('another table or column', () => {
        it.each([
            ['customer', 'orders'],
            ['owner', 'requests'],
        ])('starts again with the column %j of %j', async (column, key) => {
            const {onChange, update} = renderPicker({value: 1});

            await answer(calls[0], [ADAMS, SMITH], true);

            type('x');

            update({column, tableKey: key, value: 1});

            expect(getShownTexts()).toEqual(['No entry', 'Entry 1']);
            expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();

            await advance(300);

            expect(calls).toHaveLength(2);
            expect(calls[1]).toMatchObject({column, key, search: ''});
            expect(onChange).not.toHaveBeenCalled();
        });
    });

    describe('shared loads', () => {
        const Pickers = ({count}: {count: number}) =>
            Array.from({length: count}, (_, index) => <div key={index}>{createElement()}</div>);

        it('send one call for 50 pickers and one more after 50 writes', async () => {
            render(<Pickers count={50} />);

            expect(calls).toHaveLength(1);

            await answer(calls[0], [ADAMS]);

            expect(screen.getAllByRole('option', {name: 'adams'})).toHaveLength(50);

            await write('customers', 50);

            expect(calls).toHaveLength(2);

            await answer(calls[1], [ADAMS, SMITH]);

            expect(screen.getAllByRole('option', {name: 'smith'})).toHaveLength(50);
        });

        it('give a later picker the choices without a call, and forget them with the last one', async () => {
            const {rerender} = render(<Pickers count={1} />);

            await answer(calls[0], [ADAMS]);

            rerender(<Pickers count={2} />);

            expect(screen.getAllByRole('option', {name: 'adams'})).toHaveLength(2);
            expect(calls).toHaveLength(1);

            rerender(<Pickers count={0} />);
            rerender(<Pickers count={1} />);

            expect(calls).toHaveLength(2);
            expect(screen.queryByRole('option', {name: 'adams'})).not.toBeInTheDocument();
        });

        it('try again for a later picker after an error', async () => {
            const {rerender} = render(<Pickers count={1} />);

            await refuse(calls[0], 'Busy');

            rerender(<Pickers count={3} />);

            expect(calls).toHaveLength(2);

            await answer(calls[1], [ADAMS]);

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();
            expect(screen.getAllByRole('option', {name: 'adams'})).toHaveLength(3);
        });

        it('are not shared with another search', async () => {
            render(<Pickers count={2} />);

            await answer(calls[0], [ADAMS], true);

            fireEvent.change(screen.getAllByRole('searchbox')[0], {target: {value: 'smi'}});

            await advance(300);
            await answer(calls[1], [SMITH]);

            const [first, second] = screen.getAllByRole<HTMLSelectElement>('combobox');

            expect(first).toHaveTextContent('smith');
            expect(second).not.toHaveTextContent('smith');
        });
    });

    describe('after a write', () => {
        it('loads for every key, one call at a time, and shows the newest answer', async () => {
            renderPicker();

            await answer(calls[0], [ADAMS]);
            await write('customers');
            await write('tasks');
            await write('requests');

            expect(calls).toHaveLength(2);

            await answer(calls[1], [ADAMS]);

            expect(calls).toHaveLength(3);

            await answer(calls[2], [ADAMS, SMITH]);

            expect(getShownTexts()).toEqual(['No entry', 'adams', 'smith']);
            expect(calls).toHaveLength(3);
        });

        it('tells the pickers nothing when the answer is the same', async () => {
            const {followLinkChoices} = await import('../links');

            const listener = vi.fn();

            const unfollow = followLinkChoices({column: 'customer', search: '', tableKey: 'requests'}, listener);

            await answer(calls[0], [ADAMS]);
            await write('customers');
            await answer(calls[1], [ADAMS]);

            expect(listener).toHaveBeenCalledTimes(1);

            await write('customers');
            await answer(calls[2], [SMITH]);

            expect(listener).toHaveBeenCalledTimes(2);

            unfollow();
        });

        it('does not make the write wait', async () => {
            renderPicker();

            await answer(calls[0], [ADAMS]);

            const written = vi.fn();

            await act(async () => {
                void refreshAfterWrite('requests', Promise.resolve()).then(written);
            });

            expect(calls).toHaveLength(2);
            expect(written).toHaveBeenCalledTimes(1);
        });

        it('shows the new name of the value', async () => {
            renderPicker({value: 1});

            await answer(calls[0], [SMITH]);
            await write('customers');
            await answer(calls[1], [toOption(1, 'smithson')]);

            expect(getChosenText()).toBe('smithson');
        });

        it('does not load again and again when the app writes in an effect', async () => {
            const WritingApp = () => {
                const [value, setValue] = useState<LinkSelectProps['value']>(null);

                useEffect(() => {
                    void refreshAfterWrite('requests', Promise.resolve());
                });

                return createElement({onChange: (id) => setValue(id), value});
            };

            render(<WritingApp />);

            for (let step = 0; step < 20; step++) {
                const call = calls[step];

                if (call) {
                    await answer(call, [ADAMS]);
                }

                await advance(1000);
            }

            expect(calls.length).toBeLessThanOrEqual(2);
        });
    });

    it('stops everything when it is removed', async () => {
        const {unmount} = renderPicker();

        await answer(calls[0], [ADAMS], true);

        type('smi');

        await advance(300);
        await write('customers');

        type('smith');

        unmount();

        expect(vi.getTimerCount()).toBe(0);

        await answer(calls[1], [SMITH]);
        await write('customers');
        await advance(1000);

        expect(calls).toHaveLength(2);
    });
});
