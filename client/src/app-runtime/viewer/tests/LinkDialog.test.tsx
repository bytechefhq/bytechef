import {act, createEvent, fireEvent, render, screen} from '@testing-library/react';
import {userEvent} from '@testing-library/user-event';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {LinkDialog} from '../LinkDialog';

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

    const release = (button: HTMLElement) => fireEvent.click(button, {detail: 1});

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

        it('ignores clicks in the first 500 ms and takes them afterwards', () => {
            showDialog();
            moveMouse(50);
            wait(490);

            clickWithPointer(getOpenButton());
            clickWithPointer(getCancelButton());

            expectOpenDialog();

            wait(10);

            clickWithPointer(getCancelButton());

            expect(onClose).toHaveBeenCalledTimes(1);

            clickWithPointer(getOpenButton());

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it.each(['{Enter}', ' '])('ignores the key "%s" in the first 500 ms and takes it afterwards', async (key) => {
            showDialog();
            wait(400);

            await user.keyboard(key);

            expectOpenDialog();

            wait(200);

            await user.keyboard(key);

            expect(onClose).toHaveBeenCalledTimes(1);
            expect(onOpen).not.toHaveBeenCalled();
        });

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
            wait(420);

            const button = screen.getByRole('button', {name});

            press(button, pointerType);
            wait(100);
            release(button);

            expectOpenDialog();

            press(button, pointerType);
            release(button);

            expect(name === 'Open' ? onOpen : onClose).toHaveBeenCalledTimes(1);
        });

        it.each(['mouse', 'touch'])('ignores a press by %s from before the dialog appeared', (pointerType) => {
            sendPointer('pointerdown', 100, pointerType);
            showDialog();
            moveMouse(50);
            wait(5000);

            release(getOpenButton());
            release(getCancelButton());

            expectOpenDialog();

            clickWithPointer(getCancelButton(), pointerType);

            expect(onClose).toHaveBeenCalledTimes(1);
        });

        it('takes a click without a pointer after an early press', () => {
            showDialog();
            press(getOpenButton(), 'mouse');
            wait(600);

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
            wait(490);

            clickWithPointer(getCancelButton());

            expectOpenDialog();

            wait(10);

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
            wait(600);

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
            wait(600);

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

            wait(600);

            clickWithPointer(getOpenButton());

            expectOpenDialog();
        });

        it.each(['touch', 'pen'])('opens by %s without a movement', (pointerType) => {
            showDialog();
            wait(600);

            clickWithPointer(getOpenButton(), pointerType);

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it('asks a mouse for a movement also after a touch', () => {
            showDialog();
            wait(600);

            sendPointer('pointerdown', 100, 'touch');
            clickWithPointer(getOpenButton());

            expectOpenDialog();
        });

        it('opens by Enter without a movement', async () => {
            showDialog();
            wait(600);

            act(() => getOpenButton().focus());

            await user.keyboard('{Enter}');

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it('opens by the click of a screen reader without a movement', () => {
            showDialog();
            wait(600);

            fireEvent.click(getOpenButton(), {detail: 0});

            expect(onOpen).toHaveBeenCalledTimes(1);
        });

        it('cancels by a mouse click without a movement', () => {
            showDialog();
            wait(600);

            clickWithPointer(getCancelButton());

            expect(onClose).toHaveBeenCalledTimes(1);
        });
    });
});
