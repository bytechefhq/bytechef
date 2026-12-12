import Button from '@/components/Button/Button';
import {LIST_BODY_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {Connection} from '@/shared/middleware/automation/configuration';
import {CheckIcon, CircleCheckIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {type ComponentDisplayI, type ConnectionGroupI, isGroupedByApp} from '../utils/connectionGroups';
import {
    type ConnectionSortI,
    type ConnectionSortKeyType,
    type ConnectionStatusFilterType,
    groupByComponent,
} from '../utils/connectionStatus';
import {LIST_VIEW_TRANSITION_CSS} from '../utils/listViewTransition';
import ConnectionAppGroup from './ConnectionAppGroup';
import {ConnectionListColumnHeader} from './ConnectionListSkeleton';
import {CONNECTION_LIST_CONTAINER_CLASS_NAME} from './connectionRowGrid';

/** Why a status filter shows nothing, in terms of the connections themselves rather than "no results". */
const EMPTY_STATUS_FILTER_MESSAGES: Record<ConnectionStatusFilterType, string> = {
    all: 'No connections to show.',
    attention: 'Nothing needs attention.',
    inUse: 'No workflow uses any of these connections yet.',
    unused: 'Workflows use every one of these connections.',
};

interface ConnectionListBodyProps<ConnectionType extends Connection> {
    attentionCountByComponent: Map<string, number>;
    componentDisplays: Map<string, ComponentDisplayI>;
    connectionGroups: ConnectionGroupI<ConnectionType>[];
    groupByApp: boolean;
    listSearchText: string;
    onClearListFilters: () => void;
    onColumnSortClick: (key: ConnectionSortKeyType) => void;
    renderConnectionRow: (connection: ConnectionType, nested?: boolean) => ReactNode;
    sort: ConnectionSortI;
    statusFilter: ConnectionStatusFilterType;
    visibleConnections: ConnectionType[];
}

const ConnectionListBody = <ConnectionType extends Connection>({
    attentionCountByComponent,
    componentDisplays,
    connectionGroups,
    groupByApp,
    listSearchText,
    onClearListFilters,
    onColumnSortClick,
    renderConnectionRow,
    sort,
    statusFilter,
    visibleConnections,
}: ConnectionListBodyProps<ConnectionType>) => (
    <div className={twMerge(CONNECTION_LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
        <style>{LIST_VIEW_TRANSITION_CSS}</style>

        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            {visibleConnections.length > 0 && (
                <ConnectionListColumnHeader onColumnSortClick={onColumnSortClick} sort={sort} />
            )}

            {visibleConnections.length > 0 ? (
                connectionGroups.map((connectionGroup) => (
                    // The main body keeps one key whether it stands alone or under the pinned group,
                    // so its rows are not remounted when the pinned group appears or empties, or when a
                    // list of nothing but broken connections turns into "All fixed".
                    <section
                        aria-label={connectionGroup.label || 'Connections'}
                        className="border-b border-stroke-neutral-secondary last:border-b-0"
                        key={connectionGroups.length > 1 && connectionGroup.kind !== 'rest' ? 'pinned' : 'main'}
                    >
                        {connectionGroup.label && (
                            <h2
                                className={twMerge(
                                    'flex items-center gap-2 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/50 px-3 py-1 text-sm font-semibold',
                                    connectionGroup.kind === 'attention' && 'text-content-destructive-primary',
                                    connectionGroup.kind === 'fixed' && 'text-content-success-primary',
                                    connectionGroup.kind === 'rest' && 'text-content-neutral-secondary'
                                )}
                                style={{
                                    viewTransitionName: `connection-group-${connectionGroup.kind === 'rest' ? 'rest' : 'pinned'}`,
                                }}
                            >
                                {connectionGroup.kind === 'fixed' && (
                                    <CheckIcon
                                        aria-hidden="true"
                                        className="size-3.5 motion-safe:animate-in motion-safe:duration-300 motion-safe:zoom-in-50"
                                    />
                                )}

                                {connectionGroup.label}

                                <span className="font-medium tabular-nums">{connectionGroup.countLabel}</span>
                            </h2>
                        )}

                        <ul role="list">
                            {isGroupedByApp(connectionGroup.kind, groupByApp)
                                ? groupByComponent(
                                      connectionGroup.connections,
                                      (groupComponentName) =>
                                          componentDisplays.get(groupComponentName)?.title || groupComponentName
                                  ).map((appGroup) => (
                                      <ConnectionAppGroup
                                          attentionCount={
                                              connectionGroup.kind === 'rest'
                                                  ? (attentionCountByComponent.get(appGroup.componentName) ?? 0)
                                                  : 0
                                          }
                                          componentIcon={componentDisplays.get(appGroup.componentName)?.icon}
                                          componentName={appGroup.componentName}
                                          componentTitle={appGroup.componentTitle}
                                          connections={appGroup.connections}
                                          key={appGroup.componentName}
                                      >
                                          {appGroup.connections.map((connection) =>
                                              renderConnectionRow(connection, true)
                                          )}
                                      </ConnectionAppGroup>
                                  ))
                                : connectionGroup.connections.map((connection) => renderConnectionRow(connection))}
                        </ul>
                    </section>
                ))
            ) : (
                <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                    {!listSearchText && statusFilter === 'attention' ? (
                        <p className="flex flex-col items-center gap-1 text-sm text-content-neutral-secondary">
                            <span className="flex items-center gap-2 font-medium text-content-success-primary">
                                <CircleCheckIcon aria-hidden="true" className="size-4 flex-none" />
                                Nothing needs attention.
                            </span>

                            <span>No saved credentials have been rejected.</span>
                        </p>
                    ) : (
                        <p className="text-sm text-content-neutral-secondary">
                            {listSearchText
                                ? `No connections match “${listSearchText.trim()}”.`
                                : EMPTY_STATUS_FILTER_MESSAGES[statusFilter]}
                        </p>
                    )}

                    <Button
                        label={
                            listSearchText && statusFilter !== 'all'
                                ? 'Clear search and status'
                                : listSearchText
                                  ? 'Clear search'
                                  : 'Show all'
                        }
                        onClick={onClearListFilters}
                        size="sm"
                        variant="outline"
                    />
                </div>
            )}
        </div>
    </div>
);

export default ConnectionListBody;
