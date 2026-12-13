import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import AssetFileDialogs from '@/pages/automation/asset-files/components/AssetFileDialogs';
import AssetFileUploadZone from '@/pages/automation/asset-files/components/AssetFileUploadZone';
import useAssetFiles, {filterAssetFilesBySource} from '@/pages/automation/asset-files/hooks/useAssetFiles';
import {ASSET_FILES_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable from '@/shared/components/list2/ListTable';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {useListControls} from '@/shared/components/list2/useListControls';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {AssetFileSource} from '@/shared/middleware/graphql';
import {FileTextIcon, FilterXIcon, UploadIcon} from 'lucide-react';
import {useMemo} from 'react';

import AssetFileListSkeleton, {AssetFileListColumnHeader} from './components/AssetFileListSkeleton';
import AssetFileRow2 from './components/AssetFileRow2';
import AssetFiles2LeftSidebarNav from './components/AssetFiles2LeftSidebarNav';
import {
    ASSET_FILE_SORT_KEYS,
    ASSET_FILE_SORT_KEY_LABELS,
    ASSET_FILE_SOURCE_BY_FILTER,
    ASSET_FILE_SOURCE_FILTERS,
    ASSET_FILE_SOURCE_FILTER_LABELS,
    type AssetFileSortKeyType,
    type AssetFileSourceFilterType,
    DEFAULT_ASSET_FILE_SORT,
    DEFAULT_ASSET_FILE_SORT_DIRECTIONS,
    compareAssetFiles,
    getAssetFileSortDirectionLabel,
    matchesAssetFileSearch,
    toAssetFileSourceFilter,
} from './components/assetFileRowGrid';

const AssetFiles2 = () => {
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

    const {updateListSearchParams} = useListSearchParams(files.length);

    const sourceFilteredFiles = useMemo(() => filterAssetFilesBySource(files, sourceFilter), [files, sourceFilter]);

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems: visibleFiles,
    } = useListControls({
        compareItems: compareAssetFiles,
        defaultSort: DEFAULT_ASSET_FILE_SORT,
        defaultSortDirections: DEFAULT_ASSET_FILE_SORT_DIRECTIONS,
        items: sourceFilteredFiles,
        matchesSearch: matchesAssetFileSearch,
        sortKeys: ASSET_FILE_SORT_KEYS,
    });

    const sourceFilterCounts = useMemo(
        () => ({
            all: files.length,
            generated: files.filter((file) => file.source === AssetFileSource.AiGenerated).length,
            uploaded: files.filter((file) => file.source === AssetFileSource.UserUpload).length,
        }),
        [files]
    );

    const pageTitle = useMemo(() => {
        if (!tagId) {
            return 'All files';
        }

        const tagName = tags.find((tag) => tag.id === tagId)?.name;

        return tagName ? `Tagged “${tagName}”` : 'Tagged';
    }, [tagId, tags]);

    const isFirstRun = !isLoading && !error && totalFileCount === 0;
    const showList = !isLoading && files.length > 0;

    const handleSourceFilterChange = (filter: AssetFileSourceFilterType) =>
        updateListSearchParams({source: filter === 'all' ? undefined : ASSET_FILE_SOURCE_BY_FILTER[filter]});

    const handleClearFilters = () => {
        handleSearchTextChange('');
        handleSourceFilterChange('all');
    };

    const uploadButton = (
        <Button icon={<UploadIcon />} onClick={handleUploadClick}>
            Upload
        </Button>
    );

    let header = (
        <Header
            centerTitle
            position="main"
            right={
                <div className="flex items-center gap-2">
                    {showList && (
                        <ListToolbar<AssetFileSourceFilterType, AssetFileSortKeyType>
                            counts={sourceFilterCounts}
                            defaultSortDirections={DEFAULT_ASSET_FILE_SORT_DIRECTIONS}
                            filterGroupLabel="Source"
                            filterLabels={ASSET_FILE_SOURCE_FILTER_LABELS}
                            filters={ASSET_FILE_SOURCE_FILTERS}
                            onFilterChange={handleSourceFilterChange}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search files"
                            searchPlaceholder="Search files"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getAssetFileSortDirectionLabel}
                            sortKeyLabels={ASSET_FILE_SORT_KEY_LABELS}
                            sortKeys={ASSET_FILE_SORT_KEYS}
                            statusFilter={toAssetFileSourceFilter(sourceFilter)}
                        />
                    )}

                    {uploadButton}
                </div>
            }
            title={
                <ListPageTitle count={sourceFilteredFiles.length} plural="files" singular="file" title={pageTitle} />
            }
        />
    );

    if (isLoading) {
        header = <ListHeaderSkeleton />;
    } else if (isFirstRun) {
        header = <Header centerTitle position="main" title="Files" />;
    }

    let content = (
        <ListTable
            columnHeader={<AssetFileListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />}
            itemCount={visibleFiles.length}
            label="Files"
            listSearchText={listSearchText}
            onClearSearch={handleClearFilters}
            pluralLabel="files"
        >
            {visibleFiles.map((file) => {
                const fileTagIds = new Set((file.tags ?? []).map((tag) => tag.id));

                return (
                    <AssetFileRow2
                        file={file}
                        key={file.id}
                        onDelete={handleDeleteOpen}
                        onRename={handleRenameOpen}
                        remainingTags={tags.filter((tag) => !fileTagIds.has(tag.id))}
                    />
                );
            })}
        </ListTable>
    );

    if (isLoading) {
        content = <AssetFileListSkeleton />;
    } else if (isFirstRun) {
        content = (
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
        );
    } else if (!showList) {
        content = <EmptyState description="Try a different tag." icon={<FilterXIcon />} title="No matching files" />;
    }

    return (
        <LayoutContainer
            header={header}
            leftSidebarBody={<AssetFiles2LeftSidebarNav loading={tagsIsLoading} tagId={tagId} tags={tags} />}
            leftSidebarHeader={<Header position="sidebar" title="Files" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[error]} loading={false}>
                <AssetFileUploadZone
                    environment={currentEnvironmentId}
                    onUploaded={() => void refetch()}
                    workspaceId={currentWorkspaceId!}
                >
                    {content}
                </AssetFileUploadZone>
            </PageLoader>

            <input
                className="hidden"
                data-testid="asset-file-input"
                multiple
                onChange={handleFileInputChange}
                ref={fileInputRef}
                type="file"
            />

            <AssetFileDialogs {...dialogsProps} />
        </LayoutContainer>
    );
};

export default AssetFiles2;
