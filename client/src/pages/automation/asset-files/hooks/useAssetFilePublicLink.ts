import {
    AssetFile,
    useDisableAssetFilePublicLinkMutation,
    useEnableAssetFilePublicLinkMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {toast} from 'sonner';

const copyPublicLink = (publicLinkUrl: string) =>
    navigator.clipboard.writeText(`${window.location.origin}${publicLinkUrl}`);

const useAssetFilePublicLink = (file: AssetFile) => {
    const queryClient = useQueryClient();

    const invalidateFileQueries = () => {
        void queryClient.invalidateQueries({queryKey: ['GetAssetFiles']});
        void queryClient.invalidateQueries({queryKey: ['GetAssetFile', {id: file.id}]});
    };

    const enablePublicLinkMutation = useEnableAssetFilePublicLinkMutation({
        onSuccess: (data) => {
            const publicLinkUrl = data.enableAssetFilePublicLink.publicLinkUrl;

            if (publicLinkUrl) {
                void copyPublicLink(publicLinkUrl);

                toast.success('Public link enabled and copied to clipboard');
            }

            invalidateFileQueries();
        },
    });

    const disablePublicLinkMutation = useDisableAssetFilePublicLinkMutation({
        onSuccess: () => {
            toast.success('Public link disabled');

            invalidateFileQueries();
        },
    });

    const handleCopyPublicLinkClick = () => {
        if (file.publicLinkUrl) {
            void copyPublicLink(file.publicLinkUrl);

            toast.success('Public link copied to clipboard');
        }
    };

    return {
        handleCopyPublicLinkClick,
        handleDisablePublicLinkClick: () => disablePublicLinkMutation.mutate({id: file.id}),
        handleEnablePublicLinkClick: () => enablePublicLinkMutation.mutate({id: file.id}),
    };
};

export default useAssetFilePublicLink;
