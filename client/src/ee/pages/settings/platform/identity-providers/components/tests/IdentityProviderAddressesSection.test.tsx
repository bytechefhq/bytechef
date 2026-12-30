import {render, resetAll, screen, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it} from 'vitest';

import IdentityProviderAddressesSection from '../IdentityProviderAddressesSection';

beforeEach(() => {
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
});

describe('IdentityProviderAddressesSection', () => {
    it('should show the redirect URI and the sign-in link of an OIDC provider', () => {
        render(<IdentityProviderAddressesSection registrationId="sso-000001-7" type="OIDC" />);

        const origin = window.location.origin;

        expect(screen.getByLabelText('Redirect URI')).toHaveValue(`${origin}/login/oauth2/code/sso-000001-7`);
        expect(screen.getByLabelText('Sign-in link')).toHaveValue(`${origin}/oauth2/authorization/sso-000001-7`);
        expect(screen.getByRole('button', {name: 'Copy Redirect URI'})).toBeInTheDocument();
        expect(screen.queryByLabelText('ACS address')).not.toBeInTheDocument();
    });

    it('should show the metadata address, the ACS address and the sign-in link of a SAML provider', () => {
        render(<IdentityProviderAddressesSection registrationId="saml-000001-7" type="SAML" />);

        const origin = window.location.origin;

        expect(screen.getByLabelText('SP metadata address (entity ID)')).toHaveValue(
            `${origin}/saml2/metadata/saml-000001-7`
        );
        expect(screen.getByLabelText('ACS address')).toHaveValue(`${origin}/login/saml2/sso/saml-000001-7`);
        expect(screen.getByLabelText('Sign-in link')).toHaveValue(`${origin}/saml2/authenticate/saml-000001-7`);
        expect(screen.queryByLabelText('Redirect URI')).not.toBeInTheDocument();
    });
});
