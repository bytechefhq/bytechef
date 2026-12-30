import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
    DialogTrigger,
} from '@/components/Dialog';
import {Input} from '@/components/Input/Input';
import {Checkbox} from '@/components/ui/checkbox';
import {Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useCeEdition from '@/shared/edition/useCeEdition';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {
    McpServer,
    PlatformType,
    useCreateMcpServerMutation,
    useUpdateMcpServerMutation,
    useUpdateMcpServerToolAuthorizationMutation,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {zodResolver} from '@hookform/resolvers/zod';
import {useQueryClient} from '@tanstack/react-query';
import {ReactNode, useEffect, useState} from 'react';
import {useForm} from 'react-hook-form';
import {z} from 'zod';

const formSchema = z.object({
    authenticationRequired: z.boolean(),
    enabled: z.boolean(),
    enforceToolAuthorization: z.boolean(),
    name: z.string().min(1, {message: 'Name is required'}),
});

type FormValuesType = z.infer<typeof formSchema>;

const McpServerDialog = ({
    mcpServer,
    onOpenChange: externalOnOpenChange,
    open: externalOpen,
    triggerNode,
}: {
    mcpServer?: McpServer;
    triggerNode: ReactNode;
    open?: boolean;
    onOpenChange?: (open: boolean) => void;
}) => {
    const [internalOpen, setInternalOpen] = useState(false);
    const [savedMcpServer, setSavedMcpServer] = useState(mcpServer);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const ceEdition = useCeEdition();
    const canManageMembers = useHasWorkspaceScope(
        currentWorkspaceId,
        'WORKSPACE_MEMBER_MANAGE',
        mcpServer ? +mcpServer.environmentId : undefined
    );

    const open = externalOpen !== undefined ? externalOpen : internalOpen;
    const setOpen = externalOnOpenChange || setInternalOpen;

    const form = useForm<FormValuesType>({
        defaultValues: {
            authenticationRequired: mcpServer?.authenticationRequired ?? true,
            enabled: mcpServer?.enabled !== undefined ? mcpServer.enabled : false,
            enforceToolAuthorization: mcpServer?.enforceToolAuthorization ?? false,
            name: mcpServer?.name || '',
        },
        resolver: zodResolver(formSchema),
    });

    const queryClient = useQueryClient();

    const createMcpServerMutation = useCreateMcpServerMutation();
    const updateMcpServerMutation = useUpdateMcpServerMutation();
    const updateMcpServerToolAuthorizationMutation = useUpdateMcpServerToolAuthorizationMutation();

    const authenticationRequired = form.watch('authenticationRequired');

    const enforceToolAuthorization = form.watch('enforceToolAuthorization');

    const isSavePending =
        createMcpServerMutation.isPending ||
        updateMcpServerMutation.isPending ||
        updateMcpServerToolAuthorizationMutation.isPending;

    const updateMcpServer = async (savedServer: McpServer, values: FormValuesType) => {
        const newEnforceToolAuthorization = ceEdition
            ? savedServer.enforceToolAuthorization && values.authenticationRequired
            : values.enforceToolAuthorization;

        const serverChanged =
            values.authenticationRequired !== savedServer.authenticationRequired ||
            values.enabled !== savedServer.enabled ||
            values.name !== savedServer.name;
        const toolAuthorizationChanged = newEnforceToolAuthorization !== savedServer.enforceToolAuthorization;

        const saveServer = async () => {
            const input = {
                authenticationRequired: values.authenticationRequired,
                enabled: values.enabled,
                name: values.name,
            };

            await updateMcpServerMutation.mutateAsync({id: savedServer.id, input});

            setSavedMcpServer((currentServer) => currentServer && {...currentServer, ...input});
        };

        const saveToolAuthorization = async () => {
            await updateMcpServerToolAuthorizationMutation.mutateAsync({
                enforceToolAuthorization: newEnforceToolAuthorization,
                id: savedServer.id,
            });

            setSavedMcpServer(
                (currentServer) =>
                    currentServer && {...currentServer, enforceToolAuthorization: newEnforceToolAuthorization}
            );
        };

        if (toolAuthorizationChanged && !newEnforceToolAuthorization) {
            await saveToolAuthorization();
        }

        if (serverChanged || !toolAuthorizationChanged) {
            await saveServer();
        }

        if (toolAuthorizationChanged && newEnforceToolAuthorization) {
            await saveToolAuthorization();
        }
    };

    const onSubmit = async (values: FormValuesType) => {
        try {
            if (savedMcpServer) {
                await updateMcpServer(savedMcpServer, values);
            } else {
                await createMcpServerMutation.mutateAsync({
                    input: {
                        authenticationRequired: values.authenticationRequired,
                        enabled: values.enabled,
                        environmentId: currentEnvironmentId!.toString(),
                        name: values.name,
                        type: PlatformType.Automation,
                        workspaceId: currentWorkspaceId + '',
                    },
                });
            }
        } catch {
            return;
        } finally {
            void queryClient.invalidateQueries({queryKey: ['workspaceMcpServers']});
        }

        setOpen(false);

        form.reset();
    };

    useEffect(() => {
        if (!authenticationRequired) {
            form.setValue('enforceToolAuthorization', false);
        }
    }, [authenticationRequired, form]);

    return (
        <Dialog onOpenChange={setOpen} open={open}>
            <DialogTrigger asChild>{triggerNode}</DialogTrigger>

            <DialogContent>
                <DialogMain>
                    <DialogHeader
                        description={
                            mcpServer
                                ? 'Edit the details of the MCP server.'
                                : 'Create a new MCP server by filling out the form below.'
                        }
                        title={mcpServer ? 'Edit MCP Server' : 'Create MCP Server'}
                    />

                    <Form {...form}>
                        <form className="flex min-h-0 flex-1 flex-col" onSubmit={form.handleSubmit(onSubmit)}>
                            <DialogBody>
                                <FormField
                                    control={form.control}
                                    name="name"
                                    render={({field}) => (
                                        <FormItem>
                                            <FormLabel>Name</FormLabel>

                                            <FormControl>
                                                <Input placeholder="Enter server name" {...field} />
                                            </FormControl>

                                            <FormMessage />
                                        </FormItem>
                                    )}
                                />

                                <FormField
                                    control={form.control}
                                    name="authenticationRequired"
                                    render={({field}) => (
                                        <FormItem>
                                            <FormLabel>Require authentication</FormLabel>

                                            <div className="flex items-center gap-2">
                                                <FormControl>
                                                    <Checkbox
                                                        checked={field.value}
                                                        disabled={
                                                            !ceEdition && !canManageMembers && enforceToolAuthorization
                                                        }
                                                        onCheckedChange={field.onChange}
                                                    />
                                                </FormControl>

                                                <FormDescription>
                                                    Require an API key or OAuth token in addition to the server URL.
                                                </FormDescription>
                                            </div>

                                            <FormMessage />
                                        </FormItem>
                                    )}
                                />

                                {mcpServer && !ceEdition && (
                                    <FormField
                                        control={form.control}
                                        name="enforceToolAuthorization"
                                        render={({field}) => (
                                            <FormItem>
                                                <div className="flex items-center space-x-2">
                                                    <FormControl>
                                                        <Checkbox
                                                            checked={field.value}
                                                            disabled={!authenticationRequired || !canManageMembers}
                                                            onCheckedChange={field.onChange}
                                                        />
                                                    </FormControl>

                                                    <FormLabel className="font-normal">Limit tools by role</FormLabel>
                                                </div>

                                                <FormDescription>
                                                    Only members with a role you choose on each component can use its
                                                    tools. Workflow tools are limited to organization admins.
                                                </FormDescription>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />
                                )}
                            </DialogBody>

                            <DialogFooter>
                                <DialogCancelButton />

                                <Button disabled={isSavePending} label="Save" type="submit" />
                            </DialogFooter>
                        </form>
                    </Form>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default McpServerDialog;
