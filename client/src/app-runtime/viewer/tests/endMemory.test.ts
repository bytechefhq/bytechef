import {afterEach, describe, expect, it, vi} from 'vitest';

import {createEndMemory} from '../endMemory';

describe('createEndMemory', () => {
    afterEach(() => {
        vi.restoreAllMocks();

        sessionStorage.clear();
    });

    it('remembers per app and person until it is forgotten', () => {
        const endMemory = createEndMemory('7', 1);

        expect(endMemory.read()).toBeUndefined();

        endMemory.remember('running');

        expect(createEndMemory('7', 1).read()).toBe('running');
        expect(createEndMemory('7', 2).read()).toBeUndefined();
        expect(createEndMemory('8', 1).read()).toBeUndefined();

        endMemory.remember('unresponsive');

        expect(endMemory.read()).toBe('unresponsive');

        endMemory.forget();

        expect(createEndMemory('7', 1).read()).toBeUndefined();
    });

    it('does not mix up ids that look alike when joined', () => {
        createEndMemory('1', '1.1').remember('running');

        expect(createEndMemory('1.1', '1').read()).toBeUndefined();
    });

    it('ignores values it did not write', () => {
        createEndMemory('7', 1).remember('running');

        sessionStorage.setItem(sessionStorage.key(0)!, 'something else');

        expect(createEndMemory('7', 1).read()).toBeUndefined();
    });

    it('works without storage', () => {
        vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
            throw new DOMException('denied', 'SecurityError');
        });
        vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
            throw new DOMException('denied', 'SecurityError');
        });

        const endMemory = createEndMemory('7', 1);

        endMemory.remember('running');

        expect(endMemory.read()).toBeUndefined();
    });
});
