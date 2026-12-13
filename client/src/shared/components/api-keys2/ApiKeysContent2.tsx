import Button from '@/components/Button/Button';
import {DropdownMenuItem, DropdownMenuSeparator} from '@/components/DropdownMenu/DropdownMenu';
import EmptyList from '@/components/EmptyList';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import ApiKeyDeleteDialog from '@/shared/components/api-keys/components/ApiKeyDeleteDialog';
import ApiKeyDialog from '@/shared/components/api-keys/components/ApiKeyDialog';
import useApiKeys from '@/shared/components/api-keys/hooks/useApiKeys';
import {useApiKeysProvider} from '@/shared/components/api-keys/providers/apiKeysProvider';
import {useApiKeysStore} from '@/shared/components/api-keys/stores/useApiKeysStore';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {ApiKey} from '@/shared/middleware/graphql';
import {EditIcon, KeyIcon, Trash2Icon} from 'lucide-react';
import {useMemo} from 'react';
import {useShallow} from 'zustand/react/shallow';

import KeyList from './components/KeyList';
import KeyListSkeleton from './components/KeyListSkeleton';
import KeyListToolbar from './components/KeyListToolbar';
import useKeyListControls from './hooks/useKeyListControls';
import {type KeyListItemI, toOptionalDate} from './utils/keyList';

const SECRET_KEY_COLUMN_LABEL = 'Secret key';

interface ApiKeyListItemI extends KeyListItemI {
    apiKey: ApiKey;
}

interface ApiKeysContent2DocsLinkI {
    href: string;
    label: string;
}

interface ApiKeysContent2Props {
    description: string;
    docsLink?: ApiKeysContent2DocsLinkI;
    emptyDescription?: string;
    note?: string;
    title: string;
}

const ApiKeysContent2 = ({
    description,
    docsLink,
    emptyDescription = 'Get started by creating a new API key.',
    note,
    title,
}: ApiKeysContent2Props) => {
    const {setCurrentApiKey, setShowDeleteDialog, setShowEditDialog, showDeleteDialog, showEditDialog} =
        useApiKeysStore(
            useShallow((state) => ({
                setCurrentApiKey: state.setCurrentApiKey,
                setShowDeleteDialog: state.setShowDeleteDialog,
                setShowEditDialog: state.setShowEditDialog,
                showDeleteDialog: state.showDeleteDialog,
                showEditDialog: state.showEditDialog,
            }))
        );

    const {apiKeys, apiKeysError, apiKeysLoading} = useApiKeys();

    const {permissions} = useApiKeysProvider();

    const apiKeyItems = useMemo(
        () =>
            (apiKeys ?? []).map((apiKey): ApiKeyListItemI => ({
                apiKey,
                createdBy: apiKey.createdBy ?? undefined,
                createdDate: toOptionalDate(apiKey.createdDate),
                id: String(apiKey.id),
                keyValue: apiKey.secretKey ?? '',
                lastUsedDate: toOptionalDate(apiKey.lastUsedDate),
                name: apiKey.name ?? '',
            })),
        [apiKeys]
    );

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems,
    } = useKeyListControls(apiKeyItems);

    const canCreate = permissions?.canCreate ?? true;
    const canManage = permissions?.canManage ?? true;
    const canView = permissions?.canView ?? true;

    const loading = apiKeysLoading || !!permissions?.loading;
    const showList = !loading && canView && apiKeyItems.length > 0;

    const openApiKeyDialog = (apiKey: ApiKey, dialog: 'delete' | 'edit') => {
        setCurrentApiKey(apiKey);

        if (dialog === 'delete') {
            setShowDeleteDialog(true);
        } else {
            setShowEditDialog(true);
        }
    };

    let header = <ListHeaderSkeleton />;

    if (!loading) {
        header = (
            <Header
                centerTitle
                description={description}
                position="main"
                right={
                    showList && (
                        <div className="flex items-center gap-2">
                            <KeyListToolbar
                                itemCount={apiKeyItems.length}
                                onSearchTextChange={handleSearchTextChange}
                                onSortChange={handleSortChange}
                                searchInputRef={searchInputRef}
                                searchLabel="Search API keys"
                                searchText={searchText}
                                sort={sort}
                            />

                            {canCreate && <ApiKeyDialog triggerNode={<Button>New API Key</Button>} />}
                        </div>
                    )
                }
                title={
                    <ListPageTitle
                        count={showList ? apiKeyItems.length : undefined}
                        plural="API keys"
                        singular="API key"
                        title={title}
                    />
                }
            />
        );
    }

    let content = (
        <EmptyState
            actions={canCreate ? <Button onClick={() => setShowEditDialog(true)}>New API Key</Button> : undefined}
            description={canCreate ? emptyDescription : undefined}
            docsLink={docsLink}
            icon={<KeyIcon />}
            title="No API Keys"
        />
    );

    if (loading) {
        content = <KeyListSkeleton keyColumnLabel={SECRET_KEY_COLUMN_LABEL} label="Loading API keys" />;
    } else if (!canView) {
        content = (
            <EmptyList
                icon={<KeyIcon className="size-24 text-stroke-neutral-tertiary" />}
                message="Only workspace editors can create and manage API keys."
                title="No Access"
            />
        );
    } else if (showList) {
        content = (
            <KeyList<ApiKeyListItemI>
                footer={note && <p className="text-sm text-content-neutral-secondary">{note}</p>}
                items={visibleItems}
                keyColumnLabel={SECRET_KEY_COLUMN_LABEL}
                label="API keys"
                listSearchText={listSearchText}
                onClearSearch={() => handleSearchTextChange('')}
                onColumnSortClick={handleColumnSortClick}
                pluralLabel="API keys"
                renderMenuItems={
                    canManage
                        ? (item) => (
                              <>
                                  <DropdownMenuItem
                                      icon={<EditIcon />}
                                      label="Edit"
                                      onClick={() => openApiKeyDialog(item.apiKey, 'edit')}
                                  />

                                  <DropdownMenuSeparator />

                                  <DropdownMenuItem
                                      icon={<Trash2Icon />}
                                      label="Delete"
                                      onClick={() => openApiKeyDialog(item.apiKey, 'delete')}
                                      variant="destructive"
                                  />
                              </>
                          )
                        : undefined
                }
                sort={sort}
                viewTransitionPrefix="api-key"
            />
        );
    }

    return (
        <LayoutContainer header={header} leftSidebarOpen={false}>
            <PageLoader errors={[apiKeysError]} loading={false}>
                {content}
            </PageLoader>

            {showDeleteDialog && <ApiKeyDeleteDialog />}

            {showEditDialog && <ApiKeyDialog />}
        </LayoutContainer>
    );
};

export default ApiKeysContent2;
