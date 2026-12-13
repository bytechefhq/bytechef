import Button from '@/components/Button/Button';
import ComboBox from '@/components/ComboBox/ComboBox';
import EmptyList from '@/components/EmptyList';
import EmptyState from '@/components/EmptyState/EmptyState';
import {Input} from '@/components/Input/Input';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import TablePagination from '@/components/TablePagination';
import {Calendar} from '@/components/ui/calendar';
import {Form, FormControl, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import ConnectedUserCreateDialog from '@/ee/pages/embedded/connected-users/components/ConnectedUserCreateDialog';
import ConnectedUserImportDialog from '@/ee/pages/embedded/connected-users/components/ConnectedUserImportDialog';
import ConnectedUserTable from '@/ee/pages/embedded/connected-users/components/ConnectedUserTable';
import ConnectedUsersFilterTitle from '@/ee/pages/embedded/connected-users/components/ConnectedUsersFilterTitle';
import ConnectedUsersSelectionBar from '@/ee/pages/embedded/connected-users/components/ConnectedUsersSelectionBar';
import ConnectedUserSheet from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheet';
import UpgradeConnectedUsersDialog from '@/ee/pages/embedded/connected-users/components/upgrade-connected-users-dialog/UpgradeConnectedUsersDialog';
import {useConnectedUserArrival} from '@/ee/pages/embedded/connected-users/hooks/useConnectedUserArrival';
import {EMBEDDED_CONNECTED_USERS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {ComponentDefinitionBasic, Integration} from '@/ee/shared/middleware/embedded/configuration';
import {ConnectedUserFromJSON, type CredentialStatus} from '@/ee/shared/middleware/embedded/connected-user';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {ConnectedUserKeys, useGetConnectedUsersQuery} from '@/ee/shared/queries/embedded/connectedUsers.queries';
import {IntegrationInstanceConfigurationKeys} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {useGetIntegrationsQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Footer from '@/shared/layout/Footer';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {cn} from '@/shared/util/cn-utils';
import {zodResolver} from '@hookform/resolvers/zod';
import {useQueryClient} from '@tanstack/react-query';
import {format} from 'date-fns';
import {CalendarIcon, UploadIcon, UsersIcon} from 'lucide-react';
import {HTMLAttributes, useEffect, useMemo, useState} from 'react';
import {DateRange} from 'react-day-picker';
import {useForm} from 'react-hook-form';
import InlineSVG from 'react-inlinesvg';
import {useNavigate, useSearchParams} from 'react-router-dom';
import {z} from 'zod';

const formSchema = z.object({
    createDateRange: z.any().optional(),
    credentialStatus: z.string().optional(),
    integrationId: z.number().optional(),
    search: z.string().optional(),
});

export function DatePickerWithRange({
    className,
    onSelect,
    value,
}: {
    onSelect: (dateRange: DateRange | undefined) => void;
    value: DateRange | undefined;
} & Omit<HTMLAttributes<HTMLDivElement>, 'onSelect'>) {
    const [date, setDate] = useState<DateRange | undefined>(value);

    return (
        <div className={cn('grid gap-2', className)}>
            <Popover>
                <PopoverTrigger asChild>
                    <Button
                        className={cn('justify-start text-left font-normal', !date && 'text-muted-foreground')}
                        id="date"
                        variant={'outline'}
                    >
                        <CalendarIcon className="mr-2 size-4" />

                        {date?.from ? (
                            date.to ? (
                                <>
                                    {format(date.from, 'LLL dd, y')} - {format(date.to, 'LLL dd, y')}
                                </>
                            ) : (
                                format(date.from, 'LLL dd, y')
                            )
                        ) : (
                            <span>Pick a date</span>
                        )}
                    </Button>
                </PopoverTrigger>

                <PopoverContent align="start" className="w-auto p-0">
                    <Calendar
                        autoFocus
                        defaultMonth={date?.from}
                        mode="range"
                        numberOfMonths={2}
                        onSelect={(dateRange) => {
                            setDate(dateRange);

                            onSelect(dateRange);
                        }}
                        selected={date}
                    />
                </PopoverContent>
            </Popover>
        </div>
    );
}

const IntegrationLabel = ({
    componentDefinition,
    integration,
}: {
    componentDefinition?: ComponentDefinitionBasic;
    integration: Integration;
}) => (
    <div className="flex items-center gap-x-1">
        {componentDefinition?.icon && <InlineSVG className="size-4 flex-none" src={componentDefinition.icon} />}

        <span className="mr-1">{componentDefinition?.title || integration.componentName}</span>

        <span className="text-xs text-content-neutral-secondary">
            {integration?.tags?.map((tag) => tag.name).join(', ')}
        </span>
    </div>
);

export const CONNECTED_USER_STEPS = [
    {id: 'addConnectedUser', label: 'Add a connected user', status: 'current' as const},
    {id: 'provisionIntegration', label: 'Provision an integration', status: 'upcoming' as const},
    {id: 'connectAccount', label: 'Connect their account', status: 'upcoming' as const},
];

const ConnectedUsers = () => {
    const [searchParams] = useSearchParams();

    const [pageNumber, setPageNumber] = useState<number | undefined>(
        searchParams.get('pageNumber') ? +searchParams.get('pageNumber')! : undefined
    );

    const [createDialogOpen, setCreateDialogOpen] = useState(false);
    const [importDialogOpen, setImportDialogOpen] = useState(false);
    const [selectedConnectedUserIds, setSelectedConnectedUserIds] = useState<number[]>([]);
    const [upgradeKind, setUpgradeKind] = useState<'automation' | 'integration' | undefined>();

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const navigate = useNavigate();

    useConnectedUserArrival();

    const queryClient = useQueryClient();

    const environmentScopeNote = useEnvironmentScopeNote();

    const form = useForm<z.infer<typeof formSchema>>({
        defaultValues: {
            createDateRange: {
                from: searchParams.get('createDateFrom') ? new Date(+searchParams.get('createDateFrom')!) : undefined,
                to: searchParams.get('createDateTo') ? new Date(+searchParams.get('createDateTo')!) : undefined,
            },
            credentialStatus: searchParams.get('credentialStatus')
                ? (searchParams.get('credentialStatus')! as CredentialStatus)
                : undefined,
            integrationId: searchParams.get('integrationId') ? +searchParams.get('integrationId')! : undefined,
            search: searchParams.get('search') ? searchParams.get('search')! : '',
        },
        resolver: zodResolver(formSchema),
    });

    const {
        data: connectedUsersPage,
        error: connectedUsersError,
        isLoading: connectedUsersLoading,
    } = useGetConnectedUsersQuery({
        createDateFrom: searchParams.get('createDateFrom') ? new Date(+searchParams.get('createDateFrom')!) : undefined,
        createDateTo: searchParams.get('createDateTo') ? new Date(+searchParams.get('createDateTo')!) : undefined,
        credentialStatus: searchParams.get('credentialStatus')
            ? (searchParams.get('credentialStatus')! as CredentialStatus)
            : undefined,
        environmentId: currentEnvironmentId,
        integrationId: searchParams.get('integrationId') ? +searchParams.get('integrationId')! : undefined,
        pageNumber: searchParams.get('pageNumber') ? +searchParams.get('pageNumber')! : undefined,
        search: searchParams.get('search') ? searchParams.get('search')! : undefined,
    });

    const initialLoadComplete = useInitialLoadComplete(connectedUsersLoading);

    const connectedUsers = connectedUsersPage?.content?.map((connectedUser: object) =>
        ConnectedUserFromJSON(connectedUser)
    );

    const visibleSelectedConnectedUserIds = useMemo(() => {
        const visibleConnectedUserIds = new Set(connectedUsers?.map((connectedUser) => connectedUser.id));

        return selectedConnectedUserIds.filter((connectedUserId) => visibleConnectedUserIds.has(connectedUserId));
    }, [connectedUsers, selectedConnectedUserIds]);

    const selectedConnectedUsers = useMemo(
        () => connectedUsers?.filter((connectedUser) => visibleSelectedConnectedUserIds.includes(connectedUser.id!)),
        [connectedUsers, visibleSelectedConnectedUserIds]
    );

    const {data: integrations} = useGetIntegrationsQuery({includeAllFields: false});

    const hasActiveFilter = [
        'createDateFrom',
        'createDateTo',
        'credentialStatus',
        'integrationId',
        'pageNumber',
        'search',
    ].some((parameterName) => !!searchParams.get(parameterName));

    const isFirstRun = !connectedUsersLoading && !hasActiveFilter && connectedUsers?.length === 0;

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    function filter(
        search?: string,
        credentialStatus?: string,
        integrationId?: number,
        createDateRange?: DateRange,
        pageNumber?: number
    ) {
        void navigate(
            `/embedded/connected-users?search=${search ? search : ''}&credentialStatus=${credentialStatus ? credentialStatus : ''}&integrationId=${integrationId ? integrationId : ''}&createDateFrom=${createDateRange?.from ? createDateRange.from?.getTime() : ''}&createDateTo=${createDateRange?.to ? createDateRange.to?.getTime() : ''}&pageNumber=${pageNumber ? pageNumber : ''}`
        );
    }

    const searchParamsKey = searchParams.toString();

    const handleUpgraded = () => {
        void queryClient.invalidateQueries({queryKey: ConnectedUserKeys.connectedUsers});
        void queryClient.invalidateQueries({
            queryKey: IntegrationInstanceConfigurationKeys.integrationInstanceConfigurations,
        });
        void queryClient.invalidateQueries({queryKey: ['automationProjectConfigurations']});
        void queryClient.invalidateQueries({queryKey: ['automationProjectConfigurationConnectedUsers']});
        void queryClient.invalidateQueries({queryKey: ['automationProjects']});
        void queryClient.invalidateQueries({queryKey: ['connectedUserProjects']});

        setSelectedConnectedUserIds([]);
    };

    const handleFilterConnectedUsers = (values: z.infer<typeof formSchema>) => {
        filter(values.search, values.credentialStatus, values.integrationId, values.createDateRange, pageNumber);
    };

    const handlePaginationClick = (pageNumber: number) => {
        setPageNumber(pageNumber);

        filter(
            form.getValues().search,
            form.getValues().credentialStatus,
            form.getValues().integrationId,
            form.getValues().createDateRange,
            pageNumber
        );
    };

    useEffect(() => {
        setSelectedConnectedUserIds((previousIds) => (previousIds.length ? [] : previousIds));
    }, [currentEnvironmentId, searchParamsKey]);

    return (
        <LayoutContainer
            footer={
                connectedUsersPage?.content &&
                connectedUsersPage.content.length > 0 && (
                    <Footer centerTitle position="main">
                        <TablePagination
                            onClick={handlePaginationClick}
                            pageNumber={pageNumber ? pageNumber : 0}
                            pageSize={connectedUsersPage.size!}
                            totalElements={connectedUsersPage.totalElements!}
                            totalPages={connectedUsersPage.totalPages!}
                        />
                    </Footer>
                )
            }
            header={
                <Header
                    centerTitle
                    position="main"
                    right={
                        !isFirstRun && (
                            <div className="flex items-center gap-2">
                                <Button
                                    icon={<UploadIcon />}
                                    label="Import"
                                    onClick={() => setImportDialogOpen(true)}
                                    variant="outline"
                                />

                                <Button label="New connected user" onClick={() => setCreateDialogOpen(true)} />
                            </div>
                        )
                    }
                    title={
                        isFirstRun ? (
                            'Connected Users'
                        ) : (
                            <ConnectedUsersFilterTitle
                                filterData={{
                                    status: form.getValues('credentialStatus')!,
                                }}
                            />
                        )
                    }
                />
            }
            leftSidebarBody={
                <Form {...form}>
                    <form className="space-y-4 px-2" onSubmit={form.handleSubmit(handleFilterConnectedUsers)}>
                        <FormField
                            control={form.control}
                            name="search"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>Search</FormLabel>

                                    <FormControl>
                                        <Input
                                            className="bg-background"
                                            placeholder="Name, Email or User ERC"
                                            {...field}
                                        />
                                    </FormControl>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />

                        <FormField
                            control={form.control}
                            name="credentialStatus"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>Connection Status</FormLabel>

                                    <FormControl>
                                        <Select
                                            onValueChange={(value) => {
                                                field.onChange(value);

                                                void form.handleSubmit(handleFilterConnectedUsers)();
                                            }}
                                            value={field.value}
                                        >
                                            <SelectTrigger className="bg-background">
                                                <SelectValue placeholder="Choose Status..." />
                                            </SelectTrigger>

                                            <SelectContent>
                                                <SelectItem value="VALID">Valid</SelectItem>

                                                <SelectItem value="INVALID">Invalid</SelectItem>
                                            </SelectContent>
                                        </Select>
                                    </FormControl>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />

                        <FormField
                            control={form.control}
                            name="integrationId"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>Integration</FormLabel>

                                    <FormControl>
                                        <ComboBox
                                            items={
                                                integrations?.length
                                                    ? integrations?.map((integration) => ({
                                                          label: (
                                                              <IntegrationLabel
                                                                  componentDefinition={componentDefinitions?.find(
                                                                      (componentDefinition) =>
                                                                          componentDefinition.name ===
                                                                          integration.componentName
                                                                  )}
                                                                  integration={integration}
                                                              />
                                                          ),
                                                          value: integration.id,
                                                      }))
                                                    : []
                                            }
                                            onChange={(item) => {
                                                field.onChange(item?.value);

                                                void form.handleSubmit(handleFilterConnectedUsers)();
                                            }}
                                            value={field.value}
                                        />
                                    </FormControl>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />

                        <FormField
                            control={form.control}
                            name="createDateRange"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>Created Date</FormLabel>

                                    <FormControl>
                                        <DatePickerWithRange
                                            onSelect={(value) => {
                                                field.onChange(value);

                                                void form.handleSubmit(handleFilterConnectedUsers)();
                                            }}
                                            value={field.value}
                                        />
                                    </FormControl>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />
                    </form>
                </Form>
            }
            leftSidebarHeader={<Header title="Connected Users" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[connectedUsersError]} loading={connectedUsersLoading}>
                {connectedUsers && connectedUsers?.length > 0 ? (
                    <div className="flex w-full flex-col">
                        <ConnectedUsersSelectionBar
                            count={visibleSelectedConnectedUserIds.length}
                            onClear={() => setSelectedConnectedUserIds([])}
                            onUpgradeAutomation={() => setUpgradeKind('automation')}
                            onUpgradeIntegration={() => setUpgradeKind('integration')}
                        />

                        <ConnectedUserTable
                            connectedUsers={connectedUsers}
                            onSelectionChange={setSelectedConnectedUserIds}
                            selectedConnectedUserIds={visibleSelectedConnectedUserIds}
                        />
                    </div>
                ) : hasActiveFilter ? (
                    <EmptyList
                        icon={<UsersIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="No connected users match the current filter."
                        title="No Matching Connected Users"
                    />
                ) : (
                    <EmptyState
                        actions={
                            <>
                                <Button label="Add Connected User" onClick={() => setCreateDialogOpen(true)} />

                                <Button
                                    icon={<UploadIcon />}
                                    label="Import"
                                    onClick={() => setImportDialogOpen(true)}
                                    variant="outline"
                                />
                            </>
                        }
                        description="A connected user is one of your product's users, linked to the integrations they turn on and the connections they authorize. A user is added the first time they sign in through your embedded integrations, or you can add or import users here ahead of time."
                        docsLink={{href: EMBEDDED_CONNECTED_USERS_DOCUMENTATION_URL, label: 'How connected users work'}}
                        icon={<UsersIcon />}
                        note={environmentScopeNote}
                        title="No connected users yet"
                    >
                        <JourneySteps aria-label="Getting started" steps={CONNECTED_USER_STEPS} />
                    </EmptyState>
                )}
            </PageLoader>

            <ConnectedUserSheet />

            {upgradeKind && selectedConnectedUsers && (
                <UpgradeConnectedUsersDialog
                    connectedUsers={selectedConnectedUsers}
                    kind={upgradeKind}
                    onClose={() => setUpgradeKind(undefined)}
                    onUpgraded={handleUpgraded}
                />
            )}

            {createDialogOpen && <ConnectedUserCreateDialog onClose={() => setCreateDialogOpen(false)} />}

            {importDialogOpen && <ConnectedUserImportDialog onClose={() => setImportDialogOpen(false)} />}
        </LayoutContainer>
    );
};

export default ConnectedUsers;
