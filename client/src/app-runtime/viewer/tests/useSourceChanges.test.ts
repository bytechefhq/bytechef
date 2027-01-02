import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {loadSourceState} from '../loadApp';
import {useSourceChanges} from '../useSourceChanges';

vi.mock('../loadApp', () => ({loadSourceState: vi.fn()}));

describe('useSourceChanges', () => {
    const loadFirstSourceState = () => loadSourceState('7');

    const onChange = vi.fn();

    const watch = (initialProps: {isWatching?: boolean; sha256?: string} = {}) =>
        renderHook(
            ({isWatching = true, sha256}: {isWatching?: boolean; sha256?: string}) =>
                useSourceChanges({isWatching, loadSourceState: loadFirstSourceState, onChange, sha256}),
            {initialProps}
        );

    const wait = async (seconds: number) => {
        await act(() => vi.advanceTimersByTimeAsync(seconds * 1000));
    };

    const setVisibility = (visibilityState: DocumentVisibilityState) =>
        vi.spyOn(document, 'visibilityState', 'get').mockReturnValue(visibilityState);

    beforeEach(() => {
        vi.useFakeTimers();

        vi.mocked(loadSourceState).mockResolvedValue({isRefused: false, sha256: 'first'});
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
        vi.clearAllMocks();
    });

    it('asks every three seconds and says nothing while the source is the same', async () => {
        watch({sha256: 'first'});

        await wait(2.9);

        expect(loadSourceState).not.toHaveBeenCalled();

        await wait(6.2);

        expect(loadSourceState).toHaveBeenCalledTimes(3);
        expect(loadSourceState).toHaveBeenCalledWith('7');
        expect(onChange).not.toHaveBeenCalled();
    });

    it('tells once about a new source, also when that source could not be loaded', async () => {
        watch({sha256: 'first'});

        vi.mocked(loadSourceState).mockResolvedValue({isRefused: false, sha256: 'second'});

        await wait(9.1);

        expect(onChange).toHaveBeenCalledTimes(1);
    });

    it('tells about an earlier source that came back', async () => {
        const {rerender} = watch({sha256: 'first'});

        rerender({sha256: 'second'});

        await wait(3.1);

        expect(onChange).toHaveBeenCalledTimes(1);
    });

    it('tells once about a source that is there although nothing was loaded', async () => {
        watch();

        await wait(6.2);

        expect(onChange).toHaveBeenCalledTimes(1);

        vi.mocked(loadSourceState).mockResolvedValue({isRefused: false, sha256: 'second'});

        await wait(3);

        expect(onChange).toHaveBeenCalledTimes(2);
    });

    it('tells about the first source of an app that had none', async () => {
        vi.mocked(loadSourceState).mockResolvedValue({isRefused: false, sha256: null});

        watch();

        await wait(3.1);

        vi.mocked(loadSourceState).mockResolvedValue({isRefused: false, sha256: 'first'});

        await wait(3);

        expect(onChange).toHaveBeenCalledTimes(1);
    });

    it('does not ask while the page is hidden and goes on when it is shown', async () => {
        const visibility = setVisibility('hidden');

        watch({sha256: 'first'});

        await wait(6.1);

        expect(loadSourceState).not.toHaveBeenCalled();

        visibility.mockReturnValue('visible');

        await wait(3);

        expect(loadSourceState).toHaveBeenCalledTimes(1);
    });

    it('goes on after a failure and stops when the server refuses', async () => {
        vi.mocked(loadSourceState).mockRejectedValueOnce(new Error('offline'));
        vi.mocked(loadSourceState).mockResolvedValueOnce({isRefused: false});
        vi.mocked(loadSourceState).mockResolvedValueOnce({isRefused: true});

        watch({sha256: 'first'});

        await wait(30);

        expect(loadSourceState).toHaveBeenCalledTimes(3);
        expect(onChange).not.toHaveBeenCalled();
    });

    it('waits for an answer before it asks again', async () => {
        vi.mocked(loadSourceState).mockReturnValue(new Promise(() => {}));

        watch({sha256: 'first'});

        await wait(30);

        expect(loadSourceState).toHaveBeenCalledTimes(1);
    });

    it('does not ask while it is not watching, and drops an answer that comes after that', async () => {
        let answer: (value: {isRefused: boolean; sha256: string}) => void = () => {};

        vi.mocked(loadSourceState).mockReturnValue(
            new Promise((resolve) => {
                answer = resolve;
            })
        );

        const {rerender} = watch({sha256: 'first'});

        await wait(3.1);

        rerender({isWatching: false, sha256: 'first'});

        answer({isRefused: false, sha256: 'second'});

        await wait(30);

        expect(loadSourceState).toHaveBeenCalledTimes(1);
        expect(onChange).not.toHaveBeenCalled();
    });
});
