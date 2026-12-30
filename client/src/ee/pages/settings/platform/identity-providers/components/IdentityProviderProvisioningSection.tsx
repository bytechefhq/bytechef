import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import CopyButton from '@/components/CopyButton/CopyButton';
import {Input} from '@/components/Input/Input';

import useIdentityProviderProvisioningSection from './hooks/useIdentityProviderProvisioningSection';

interface IdentityProviderProvisioningSectionProps {
    domains: string[];
    identityProviderId: string;
    scimKeyConfigured: boolean;
}

const IdentityProviderProvisioningSection = ({
    domains,
    identityProviderId,
    scimKeyConfigured,
}: IdentityProviderProvisioningSectionProps) => {
    const {
        confirmation,
        handleConfirm,
        handleConfirmationCancel,
        handleGenerateClick,
        handleRevokeClick,
        isPending,
        keyConfigured,
        scimAddress,
        scimKey,
    } = useIdentityProviderProvisioningSection({identityProviderId, scimKeyConfigured});

    const hasDomains = domains.length > 0;

    return (
        <fieldset className="space-y-4 border-0 p-0">
            <legend className="text-sm font-semibold">Provisioning</legend>

            <p className="text-xs text-muted-foreground">
                Your identity provider can create, change and deactivate users with SCIM.
            </p>

            <div className="space-y-2">
                <label className="text-sm font-medium" htmlFor="scimAddress">
                    SCIM address
                </label>

                <div className="flex gap-2">
                    <Input id="scimAddress" readOnly value={scimAddress} />

                    <CopyButton aria-label="Copy SCIM address" value={scimAddress} variant="outline" />
                </div>
            </div>

            {scimKey && (
                <div className="space-y-2">
                    <label className="text-sm font-medium" htmlFor="scimKey">
                        SCIM key
                    </label>

                    <div className="flex gap-2">
                        <Input autoComplete="off" className="font-mono" id="scimKey" readOnly value={scimKey} />

                        <CopyButton aria-label="Copy SCIM key" value={scimKey} variant="outline" />
                    </div>

                    <p className="text-xs text-muted-foreground">Copy this key now. You can&apos;t see it again.</p>
                </div>
            )}

            {!hasDomains && (
                <p className="text-xs text-muted-foreground">
                    Add an email domain first. SCIM manages only users in the provider&apos;s domains.
                </p>
            )}

            {keyConfigured && (
                <p className="text-xs text-muted-foreground">
                    A key is set. It keeps working when the provider is disabled, until you revoke it.
                </p>
            )}

            <div className="flex gap-2">
                <Button
                    disabled={!hasDomains || isPending}
                    label={keyConfigured ? 'Generate new key' : 'Generate key'}
                    onClick={handleGenerateClick}
                    type="button"
                    variant="outline"
                />

                {keyConfigured && (
                    <Button
                        disabled={isPending}
                        label="Revoke key"
                        onClick={handleRevokeClick}
                        type="button"
                        variant="destructiveGhost"
                    />
                )}
            </div>

            <AlertDialog
                confirmLabel="Generate new key"
                description="Provisioning with the current key stops. Enter the new key in your identity provider."
                isPending={isPending}
                onCancel={handleConfirmationCancel}
                onConfirm={handleConfirm}
                open={confirmation === 'generate'}
                title="Generate a new SCIM key?"
            />

            <AlertDialog
                confirmLabel="Revoke key"
                description="Provisioning with the current key stops. Existing users stay as they are."
                isPending={isPending}
                onCancel={handleConfirmationCancel}
                onConfirm={handleConfirm}
                open={confirmation === 'revoke'}
                title="Revoke the SCIM key?"
            />
        </fieldset>
    );
};

export default IdentityProviderProvisioningSection;
