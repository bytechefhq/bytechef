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
import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import AppUserAuthModeSelect from '@/pages/automation/apps/components/AppUserAuthModeSelect';
import {HOSTING_TARGET_LABELS} from '@/pages/automation/apps/constants';
import {describeMissingAppNeed, getConfirmedTableVisitors} from '@/pages/automation/apps/utils/appDeployedNeeds';
import {TABLE_VISITORS_LABEL} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import {
    AppHostingTarget,
    AppInstance,
    AppNeedKind,
    AppUserAuthMode,
    useAppConfirmedNeedsQuery,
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

    const selectedUserAuthMode = useWatch({control, name: 'userAuthMode'});

    const byteChefSelected = selectedHostingTarget === AppHostingTarget.Bytechef;

    const signInOff = !byteChefSelected && selectedUserAuthMode === AppUserAuthMode.None;

    const {data: confirmedNeedsData, isError: confirmedNeedsError} = useAppConfirmedNeedsQuery(
        {appInstanceId: appInstance.id},
        {enabled: signInOff}
    );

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

    const tableVisitors = useMemo(
        () =>
            signInOff
                ? getConfirmedTableVisitors(confirmedNeedsData?.appConfirmedNeeds.needs ?? [], {
                      isSignInOff: true,
                      isStandalone: true,
                  })
                : [],
        [confirmedNeedsData, signInOff]
    );

    const checkingTables = signInOff && !confirmedNeedsData && !confirmedNeedsError;

    const switchingSignInOff = signInOff && appInstance.userAuthMode !== AppUserAuthMode.None;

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

                                    {checkingTables && (
                                        <p className="text-sm text-content-neutral-secondary" role="status">
                                            Checking the tables of this app...
                                        </p>
                                    )}

                                    {signInOff && !confirmedNeedsData && confirmedNeedsError && (
                                        <p className="text-sm text-content-destructive-primary">
                                            The tables of this app could not be checked.
                                        </p>
                                    )}

                                    {tableVisitors.map(({key, texts}) => {
                                        const tableLabel = describeMissingAppNeed({key, kind: AppNeedKind.Table});

                                        return (
                                            <div className="space-y-1" key={key}>
                                                <p className="text-sm font-medium">{tableLabel}</p>

                                                <AppLinkTexts
                                                    ariaLabel={`${TABLE_VISITORS_LABEL} of ${tableLabel}`}
                                                    texts={texts}
                                                />
                                            </div>
                                        );
                                    })}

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
                                        (checkingTables && switchingSignInOff) ||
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
