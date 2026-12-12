import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import ApiPlatformLeftSidebarHeader from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarHeader';
import ApiPlatformLeftSidebarNav from '@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav';
import ApiClientDialog from '@/ee/pages/automation/api-platform/api-clients/components/ApiClientDialog';
import ApiClientTable from '@/ee/pages/automation/api-platform/api-clients/components/ApiClientTable';
import {useGetApiCollectionTagsQuery} from '@/ee/shared/mutations/automation/apiCollectionTags.queries';
import {useGetApiClientsQuery} from '@/ee/shared/queries/platform/apiClients.queries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {KeyIcon} from 'lucide-react';
import {useState} from 'react';

const ApiClients = () => {
    const [showEditDialog, setShowEditDialog] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: apiKeys, error: apiKeysError, isLoading: apiKeysLoading} = useGetApiClientsQuery();

    const {data: projects, isLoading: projectsIsLoading} = useGetWorkspaceProjectsQuery({
        apiCollections: true,
        id: currentWorkspaceId!,
        includeAllFields: false,
        projectDeployments: true,
    });

    const {data: tags, isLoading: tagsIsLoading} = useGetApiCollectionTagsQuery();

    return (
        <PageLoader errors={[apiKeysError]} loading={apiKeysLoading}>
            <LayoutContainer
                header={
                    <Header
                        centerTitle
                        position="main"
                        right={
                            apiKeys &&
                            apiKeys.length > 0 && <ApiClientDialog triggerNode={<Button>New API Client</Button>} />
                        }
                        title="API Clients"
                    />
                }
                leftSidebarBody={
                    <ApiPlatformLeftSidebarNav
                        projects={projects}
                        projectsIsLoading={projectsIsLoading}
                        tags={tags}
                        tagsIsLoading={tagsIsLoading}
                    />
                }
                leftSidebarHeader={<ApiPlatformLeftSidebarHeader />}
                leftSidebarWidth="64"
            >
                {apiKeys && apiKeys.length > 0 ? (
                    <ApiClientTable apiClients={apiKeys} />
                ) : (
                    <EmptyList
                        button={<Button onClick={() => setShowEditDialog(true)}>New API Client</Button>}
                        icon={<KeyIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="Get started by creating a new API client."
                        title="No API Clients"
                    />
                )}

                {showEditDialog && <ApiClientDialog onClose={() => setShowEditDialog(false)} />}
            </LayoutContainer>
        </PageLoader>
    );
};

export default ApiClients;
