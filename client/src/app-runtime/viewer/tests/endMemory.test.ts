import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {type RunI, createEndMemory} from '../endMemory';

const DAY = 86_400_000;

describe('createEndMemory', () => {
    let isHidden: boolean;
    let pausedTime: number;
    let runs: RunI[];

    const askAfter = async (instanceId = '7', userId: number | string = 1) => {
        const answer = createEndMemory(instanceId, userId).hasUncleanEnd();

        await vi.advanceTimersByTimeAsync(5000);

        return answer;
    };

    const pauseTab = (milliseconds: number) => {
        pausedTime += milliseconds;
    };

    const setHidden = (value: boolean) => {
        isHidden = value;

        document.dispatchEvent(new Event('visibilitychange'));
    };

    const startRun = (instanceId = '7', userId: number | string = 1) => {
        const run = createEndMemory(instanceId, userId).startRun();

        runs.push(run);

        return run;
    };

    const startFrozenRun = (instanceId = '7', userId: number | string = 1) => {
        const setIntervalMock = vi.spyOn(window, 'setInterval').mockReturnValue(0 as never);

        const run = startRun(instanceId, userId);

        setIntervalMock.mockRestore();

        return run;
    };

    beforeEach(() => {
        vi.useFakeTimers();

        isHidden = false;
        pausedTime = 0;
        runs = [];

        const getTime = performance.now.bind(performance);

        vi.spyOn(performance, 'now').mockImplementation(() => getTime() + pausedTime);

        vi.spyOn(document, 'hidden', 'get').mockImplementation(() => isHidden);
    });

    afterEach(() => {
        runs.forEach((run) => run.finish('clean'));

        vi.useRealTimers();
        vi.restoreAllMocks();

        localStorage.clear();
    });

    it('asks after a tab that was closed while frozen, per app and person', async () => {
        startFrozenRun();

        expect(await askAfter()).toBe(true);
        expect(await askAfter('8')).toBe(false);
        expect(await askAfter('7', 2)).toBe(false);
    });

    it('keeps asking until the person accepts', async () => {
        startFrozenRun();

        expect(await askAfter()).toBe(true);

        const endMemory = createEndMemory('7', 1);

        const answer = endMemory.hasUncleanEnd();

        await vi.advanceTimersByTimeAsync(5000);

        expect(await answer).toBe(true);

        endMemory.accept();

        expect(await askAfter()).toBe(false);
        expect(localStorage).toHaveLength(0);
    });

    it('asks at once after an app that the viewer ended because it was silent', async () => {
        startRun().finish('unresponsive');

        await vi.advanceTimersByTimeAsync(60_000);

        window.dispatchEvent(new PageTransitionEvent('pagehide'));

        expect(await createEndMemory('7', 1).hasUncleanEnd()).toBe(true);
    });

    it('does not ask after a run that ended normally', async () => {
        startRun().finish('clean');

        expect(localStorage).toHaveLength(0);
        expect(await createEndMemory('7', 1).hasUncleanEnd()).toBe(false);
    });

    it('does not ask while the app runs in another tab, and answers soon', async () => {
        startRun();

        let answer: boolean | undefined;

        void createEndMemory('7', 1)
            .hasUncleanEnd()
            .then((value) => (answer = value));

        await vi.advanceTimersByTimeAsync(1500);

        expect(answer).toBe(false);
        expect(localStorage).toHaveLength(1);
    });

    it('does not ask when the tab in which the app runs wakes up after a long sleep', async () => {
        startRun();

        vi.setSystemTime(Date.now() + 3_600_000);

        expect(await askAfter()).toBe(false);
    });

    it('asks after a frozen tab while the app also runs in another one', async () => {
        startFrozenRun();

        startRun();

        expect(await askAfter()).toBe(true);
    });

    it('keeps the run of another tab when the person accepts', async () => {
        startFrozenRun();

        startRun();

        const endMemory = createEndMemory('7', 1);

        const answer = endMemory.hasUncleanEnd();

        await vi.advanceTimersByTimeAsync(5000);

        expect(await answer).toBe(true);

        endMemory.accept();

        expect(localStorage).toHaveLength(1);
    });

    it('forgets a tab that is closed, reloaded or left, and remembers it when the person comes back', () => {
        const run = startRun();

        window.dispatchEvent(new PageTransitionEvent('pagehide', {persisted: true}));

        expect(localStorage).toHaveLength(0);

        vi.advanceTimersByTime(5000);

        expect(localStorage).toHaveLength(0);

        window.dispatchEvent(new PageTransitionEvent('pageshow', {persisted: true}));

        expect(localStorage).toHaveLength(1);

        run.finish('clean');

        window.dispatchEvent(new PageTransitionEvent('pageshow', {persisted: true}));
        setHidden(false);

        expect(localStorage).toHaveLength(0);
    });

    it.each([
        ['at once', () => undefined],
        ['after the timer', () => vi.advanceTimersByTime(1000)],
        ['after it is hidden', () => setHidden(true)],
    ])('asks after a frozen tab that is closed and then leaves the page %s', async (_, continueTab) => {
        startRun();

        vi.advanceTimersByTime(3000);

        pauseTab(8000);

        continueTab();

        window.dispatchEvent(new PageTransitionEvent('pagehide'));

        expect(await createEndMemory('7', 1).hasUncleanEnd()).toBe(true);
    });

    it('asks when the frozen tab leaves the page while the new one checks', async () => {
        startFrozenRun();

        const answer = createEndMemory('7', 1).hasUncleanEnd();

        await vi.advanceTimersByTimeAsync(500);

        pauseTab(8000);

        window.dispatchEvent(new PageTransitionEvent('pagehide'));

        await vi.advanceTimersByTimeAsync(5000);

        expect(await answer).toBe(true);
    });

    it('does not ask again when the closed tab goes on after the person accepted its end', async () => {
        startFrozenRun();

        const endMemory = createEndMemory('7', 1);

        const answer = endMemory.hasUncleanEnd();

        await vi.advanceTimersByTimeAsync(5000);

        expect(await answer).toBe(true);

        endMemory.accept();

        pauseTab(60_000);

        window.dispatchEvent(new PageTransitionEvent('pagehide'));

        expect(localStorage).toHaveLength(0);
    });

    it('does not ask after a tab that froze, went on and was closed later', async () => {
        startRun();

        pauseTab(8000);

        vi.advanceTimersByTime(3000);

        window.dispatchEvent(new PageTransitionEvent('pagehide'));

        expect(localStorage).toHaveLength(0);
    });

    it('does not ask after a frozen tab that went on while hidden', () => {
        startRun();

        pauseTab(8000);

        setHidden(true);

        vi.advanceTimersByTime(3000);

        expect(localStorage).toHaveLength(0);
    });

    it('does not take the slow timers of a hidden tab for a freeze', () => {
        startRun();

        setHidden(true);

        pauseTab(400_000);

        vi.advanceTimersByTime(1000);

        pauseTab(60_000);

        window.dispatchEvent(new PageTransitionEvent('pagehide'));

        expect(localStorage).toHaveLength(0);

        window.dispatchEvent(new PageTransitionEvent('pageshow'));
        setHidden(false);

        expect(localStorage).toHaveLength(1);

        window.dispatchEvent(new PageTransitionEvent('pagehide'));

        expect(localStorage).toHaveLength(0);
    });

    it('does not write again when a closed tab goes on for a moment after its freeze', () => {
        startRun();

        localStorage.clear();

        pauseTab(8000);

        vi.advanceTimersByTime(1000);

        expect(localStorage).toHaveLength(0);

        vi.advanceTimersByTime(1000);

        expect(localStorage).toHaveLength(1);
    });

    it('remembers nothing while the tab is hidden, where the browser may discard it', async () => {
        startRun();

        setHidden(true);

        vi.advanceTimersByTime(60_000);

        expect(localStorage).toHaveLength(0);
        expect(await createEndMemory('7', 1).hasUncleanEnd()).toBe(false);

        setHidden(false);

        expect(localStorage).toHaveLength(1);
    });

    it('remembers nothing of an app that is opened in a hidden tab until it is shown', () => {
        isHidden = true;

        startRun();

        expect(localStorage).toHaveLength(0);

        setHidden(false);

        expect(localStorage).toHaveLength(1);
    });

    it('drops old entries of every app and person, and entries it cannot read', async () => {
        startFrozenRun('8', 2);

        localStorage.setItem('bytechef.appViewer.["9","3"].x', 'something else');
        localStorage.setItem('other', 'kept');

        vi.setSystemTime(Date.now() + 8 * DAY);

        expect(await createEndMemory('7', 1).hasUncleanEnd()).toBe(false);
        expect(Object.keys(localStorage)).toEqual(['other']);
    });

    it('does not mix up ids that look alike when joined', async () => {
        startFrozenRun('1', '1.1');

        expect(await askAfter('1.1', '1')).toBe(false);
        expect(await askAfter('1', '1')).toBe(false);
    });

    it('works without storage', async () => {
        const deny = () => {
            throw new DOMException('denied', 'SecurityError');
        };

        vi.spyOn(window, 'localStorage', 'get').mockImplementation(deny);

        const endMemory = createEndMemory('7', 1);

        const run = endMemory.startRun();

        runs.push(run);

        vi.advanceTimersByTime(5000);

        expect(await endMemory.hasUncleanEnd()).toBe(false);

        endMemory.accept();

        run.finish('unresponsive');
    });
});
