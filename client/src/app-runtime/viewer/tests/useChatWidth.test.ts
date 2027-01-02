import {act, renderHook} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';

import {useChatWidth} from '../useChatWidth';

const NAME = 'bytechef.appChatWidth.["7","1"]';

describe('useChatWidth', () => {
    const open = () => renderHook(() => useChatWidth('7', 1, 40));

    afterEach(() => {
        vi.restoreAllMocks();

        localStorage.clear();
    });

    it('reads the width of the person', () => {
        localStorage.setItem(NAME, '60');

        expect(open().result.current.width).toBe(60);
    });

    it.each(['', 'wide', '5', '900', 'NaN'])('ignores the stored value "%s"', (value) => {
        localStorage.setItem(NAME, value);

        expect(open().result.current.width).toBe(40);
    });

    it('works without storage', () => {
        const fail = () => {
            throw new Error('denied');
        };

        vi.spyOn(Storage.prototype, 'getItem').mockImplementation(fail);
        vi.spyOn(Storage.prototype, 'setItem').mockImplementation(fail);

        const {result} = open();

        expect(result.current.width).toBe(40);

        act(() => result.current.changeWidth(50));

        expect(result.current.width).toBe(50);
    });
});
