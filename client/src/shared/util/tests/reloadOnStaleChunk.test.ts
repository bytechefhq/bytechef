import {registerStaleChunkReload, reloadOnStaleChunk} from '@/shared/util/reloadOnStaleChunk';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const createStorage = () => {
    const values = new Map<string, string>();

    return {
        getItem: (key: string) => values.get(key) ?? null,
        setItem: (key: string, value: string) => {
            values.set(key, value);
        },
    };
};

describe('reloadOnStaleChunk', () => {
    it('reloads the page the first time a chunk fails to load', () => {
        const reload = vi.fn();

        expect(reloadOnStaleChunk({getStorage: createStorage, now: () => 100_000, reload})).toBe(true);
        expect(reload).toHaveBeenCalledTimes(1);
    });

    it('does not reload again while the chunk is still missing right after a reload', () => {
        const reload = vi.fn();
        const storage = createStorage();

        reloadOnStaleChunk({getStorage: () => storage, now: () => 100_000, reload});

        expect(reloadOnStaleChunk({getStorage: () => storage, now: () => 105_000, reload})).toBe(false);
        expect(reload).toHaveBeenCalledTimes(1);
    });

    it('reloads again once the cooldown has passed, for the next deploy', () => {
        const reload = vi.fn();
        const storage = createStorage();

        reloadOnStaleChunk({getStorage: () => storage, now: () => 100_000, reload});

        expect(reloadOnStaleChunk({getStorage: () => storage, now: () => 111_000, reload})).toBe(true);
        expect(reload).toHaveBeenCalledTimes(2);
    });

    it('does not reload when storage is unavailable, since nothing would stop a reload loop', () => {
        const reload = vi.fn();

        const getStorage = () => {
            throw new DOMException('The operation is insecure.', 'SecurityError');
        };

        expect(reloadOnStaleChunk({getStorage, reload})).toBe(false);
        expect(reload).not.toHaveBeenCalled();
    });
});

describe('registerStaleChunkReload', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        window.dispatchEvent(new Event('pagehide'));

        vi.useRealTimers();

        window.sessionStorage.clear();

        vi.restoreAllMocks();
    });

    it('reloads the page when Vite reports a failed dynamic import', () => {
        const reload = vi.fn();

        vi.spyOn(window, 'location', 'get').mockReturnValue({...window.location, reload});

        registerStaleChunkReload();

        const event = new Event('vite:preloadError', {cancelable: true});

        window.dispatchEvent(event);

        expect(reload).toHaveBeenCalledTimes(1);
        expect(event.defaultPrevented).toBe(true);
    });

    it('lets Vite throw the error when the chunk is still missing right after a reload', () => {
        const reload = vi.fn();

        vi.spyOn(window, 'location', 'get').mockReturnValue({...window.location, reload});

        registerStaleChunkReload();

        window.sessionStorage.setItem('bytechef.stale-chunk-reload-at', String(Date.now()));

        const event = new Event('vite:preloadError', {cancelable: true});

        window.dispatchEvent(event);

        expect(reload).not.toHaveBeenCalled();
        expect(event.defaultPrevented).toBe(false);
    });

    it('does not cancel a navigation that aborted the import of the chunk', () => {
        const reload = vi.fn();

        vi.spyOn(window, 'location', 'get').mockReturnValue({...window.location, reload});

        registerStaleChunkReload();

        window.dispatchEvent(new Event('beforeunload'));

        const event = new Event('vite:preloadError', {cancelable: true});

        window.dispatchEvent(event);

        expect(reload).not.toHaveBeenCalled();
        expect(event.defaultPrevented).toBe(true);

        window.dispatchEvent(new Event('pagehide'));

        vi.advanceTimersByTime(60_000);

        expect(reload).not.toHaveBeenCalled();
    });

    it('reloads the page once the grace time is over when the page never went away, as after a download', () => {
        const reload = vi.fn();

        vi.spyOn(window, 'location', 'get').mockReturnValue({...window.location, reload});

        registerStaleChunkReload();

        window.dispatchEvent(new Event('beforeunload'));

        vi.advanceTimersByTime(4_000);

        window.dispatchEvent(new Event('vite:preloadError', {cancelable: true}));

        vi.advanceTimersByTime(5_999);

        expect(reload).not.toHaveBeenCalled();

        vi.advanceTimersByTime(1);

        expect(reload).toHaveBeenCalledTimes(1);
    });

    it('gives a navigation that starts while the reload waits its own grace time', () => {
        const reload = vi.fn();

        vi.spyOn(window, 'location', 'get').mockReturnValue({...window.location, reload});

        registerStaleChunkReload();

        window.dispatchEvent(new Event('beforeunload'));
        window.dispatchEvent(new Event('vite:preloadError', {cancelable: true}));

        vi.advanceTimersByTime(9_000);

        window.dispatchEvent(new Event('beforeunload'));

        vi.advanceTimersByTime(9_999);

        expect(reload).not.toHaveBeenCalled();

        vi.advanceTimersByTime(1);

        expect(reload).toHaveBeenCalledTimes(1);
    });

    it('reloads the page again when it is still open long after a navigation started, as after a download', () => {
        const reload = vi.fn();

        vi.spyOn(window, 'location', 'get').mockReturnValue({...window.location, reload});

        registerStaleChunkReload();

        const now = Date.now();

        window.dispatchEvent(new Event('beforeunload'));

        vi.spyOn(Date, 'now').mockReturnValue(now + 60_000);

        window.dispatchEvent(new Event('vite:preloadError', {cancelable: true}));

        expect(reload).toHaveBeenCalled();
    });
});
