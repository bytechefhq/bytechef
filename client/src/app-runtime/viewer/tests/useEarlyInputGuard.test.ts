import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useEarlyInputGuard} from '../useEarlyInputGuard';

import type {SyntheticEvent} from 'react';

describe('useEarlyInputGuard', () => {
    const wait = (time: number) => act(() => vi.advanceTimersByTime(time));

    const showFrames = () =>
        act(() => {
            vi.advanceTimersToNextFrame();
            vi.advanceTimersToNextFrame();
        });

    const createInput = (detail = 0) =>
        ({nativeEvent: new MouseEvent('click', {detail})}) as unknown as SyntheticEvent<Element, UIEvent>;

    beforeEach(() => {
        vi.useFakeTimers({toFake: ['cancelAnimationFrame', 'performance', 'requestAnimationFrame']});
        vi.spyOn(Event.prototype, 'timeStamp', 'get').mockImplementation(() => performance.now());
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.useRealTimers();
    });

    it('refuses again after a restart', () => {
        const {result} = renderHook(() => useEarlyInputGuard());

        showFrames();
        wait(500);

        expect(result.current.refuseEarlyInput(createInput())).toBe(false);

        act(() => result.current.restart());

        expect(result.current.refuseEarlyInput(createInput())).toBe(true);

        showFrames();
        wait(490);

        expect(result.current.refuseEarlyInput(createInput())).toBe(true);

        wait(500);

        expect(result.current.refuseEarlyInput(createInput())).toBe(false);
    });

    it('refuses a click whose press came before the restart', () => {
        const {result} = renderHook(() => useEarlyInputGuard());

        showFrames();
        wait(1000);

        window.dispatchEvent(new PointerEvent('pointerdown', {pointerType: 'mouse'}));

        act(() => result.current.restart());

        showFrames();
        wait(600);

        expect(result.current.refuseEarlyInput(createInput(1))).toBe(true);
    });

    it('stays the same without a restart', () => {
        const {rerender, result} = renderHook(() => useEarlyInputGuard());

        const guard = result.current;

        showFrames();
        wait(500);
        rerender();

        expect(result.current).toBe(guard);
        expect(result.current.refuseEarlyInput(createInput())).toBe(false);
    });
});
