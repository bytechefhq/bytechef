import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import PortalAppCard from '@/pages/automation/portal/components/PortalAppCard';
import PortalFilters from '@/pages/automation/portal/components/PortalFilters';
import PortalInstanceSelect from '@/pages/automation/portal/components/PortalInstanceSelect';
import usePortal from '@/pages/automation/portal/hooks/usePortal';
import {PortalAppInstanceType, PortalAppType} from '@/pages/automation/portal/utils';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ArrowLeftIcon, LayoutGridIcon} from 'lucide-react';
import {useId, useMemo, useState} from 'react';
import {useNavigate} from 'react-router-dom';

const DEVELOPMENT_MESSAGE =
    'Apps that run in ByteChef do not appear here in Development. Deploy the app to Staging or Production and switch to that environment.';
const NO_APPS_MESSAGE =
    'An app appears here when it is active, has "Show in App Portal" turned on and has an instance in this environment that you can open.';

interface PortalSectionProps {
    onLaunch: (portalAppInstance: PortalAppInstanceType) => void;
    onSelectInstance: (portalApp: PortalAppType) => void;
    onToggleFavorite: (portalApp: PortalAppType) => void;
    portalApps: PortalAppType[];
    title: string;
}

const PortalSection = ({onLaunch, onSelectInstance, onToggleFavorite, portalApps, title}: PortalSectionProps) => {
    const headingId = useId();

    return (
        <section aria-labelledby={headingId} className="space-y-3">
            <h2 className="text-sm font-semibold text-content-neutral-secondary" id={headingId}>
                {title}
            </h2>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
                {portalApps.map((portalApp) => (
                    <PortalAppCard
                        key={portalApp.id}
                        onLaunch={onLaunch}
                        onSelectInstance={onSelectInstance}
                        onToggleFavorite={onToggleFavorite}
                        portalApp={portalApp}
                    />
                ))}
            </div>
        </section>
    );
};

const Portal = () => {
    const [selectedAppId, setSelectedAppId] = useState<string | undefined>();

    const {
        allApps,
        categoryFilter,
        categoryOptions,
        clearFilters,
        error,
        favoriteApps,
        hasApps,
        isLoading,
        launchInstance,
        recentlyUsedApps,
        search,
        setCategoryFilter,
        setSearch,
        toggleFavorite,
    } = usePortal();

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const navigate = useNavigate();

    const selectedApp = useMemo(
        () => allApps.find((portalApp) => portalApp.id === selectedAppId),
        [allApps, selectedAppId]
    );

    const sectionProps = {
        onLaunch: launchInstance,
        onSelectInstance: (portalApp: PortalAppType) => setSelectedAppId(portalApp.id),
        onToggleFavorite: toggleFavorite,
    };

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    position="main"
                    title={
                        <div className="flex items-center gap-1">
                            <Button
                                aria-label="Back"
                                icon={<ArrowLeftIcon className="size-5" />}
                                onClick={() => navigate('/automation')}
                                size="icon"
                                variant="ghost"
                            />

                            <span>App Portal</span>
                        </div>
                    }
                />
            }
            leftSidebarHidden
        >
            <PageLoader errors={[error as Error | null]} loading={isLoading}>
                {hasApps ? (
                    <div className="w-full space-y-6 px-4 py-4 3xl:mx-auto 3xl:w-4/5">
                        <PortalFilters
                            categoryFilter={categoryFilter}
                            categoryOptions={categoryOptions}
                            onCategoryFilterChange={setCategoryFilter}
                            onSearchChange={setSearch}
                            search={search}
                        />

                        {allApps.length > 0 ? (
                            <>
                                {favoriteApps.length > 0 && (
                                    <PortalSection {...sectionProps} portalApps={favoriteApps} title="Favorites" />
                                )}

                                {recentlyUsedApps.length > 0 && (
                                    <PortalSection
                                        {...sectionProps}
                                        portalApps={recentlyUsedApps}
                                        title="Recently used"
                                    />
                                )}

                                <PortalSection {...sectionProps} portalApps={allApps} title="All apps" />
                            </>
                        ) : (
                            <EmptyFilterResult entityName="apps" entityTitle="Apps" onClear={clearFilters} />
                        )}
                    </div>
                ) : (
                    <EmptyList
                        icon={<LayoutGridIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message={
                            currentEnvironmentId === DEVELOPMENT_ENVIRONMENT ? DEVELOPMENT_MESSAGE : NO_APPS_MESSAGE
                        }
                        title="No Apps Yet"
                    />
                )}
            </PageLoader>

            {selectedApp && (
                <PortalInstanceSelect
                    onLaunch={launchInstance}
                    onOpenChange={(open) => {
                        if (!open) {
                            setSelectedAppId(undefined);
                        }
                    }}
                    portalApp={selectedApp}
                />
            )}
        </LayoutContainer>
    );
};

export default Portal;
