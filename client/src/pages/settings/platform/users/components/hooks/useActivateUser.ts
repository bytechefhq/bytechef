import {useActivateUserMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

interface UseActivateUserI {
    handleActivate: (login: string) => void;
    isPending: boolean;
}

export default function useActivateUser(): UseActivateUserI {
    const queryClient = useQueryClient();

    const activateUserMutation = useActivateUserMutation({
        onSettled: () => {
            void queryClient.invalidateQueries({queryKey: ['users']});
        },
    });

    const handleActivate = (login: string) => activateUserMutation.mutate({login});

    return {
        handleActivate,
        isPending: activateUserMutation.isPending,
    };
}
