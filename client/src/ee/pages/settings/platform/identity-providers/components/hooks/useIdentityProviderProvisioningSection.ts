import {
    useGenerateIdentityProviderScimKeyMutation,
    useRevokeIdentityProviderScimKeyMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';

type ConfirmationType = 'generate' | 'revoke';

interface UseIdentityProviderProvisioningSectionProps {
    identityProviderId: string;
    scimKeyConfigured: boolean;
}

interface UseIdentityProviderProvisioningSectionI {
    confirmation: ConfirmationType | null;
    handleConfirm: () => void;
    handleConfirmationCancel: () => void;
    handleGenerateClick: () => void;
    handleRevokeClick: () => void;
    isPending: boolean;
    keyConfigured: boolean;
    scimAddress: string;
    scimKey: string | null;
}

export default function useIdentityProviderProvisioningSection({
    identityProviderId,
    scimKeyConfigured,
}: UseIdentityProviderProvisioningSectionProps): UseIdentityProviderProvisioningSectionI {
    const [confirmation, setConfirmation] = useState<ConfirmationType | null>(null);
    const [keyConfigured, setKeyConfigured] = useState(scimKeyConfigured);
    const [scimKey, setScimKey] = useState<string | null>(null);

    const queryClient = useQueryClient();

    const invalidateIdentityProviders = () => {
        void queryClient.invalidateQueries({queryKey: ['identityProviders']});
    };

    const generateMutation = useGenerateIdentityProviderScimKeyMutation({
        gcTime: 0,
        onSuccess: invalidateIdentityProviders,
    });

    const revokeMutation = useRevokeIdentityProviderScimKeyMutation({
        onSuccess: invalidateIdentityProviders,
    });

    const generateKey = () => {
        generateMutation.mutate(
            {id: identityProviderId},
            {
                onSettled: () => setConfirmation(null),
                onSuccess: ({generateIdentityProviderScimKey}) => {
                    setKeyConfigured(true);
                    setScimKey(generateIdentityProviderScimKey);

                    generateMutation.reset();
                },
            }
        );
    };

    const revokeKey = () => {
        revokeMutation.mutate(
            {id: identityProviderId},
            {
                onSettled: () => setConfirmation(null),
                onSuccess: () => {
                    setKeyConfigured(false);
                    setScimKey(null);
                },
            }
        );
    };

    const handleConfirm = () => {
        if (confirmation === 'generate') {
            generateKey();
        } else {
            revokeKey();
        }
    };

    const handleGenerateClick = () => {
        if (keyConfigured) {
            setConfirmation('generate');
        } else {
            generateKey();
        }
    };

    return {
        confirmation,
        handleConfirm,
        handleConfirmationCancel: () => setConfirmation(null),
        handleGenerateClick,
        handleRevokeClick: () => setConfirmation('revoke'),
        isPending: generateMutation.isPending || revokeMutation.isPending,
        keyConfigured,
        scimAddress: `${window.location.origin}/api/scim/v2`,
        scimKey,
    };
}
