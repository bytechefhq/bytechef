import {describe, expect, it} from 'vitest';

import {resolveNodeOperationType} from '../resolveNodeOperationType';

describe('resolveNodeOperationType', () => {
    it('keeps the type of the node until its component definition has loaded', () => {
        expect(
            resolveNodeOperationType({
                componentName: 'logger',
                componentVersion: undefined,
                currentType: 'logger/v1/info',
                operationName: 'info',
            })
        ).toBe('logger/v1/info');
    });

    it('builds the type from the loaded component version and the selected operation', () => {
        expect(
            resolveNodeOperationType({
                componentName: 'logger',
                componentVersion: 2,
                currentType: 'logger/v1/info',
                operationName: 'debug',
            })
        ).toBe('logger/v2/debug');
    });
});
