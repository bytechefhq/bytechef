import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import NotificationDialog from '@/pages/settings/platform/notifications/components/NotificationDialog';
import SigningSecretDialog from '@/pages/settings/platform/notifications/components/SigningSecretDialog';
import useNotifications, {
    NotificationFormValuesType,
} from '@/pages/settings/platform/notifications/hooks/useNotifications';
import {NOTIFICATIONS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListTable, {ListTableSkeleton} from '@/shared/components/list2/ListTable';
import ListToolbar from '@/shared/components/list2/ListToolbar';
import {useListControls} from '@/shared/components/list2/useListControls';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {Notification} from '@/shared/middleware/platform/notification';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {Link2Icon} from 'lucide-react';
import {UseFormReturn} from 'react-hook-form';

import NotificationListColumnHeader, {NotificationSkeletonRow} from './components/NotificationListColumnHeader';
import NotificationListRows from './components/NotificationListRows';
import {
    DEFAULT_NOTIFICATION_SORT,
    DEFAULT_NOTIFICATION_SORT_DIRECTIONS,
    NOTIFICATION_ROW_GRID_CLASS_NAME,
    NOTIFICATION_SORT_KEYS,
    NOTIFICATION_SORT_KEY_LABELS,
    compareNotifications,
    getNotificationSortDirectionLabel,
    matchesNotificationSearch,
} from './components/notificationRowGrid';
import useNotificationListTable from './components/useNotificationListTable';

const EMPTY_NOTIFICATIONS: Notification[] = [];

type NotificationFormType = UseFormReturn<NotificationFormValuesType, unknown, NotificationFormValuesType>;

const Notifications2 = () => {
    const isEnterpriseEdition = useApplicationInfoStore((state) => state.application?.edition === EditionType.EE);

    const {
        closeDeleteDialog,
        closeEditDialog,
        closeSigningSecretDialog,
        form,
        handleDeleteNotification,
        isDeleteDialogOpen,
        isEditDialogOpen,
        isNotificationsLoading,
        notificationsData,
        notificationsError,
        openDeleteDialog,
        openEditDialog,
        regenerateSigningSecret,
        saveNotification,
        selectedNotification,
        signingSecret,
        testNotification,
    } = useNotifications();

    const notifications = notificationsData ?? EMPTY_NOTIFICATIONS;

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems,
    } = useListControls({
        compareItems: compareNotifications,
        defaultSort: DEFAULT_NOTIFICATION_SORT,
        defaultSortDirections: DEFAULT_NOTIFICATION_SORT_DIRECTIONS,
        items: notifications,
        matchesSearch: matchesNotificationSearch,
        sortKeys: NOTIFICATION_SORT_KEYS,
    });

    const showList = !isNotificationsLoading && !notificationsError && notifications.length > 0;
    const isFirstRun = !isNotificationsLoading && !notificationsError && notifications.length === 0;

    const {handleEditClick, table} = useNotificationListTable({
        notifications: visibleItems,
        onColumnSortClick: showList ? handleColumnSortClick : undefined,
        onDeleteClick: openDeleteDialog,
        onEditClick: openEditDialog,
        sort: showList ? sort : undefined,
    });

    const notificationToDeleteId = selectedNotification?.id;

    const newNotificationButton = <Button label="New Notification" onClick={() => openEditDialog()} />;

    let header = (
        <Header
            centerTitle
            description={
                isEnterpriseEdition
                    ? 'Email, Slack, or webhook alerts for workflow runs.'
                    : 'Email or Slack alerts for workflow runs.'
            }
            position="main"
            right={
                showList && (
                    <div className="flex items-center gap-2">
                        <ListToolbar
                            counts={{all: notifications.length}}
                            defaultSortDirections={DEFAULT_NOTIFICATION_SORT_DIRECTIONS}
                            filterLabels={{all: 'All'}}
                            filters={['all']}
                            onFilterChange={() => undefined}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search notifications"
                            searchPlaceholder="Search notifications"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getNotificationSortDirectionLabel}
                            sortKeyLabels={NOTIFICATION_SORT_KEY_LABELS}
                            sortKeys={NOTIFICATION_SORT_KEYS}
                            statusFilter="all"
                        />

                        {newNotificationButton}
                    </div>
                )
            }
            title={
                <ListPageTitle
                    count={showList ? notifications.length : undefined}
                    plural="notifications"
                    singular="notification"
                    title="Notifications"
                />
            }
        />
    );

    if (isNotificationsLoading) {
        header = <ListHeaderSkeleton />;
    }

    let content = null;

    if (isNotificationsLoading) {
        content = (
            <ListTableSkeleton
                columnHeader={<NotificationListColumnHeader table={table} />}
                label="Loading notifications"
                renderSkeletonRow={() => <NotificationSkeletonRow />}
                rowGridClassName={NOTIFICATION_ROW_GRID_CLASS_NAME}
            />
        );
    } else if (isFirstRun) {
        content = (
            <EmptyState
                actions={newNotificationButton}
                description="Get an email, Slack message or webhook call when a workflow run starts, completes or fails."
                docsLink={{href: NOTIFICATIONS_DOCUMENTATION_URL, label: 'How notifications work'}}
                icon={<Link2Icon />}
                title="No Notifications"
            />
        );
    } else if (showList) {
        content = (
            <ListTable
                columnHeader={<NotificationListColumnHeader table={table} />}
                itemCount={visibleItems.length}
                label="Notifications"
                listSearchText={listSearchText}
                onClearSearch={() => handleSearchTextChange('')}
                pluralLabel="notifications"
            >
                <NotificationListRows onRowSelect={handleEditClick} table={table} />
            </ListTable>
        );
    }

    return (
        <LayoutContainer header={header} leftSidebarOpen={false}>
            <PageLoader errors={[notificationsError]} loading={false}>
                {content}
            </PageLoader>

            {signingSecret && <SigningSecretDialog onClose={closeSigningSecretDialog} signingSecret={signingSecret} />}

            {isDeleteDialogOpen && notificationToDeleteId !== undefined && (
                <AlertDialog
                    confirmLabel="Delete"
                    description="This action cannot be undone."
                    onCancel={closeDeleteDialog}
                    onConfirm={() => handleDeleteNotification(notificationToDeleteId)}
                    open
                    title={`Delete ${selectedNotification?.name} notification?`}
                />
            )}

            {isEditDialogOpen && (
                <NotificationDialog
                    closeEditDialog={closeEditDialog}
                    form={form as unknown as NotificationFormType}
                    isEditDialogOpen
                    onRegenerateSigningSecret={regenerateSigningSecret}
                    saveNotification={saveNotification}
                    selectedNotification={selectedNotification}
                    testNotification={testNotification}
                />
            )}
        </LayoutContainer>
    );
};

export default Notifications2;
