import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {AppKind, useAppVersionsQuery} from '@/shared/middleware/graphql';
import {HistoryIcon} from 'lucide-react';

interface AppVersionsTabProps {
    app: {id: string; kind: AppKind};
}

const AppVersionsTab = ({app}: AppVersionsTabProps) => {
    const {data, error, isLoading} = useAppVersionsQuery({appId: app.id});

    const appVersions = data?.appVersions ?? [];

    return (
        <PageLoader errors={[error as Error | null]} loading={isLoading}>
            {appVersions.length === 0 ? (
                <EmptyState
                    description="The app gets its first version when the project is published with its draft accepted."
                    icon={<HistoryIcon />}
                    title="Not published yet"
                />
            ) : (
                <ul className="divide-y divide-stroke-neutral-primary">
                    {appVersions.map((appVersion) => (
                        <li
                            className="flex items-center justify-between gap-4 py-2 text-sm first:pt-0"
                            key={appVersion.id}
                        >
                            <span className="font-semibold">V{appVersion.projectVersion}</span>

                            <span className="flex-1 text-content-neutral-secondary">
                                {[
                                    appVersion.createdDate && new Date(appVersion.createdDate).toLocaleString(),
                                    appVersion.createdBy,
                                ]
                                    .filter(Boolean)
                                    .join(' by ')}
                            </span>

                            {app.kind === AppKind.Standalone && (
                                <span className="font-mono text-xs text-content-neutral-secondary">
                                    {appVersion.gitCommitSha
                                        ? `${appVersion.gitRef ? `${appVersion.gitRef} @ ` : ''}${appVersion.gitCommitSha.slice(0, 8)}`
                                        : 'No commit recorded'}
                                </span>
                            )}
                        </li>
                    ))}
                </ul>
            )}
        </PageLoader>
    );
};

export default AppVersionsTab;
