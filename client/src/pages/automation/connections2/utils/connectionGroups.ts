import {Connection} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';

import {getConnectionHealth, groupByComponent} from './connectionStatus';

export type ConnectionGroupKindType = 'all' | 'attention' | 'fixed' | 'rest';

export interface ConnectionGroupI<ConnectionType> {
    connections: ConnectionType[];
    countLabel: string;
    kind: ConnectionGroupKindType;
    label?: string;
}

export interface ComponentDisplayI {
    icon?: string;
    title: string;
    version: number;
}

type GroupableConnectionType = Pick<Connection, 'active' | 'componentName' | 'credentialStatus' | 'id'>;

/**
 * Broken connections go first in every sort, together with any this visit has just reconnected: a fixed row stays
 * where the user was looking instead of jumping into the alphabet, and the group turns from "Needs attention" into
 * "All fixed" once nothing is broken. A single group gets no label; under "Needs attention" it would say nothing.
 */
export function buildConnectionGroups<ConnectionType extends GroupableConnectionType>(
    visibleConnections: ConnectionType[],
    reconnectedConnectionIds: number[]
): ConnectionGroupI<ConnectionType>[] {
    const isPinned = (connection: ConnectionType) =>
        getConnectionHealth(connection).credentialsInvalid ||
        (connection.id !== undefined && reconnectedConnectionIds.includes(connection.id));

    const pinned = visibleConnections.filter(isPinned);
    const rest = visibleConnections.filter((connection) => !isPinned(connection));

    const brokenCount = pinned.filter((connection) => getConnectionHealth(connection).credentialsInvalid).length;

    // Every connection shown was broken and has been reconnected (the usual end of a "Needs attention" session), so
    // the single group says so instead of standing unlabelled.
    if (pinned.length > 0 && rest.length === 0 && brokenCount === 0) {
        return [{connections: pinned, countLabel: `${pinned.length} reconnected`, kind: 'fixed', label: 'All fixed'}];
    }

    if (pinned.length === 0 || rest.length === 0) {
        return [{connections: [...pinned, ...rest], countLabel: '', kind: 'all'}];
    }

    return [
        brokenCount > 0
            ? {connections: pinned, countLabel: String(brokenCount), kind: 'attention', label: 'Needs attention'}
            : {connections: pinned, countLabel: `${pinned.length} reconnected`, kind: 'fixed', label: 'All fixed'},
        {connections: rest, countLabel: String(rest.length), kind: 'rest', label: 'Everything else'},
    ];
}

/** The pinned groups stay one flat list, so the rows that need the user are never scattered across app headers. */
export function isGroupedByApp(kind: ConnectionGroupKindType, groupByApp: boolean): boolean {
    return groupByApp && kind !== 'attention' && kind !== 'fixed';
}

/** The connections top to bottom, as the list shows them: group after group, and app after app where grouped. */
export function getRenderedConnectionOrder<ConnectionType extends GroupableConnectionType>(
    connectionGroups: ConnectionGroupI<ConnectionType>[],
    groupByApp: boolean,
    getComponentTitle: (componentName: string) => string
): ConnectionType[] {
    return connectionGroups.flatMap((connectionGroup) =>
        isGroupedByApp(connectionGroup.kind, groupByApp)
            ? groupByComponent(connectionGroup.connections, getComponentTitle).flatMap(
                  (appGroup) => appGroup.connections
              )
            : connectionGroup.connections
    );
}

/** The first `maxCount` broken connections that workflows use, top to bottom. */
export function pickOpenByDefaultConnectionIds(
    renderedConnections: GroupableConnectionType[],
    maxCount: number
): Set<number> {
    return new Set(
        renderedConnections
            .filter((connection) => {
                const {credentialsInvalid, inUse} = getConnectionHealth(connection);

                return connection.id !== undefined && credentialsInvalid && inUse;
            })
            .slice(0, maxCount)
            .map((connection) => connection.id!)
    );
}

/** Title and icon per component, from its latest version, for the app group headers. */
export function getLatestComponentDisplays(
    componentDefinitions: Pick<ComponentDefinitionBasic, 'icon' | 'name' | 'title' | 'version'>[]
): Map<string, ComponentDisplayI> {
    const displays = new Map<string, ComponentDisplayI>();

    componentDefinitions.forEach((componentDefinition) => {
        const current = displays.get(componentDefinition.name);

        if (!current || componentDefinition.version > current.version) {
            displays.set(componentDefinition.name, {
                icon: componentDefinition.icon,
                title: componentDefinition.title || componentDefinition.name,
                version: componentDefinition.version,
            });
        }
    });

    return displays;
}
