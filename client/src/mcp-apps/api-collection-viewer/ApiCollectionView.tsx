import {getApiCollectionEndpointPath} from '@/ee/pages/automation/api-platform/api-collections/utils/getApiCollectionEndpointPath';
import {twMerge} from 'tailwind-merge';

import {ApiCollectionDataI, ApiCollectionEndpointDataI} from './extractApiCollectionData';

const HTTP_METHOD_TEXT_COLORS: Record<string, string> = {
    DELETE: 'text-content-destructive-primary',
    GET: 'text-content-brand-primary',
    PATCH: 'text-orange-700 dark:text-orange-400',
    POST: 'text-content-success-primary',
    PUT: 'text-content-warning-primary',
};

interface ApiCollectionViewProps {
    data: ApiCollectionDataI;
}

interface BadgeProps {
    children: string;
    className?: string;
}

function Badge({children, className}: BadgeProps) {
    return (
        <span
            className={twMerge(
                'rounded-md border border-stroke-neutral-secondary px-2 py-0.5 text-xs text-content-neutral-secondary',
                className
            )}
        >
            {children}
        </span>
    );
}

function EnabledBadge({enabled}: {enabled: boolean}) {
    return (
        <Badge className={twMerge(enabled && 'border-stroke-brand-secondary text-content-brand-primary')}>
            {enabled ? 'Enabled' : 'Disabled'}
        </Badge>
    );
}

function EndpointRow({data, endpoint}: {data: ApiCollectionDataI; endpoint: ApiCollectionEndpointDataI}) {
    const workflowLabel = endpoint.workflowLabel || endpoint.workflowUuid;

    return (
        <tr className={twMerge(!endpoint.enabled && 'text-content-neutral-secondary')}>
            <td className="px-3 py-2 align-top">
                <Badge className={twMerge('font-semibold', HTTP_METHOD_TEXT_COLORS[endpoint.httpMethod])}>
                    {endpoint.httpMethod}
                </Badge>
            </td>

            <td className="px-3 py-2 align-top">
                <div className="font-mono text-xs font-semibold break-all">
                    {getApiCollectionEndpointPath(data.collectionVersion, data.contextPath, endpoint.path)}
                </div>

                {endpoint.name && <div className="text-xs text-content-neutral-secondary">{endpoint.name}</div>}
            </td>

            <td className="px-3 py-2 align-top break-words">{workflowLabel || 'No workflow'}</td>

            <td className="px-3 py-2 text-right align-top">
                <EnabledBadge enabled={endpoint.enabled} />
            </td>
        </tr>
    );
}

export default function ApiCollectionView({data}: ApiCollectionViewProps) {
    const projectLabel = data.projectName
        ? [data.projectName, data.projectVersion === undefined ? undefined : `v${data.projectVersion}`]
              .filter(Boolean)
              .join(' ')
        : undefined;

    return (
        <div className="flex h-full flex-col gap-4 overflow-auto bg-surface-neutral-primary p-4 text-sm text-content-neutral-primary">
            <header className="flex flex-col gap-1">
                <div className="flex flex-wrap items-center gap-2">
                    <h1 className="text-base font-semibold">{data.name}</h1>

                    <EnabledBadge enabled={data.enabled} />

                    {data.environment && <Badge>{data.environment}</Badge>}

                    {data.collectionVersion !== undefined && <Badge>{`API v${data.collectionVersion}`}</Badge>}
                </div>

                {projectLabel && (
                    <span className="text-xs text-content-neutral-secondary">{`Project ${projectLabel}`}</span>
                )}

                {data.description && <p className="text-content-neutral-secondary">{data.description}</p>}
            </header>

            {data.endpoints.length > 0 ? (
                <div className="overflow-x-auto rounded-md border border-stroke-neutral-secondary">
                    <table aria-label="Endpoints" className="w-full text-left">
                        <thead className="bg-surface-neutral-secondary text-xs text-content-neutral-secondary">
                            <tr>
                                <th className="px-3 py-2 font-semibold">Method</th>

                                <th className="px-3 py-2 font-semibold">Path</th>

                                <th className="px-3 py-2 font-semibold">Workflow</th>

                                <th className="px-3 py-2 text-right font-semibold">Status</th>
                            </tr>
                        </thead>

                        <tbody className="divide-y divide-stroke-neutral-secondary">
                            {data.endpoints.map((endpoint, index) => (
                                <EndpointRow data={data} endpoint={endpoint} key={endpoint.id ?? index} />
                            ))}
                        </tbody>
                    </table>
                </div>
            ) : (
                <p className="text-content-neutral-secondary">This API collection has no endpoints.</p>
            )}
        </div>
    );
}
