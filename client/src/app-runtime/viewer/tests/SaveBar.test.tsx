import {act, createEvent, fireEvent, render, screen} from '@testing-library/react';
import {userEvent} from '@testing-library/user-event';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {LoadingBar, SaveBar} from '../SaveBar';

describe('SaveBar', () => {
    let onDismiss: ReturnType<typeof vi.fn<() => void>>;
    let onSave: ReturnType<typeof vi.fn<() => void>>;
    let user: ReturnType<typeof userEvent.setup>;

    const wait = (time: number) => act(() => vi.advanceTimersByTime(time));

    const showBar = (props: {isPartial?: boolean; isStored?: boolean} = {}) => {
        render(<SaveBar fileName="requests.csv" onDismiss={onDismiss} onSave={onSave} {...props} />);

        act(() => {
            vi.advanceTimersToNextFrame();
            vi.advanceTimersToNextFrame();
        });
    };

    const getButton = (name: string) => screen.getByRole('button', {name});

    const release = (button: HTMLElement, pointerType?: string) =>
        fireEvent(
            button,
            pointerType === undefined
                ? createEvent.click(button, {detail: 1})
                : new PointerEvent('click', {bubbles: true, cancelable: true, detail: 1, pointerType})
        );

    const setTouchPoints = (maxTouchPoints: number) =>
        Object.defineProperty(navigator, 'maxTouchPoints', {configurable: true, value: maxTouchPoints});

    const getHandler = (name: string) => (name === 'Dismiss' ? onDismiss : onSave);

    const expectNothingDone = () => {
        expect(onDismiss).not.toHaveBeenCalled();
        expect(onSave).not.toHaveBeenCalled();
    };

    beforeEach(() => {
        vi.useFakeTimers({toFake: ['cancelAnimationFrame', 'performance', 'requestAnimationFrame']});
        vi.spyOn(Event.prototype, 'timeStamp', 'get').mockImplementation(() => performance.now());

        onDismiss = vi.fn<() => void>();
        onSave = vi.fn<() => void>();
        user = userEvent.setup({advanceTimers: vi.advanceTimersByTime});
    });

    afterEach(() => {
        Reflect.deleteProperty(navigator, 'maxTouchPoints');

        vi.restoreAllMocks();
        vi.useRealTimers();
    });

    it('names the file and offers to save or dismiss it', () => {
        showBar();

        const name = screen.getByText('requests.csv');

        expect(name.tagName).toBe('BDI');
        expect(name.parentElement).toHaveTextContent(/^The app prepared a file: requests\.csv$/);
        expect(getButton('Save requests.csv')).toHaveTextContent(/^Save$/);
        expect(getButton('Dismiss')).toBeInTheDocument();
    });

    it('says that rows are missing and still saves', () => {
        showBar({isPartial: true});

        expect(screen.getByText('There are more rows than this file holds.')).toBeInTheDocument();

        wait(500);

        fireEvent.click(getButton('Save requests.csv'));

        expect(onSave).toHaveBeenCalledTimes(1);
    });

    it('says nothing about rows when they are all there', () => {
        showBar();

        expect(screen.queryByText(/Not all rows/)).not.toBeInTheDocument();
    });

    it.each(['Save requests.csv', 'Dismiss'])('takes a first click on %s after 500 ms', (name) => {
        showBar();
        wait(500);

        fireEvent.click(getButton(name));

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
        expect(onDismiss.mock.calls.length + onSave.mock.calls.length).toBe(1);
    });

    it.each(['Save requests.csv', 'Dismiss'])('starts the time again for an early click on %s', (name) => {
        showBar();

        for (const time of [490, 490, 200, 200, 200]) {
            wait(time);

            fireEvent.click(getButton(name));
        }

        expectNothingDone();

        wait(500);

        fireEvent.click(getButton(name));

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
    });

    it('ignores an early press that is released late', () => {
        showBar();
        wait(420);

        const button = getButton('Save requests.csv');

        fireEvent.pointerDown(button);
        wait(600);
        fireEvent.click(button, {detail: 1});

        expectNothingDone();
    });

    it.each([
        ['mouse', 'Save requests.csv'],
        ['mouse', 'Dismiss'],
        ['', 'Save requests.csv'],
        ['', 'Dismiss'],
    ])('judges a click by "%s" on %s without a press by its own time', (pointerType, name) => {
        showBar();
        wait(490);

        release(getButton(name), pointerType);

        expectNothingDone();

        wait(500);

        release(getButton(name), pointerType);

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['mouse', 'Save requests.csv'],
        ['mouse', 'Dismiss'],
        ['', 'Save requests.csv'],
        ['', 'Dismiss'],
    ])('takes a first late click by "%s" on %s without a press', (pointerType, name) => {
        setTouchPoints(0);
        showBar();
        wait(5000);

        release(getButton(name), pointerType);

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['mouse', 'Save requests.csv'],
        ['mouse', 'Dismiss'],
        ['', 'Save requests.csv'],
        ['', 'Dismiss'],
    ])('refuses the first click by "%s" on %s without a press on a touch screen', (pointerType, name) => {
        showBar();
        wait(5000);
        setTouchPoints(5);

        release(getButton(name), pointerType);

        expectNothingDone();

        wait(490);

        release(getButton(name), pointerType);

        expectNothingDone();

        wait(500);

        release(getButton(name), pointerType);

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['mouse', 'Save requests.csv'],
        ['mouse', 'Dismiss'],
        ['touch', 'Save requests.csv'],
        ['touch', 'Dismiss'],
    ])('takes a first press by %s on %s on a touch screen', (pointerType, name) => {
        setTouchPoints(5);
        showBar();
        wait(500);

        const button = getButton(name);

        fireEvent.pointerDown(button, {pointerType});
        release(button, pointerType);

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
    });

    it.each(['Save requests.csv', 'Dismiss'])(
        'takes a first click on %s without a pointer on a touch screen',
        (name) => {
            setTouchPoints(5);
            showBar();
            wait(500);

            fireEvent.click(getButton(name), {detail: 0});

            expect(getHandler(name)).toHaveBeenCalledTimes(1);
        }
    );

    it.each([
        ['touch', 'Save requests.csv'],
        ['touch', 'Dismiss'],
        ['pen', 'Save requests.csv'],
        ['pen', 'Dismiss'],
        [undefined, 'Save requests.csv'],
        [undefined, 'Dismiss'],
    ])('refuses the first click by %s on %s without a press and starts the time again', (pointerType, name) => {
        showBar();
        wait(5000);

        release(getButton(name), pointerType);

        expectNothingDone();

        wait(490);

        release(getButton(name), pointerType);

        expectNothingDone();

        wait(500);

        release(getButton(name), pointerType);

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['touch', 'Save requests.csv'],
        ['touch', 'Dismiss'],
        ['pen', 'Save requests.csv'],
        ['pen', 'Dismiss'],
    ])('ignores a press by %s from before the bar appeared that is released on %s', (pointerType, name) => {
        fireEvent.pointerDown(window, {pointerType});
        showBar();
        wait(5000);

        const button = getButton(name);

        release(button, pointerType);

        expectNothingDone();

        wait(500);

        fireEvent.pointerDown(button, {pointerType});
        release(button, pointerType);

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['Save requests.csv', 'touch'],
        ['Save requests.csv', 'pen'],
        ['Dismiss', 'touch'],
        ['Dismiss', 'pen'],
    ])('ignores a click on %s by a %s that follows a press of the mouse', (name, pointerType) => {
        showBar();
        wait(1000);

        fireEvent.pointerDown(getButton(name), {button: 2, pointerType: 'mouse'});

        release(getButton(name), pointerType);

        expectNothingDone();

        wait(500);

        fireEvent.pointerDown(getButton(name), {pointerType});

        release(getButton(name), pointerType);

        expect(getHandler(name)).toHaveBeenCalledOnce();
    });

    it('needs no movement of the mouse', () => {
        showBar();
        wait(600);

        const button = getButton('Save requests.csv');

        fireEvent.pointerDown(button, {clientX: 100, clientY: 100, pointerType: 'mouse'});
        fireEvent.click(button, {detail: 1});

        expect(onSave).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['Save requests.csv', '{Enter}'],
        ['Save requests.csv', ' '],
        ['Dismiss', '{Enter}'],
        ['Dismiss', ' '],
    ])('takes a key on %s only after 500 ms: "%s"', async (name, key) => {
        showBar();
        wait(400);

        act(() => getButton(name).focus());

        await user.keyboard(key);

        expectNothingDone();

        wait(500);

        await user.keyboard(key);

        expect(getHandler(name)).toHaveBeenCalledTimes(1);
    });

    it.each(['Enter', ' '])('always ignores the repeated key "%s"', (key) => {
        showBar();
        wait(5000);

        for (const name of ['Save requests.csv', 'Dismiss']) {
            expect(fireEvent.keyDown(getButton(name), {key, repeat: true})).toBe(false);
        }

        expect(fireEvent.keyUp(getButton('Save requests.csv'), {key: ' '})).toBe(false);
    });

    it('says that a stored file is ready', () => {
        showBar({isStored: true});

        expect(screen.getByText('requests.csv').parentElement).toHaveTextContent(/^The file is ready: requests\.csv$/);
        expect(getButton('Save requests.csv')).toHaveTextContent(/^Save$/);
        expect(getButton('Dismiss')).toBeInTheDocument();
    });

    describe('LoadingBar', () => {
        let onCancel: ReturnType<typeof vi.fn<() => void>>;

        beforeEach(() => {
            onCancel = vi.fn<() => void>();

            render(<LoadingBar onCancel={onCancel} />);

            act(() => {
                vi.advanceTimersToNextFrame();
                vi.advanceTimersToNextFrame();
            });
        });

        it('offers only to cancel', () => {
            expect(screen.getByText('Getting the file\u2026')).toBeInTheDocument();
            expect(screen.getAllByRole('button').map(({textContent}) => textContent)).toEqual(['Cancel']);
        });

        it('takes a click only after 500 ms', () => {
            wait(490);

            fireEvent.click(getButton('Cancel'));

            expect(onCancel).not.toHaveBeenCalled();

            wait(500);

            fireEvent.click(getButton('Cancel'));

            expect(onCancel).toHaveBeenCalledTimes(1);
        });

        it.each(['{Enter}', ' '])('takes the key "%s" only after 500 ms', async (key) => {
            wait(400);

            act(() => getButton('Cancel').focus());

            await user.keyboard(key);

            expect(onCancel).not.toHaveBeenCalled();

            wait(500);

            await user.keyboard(key);

            expect(onCancel).toHaveBeenCalledTimes(1);
        });
    });
});
