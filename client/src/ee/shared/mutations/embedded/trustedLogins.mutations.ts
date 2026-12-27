import {TrustedLogin, TrustedLoginApi} from '@/ee/shared/middleware/embedded/security';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMutation} from '@tanstack/react-query';

interface SaveTrustedLoginMutationProps {
    onError?: (error: Error, variables: TrustedLogin) => void;
    onSuccess?: (result: TrustedLogin, variables: TrustedLogin) => void;
}

export const useCreateTrustedLoginMutation = (mutationProps?: SaveTrustedLoginMutationProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    return useMutation<TrustedLogin, Error, TrustedLogin>({
        mutationFn: (trustedLogin: TrustedLogin) =>
            new TrustedLoginApi().createTrustedLogin({
                trustedLogin: {
                    ...trustedLogin,
                    environmentId: currentEnvironmentId,
                },
            }),
        onError: mutationProps?.onError,
        onSuccess: mutationProps?.onSuccess,
    });
};

interface DeleteTrustedLoginMutationProps {
    onError?: (error: Error, variables: number) => void;
    onSuccess?: (result: void, variables: number) => void;
}

export const useDeleteTrustedLoginMutation = (mutationProps?: DeleteTrustedLoginMutationProps) =>
    useMutation<void, Error, number>({
        mutationFn: (id: number) => new TrustedLoginApi().deleteTrustedLogin({id}),
        onError: mutationProps?.onError,
        onSuccess: mutationProps?.onSuccess,
    });

export const useUpdateTrustedLoginMutation = (mutationProps?: SaveTrustedLoginMutationProps) =>
    useMutation<TrustedLogin, Error, TrustedLogin>({
        mutationFn: (trustedLogin: TrustedLogin) =>
            new TrustedLoginApi().updateTrustedLogin({id: trustedLogin.id!, trustedLogin}),
        onError: mutationProps?.onError,
        onSuccess: mutationProps?.onSuccess,
    });
