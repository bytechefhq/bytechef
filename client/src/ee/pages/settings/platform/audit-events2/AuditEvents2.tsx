import Button from '@/components/Button/Button';
import AuditEventDetailSheet from '@/ee/pages/settings/platform/audit-events/components/AuditEventDetailSheet';
import AuditEventsActiveFilterBadges from '@/ee/pages/settings/platform/audit-events/components/AuditEventsActiveFilterBadges';
import AuditEventsDisabled from '@/ee/pages/settings/platform/audit-events/components/AuditEventsDisabled';
import AuditEventsEmptyState from '@/ee/pages/settings/platform/audit-events/components/AuditEventsEmptyState';
import AuditEventsFilters from '@/ee/pages/settings/platform/audit-events/components/AuditEventsFilters';
import {useAuditEventFilters} from '@/ee/pages/settings/platform/audit-events/hooks/useAuditEventFilters';
import {AuditEventItemType} from '@/ee/pages/settings/platform/audit-events/types';
import ListFooter from '@/shared/components/list2/ListFooter';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListPagination from '@/shared/components/list2/ListPagination';
import ListSearchInput from '@/shared/components/list2/ListSearchInput';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useAuditEventsQuery} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {keepPreviousData} from '@tanstack/react-query';
import {useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import AuditEventList2 from './components/AuditEventList2';
import AuditEventListSkeleton from './components/AuditEventListSkeleton';

const AUDIT_EVENTS_DESCRIPTION = 'A record of who did what in this account, and when.';

const AUDIT_EVENTS_TITLE = 'Audit Events';

const PAGE_SIZE = 25;

const AuditEvents2 = () => {
    const [detailSheetOpen, setDetailSheetOpen] = useState(false);
    const [selectedAuditEvent, setSelectedAuditEvent] = useState<AuditEventItemType | undefined>();

    const searchInputRef = useRef<HTMLInputElement>(null);

    const application = useApplicationInfoStore((state) => state.application);
    const auditEnabled = useApplicationInfoStore((state) => state.audit.enabled);

    const {
        filters,
        handleClearDateRange,
        handleClearEventType,
        handleClearFromDate,
        handleClearPlatform,
        handleClearToDate,
        handleCustomFromDateChange,
        handleCustomToDateChange,
        handleDateRangePresetChange,
        handleEventTypeChange,
        handlePlatformChange,
        handleResetFilters,
        hasActiveFilters,
        page,
        search,
        searchInput,
        setPage,
        setSearchInput,
    } = useAuditEventFilters();

    const auditDisabled = application !== null && !auditEnabled;

    const {data, isError, isLoading, refetch} = useAuditEventsQuery(
        {
            eventType: filters.eventType,
            fromDate: filters.fromDate,
            page,
            platform: filters.platform,
            search,
            size: PAGE_SIZE,
            toDate: filters.toDate,
        },
        {enabled: !auditDisabled, placeholderData: keepPreviousData}
    );

    useSlashToSearch(searchInputRef);

    const auditEvents = data?.auditEvents.content || [];
    const totalElements = data?.auditEvents.totalElements;
    const totalPages = data?.auditEvents.totalPages || 0;

    const noAuditEventsRecorded = !!data && auditEvents.length === 0 && page === 0 && !search && !hasActiveFilters;

    const handleClearSearchAndFilters = () => {
        setSearchInput('');

        handleResetFilters();
    };

    const handleSelectAuditEvent = (auditEvent: AuditEventItemType) => {
        setSelectedAuditEvent(auditEvent);

        setDetailSheetOpen(true);
    };

    if (auditDisabled) {
        return (
            <LayoutContainer
                header={
                    <Header
                        centerTitle
                        description={AUDIT_EVENTS_DESCRIPTION}
                        position="main"
                        title={AUDIT_EVENTS_TITLE}
                    />
                }
                leftSidebarOpen={false}
            >
                <AuditEventsDisabled />
            </LayoutContainer>
        );
    }

    const listContent = (
        <AuditEventList2
            auditEvents={auditEvents}
            listSearchText={search || ''}
            onClearSearch={handleClearSearchAndFilters}
            onSelect={handleSelectAuditEvent}
            top={
                <AuditEventsActiveFilterBadges
                    filters={filters}
                    hasActiveFilters={hasActiveFilters}
                    onClearDateRange={handleClearDateRange}
                    onClearEventType={handleClearEventType}
                    onClearFromDate={handleClearFromDate}
                    onClearPlatform={handleClearPlatform}
                    onClearToDate={handleClearToDate}
                    onResetFilters={handleResetFilters}
                />
            }
        />
    );

    let content = listContent;

    if (isError) {
        content = (
            <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME, 'items-center gap-3 py-12')}>
                <p className="text-sm text-content-destructive-primary">Audit events could not be loaded.</p>

                <Button label="Retry" onClick={() => refetch()} size="sm" variant="outline" />
            </div>
        );
    } else if (isLoading) {
        content = <AuditEventListSkeleton />;
    } else if (noAuditEventsRecorded) {
        content = <AuditEventsEmptyState />;
    }

    const footer = content === listContent && totalPages > 1 && (
        <ListFooter>
            <ListPagination
                label="Audit events pages"
                onNextPage={() => setPage((currentPage) => currentPage + 1)}
                onPreviousPage={() => setPage((currentPage) => currentPage - 1)}
                page={page}
                pageSize={PAGE_SIZE}
                totalElements={totalElements}
                totalPages={totalPages}
            />
        </ListFooter>
    );

    return (
        <LayoutContainer
            footer={footer}
            header={
                <Header
                    centerTitle
                    description={AUDIT_EVENTS_DESCRIPTION}
                    position="main"
                    right={
                        <div className="flex items-center gap-2">
                            <ListSearchInput
                                onSearchTextChange={setSearchInput}
                                searchInputRef={searchInputRef}
                                searchLabel="Search audit events"
                                searchPlaceholder="Search audit events"
                                searchText={searchInput}
                            />

                            <AuditEventsFilters
                                filters={filters}
                                hasActiveFilters={hasActiveFilters}
                                onClearDateRange={handleClearDateRange}
                                onCustomFromDateChange={handleCustomFromDateChange}
                                onCustomToDateChange={handleCustomToDateChange}
                                onDateRangePresetChange={handleDateRangePresetChange}
                                onEventTypeChange={handleEventTypeChange}
                                onPlatformChange={handlePlatformChange}
                                onResetFilters={handleResetFilters}
                            />
                        </div>
                    }
                    title={
                        <ListPageTitle
                            count={totalElements}
                            plural="audit events"
                            singular="audit event"
                            title={AUDIT_EVENTS_TITLE}
                        />
                    }
                />
            }
            leftSidebarOpen={false}
        >
            {content}

            <AuditEventDetailSheet
                auditEvent={selectedAuditEvent}
                onOpenChange={setDetailSheetOpen}
                open={detailSheetOpen}
            />
        </LayoutContainer>
    );
};

export default AuditEvents2;
