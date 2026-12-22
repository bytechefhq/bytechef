import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {Input} from '@/components/Input/Input';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Form, FormControl, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import AppUserAuthModeSelect from '@/pages/automation/apps/components/AppUserAuthModeSelect';
import {HOSTING_TARGET_LABELS} from '@/pages/automation/apps/constants';
import {
    AppHostingTarget,
    AppInstance,
    AppUserAuthMode,
    useUpdateAppInstanceMutation,
    useUpdateAppInstanceUserAuthMutation,
} from '@/shared/middleware/graphql';
import {zodResolver} from '@hookform/resolvers/zod';
import {useQueryClient} from '@tanstack/react-query';
import {useMemo} from 'react';
import {useForm, useWatch} from 'react-hook-form';
import {z} from 'zod';

const HTTP_PROTOCOL_PATTERN = /^https?$/;

const formSchema = z.object({
    hostingTarget: z.enum(AppHostingTarget),
    url: z
        .string()
        .optional()
        .refine(
            (value) => !value || z.url({protocol: HTTP_PROTOCOL_PATTERN}).safeParse(value).success,
            'URL must be an http or https URL'
        ),
    userAuthMode: z.enum(AppUserAuthMode),
});

type AppInstanceFormType = z.infer<typeof formSchema>;

type AppInstanceDialogInstanceType = Pick<AppInstance, 'hostingTarget' | 'id' | 'url' | 'userAuthMode'>;

interface AppInstanceDialogProps {
    appInstance: AppInstanceDialogInstanceType;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const AppInstanceDialog = ({appInstance, onOpenChange, open}: AppInstanceDialogProps) => {
    const queryClient = useQueryClient();

    const form = useForm<AppInstanceFormType>({
        defaultValues: {
            hostingTarget: appInstance.hostingTarget,
            url: appInstance.url || '',
            userAuthMode: appInstance.userAuthMode,
        },
        resolver: zodResolver(formSchema),
    });

    const {control, getValues, handleSubmit} = form;

    const selectedHostingTarget = useWatch({control, name: 'hostingTarget'});

    const updateAppInstanceUserAuthMutation = useUpdateAppInstanceUserAuthMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['app']});
            void queryClient.invalidateQueries({queryKey: ['apps']});
            void queryClient.invalidateQueries({queryKey: ['projectDeploymentApps']});

            onOpenChange(false);
        },
    });

    const updateAppInstanceMutation = useUpdateAppInstanceMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['app']});
            void queryClient.invalidateQueries({queryKey: ['apps']});
            void queryClient.invalidateQueries({queryKey: ['projectDeploymentApps']});

            const userAuthMode = getValues('userAuthMode');

            if (userAuthMode !== appInstance.userAuthMode) {
                updateAppInstanceUserAuthMutation.mutate({id: appInstance.id, userAuthMode});

                return;
            }

            onOpenChange(false);
        },
    });

    const byteChefSelected = selectedHostingTarget === AppHostingTarget.Bytechef;

    const editingByteChefInstance = appInstance.hostingTarget === AppHostingTarget.Bytechef;

    const hostingTargetOptions = useMemo(
        () =>
            Object.values(AppHostingTarget).filter(
                (hostingTarget) => editingByteChefInstance || hostingTarget !== AppHostingTarget.Bytechef
            ),
        [editingByteChefInstance]
    );

    function saveAppInstance(values: AppInstanceFormType) {
        updateAppInstanceMutation.mutate({
            id: appInstance.id,
            input: {
                hostingTarget: values.hostingTarget,
                url: values.url ?? '',
            },
        });
    }

    return (
        <Dialog onOpenChange={onOpenChange} open={open}>
            <DialogContent aria-describedby={undefined} size="md">
                <DialogMain>
                    <DialogHeader title="Edit Instance" />

                    <Form {...form}>
                        <form className="flex min-h-0 flex-1 flex-col" onSubmit={handleSubmit(saveAppInstance)}>
                            <DialogBody>
                                <fieldset className="space-y-4 border-0 p-0">
                                    <FormField
                                        control={control}
                                        name="hostingTarget"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Hosting target</FormLabel>

                                                <Select
                                                    disabled={editingByteChefInstance}
                                                    onValueChange={field.onChange}
                                                    value={field.value}
                                                >
                                                    <FormControl>
                                                        <SelectTrigger>
                                                            <SelectValue />
                                                        </SelectTrigger>
                                                    </FormControl>

                                                    <SelectContent>
                                                        {hostingTargetOptions.map((hostingTarget) => (
                                                            <SelectItem key={hostingTarget} value={hostingTarget}>
                                                                {HOSTING_TARGET_LABELS[hostingTarget]}
                                                            </SelectItem>
                                                        ))}
                                                    </SelectContent>
                                                </Select>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />

                                    {!byteChefSelected && (
                                        <FormField
                                            control={control}
                                            name="userAuthMode"
                                            render={({field}) => (
                                                <FormItem>
                                                    <FormLabel>Sign-in</FormLabel>

                                                    <AppUserAuthModeSelect
                                                        onValueChange={field.onChange}
                                                        value={field.value}
                                                    />

                                                    <FormMessage />
                                                </FormItem>
                                            )}
                                        />
                                    )}

                                    {!byteChefSelected && (
                                        <FormField
                                            control={control}
                                            name="url"
                                            render={({field}) => (
                                                <FormItem>
                                                    <FormLabel>URL</FormLabel>

                                                    <FormControl>
                                                        <Input placeholder="https://my-app.vercel.app" {...field} />
                                                    </FormControl>

                                                    <FormMessage />
                                                </FormItem>
                                            )}
                                        />
                                    )}
                                </fieldset>
                            </DialogBody>

                            <DialogFooter>
                                <DialogCancelButton label="Cancel" />

                                <Button
                                    disabled={
                                        updateAppInstanceMutation.isPending ||
                                        updateAppInstanceUserAuthMutation.isPending
                                    }
                                    label="Save"
                                    type="submit"
                                />
                            </DialogFooter>
                        </form>
                    </Form>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AppInstanceDialog;
