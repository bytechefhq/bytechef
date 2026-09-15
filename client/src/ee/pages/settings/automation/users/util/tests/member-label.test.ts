import {getMemberLabel} from '@/ee/pages/settings/automation/users/util/member-label';
import {describe, expect, it} from 'vitest';

describe('getMemberLabel', () => {
    it('returns the email of the member', () => {
        expect(getMemberLabel({user: {email: 'ana@example.com'}, userId: '7'})).toBe('ana@example.com');
    });

    it.each([[undefined], [null], [{email: null}], [{email: ''}]])('falls back to the user id for %j', (user) => {
        expect(getMemberLabel({user, userId: '7'})).toBe('user 7');
    });
});
