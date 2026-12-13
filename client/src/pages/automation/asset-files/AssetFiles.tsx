import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {Input} from '@/components/ui/input';
import AssetFileDialogs from '@/pages/automation/asset-files/components/AssetFileDialogs';
import AssetFileList from '@/pages/automation/asset-files/components/AssetFileList';
import AssetFileUploadZone from '@/pages/automation/asset-files/components/AssetFileUploadZone';
import useAssetFiles, {filterAssetFilesBySource} from '@/pages/automation/asset-files/hooks/useAssetFiles';
import {useAssetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import {ASSET_FILES_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {LeftSidebarNav, LeftSidebarNavItem} from '@/shared/layout/LeftSidebarNav';
import {FileTextIcon, TagIcon, UploadIcon} from 'lucide-react';
import {useMemo} from 'react';

const AssetFiles = () => {
    const searchQuery = useAssetFilesStore((state) => state.searchQuery);
    const setSearchQuery = useAssetFilesStore((state) => state.setSearchQuery);

    const {
        currentEnvironmentId,
        currentWorkspaceId,
        dialogsProps,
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
    } = useAssetFiles();

    const filteredFiles = useMemo(() => {
        const sourceFilteredFiles = filterAssetFilesBySource(files, sourceFilter);

        const normalizedSearchQuery = searchQuery.trim().toLowerCase();

        if (!normalizedSearchQuery) {
            return sourceFilteredFiles;
        }

        return sourceFilteredFiles.filter((file) => file.name.toLowerCase().includes(normalizedSearchQuery));
    }, [files, searchQuery, sourceFilter]);

    const hiddenFileInput = (
        <input
            className="hidden"
            data-testid="asset-file-input"
            multiple
            onChange={handleFileInputChange}
            ref={fileInputRef}
            type="file"
        />
    );

    const showCenteredEmpty = !isLoading && !error && totalFileCount === 0;

    const toolbarRight = !showCenteredEmpty && (
        <div className="flex items-center gap-1">
            <Input
                className="w-64"
                data-testid="asset-file-search"
                onChange={(event) => setSearchQuery(event.target.value)}
                placeholder="Search files..."
                value={searchQuery}
            />

            <Button icon={<UploadIcon />} onClick={handleUploadClick}>
                Upload
            </Button>
        </div>
    );

    const sidebarBody = (
        <>
            <LeftSidebarNav
                body={
                    <>
                        <LeftSidebarNavItem item={{current: !sourceFilter && !tagId, name: 'All Files'}} toLink="" />

                        <LeftSidebarNavItem
                            item={{current: sourceFilter === 'USER_UPLOAD', name: 'Uploaded'}}
                            toLink="?source=USER_UPLOAD"
                        />

                        <LeftSidebarNavItem
                            item={{current: sourceFilter === 'AI_GENERATED', name: 'Generated'}}
                            toLink="?source=AI_GENERATED"
                        />
                    </>
                }
                title="Source"
            />

            <LeftSidebarNav
                body={
                    <>
                        {!tags.length ? (
                            <p className="px-2 text-xs">No tags.</p>
                        ) : (
                            tags.map((tag) => (
                                <LeftSidebarNavItem
                                    icon={<TagIcon className="mr-1 size-4" />}
                                    item={{
                                        current: tagId === tag.id,
                                        id: tag.id,
                                        name: tag.name,
                                    }}
                                    key={tag.id}
                                    toLink={`?tagId=${tag.id}`}
                                />
                            ))
                        )}
                    </>
                }
                loading={tagsIsLoading}
                title="Tags"
            />
        </>
    );

    return (
        <LayoutContainer
            header={<Header centerTitle={true} position="main" right={toolbarRight} title="Files" />}
            leftSidebarBody={sidebarBody}
            leftSidebarHeader={<Header position="sidebar" title="Files" />}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error]} loading={isLoading}>
                <AssetFileUploadZone
                    environment={currentEnvironmentId}
                    onUploaded={() => void refetch()}
                    workspaceId={currentWorkspaceId!}
                >
                    {showCenteredEmpty ? (
                        <EmptyState
                            actions={
                                <Button icon={<UploadIcon />} onClick={handleUploadClick}>
                                    Upload a File
                                </Button>
                            }
                            className="h-full"
                            description="Files are documents, images and other assets kept in ByteChef. Workflows and agents can read them, and the files they generate are saved here too. Upload one, or drop it anywhere on this page."
                            docsLink={{href: ASSET_FILES_DOCUMENTATION_URL, label: 'How files work'}}
                            icon={<FileTextIcon />}
                            title="Upload your first file"
                        />
                    ) : filteredFiles.length > 0 ? (
                        <AssetFileList
                            files={filteredFiles}
                            onDelete={(fileId) => handleDeleteOpen(fileId)}
                            onRename={handleRenameOpen}
                            tags={tags}
                        />
                    ) : (
                        <div className="flex size-full items-center justify-center">
                            <EmptyList
                                icon={<FileTextIcon className="size-24 text-stroke-neutral-tertiary" />}
                                message="No files match the current filters."
                                title="No Matching Files"
                            />
                        </div>
                    )}
                </AssetFileUploadZone>
            </PageLoader>

            {hiddenFileInput}

            <AssetFileDialogs {...dialogsProps} />
        </LayoutContainer>
    );
};

export default AssetFiles;
