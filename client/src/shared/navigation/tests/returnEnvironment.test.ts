import {
    getReturnEnvironmentId,
    withReturnEnvironmentId,
    withoutReturnEnvironmentId,
} from '@/shared/navigation/returnEnvironment';
import {describe, expect, it} from 'vitest';

describe('returnEnvironment', () => {
    it('adds the return environment next to the existing state', () => {
        expect(withReturnEnvironmentId({projectDeploymentId: 3}, 2)).toEqual({
            projectDeploymentId: 3,
            returnEnvironmentId: 2,
        });
        expect(withReturnEnvironmentId(null, 1)).toEqual({returnEnvironmentId: 1});
    });

    it('reads the return environment only when it is a number', () => {
        expect(getReturnEnvironmentId({returnEnvironmentId: 2})).toBe(2);
        expect(getReturnEnvironmentId({returnEnvironmentId: '2'})).toBeUndefined();
        expect(getReturnEnvironmentId(null)).toBeUndefined();
    });

    it('removes the return environment and keeps the rest of the state', () => {
        expect(withoutReturnEnvironmentId({projectDeploymentId: 3, returnEnvironmentId: 2})).toEqual({
            projectDeploymentId: 3,
        });
        expect(withoutReturnEnvironmentId({returnEnvironmentId: 2})).toBeNull();
    });
});
