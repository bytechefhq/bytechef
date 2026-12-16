import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {WorkerMessageType} from '../protocol';

describe('main', () => {
    let messages: WorkerMessageType[];

    beforeEach(async () => {
        vi.resetModules();

        messages = [];

        vi.spyOn(self, 'postMessage').mockImplementation((message: unknown) => {
            messages.push(message as WorkerMessageType);
        });

        await import('../main');
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('reports an uncaught error and a rejected promise once each', () => {
        const errorEvent = new ErrorEvent('error', {cancelable: true, error: new Error('Broken timer')});

        const rejectionEvent = Object.assign(new Event('unhandledrejection', {cancelable: true}), {
            reason: new Error('Broken promise'),
        });

        self.dispatchEvent(errorEvent);
        self.dispatchEvent(rejectionEvent);

        expect(messages).toEqual([
            {kind: 'error', message: 'Broken timer', version: 1, where: 'script'},
            {kind: 'error', message: 'Broken promise', version: 1, where: 'promise'},
        ]);
        expect(errorEvent.defaultPrevented).toBe(true);
        expect(rejectionEvent.defaultPrevented).toBe(true);
    });
});
