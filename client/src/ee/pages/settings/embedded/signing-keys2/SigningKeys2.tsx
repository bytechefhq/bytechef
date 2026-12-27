import Button from '@/components/Button/Button';
import {DropdownMenuItem, DropdownMenuSeparator} from '@/components/DropdownMenu/DropdownMenu';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {EMBEDDED_SIGNING_KEYS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import SigningKeyDeleteDialog from '@/ee/pages/settings/embedded/signing-keys/components/SigningKeyDeleteDialog';
import SigningKeyDialog from '@/ee/pages/settings/embedded/signing-keys/components/SigningKeyDialog';
import TrustedLogins from '@/ee/pages/settings/embedded/trusted-logins/TrustedLogins';
import {SigningKey} from '@/ee/shared/middleware/embedded/security';
import {useGeSigningKeysQuery} from '@/ee/shared/queries/embedded/signingKeys.queries';
import KeyList from '@/shared/components/api-keys2/components/KeyList';
import KeyListSkeleton from '@/shared/components/api-keys2/components/KeyListSkeleton';
import KeyListToolbar from '@/shared/components/api-keys2/components/KeyListToolbar';
import useKeyListControls from '@/shared/components/api-keys2/hooks/useKeyListControls';
import {type KeyListItemI, toOptionalDate} from '@/shared/components/api-keys2/utils/keyList';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {ClipboardSignatureIcon, EditIcon, Trash2Icon} from 'lucide-react';
import {useCallback, useMemo, useState} from 'react';

const KEY_ID_COLUMN_LABEL = 'Key ID';

interface SigningKeyListItemI extends KeyListItemI {
    signingKey: SigningKey;
}

const SigningKeys2 = () => {
    const [currentSigningKey, setCurrentSigningKey] = useState<SigningKey>();
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);

    const tenantAdmin = useIsTenantAdmin();

    const {data: signingKeys, error: signingKeysError, isLoading: signingKeysLoading} = useGeSigningKeysQuery();

    const signingKeyItems = useMemo(
        () =>
            (signingKeys ?? []).map((signingKey): SigningKeyListItemI => ({
                createdBy: signingKey.createdBy,
                createdDate: toOptionalDate(signingKey.createdDate),
                id: String(signingKey.id),
                keyValue: signingKey.keyId,
                lastUsedDate: toOptionalDate(signingKey.lastUsedDate),
                name: signingKey.name,
                signingKey,
            })),
        [signingKeys]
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
    } = useKeyListControls(signingKeyItems);

    const showList = !signingKeysLoading && signingKeyItems.length > 0;

    const openSigningKeyDialog = useCallback((signingKey: SigningKey | undefined, dialog: 'delete' | 'edit') => {
        setCurrentSigningKey(signingKey);

        if (dialog === 'delete') {
            setShowDeleteDialog(true);
        } else {
            setShowEditDialog(true);
        }
    }, []);

    const renderMenuItems = useCallback(
        (item: SigningKeyListItemI) => (
            <>
                <DropdownMenuItem
                    icon={<EditIcon />}
                    label="Edit"
                    onClick={() => openSigningKeyDialog(item.signingKey, 'edit')}
                />

                <DropdownMenuSeparator />

                <DropdownMenuItem
                    icon={<Trash2Icon />}
                    label="Delete"
                    onClick={() => openSigningKeyDialog(item.signingKey, 'delete')}
                    variant="destructive"
                />
            </>
        ),
        [openSigningKeyDialog]
    );

    let header = <ListHeaderSkeleton />;

    if (!signingKeysLoading) {
        header = (
            <Header
                centerTitle
                description="Sign the user tokens your backend gives the SDK."
                position="main"
                right={
                    showList && (
                        <div className="flex items-center gap-2">
                            <KeyListToolbar
                                itemCount={signingKeyItems.length}
                                onSearchTextChange={handleSearchTextChange}
                                onSortChange={handleSortChange}
                                searchInputRef={searchInputRef}
                                searchLabel="Search signing keys"
                                searchText={searchText}
                                sort={sort}
                            />

                            <SigningKeyDialog triggerNode={<Button>New Signing Key</Button>} />
                        </div>
                    )
                }
                title={
                    <ListPageTitle
                        count={showList ? signingKeyItems.length : undefined}
                        plural="signing keys"
                        singular="signing key"
                        title="Signing Keys"
                    />
                }
            />
        );
    }

    let content = (
        <EmptyState
            actions={<Button onClick={() => openSigningKeyDialog(undefined, 'edit')}>New Signing Key</Button>}
            description="Your backend signs a short-lived token for each user with a signing key, and the frontend SDK passes it to ByteChef to open the Connect popup."
            docsLink={{href: EMBEDDED_SIGNING_KEYS_DOCUMENTATION_URL, label: 'How signing keys work'}}
            icon={<ClipboardSignatureIcon />}
            title="No Signing Keys"
        />
    );

    if (signingKeysLoading) {
        content = <KeyListSkeleton keyColumnLabel={KEY_ID_COLUMN_LABEL} label="Loading signing keys" />;
    } else if (showList) {
        content = (
            <KeyList<SigningKeyListItemI>
                copyKeyLabel="Copy key ID"
                items={visibleItems}
                keyColumnLabel={KEY_ID_COLUMN_LABEL}
                label="Signing keys"
                listSearchText={listSearchText}
                onClearSearch={() => handleSearchTextChange('')}
                onColumnSortClick={handleColumnSortClick}
                pluralLabel="signing keys"
                renderMenuItems={renderMenuItems}
                sort={sort}
                viewTransitionPrefix="signing-key"
            />
        );
    }

    return (
        <LayoutContainer header={header} leftSidebarOpen={false}>
            <PageLoader errors={[signingKeysError]} loading={false}>
                <div className="flex w-full flex-col gap-8">
                    {content}

                    {tenantAdmin && !signingKeysLoading && <TrustedLogins />}
                </div>
            </PageLoader>

            {showDeleteDialog && currentSigningKey?.id !== undefined && (
                <SigningKeyDeleteDialog apiKeyId={currentSigningKey.id} onClose={() => setShowDeleteDialog(false)} />
            )}

            {showEditDialog && (
                <SigningKeyDialog onClose={() => setShowEditDialog(false)} signingKey={currentSigningKey} />
            )}
        </LayoutContainer>
    );
};

export default SigningKeys2;
