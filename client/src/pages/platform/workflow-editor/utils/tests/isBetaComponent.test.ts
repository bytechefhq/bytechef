import {describe, expect, it} from 'vitest';

import isBetaComponent from '../isBetaComponent';

describe('isBetaComponent', () => {
    it('marks the DataStream component as beta', () => {
        expect(isBetaComponent('dataStream')).toBe(true);
    });

    it('does not mark other components as beta', () => {
        expect(isBetaComponent('script')).toBe(false);
        expect(isBetaComponent(undefined)).toBe(false);
    });
});
