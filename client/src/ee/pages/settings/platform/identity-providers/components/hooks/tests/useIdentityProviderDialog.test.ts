import {useIdentityProviderDialogStore} from '@/ee/pages/settings/platform/identity-providers/stores/useIdentityProviderDialogStore';
import {IdentityProviderType} from '@/shared/middleware/graphql';
import {act, createTestQueryClientWrapper, renderHook} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useIdentityProviderDialog from '../useIdentityProviderDialog';

const hoisted = vi.hoisted(() => ({
    updateMutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useCreateIdentityProviderMutation: () => ({mutate: vi.fn()}),
    useUpdateIdentityProviderMutation: () => ({mutate: hoisted.updateMutate}),
}));

const identityProvider: IdentityProviderType = {
    autoProvision: false,
    clientId: 'client-123',
    defaultAuthority: 'ROLE_ADMIN',
    domains: ['example.com'],
    enabled: true,
    enforced: true,
    id: '7',
    issuerUri: 'https://login.example.com',
    mfaRequired: false,
    name: 'Example SSO',
    registrationId: 'sso-7',
    scimKeyConfigured: false,
    scopes: 'openid,email',
    type: 'OIDC',
};

const renderDialogHook = () => renderHook(() => useIdentityProviderDialog(), {wrapper: createTestQueryClientWrapper()});

beforeEach(() => {
    hoisted.updateMutate.mockReset();

    useIdentityProviderDialogStore.getState().reset();
});

describe('useIdentityProviderDialog', () => {
    it('fills the form of every hook instance when one instance opens a provider for editing', () => {
        const {result: rowResult} = renderDialogHook();
        const {result: dialogResult} = renderDialogHook();

        act(() => {
            rowResult.current.handleOpenEdit(identityProvider);
        });

        expect(dialogResult.current.isEditing).toBe(true);
        expect(dialogResult.current.name).toBe('Example SSO');
        expect(dialogResult.current.issuerUri).toBe('https://login.example.com');
        expect(dialogResult.current.clientId).toBe('client-123');
        expect(dialogResult.current.domains).toEqual(['example.com']);
        expect(dialogResult.current.defaultAuthority).toBe('ROLE_ADMIN');
        expect(dialogResult.current.isEnforced).toBe(true);
    });

    it('saves the edited provider with its current values from the dialog instance', () => {
        const {result: rowResult} = renderDialogHook();
        const {result: dialogResult} = renderDialogHook();

        act(() => {
            rowResult.current.handleOpenEdit(identityProvider);
        });

        act(() => {
            dialogResult.current.handleSave();
        });

        expect(hoisted.updateMutate).toHaveBeenCalledWith({
            id: '7',
            input: expect.objectContaining({
                clientId: 'client-123',
                domains: ['example.com'],
                issuerUri: 'https://login.example.com',
                name: 'Example SSO',
            }),
        });
    });

    it('empties the form again when the dialog is closed and reopened to add a provider', () => {
        const {result: rowResult} = renderDialogHook();
        const {result: dialogResult} = renderDialogHook();

        act(() => {
            rowResult.current.handleOpenEdit(identityProvider);
        });

        act(() => {
            dialogResult.current.handleClose();
        });

        act(() => {
            rowResult.current.handleOpenCreate();
        });

        expect(dialogResult.current.isEditing).toBe(false);
        expect(dialogResult.current.name).toBe('');
        expect(dialogResult.current.domains).toEqual([]);
    });
});
