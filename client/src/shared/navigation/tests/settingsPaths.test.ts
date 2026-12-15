import {
    getOrganizationSettingsRedirectPath,
    toOriginalSettingsPath,
    toRedesignedSettingsPath,
} from '@/shared/navigation/settingsPaths';
import {describe, expect, it} from 'vitest';

describe('getOrganizationSettingsRedirectPath', () => {
    it('moves an Automation Organization page to /settings', () => {
        expect(getOrganizationSettingsRedirectPath('/automation/settings/users', '')).toBe('/settings/users');
    });

    it('keeps the nested path and the query of an Embedded Organization page', () => {
        expect(getOrganizationSettingsRedirectPath('/embedded/settings/ai/skills/42', '?tagId=3')).toBe(
            '/settings/ai/skills/42?tagId=3'
        );
    });

    it('keeps a nested API Connectors page', () => {
        expect(getOrganizationSettingsRedirectPath('/automation/settings/api-connectors/new/import', '')).toBe(
            '/settings/api-connectors/new/import'
        );
    });

    it('leaves Memories, which is not an Organization page, alone', () => {
        expect(getOrganizationSettingsRedirectPath('/automation/settings/ai/memories', '')).toBeUndefined();
    });

    it('leaves a workspace settings page alone', () => {
        expect(getOrganizationSettingsRedirectPath('/automation/settings/workspace-api-keys', '')).toBeUndefined();
    });

    it('matches an Organization page only as a whole path segment', () => {
        expect(getOrganizationSettingsRedirectPath('/automation/settings/users-extra', '')).toBeUndefined();
    });
});

describe('getOrganizationSettingsRedirectPath with a fragment', () => {
    it('keeps the query and the fragment of an old Organization page', () => {
        expect(
            getOrganizationSettingsRedirectPath('/automation/settings/notifications', '?id=4', '#body-template')
        ).toBe('/settings/notifications?id=4#body-template');
    });
});

describe('toRedesignedSettingsPath', () => {
    it('maps an old settings list path to its redesigned page', () => {
        expect(toRedesignedSettingsPath('/settings/admin-api-keys')).toBe('/settings/admin-api-keys2');
        expect(toRedesignedSettingsPath('/embedded/settings/ai/memories')).toBe('/embedded/settings/ai/memories2');
    });

    it('keeps a path that has no redesigned page', () => {
        expect(toRedesignedSettingsPath('/settings/billing')).toBe('/settings/billing');
        expect(toRedesignedSettingsPath('/automation/settings/ai/agents')).toBe('/automation/settings/ai/agents');
    });
});

describe('toOriginalSettingsPath', () => {
    it('maps a redesigned settings list path back to its original page', () => {
        expect(toOriginalSettingsPath('/settings/admin-api-keys2')).toBe('/settings/admin-api-keys');
        expect(toOriginalSettingsPath('/settings/ai/skills2/new')).toBe('/settings/ai/skills/new');
    });

    it('keeps a path that is not a redesigned page', () => {
        expect(toOriginalSettingsPath('/settings/billing')).toBe('/settings/billing');
    });
});
