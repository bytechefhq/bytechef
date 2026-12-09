import '@/shared/styles/dropdownMenu.css';
import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import BetaBadge from '@/shared/components/BetaBadge';
import TagList from '@/shared/components/TagList';
import ListItemDetailsSheet from '@/shared/components/list-item-details-sheet/ListItemDetailsSheet';
import useMcpServerListItemClick from '@/shared/components/mcp-server/hooks/useMcpServerListItemClick';
import EEVersion from '@/shared/edition/EEVersion';
import {
    A2aServer,
    PromotionResourceType,
    Tag,
    useDeleteA2aServerMutation,
    useEnvironmentsQuery,
    useUpdateA2aServerMutation,
    useUpdateA2aServerTagsMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {EditIcon, EllipsisVerticalIcon, NetworkIcon, PlusIcon, RocketIcon, Trash2Icon} from 'lucide-react';
import {Suspense, lazy, useCallback, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import A2aServerConnect from './A2aServerConnect';
import A2aServerDialog from './A2aServerDialog';
import A2aServerWorkflowDialog from './A2aServerWorkflowDialog';
import A2aProjectList from './a2a-project-list/A2aProjectList';
import useA2aProjectList from './a2a-project-list/hooks/useA2aProjectList';

const EnvironmentPromotionDialog = lazy(
    () => import('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog')
);

interface A2aServerListItemProps {
    a2aServer: A2aServer;
    tags?: Tag[];
}

const A2aServerListItem = ({a2aServer, tags}: A2aServerListItemProps) => {
    const [activeTab, setActiveTab] = useState('projects');
    const [addProjectDialogOpen, setAddProjectDialogOpen] = useState(false);
    const [deleteDialogOpen, setDeleteDialogOpen] = useState(false);
    const [editDialogOpen, setEditDialogOpen] = useState(false);
    const [sheetOpen, setSheetOpen] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const queryClient = useQueryClient();

    const handleSheetOpen = useCallback(() => setSheetOpen(true), []);

    const {handleMcpServerListItemClick} = useMcpServerListItemClick(handleSheetOpen);

    const {a2aProjects} = useA2aProjectList(a2aServer.id);

    const deleteA2aServerMutation = useDeleteA2aServerMutation();
    const environmentsQuery = useEnvironmentsQuery();
    const updateA2aServerMutation = useUpdateA2aServerMutation();
    const updateA2aServerTagsMutation = useUpdateA2aServerTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['a2aServers']});
            void queryClient.invalidateQueries({queryKey: ['a2aServerTags']});
        },
    });

    const a2aServerTagIds = a2aServer.tags?.map((tag) => tag?.id);

    const showPromoteToEnvironment = (environmentsQuery.data?.environments?.length ?? 0) >= 2;

    const workflowCount = a2aProjects.reduce((total, a2aProject) => total + (a2aProject.workflowIds?.length || 0), 0);

    const handleDelete = () => {
        deleteA2aServerMutation.mutate(
            {id: a2aServer.id},
            {
                onSuccess: () => {
                    void queryClient.invalidateQueries({queryKey: ['a2aServers']});

                    setDeleteDialogOpen(false);
                },
            }
        );
    };

    const handleEnabledChange = (enabled: boolean) => {
        updateA2aServerMutation.mutate(
            {id: a2aServer.id, input: {enabled}},
            {
                onSuccess: () => {
                    void queryClient.invalidateQueries({queryKey: ['a2aServers']});
                },
            }
        );
    };

    return (
        <>
            <div
                aria-current={sheetOpen ? 'true' : undefined}
                className={twMerge(
                    'mb-2 flex w-full cursor-pointer items-center justify-between rounded border border-border/50 px-3 hover:bg-surface-neutral-primary-hover',
                    sheetOpen && 'bg-surface-neutral-primary-hover'
                )}
                onClick={handleMcpServerListItemClick}
                role="presentation"
            >
                <div className="flex flex-1 items-center py-1">
                    <div className="flex-1">
                        <div className="flex min-h-6 items-center gap-2">
                            <button className="text-base font-semibold" onClick={handleSheetOpen} type="button">
                                {a2aServer.name}
                            </button>

                            {a2aServer.authenticationRequired && (
                                <Badge label="Auth required" styleType="secondary-outline" />
                            )}
                        </div>

                        <div className="mt-1 flex min-h-6 items-center gap-4">
                            <button
                                className="flex items-center gap-1 text-xs font-semibold text-muted-foreground"
                                onClick={handleSheetOpen}
                                type="button"
                            >
                                {workflowCount === 1 ? '1 skill' : `${workflowCount} skills`}
                            </button>

                            <div data-interactive>
                                <TagList
                                    getRequest={(id, tagList) => ({
                                        id: id!,
                                        tags: tagList || [],
                                    })}
                                    id={Number.parseInt(a2aServer.id)}
                                    remainingTags={tags
                                        ?.filter((tag) => !a2aServerTagIds?.includes(tag.id))
                                        .map((tag) => ({id: Number.parseInt(tag.id), name: tag.name}))}
                                    tags={(a2aServer.tags ?? [])
                                        .filter((tag) => tag != null)
                                        .map((tag) => ({id: Number.parseInt(tag!.id), name: tag!.name}))}
                                    updateTagsMutation={updateA2aServerTagsMutation}
                                />
                            </div>

                            {a2aServer.description && (
                                <span className="text-xs text-muted-foreground">{a2aServer.description}</span>
                            )}
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        <div className="flex min-w-52 flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            <div className="flex min-h-6 items-center">
                                {updateA2aServerMutation.isPending && <LoadingIcon />}

                                <Switch
                                    aria-label="Enabled"
                                    checked={a2aServer.enabled}
                                    disabled={updateA2aServerMutation.isPending}
                                    onCheckedChange={handleEnabledChange}
                                />
                            </div>

                            <span className="flex min-h-6 items-center text-xs text-content-neutral-secondary">
                                {a2aServer.lastModifiedDate
                                    ? `Modified at ${new Date(a2aServer.lastModifiedDate).toLocaleDateString()} ${new Date(a2aServer.lastModifiedDate).toLocaleTimeString()}`
                                    : 'No modifications'}
                            </span>
                        </div>

                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label="Server actions"
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                <DropdownMenuItem
                                    className="dropdown-menu-item"
                                    onClick={() => setEditDialogOpen(true)}
                                >
                                    <EditIcon /> Edit
                                </DropdownMenuItem>

                                {showPromoteToEnvironment && (
                                    <EEVersion hidden={true}>
                                        <DropdownMenuItem
                                            className="dropdown-menu-item"
                                            onClick={() => setShowPromotionDialog(true)}
                                        >
                                            <RocketIcon />

                                            <span>Promote to environment…</span>

                                            <BetaBadge className="ml-auto" />
                                        </DropdownMenuItem>
                                    </EEVersion>
                                )}

                                <DropdownMenuSeparator />

                                <DropdownMenuItem
                                    className="dropdown-menu-item-destructive"
                                    onClick={() => setDeleteDialogOpen(true)}
                                    variant="destructive"
                                >
                                    <Trash2Icon /> Delete
                                </DropdownMenuItem>
                            </DropdownMenuContent>
                        </DropdownMenu>
                    </div>
                </div>
            </div>

            {sheetOpen && (
                <ListItemDetailsSheet
                    icon={<NetworkIcon className="shrink-0" />}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                    title={a2aServer.name}
                >
                    <Tabs className="flex-1" onValueChange={setActiveTab} value={activeTab}>
                        <div className="flex items-center justify-between">
                            <TabsList>
                                <TabsTrigger value="projects">Workflow Skills</TabsTrigger>

                                <TabsTrigger value="connect">Connect</TabsTrigger>
                            </TabsList>

                            {activeTab === 'projects' && (
                                <Button
                                    icon={<PlusIcon />}
                                    label="Add Workflows"
                                    onClick={() => setAddProjectDialogOpen(true)}
                                    size="sm"
                                    variant="secondary"
                                />
                            )}
                        </div>

                        <TabsContent className="pt-2" value="projects">
                            <A2aProjectList a2aServer={a2aServer} />
                        </TabsContent>

                        <TabsContent className="max-w-(--breakpoint-lg) pt-3" value="connect">
                            <A2aServerConnect a2aServer={a2aServer} />
                        </TabsContent>
                    </Tabs>

                    <A2aServerWorkflowDialog
                        a2aServer={a2aServer}
                        onOpenChange={setAddProjectDialogOpen}
                        open={addProjectDialogOpen}
                    />
                </ListItemDetailsSheet>
            )}

            <A2aServerDialog
                a2aServer={a2aServer}
                onOpenChange={setEditDialogOpen}
                open={editDialogOpen}
                triggerNode={<span className="hidden" />}
            />

            <AlertDialog
                isPending={deleteA2aServerMutation.isPending}
                onCancel={() => setDeleteDialogOpen(false)}
                onConfirm={handleDelete}
                open={deleteDialogOpen}
            />

            {showPromotionDialog && (
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <EnvironmentPromotionDialog
                            onClose={() => setShowPromotionDialog(false)}
                            onPromoted={() => {
                                void queryClient.invalidateQueries({queryKey: ['a2aServers']});
                            }}
                            resourceType={PromotionResourceType.A2AServer}
                            sourceEnvironmentId={+a2aServer.environmentId}
                            sourceId={a2aServer.id}
                            sourceName={a2aServer.name}
                            targetListPath="/automation/a2a-servers"
                        />
                    </Suspense>
                </EEVersion>
            )}
        </>
    );
};

export default A2aServerListItem;
