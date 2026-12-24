import {act, createEvent, fireEvent, render, screen} from '@testing-library/react';
import {userEvent} from '@testing-library/user-event';
import {useLayoutEffect} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {LinkDialog} from '../LinkDialog';

const REFUSED_OPEN_MESSAGE = 'Move the pointer or wait a moment, then choose Open again.';

describe('LinkDialog', () => {
    let onClose: ReturnType<typeof vi.fn<() => void>>;
    let onOpen: ReturnType<typeof vi.fn<() => void>>;
    let user: ReturnType<typeof userEvent.setup>;

    const renderDialog = (address = 'https://example.com/a?b=c') =>
        render(
            <LinkDialog
                address={new URL(address)}
                onClose={onClose}
                onCloseAutoFocus={() => undefined}
                onOpen={onOpen}
            />
        );

    const showDialog = (address?: string) => {
        renderDialog(address);

        act(() => {
            vi.advanceTimersToNextFrame();
            vi.advanceTimersToNextFrame();
        });
    };

    const wait = (time: number) => act(() => vi.advanceTimersByTime(time));

    const getCancelButton = () => screen.getByRole('button', {name: 'Cancel'});

    const getOpenButton = () => screen.getByRole('button', {name: 'Open'});

    const sendPointer = (type: 'pointerdown' | 'pointermove', clientX: number, pointerType = 'mouse') =>
        window.dispatchEvent(new PointerEvent(type, {clientX, clientY: 100, pointerType}));

    const moveMouse = (distance: number) => {
        sendPointer('pointermove', 100);
        sendPointer('pointermove', 100 + distance);
    };

    const press = (button: HTMLElement, pointerType: string) =>
        fireEvent.pointerDown(button, {clientX: 100, clientY: 100, pointerType});

    const release = (button: HTMLElement, pointerType?: string) =>
        fireEvent(
            button,
            pointerType === undefined
                ? createEvent.click(button, {detail: 1})
                : new PointerEvent('click', {bubbles: true, cancelable: true, detail: 1, pointerType})
        );

    const clickWithPointer = (button: HTMLElement, pointerType = 'mouse', time?: number) => {
        const pointerDown = createEvent.pointerDown(button, {clientX: 100, clientY: 100, pointerType});
        const click = createEvent.click(button, {detail: 1});

        if (time !== undefined) {
            Object.defineProperty(click, 'timeStamp', {value: time});
        }

        fireEvent(button, pointerDown);
        fireEvent(button, click);
    };

    const pressKeyAt = (key: string, time: number) => {
        const keyDown = createEvent.keyDown(document.activeElement!, {key});

        Object.defineProperty(keyDown, 'timeStamp', {value: time});

        return fireEvent(document.activeElement!, keyDown);
    };

    const setTouchPoints = (maxTouchPoints: number) =>
        Object.defineProperty(navigator, 'maxTouchPoints', {configurable: true, value: maxTouchPoints});

    const getMessage = () => screen.getByRole('status').textContent;

    const expectOpenDialog = () => {
        expect(screen.getByRole('alertdialog')).toBeInTheDocument();
        expect(onClose).not.toHaveBeenCalled();
        expect(onOpen).not.toHaveBeenCalled();
    };

    beforeEach(() => {
        vi.useFakeTimers({toFake: ['cancelAnimationFrame', 'performance', 'requestAnimationFrame']});
        vi.spyOn(Event.prototype, 'timeStamp', 'get').mockImplementation(() => performance.now());

        onClose = vi.fn<() => void>();
        onOpen = vi.fn<() => void>();
        user = userEvent.setup({advanceTimers: vi.advanceTimersByTime});
    });

    afterEach(() => {
        Reflect.deleteProperty(navigator, 'maxTouchPoints');

        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    describe('content', () => {
        it('shows the question, the warning, the host in bold and the full address', () => {
            showDialog('https://example.com:8443/a?b=c');

            expect(screen.getByRole('alertdialog', {name: 'Open this page outside the app?'})).toBeInTheDocument();
            expect(
                screen.getByText('An app can put data into an address. Open it only if you expect it.')
            ).toBeInTheDocument();
            expect(screen.getByText('example.com').tagName).toBe('STRONG');
            expect(screen.getByRole('alertdialog')).toHaveAccessibleDescription(
                /^(?=.*\bexample\.com\b)(?=.*An app can put data into an address\.)/
            );
            expect(screen.getByRole('region', {name: 'Address'})).toHaveTextContent('https://example.com:8443/a?b=c');
        });

        it('shows the encoded form of a host with letters that can look like others', () => {
            showDialog('https://b\u00fccher.example/a');

            expect(screen.getByText('xn--bcher-kva.example')).toBeInTheDocument();
            expect(screen.getByRole('region', {name: 'Address'})).toHaveTextContent('https://xn--bcher-kva.example/a');
        });

        it('shows no host for an email address', () => {
            showDialog('mailto:ana@example.com');

            const dialog = screen.getByRole('alertdialog', {name: 'Open this address outside the app?'});

            expect(dialog.querySelector('strong')).toBeNull();

            const description = dialog.getAttribute('aria-describedby')!;

            const describedElementIds = description.split(' ');

            for (const describedElementId of describedElementIds) {
                expect(document.getElementById(describedElementId)).not.toHaveAttribute('aria-label');
            }

            expect(dialog).toHaveAccessibleDescription(
                /^(?=.*mailto:ana@example\.com)(?=.*An app can put data into an address\.)/
            );
            expect(screen.getByRole('region', {name: 'Address'})).toHaveTextContent('mailto:ana@example.com');
        });

        it('lets the keyboard reach a long address and scroll it', () => {
            showDialog();

            const addressBox = screen.getByRole('region', {name: 'Address'});

            expect(addressBox).toHaveAttribute('tabindex', '0');
            expect(addressBox).toHaveClass('break-all', 'max-h-40', 'overflow-y-auto');
        });
    });

    describe('early input', () => {
        it('gives the focus to Cancel', () => {
            showDialog();

            expect(getCancelButton()).toHaveFocus();
        });

        it('ignores clicks until 500 ms after the fade-in and takes them afterwards', () => {
            showDialog();
            moveMouse(50);
            wait(690);

            clickWithPointer(getOpenButton());
            clickWithPointer(getCancelButton());

            expectOpenDialog();

            wait(500);

            clickWithPointer(getCancelButton());

            expect(onClose).toHaveBeenCalledTimes(1);

            clickWithPointer(getOpenButton());

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it.each(['Cancel', 'Open'])('takes a first click on %s 500 ms after the fade-in', (name) => {
            showDialog();
            moveMouse(50);
            wait(700);

            clickWithPointer(screen.getByRole('button', {name}));

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['mouse', 'Cancel'],
            ['mouse', 'Open'],
            ['pen', 'Open'],
            ['touch', 'Cancel'],
            ['touch', 'Open'],
        ])('never takes a run of clicks by %s on %s, and takes one after a pause', (pointerType, name) => {
            showDialog();
            moveMouse(50);

            const button = screen.getByRole('button', {name});

            for (let clickIndex = 0; clickIndex < 20; clickIndex++) {
                wait(200);
                clickWithPointer(button, pointerType);
            }

            expectOpenDialog();

            wait(490);
            clickWithPointer(button, pointerType);

            expectOpenDialog();

            wait(500);
            clickWithPointer(button, pointerType);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each(['{Enter}', ' '])('never takes a run of the key "%s", and takes one after a pause', async (key) => {
            showDialog();

            for (let keyIndex = 0; keyIndex < 20; keyIndex++) {
                wait(200);

                await user.keyboard(key);
            }

            expectOpenDialog();

            wait(500);

            await user.keyboard(key);

            expect(onClose).toHaveBeenCalledTimes(1);
        });

        it('does not start the time again for a repeated key', () => {
            showDialog();
            wait(600);

            fireEvent.keyDown(getCancelButton(), {key: 'Enter', repeat: true});

            wait(100);

            expect(fireEvent.keyDown(getCancelButton(), {key: 'Enter'})).toBe(true);
        });

        it.each(['{Enter}', ' '])(
            'ignores the key "%s" until 500 ms after the fade-in and takes it afterwards',
            async (key) => {
                showDialog();
                wait(600);

                await user.keyboard(key);

                expectOpenDialog();

                wait(500);

                await user.keyboard(key);

                expect(onClose).toHaveBeenCalledTimes(1);
                expect(onOpen).not.toHaveBeenCalled();
            }
        );

        it('ignores a click that was made early and is handled late', () => {
            showDialog();
            moveMouse(50);

            const clickTime = performance.now() + 100;

            wait(2000);

            clickWithPointer(getOpenButton(), 'mouse', clickTime);
            clickWithPointer(getCancelButton(), 'mouse', clickTime);

            expectOpenDialog();
        });

        it.each([
            ['mouse', 'Open'],
            ['mouse', 'Cancel'],
            ['touch', 'Open'],
            ['touch', 'Cancel'],
        ])('ignores an early press by %s on %s that is released late', (pointerType, name) => {
            showDialog();
            moveMouse(50);
            wait(620);

            const button = screen.getByRole('button', {name});

            press(button, pointerType);
            wait(600);
            release(button);

            expectOpenDialog();

            wait(490);
            clickWithPointer(button, pointerType);

            expectOpenDialog();

            wait(500);
            clickWithPointer(button, pointerType);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['mouse', 'Cancel'],
            ['mouse', 'Open'],
            ['', 'Cancel'],
            ['', 'Open'],
        ])('judges a click by "%s" on %s without a press by its own time', (pointerType, name) => {
            showDialog();
            wait(690);

            const button = screen.getByRole('button', {name});

            release(button, pointerType);

            expectOpenDialog();

            wait(500);
            release(button, pointerType);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['mouse', 'Cancel'],
            ['mouse', 'Open'],
            ['', 'Cancel'],
            ['', 'Open'],
        ])('takes a first late click by "%s" on %s without a press', (pointerType, name) => {
            setTouchPoints(0);
            showDialog();
            wait(5000);

            release(screen.getByRole('button', {name}), pointerType);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['mouse', 'Cancel'],
            ['mouse', 'Open'],
            ['', 'Cancel'],
            ['', 'Open'],
        ])('refuses the first click by "%s" on %s without a press on a touch screen', (pointerType, name) => {
            showDialog();
            wait(5000);
            setTouchPoints(5);

            const button = screen.getByRole('button', {name});

            release(button, pointerType);

            expectOpenDialog();

            wait(490);
            release(button, pointerType);

            expectOpenDialog();

            wait(500);
            release(button, pointerType);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['mouse', 'Cancel'],
            ['mouse', 'Open'],
            ['touch', 'Cancel'],
            ['touch', 'Open'],
        ])('takes a first press by %s on %s on a touch screen', (pointerType, name) => {
            setTouchPoints(5);
            showDialog();
            moveMouse(50);
            wait(700);

            clickWithPointer(screen.getByRole('button', {name}), pointerType);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each(['Cancel', 'Open'])('takes a first click on %s without a pointer on a touch screen', (name) => {
            setTouchPoints(5);
            showDialog();
            wait(700);

            fireEvent.click(screen.getByRole('button', {name}), {detail: 0});

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['touch', 'Cancel'],
            ['touch', 'Open'],
            ['pen', 'Cancel'],
            ['pen', 'Open'],
            [undefined, 'Cancel'],
            [undefined, 'Open'],
        ])('refuses the first click by %s on %s without a press and starts the time again', (pointerType, name) => {
            showDialog();
            wait(5000);

            const button = screen.getByRole('button', {name});

            release(button, pointerType);

            expectOpenDialog();

            wait(490);
            release(button, pointerType);

            expectOpenDialog();

            wait(500);
            release(button, pointerType);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['touch', 'Cancel'],
            ['touch', 'Open'],
            ['pen', 'Cancel'],
            ['pen', 'Open'],
        ])('ignores a press by %s from before the dialog appeared that is released on %s', (pointerType, name) => {
            sendPointer('pointerdown', 100, pointerType);
            showDialog();
            wait(5000);

            const button = screen.getByRole('button', {name});

            release(button, pointerType);

            expectOpenDialog();

            wait(500);
            clickWithPointer(button, pointerType);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it('forgets an early press after its click', () => {
            showDialog();
            press(screen.getByRole('alertdialog'), 'mouse');
            release(screen.getByRole('alertdialog'), 'mouse');
            wait(5000);

            release(getOpenButton(), 'mouse');

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it('sees a press from before the dialog is painted', () => {
            const EarlyPress = () => {
                useLayoutEffect(() => {
                    sendPointer('pointerdown', 100, 'touch');
                }, []);

                return (
                    <LinkDialog
                        address={new URL('https://example.com')}
                        onClose={onClose}
                        onCloseAutoFocus={() => undefined}
                        onOpen={onOpen}
                    />
                );
            };

            render(<EarlyPress />);
            wait(5000);

            release(getOpenButton());

            expectOpenDialog();
        });

        it('takes a click without a pointer after an early press', () => {
            showDialog();
            press(getOpenButton(), 'mouse');
            wait(700);

            fireEvent.click(getOpenButton(), {detail: 0});

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it.each(['Enter', ' '])('ignores the key "%s" that was pressed early and is handled late', (key) => {
            showDialog();

            const keyTime = performance.now() + 100;

            wait(2000);

            expect(pressKeyAt(key, keyTime)).toBe(false);
            expect(pressKeyAt(key, performance.now())).toBe(true);
        });

        it('counts the time from the moment when the dialog is on the screen', () => {
            const frameCallbacks: FrameRequestCallback[] = [];

            vi.stubGlobal('requestAnimationFrame', (callback: FrameRequestCallback) => frameCallbacks.push(callback));

            const drawFrame = () => act(() => frameCallbacks.splice(0).forEach((callback) => callback(0)));

            renderDialog();
            wait(2000);

            clickWithPointer(getCancelButton());

            drawFrame();
            wait(2000);

            clickWithPointer(getCancelButton());

            expectOpenDialog();

            drawFrame();
            wait(690);

            clickWithPointer(getCancelButton());

            expectOpenDialog();

            wait(500);

            clickWithPointer(getCancelButton());

            expect(onClose).toHaveBeenCalledTimes(1);
        });

        it.each(['Enter', ' '])('always ignores the repeated key "%s"', (key) => {
            showDialog();
            wait(5000);

            expect(fireEvent.keyDown(getCancelButton(), {key, repeat: true})).toBe(false);
            expect(fireEvent.keyDown(getOpenButton(), {key, repeat: true})).toBe(false);
        });

        it('ignores the release of a space bar that was pressed before the dialog took keys', () => {
            showDialog();
            wait(5000);

            fireEvent.keyDown(getCancelButton(), {key: ' ', repeat: true});

            expect(fireEvent.keyUp(getCancelButton(), {key: ' '})).toBe(false);

            fireEvent.keyDown(getCancelButton(), {key: ' '});
            fireEvent.keyDown(getCancelButton(), {key: ' ', repeat: true});

            expect(fireEvent.keyUp(getCancelButton(), {key: ' '})).toBe(true);
        });

        it('leaves other keys alone', () => {
            showDialog();

            expect(fireEvent.keyDown(getCancelButton(), {key: 'ArrowDown', repeat: true})).toBe(true);
        });

        it('cancels with Escape at any time', async () => {
            renderDialog();

            await user.keyboard('{Escape}');

            expect(onClose).toHaveBeenCalledTimes(1);
            expect(onOpen).not.toHaveBeenCalled();
        });
    });

    describe('mouse movement', () => {
        it('opens by a mouse click only after the mouse has moved 10 px', () => {
            showDialog();
            wait(700);

            clickWithPointer(getOpenButton());

            expectOpenDialog();

            sendPointer('pointermove', 105);
            clickWithPointer(getOpenButton());

            expectOpenDialog();

            sendPointer('pointermove', 110);
            clickWithPointer(getOpenButton());

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it('takes the first event of a mouse that rests far from the corner as its place', () => {
            showDialog();
            wait(700);

            sendPointer('pointermove', 700);
            sendPointer('pointerdown', 700);
            release(getOpenButton());

            expectOpenDialog();
        });

        it('does not count a movement from before the dialog was on the screen', () => {
            renderDialog();
            moveMouse(50);

            act(() => {
                vi.advanceTimersToNextFrame();
                vi.advanceTimersToNextFrame();
            });

            wait(700);

            clickWithPointer(getOpenButton());

            expectOpenDialog();
        });

        it.each(['touch', 'pen'])('opens by %s without a movement', (pointerType) => {
            showDialog();
            wait(700);

            clickWithPointer(getOpenButton(), pointerType);

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it('asks a mouse for a movement also after a touch', () => {
            showDialog();
            wait(700);

            sendPointer('pointerdown', 100, 'touch');
            clickWithPointer(getOpenButton());

            expectOpenDialog();
        });

        it('opens by Enter without a movement', async () => {
            showDialog();
            wait(700);

            act(() => getOpenButton().focus());

            await user.keyboard('{Enter}');

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it('opens by the click of a screen reader without a movement', () => {
            showDialog();
            wait(700);

            fireEvent.click(getOpenButton(), {detail: 0});

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it('cancels by a mouse click without a movement', () => {
            showDialog();
            wait(700);

            clickWithPointer(getCancelButton());

            expect(onClose).toHaveBeenCalledTimes(1);
        });
    });

    describe('refused click on Open', () => {
        it('shows nothing before a click', () => {
            showDialog();

            expect(getMessage()).toBe('');
        });

        it('says what to do after a click under a mouse that has not moved', () => {
            showDialog();
            wait(5000);

            clickWithPointer(getOpenButton());

            expectOpenDialog();
            expect(getMessage()).toBe(REFUSED_OPEN_MESSAGE);
        });

        it.each(['mouse', 'touch'])('says what to do after an early click by %s', (pointerType) => {
            showDialog();
            moveMouse(50);

            clickWithPointer(getOpenButton(), pointerType);

            expect(getMessage()).toBe(REFUSED_OPEN_MESSAGE);
        });

        it('changes the message for every refused click, so that it is announced again', () => {
            showDialog();

            const messages = [1, 2, 3].map(() => {
                clickWithPointer(getOpenButton());

                return getMessage()!;
            });

            expect(messages[1]).not.toBe(messages[0]);
            expect(messages[2]).not.toBe(messages[1]);
            expect(messages.map((message) => message.trim())).toEqual(Array(3).fill(REFUSED_OPEN_MESSAGE));
        });

        it('says nothing after an early click on Cancel', () => {
            showDialog();

            clickWithPointer(getCancelButton());

            expectOpenDialog();
            expect(getMessage()).toBe('');
        });

        it('keeps the place of the message from the start', () => {
            showDialog();

            const placeholder = screen.getByText(REFUSED_OPEN_MESSAGE);

            expect(placeholder).toHaveAttribute('aria-hidden', 'true');
            expect(placeholder).toHaveClass('invisible');
        });
    });

    describe('focus', () => {
        let frame: HTMLIFrameElement;

        beforeEach(() => {
            vi.useFakeTimers({
                toFake: ['cancelAnimationFrame', 'clearTimeout', 'performance', 'requestAnimationFrame', 'setTimeout'],
            });

            frame = document.createElement('iframe');

            document.body.append(frame);
        });

        afterEach(() => frame.remove());

        const mockActiveElement = (element: Element) =>
            vi.spyOn(document, 'activeElement', 'get').mockReturnValue(element);

        it('comes back to Cancel from the frame of the app, also when the browser names the frame late', () => {
            showDialog();
            act(() => getOpenButton().focus());

            const activeElementSpy = mockActiveElement(document.body);

            fireEvent.blur(window);

            activeElementSpy.mockReturnValue(frame);

            const focusSpy = vi.spyOn(getCancelButton(), 'focus');

            wait(10);

            expect(focusSpy).toHaveBeenCalledTimes(1);
        });

        it('stays when the person goes to another window', () => {
            showDialog();
            act(() => getOpenButton().focus());

            fireEvent.blur(window);
            wait(10);

            expect(getOpenButton()).toHaveFocus();
        });

        it('is left alone after the dialog is closed', () => {
            const {unmount} = renderDialog();

            const focusSpy = vi.spyOn(getCancelButton(), 'focus');

            mockActiveElement(frame);

            fireEvent.blur(window);
            unmount();
            wait(10);

            expect(focusSpy).not.toHaveBeenCalled();
        });
    });
});
