import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {Connection} from '@/shared/middleware/automation/configuration';
import {ComponentIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {getConnectionHealth} from '../utils/connectionStatus';
import {CONNECTION_ROW_GRID_CLASS_NAME} from './connectionRowGrid';

interface ConnectionAppGroupProps<ConnectionType extends Connection> {
    attentionCount: number;
    children: ReactNode;
    componentIcon?: string;
    componentName: string;
    componentTitle: string;
    connections: ConnectionType[];
}

/**
 * One app and its connections. The header carries the app's icon and name, and the rows under it leave their icon
 * slot empty, so the eye reads app, then connection. Every app gets a header, even with one connection, so the
 * hierarchy never changes partway down the list. The usage split says which duplicates are safe to delete.
 */
const ConnectionAppGroup = <ConnectionType extends Connection>({
    attentionCount,
    children,
    componentIcon,
    componentName,
    componentTitle,
    connections,
}: ConnectionAppGroupProps<ConnectionType>) => {
    const inUseCount = connections.filter((connection) => getConnectionHealth(connection).inUse).length;
    const unusedCount = connections.length - inUseCount;

    const usageSummary = [
        `${connections.length} ${connections.length === 1 ? 'connection' : 'connections'}`,
        [inUseCount > 0 && `${inUseCount} in use`, unusedCount > 0 && `${unusedCount} unused`]
            .filter(Boolean)
            .join(', '),
        attentionCount > 0 && `${attentionCount} more under Needs attention`,
    ]
        .filter(Boolean)
        .join(' · ');

    return (
        <li className="border-b border-stroke-neutral-secondary last:border-b-0">
            <div
                className={twMerge(
                    CONNECTION_ROW_GRID_CLASS_NAME,
                    'min-h-10 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/60 py-1.5'
                )}
                style={{viewTransitionName: `connection-app-${componentName}`}}
            >
                <h3 className="col-[2/-1] flex min-w-0 flex-wrap items-center gap-x-2 gap-y-0.5">
                    <span className="flex min-w-0 items-center gap-2">
                        {componentIcon ? (
                            <LazyLoadSVG
                                className="size-5 flex-none"
                                preloader={<ComponentIcon className="size-5" />}
                                src={componentIcon}
                            />
                        ) : (
                            <ComponentIcon aria-hidden="true" className="size-5 flex-none" />
                        )}

                        <span className="truncate text-sm font-semibold text-content-neutral-primary">
                            {componentTitle}
                        </span>
                    </span>

                    <span className="text-xs text-content-neutral-secondary tabular-nums">{usageSummary}</span>
                </h3>
            </div>

            <ul aria-label={componentTitle} role="list">
                {children}
            </ul>
        </li>
    );
};

export default ConnectionAppGroup;
