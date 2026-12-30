import CopyButton from '@/components/CopyButton/CopyButton';
import {Input} from '@/components/Input/Input';
import {useMemo} from 'react';

interface IdentityProviderAddressesSectionProps {
    registrationId: string;
    type: string;
}

const IdentityProviderAddressesSection = ({registrationId, type}: IdentityProviderAddressesSectionProps) => {
    const addresses = useMemo(() => {
        const origin = window.location.origin;

        if (type === 'SAML') {
            return [
                {
                    id: 'metadataAddress',
                    label: 'SP metadata address (entity ID)',
                    value: `${origin}/saml2/metadata/${registrationId}`,
                },
                {id: 'acsAddress', label: 'ACS address', value: `${origin}/login/saml2/sso/${registrationId}`},
                {id: 'signInLink', label: 'Sign-in link', value: `${origin}/saml2/authenticate/${registrationId}`},
            ];
        }

        return [
            {id: 'redirectUri', label: 'Redirect URI', value: `${origin}/login/oauth2/code/${registrationId}`},
            {id: 'signInLink', label: 'Sign-in link', value: `${origin}/oauth2/authorization/${registrationId}`},
        ];
    }, [registrationId, type]);

    return (
        <fieldset className="space-y-4 border-0 p-0">
            <legend className="text-sm font-semibold">Addresses</legend>

            <p className="text-xs text-muted-foreground">
                Enter these addresses in your identity provider. Send the sign-in link to users who sign in for the
                first time.
            </p>

            {addresses.map((address) => (
                <div className="space-y-2" key={address.id}>
                    <label className="text-sm font-medium" htmlFor={address.id}>
                        {address.label}
                    </label>

                    <div className="flex gap-2">
                        <Input id={address.id} readOnly value={address.value} />

                        <CopyButton aria-label={`Copy ${address.label}`} value={address.value} variant="outline" />
                    </div>
                </div>
            ))}
        </fieldset>
    );
};

export default IdentityProviderAddressesSection;
