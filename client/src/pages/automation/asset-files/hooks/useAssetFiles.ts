import {useAssetFileUpload} from '@/pages/automation/asset-files/hooks/useAssetFileUpload';
import {useAssetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useOnEnvironmentChange} from '@/shared/hooks/useOnEnvironmentChange';
import {
    AssetFile,
    AssetFileSource,
    useDeleteAssetFileMutation,
    useGetAssetFileTagsQuery,
    useGetAssetFilesQuery,
    useUpdateAssetFileMutation,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {ChangeEvent, useEffect, useMemo, useRef, useState} from 'react';
import {useParams, useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';

export const isAssetFileSource = (value: string | null): value is AssetFileSource =>
    value === AssetFileSource.AiGenerated || value === AssetFileSource.UserUpload;

export const filterAssetFilesBySource = (files: AssetFile[], source: string | null) =>
    isAssetFileSource(source) ? files.filter((file) => file.source === source) : files;

const useAssetFiles = () => {
    const [fileIdToDelete, setFileIdToDelete] = useState<string | null>(null);
    const [fileIdToRename, setFileIdToRename] = useState<string | null>(null);
    const [renameValue, setRenameValue] = useState<string>('');

    const fileInputRef = useRef<HTMLInputElement>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const setSearchQuery = useAssetFilesStore((state) => state.setSearchQuery);
    const setSelectedFileId = useAssetFilesStore((state) => state.setSelectedFileId);

    const [searchParams, setSearchParams] = useSearchParams();
    const {fileId: deepLinkFileId} = useParams<{fileId?: string}>();

    const {upload} = useAssetFileUpload();
    const queryClient = useQueryClient();

    const tagId = searchParams.get('tagId');
    const sourceFilter = searchParams.get('source');

    const workspaceIdAsString = String(currentWorkspaceId);

    useOnEnvironmentChange(() => {
        setSearchQuery('');

        if (tagId) {
            const nextSearchParams = new URLSearchParams(searchParams);

            nextSearchParams.delete('tagId');
            setSearchParams(nextSearchParams, {replace: true});
        }
    });

    const {
        data: filesData,
        error,
        isLoading,
        refetch,
    } = useGetAssetFilesQuery({
        environment: currentEnvironmentId,
        mimeTypePrefix: null,
        tagIds: tagId ? [tagId] : undefined,
        workspaceId: workspaceIdAsString,
    });

    const {data: unfilteredFilesData} = useGetAssetFilesQuery(
        {
            environment: currentEnvironmentId,
            mimeTypePrefix: null,
            workspaceId: workspaceIdAsString,
        },
        {enabled: !!tagId}
    );

    const {data: tagsData, isLoading: tagsIsLoading} = useGetAssetFileTagsQuery({workspaceId: workspaceIdAsString});

    const deleteMutation = useDeleteAssetFileMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['GetAssetFiles']});

            setFileIdToDelete(null);
        },
    });

    const updateMutation = useUpdateAssetFileMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['GetAssetFiles']});

            setFileIdToRename(null);
            setRenameValue('');
        },
    });

    const files = useMemo(() => filesData?.assetFiles ?? [], [filesData?.assetFiles]);
    const tags = useMemo(() => tagsData?.assetFileTags ?? [], [tagsData?.assetFileTags]);

    const totalFileCount = tagId ? (unfilteredFilesData?.assetFiles?.length ?? files.length) : files.length;

    const handleUploadClick = () => {
        fileInputRef.current?.click();
    };

    const handleFileInputChange = async (event: ChangeEvent<HTMLInputElement>) => {
        const selectedFiles = Array.from(event.target.files ?? []);

        for (const file of selectedFiles) {
            try {
                await upload(currentWorkspaceId!, currentEnvironmentId, file);
            } catch (uploadError) {
                console.error('Upload failed', uploadError);

                toast.error(`Upload failed: ${file.name}`);
            }
        }

        if (fileInputRef.current) {
            fileInputRef.current.value = '';
        }

        void refetch();
    };

    const handleRenameOpen = (fileId: string, fileName: string) => {
        setFileIdToRename(fileId);
        setRenameValue(fileName);
    };

    const handleRenameClose = () => {
        setFileIdToRename(null);
        setRenameValue('');
    };

    const handleRenameSubmit = () => {
        const trimmedName = renameValue.trim();

        if (!fileIdToRename || !trimmedName) {
            return;
        }

        updateMutation.mutate({input: {id: fileIdToRename, name: trimmedName}});
    };

    const handleDeleteOpen = (fileId: string) => {
        setFileIdToDelete(fileId);
    };

    const handleDeleteConfirm = () => {
        if (!fileIdToDelete) {
            return;
        }

        deleteMutation.mutate({id: fileIdToDelete});
    };

    useEffect(() => {
        if (!deepLinkFileId) {
            return;
        }

        const parsedFileId = Number(deepLinkFileId);

        if (!Number.isFinite(parsedFileId)) {
            return;
        }

        setSelectedFileId(parsedFileId);
    }, [deepLinkFileId, setSelectedFileId]);

    return {
        currentEnvironmentId,
        currentWorkspaceId,
        dialogsProps: {
            fileIdToDelete,
            fileIdToRename,
            onDeleteCancel: () => setFileIdToDelete(null),
            onDeleteConfirm: handleDeleteConfirm,
            onRenameClose: handleRenameClose,
            onRenameSubmit: handleRenameSubmit,
            onRenameValueChange: setRenameValue,
            renameValue,
        },
        error,
        fileInputRef,
        files,
        handleDeleteOpen,
        handleFileInputChange,
        handleRenameOpen,
        handleUploadClick,
        isLoading,
        refetch,
        sourceFilter,
        tagId,
        tags,
        tagsIsLoading,
        totalFileCount,
    };
};

export default useAssetFiles;
