import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {ErrorMessageI} from '../protocol';

function createError(message: string, stack: string) {
    return Object.assign(new Error(message), {stack});
}

describe('reportError', () => {
    let errors: typeof import('../errors');
    let messages: ErrorMessageI[];

    beforeEach(async () => {
        vi.useFakeTimers();
        vi.resetModules();

        messages = [];

        vi.spyOn(self, 'postMessage').mockImplementation((message: unknown) => {
            messages.push(message as ErrorMessageI);
        });

        window.location.href = 'blob:null/4f2c';

        errors = await import('../errors');

        errors.setFirstAppLine(60);
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    it.each([
        [
            'Chromium',
            'TypeError: No rows\n    at renderRow (blob:null/4f2c:12:8)\n    at App (blob:null/4f2c:71:15)\n    at blob:null/4f2c:80:1',
        ],
        ['Firefox', 'renderRow@blob:null/4f2c:12:8\nApp@blob:null/4f2c:71:15\n@blob:null/4f2c:80:1\n'],
        ['WebKit', 'renderRow@blob:null/4f2c:12:8\nApp@blob:null/4f2c:71:15\nglobal code@blob:null/4f2c:80:1'],
    ])('finds the line of the app in a stack of %s', (browser, stack) => {
        errors.reportError(createError('No rows', stack), 'render');

        expect(messages).toEqual([{kind: 'error', line: 12, message: 'No rows', version: 1, where: 'render'}]);
    });

    it('leaves the line out when no frame belongs to the app', () => {
        errors.reportError(
            createError(
                'Failed at 10:75:30',
                'Error: Failed at 10:75:30\n at run (blob:null/4f2c:3:1)\n at x (a.js:70:1)'
            ),
            'script'
        );

        expect(messages).toEqual([{kind: 'error', message: 'Failed at 10:75:30', version: 1, where: 'script'}]);
    });

    it.each([
        ['text', 'Stopped', 'Stopped'],
        ['undefined', undefined, 'undefined'],
        ['an object without text', Object.create(null), 'Unknown error'],
        ['an error without a message', new Error(''), 'Error'],
    ])('reports a thrown value that is %s', (name, value, message) => {
        errors.reportError(value, 'promise');

        expect(messages.map((error) => error.message)).toEqual([message]);
    });

    it('cuts a very long message', () => {
        errors.reportError('x'.repeat(100_000), 'script');

        expect(messages[0].message).toHaveLength(2000);
    });

    it('sends an error that repeats in a loop once a minute', () => {
        for (let index = 0; index < 1000; index++) {
            errors.reportError('Broken', 'script');
        }

        expect(messages).toHaveLength(1);

        vi.advanceTimersByTime(60_000);

        errors.reportError('Broken', 'script');

        expect(messages).toHaveLength(2);
    });

    it('sends at most ten different errors a minute', () => {
        for (let index = 0; index < 1000; index++) {
            errors.reportError(`Broken ${index}`, 'script');
        }

        expect(messages).toHaveLength(10);
    });
});
