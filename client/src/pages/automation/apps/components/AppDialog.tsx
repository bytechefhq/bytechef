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
import Switch from '@/components/Switch/Switch';
import {Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {Label} from '@/components/ui/label';
import {RadioGroup, RadioGroupItem} from '@/components/ui/radio-group';
import {Textarea} from '@/components/ui/textarea';
import {deleteAppIcon, uploadAppIcon} from '@/pages/automation/apps/appIcon';
import AppIconField from '@/pages/automation/apps/components/AppIconField';
import {APP_KIND_DESCRIPTIONS, APP_KIND_LABELS, APP_MANAGE_SCOPE} from '@/pages/automation/apps/constants';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import CategoryFormField from '@/shared/components/entity-form/CategoryFormField';
import TagsFormField from '@/shared/components/entity-form/TagsFormField';
import {
    App,
    AppCategoryInput,
    AppKind,
    CreateAppMutation,
    TagInput,
    useAppCategoriesQuery,
    useAppTagsQuery,
    useCreateAppMutation,
    useMyWorkspaceScopesQuery,
    useUpdateAppMutation,
    useUpdateAppTagsMutation,
} from '@/shared/middleware/graphql';
import {zodResolver} from '@hookform/resolvers/zod';
import {useQueryClient} from '@tanstack/react-query';
import {ReactNode, useEffect, useMemo, useRef, useState} from 'react';
import {useForm} from 'react-hook-form';
import {z} from 'zod';

const formSchema = z.object({
    category: z
        .object({
            id: z.string().optional(),
            label: z.string().optional(),
            name: z.string(),
            value: z.string().optional(),
        })
        .optional(),
    description: z.string().max(1024, 'Description cannot be longer than 1024 characters').optional(),
    kind: z.nativeEnum(AppKind),
    name: z.string().min(1, 'Name is required').max(256, 'Name cannot be longer than 256 characters'),
    portalDiscoverable: z.boolean(),
    tags: z
        .array(
            z.object({
                id: z.string().optional(),
                label: z.string().optional(),
                name: z.string(),
                value: z.string().optional(),
            })
        )
        .optional(),
});

type AppFormType = z.infer<typeof formSchema>;

type AppDialogAppType = Pick<App, 'description' | 'id' | 'name'> &
    Partial<Pick<App, 'categoryId' | 'hasIcon' | 'kind' | 'portalDiscoverable' | 'tagIds' | 'workspaceId'>>;

interface AppCategoryI {
    id: string;
    name: string;
}

interface AppTagI {
    id: string;
    name: string;
}

const getTagsValue = (app: AppDialogAppType, tags?: AppTagI[]): AppFormType['tags'] =>
    (app.tagIds || []).flatMap((tagId) => {
        const tag = tags?.find((appTag) => appTag.id === tagId);

        return tag ? [{id: tag.id, label: tag.name, name: tag.name}] : [];
    });

const toTagInputs = (tags: AppFormType['tags']): TagInput[] =>
    (tags || []).map((tag) => (tag.id ? {id: tag.id, name: tag.name} : {name: tag.name}));

const getCategoryValue = (app: AppDialogAppType, categories?: AppCategoryI[]): AppFormType['category'] => {
    const category = app.categoryId ? categories?.find((appCategory) => appCategory.id === app.categoryId) : undefined;

    return category ? {id: category.id, label: category.name, name: category.name} : undefined;
};

const NEW_APP: AppDialogAppType = {description: '', id: '', name: ''};

const APP_KINDS = [AppKind.Bytechef, AppKind.Standalone];

const getFormValues = (app: AppDialogAppType, categories?: AppCategoryI[], tags?: AppTagI[]): AppFormType => ({
    category: getCategoryValue(app, categories),
    description: app.description || '',
    kind: app.kind || AppKind.Bytechef,
    name: app.name,
    portalDiscoverable: !!app.portalDiscoverable,
    tags: getTagsValue(app, tags),
});

const toCategoryInput = (
    category: AppFormType['category'],
    currentCategoryId?: string | null
): AppCategoryInput | undefined => {
    if (!category?.name) {
        return undefined;
    }

    if (category.id) {
        return category.id === currentCategoryId ? undefined : {id: category.id};
    }

    return {name: category.name};
};

interface AppDialogProps {
    app?: AppDialogAppType;
    onCreated?: (app: CreateAppMutation['createApp']) => void;
    onOpenChange?: (open: boolean) => void;
    open?: boolean;
    projectId?: string;
    triggerNode?: ReactNode;
}

const AppDialog = ({app = NEW_APP, onCreated, onOpenChange, open, projectId, triggerNode}: AppDialogProps) => {
    const [iconError, setIconError] = useState<string | undefined>();
    const [iconPreparing, setIconPreparing] = useState(false);
    const [iconSaving, setIconSaving] = useState(false);
    const [isOpen, setIsOpen] = useState(!triggerNode && open === undefined);
    const [pendingIconFile, setPendingIconFile] = useState<File | undefined>();
    const [removeIcon, setRemoveIcon] = useState(false);

    const pendingTagInputsRef = useRef<TagInput[] | undefined>(undefined);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const dialogOpen = open ?? isOpen;

    const creating = !app.id;

    const categoryWorkspaceId = app.workspaceId || (currentWorkspaceId ? String(currentWorkspaceId) : '');

    const queryClient = useQueryClient();

    const {data: scopesData} = useMyWorkspaceScopesQuery(
        {workspaceId: categoryWorkspaceId},
        {enabled: dialogOpen && !!categoryWorkspaceId}
    );

    const canManageApps = (scopesData?.myWorkspaceScopes || []).includes(APP_MANAGE_SCOPE);

    const {data: appCategoriesData, isLoading: appCategoriesLoading} = useAppCategoriesQuery(
        {workspaceId: categoryWorkspaceId},
        {enabled: dialogOpen && !!categoryWorkspaceId && canManageApps}
    );

    const {data: appTagsData} = useAppTagsQuery(
        {workspaceId: categoryWorkspaceId},
        {enabled: dialogOpen && !!categoryWorkspaceId}
    );

    const form = useForm<AppFormType>({
        defaultValues: getFormValues(app),
        resolver: zodResolver(formSchema),
    });

    const {control, getFieldState, handleSubmit, reset, setValue} = form;

    const updateAppMutation = useUpdateAppMutation({
        onSuccess: (_data, variables) => {
            void queryClient.invalidateQueries({queryKey: ['apps']});
            void queryClient.invalidateQueries({queryKey: ['app']});
            void queryClient.invalidateQueries({queryKey: ['projectApps']});
            void queryClient.invalidateQueries({queryKey: ['workspaceApps']});

            if (variables?.input.category?.name) {
                void queryClient.invalidateQueries({queryKey: ['appCategories']});
            }

            void saveTagChange().then((tagsSaved) => {
                if (!tagsSaved) {
                    return;
                }

                if (pendingIconFile || removeIcon) {
                    void saveIconChange().then((errorMessage) => {
                        if (errorMessage) {
                            setIconError(`The app was saved, but its icon was not changed: ${errorMessage}`);
                        } else {
                            closeDialog();
                        }
                    });
                } else {
                    closeDialog();
                }
            });
        },
    });

    const createAppMutation = useCreateAppMutation({
        onSuccess: (data) => {
            void queryClient.invalidateQueries({queryKey: ['projectApps']});
            void queryClient.invalidateQueries({queryKey: ['workspaceApps']});

            closeDialog();

            onCreated?.(data.createApp);
        },
    });

    const updateAppTagsMutation = useUpdateAppTagsMutation();

    const saving =
        iconSaving || createAppMutation.isPending || updateAppMutation.isPending || updateAppTagsMutation.isPending;

    const appCategories = useMemo(
        () =>
            appCategoriesData?.appCategories.flatMap((appCategory): AppCategoryI[] =>
                appCategory.id && appCategory.name ? [{id: appCategory.id, name: appCategory.name}] : []
            ),
        [appCategoriesData?.appCategories]
    );

    const appTags = useMemo(
        () =>
            appTagsData?.appTags.flatMap((appTag): AppTagI[] =>
                appTag.id && appTag.name ? [{id: appTag.id, name: appTag.name}] : []
            ),
        [appTagsData?.appTags]
    );

    async function saveTagChange(): Promise<boolean> {
        const tagInputs = pendingTagInputsRef.current;

        pendingTagInputsRef.current = undefined;

        if (!tagInputs) {
            return true;
        }

        try {
            await updateAppTagsMutation.mutateAsync({id: app.id, tags: tagInputs});

            void queryClient.invalidateQueries({queryKey: ['appTags']});
            void queryClient.invalidateQueries({queryKey: ['apps']});
            void queryClient.invalidateQueries({queryKey: ['app']});

            return true;
        } catch {
            return false;
        }
    }

    async function saveIconChange(): Promise<string | undefined> {
        setIconError(undefined);
        setIconSaving(true);

        try {
            if (pendingIconFile) {
                await uploadAppIcon(app.id, pendingIconFile);
            } else if (removeIcon) {
                await deleteAppIcon(app.id);
            }

            setPendingIconFile(undefined);
            setRemoveIcon(false);

            return undefined;
        } catch (error) {
            return error instanceof Error ? error.message : 'The icon request failed.';
        } finally {
            setIconSaving(false);

            void queryClient.invalidateQueries({queryKey: ['apps']});
            void queryClient.invalidateQueries({queryKey: ['app']});
        }
    }

    function closeDialog() {
        reset(getFormValues(app, appCategories, appTags));

        setIconError(undefined);
        setIconPreparing(false);
        setPendingIconFile(undefined);
        setRemoveIcon(false);
        setIsOpen(false);

        onOpenChange?.(false);
    }

    function saveApp(values: AppFormType) {
        if (creating) {
            const newCategory = toCategoryInput(values.category);

            createAppMutation.mutate({
                input: {
                    ...(newCategory ? {category: newCategory} : {}),
                    description: values.description ?? '',
                    kind: values.kind,
                    name: values.name,
                    portalDiscoverable: values.portalDiscoverable,
                },
                projectId: projectId ?? '',
            });

            return;
        }

        pendingTagInputsRef.current = getFieldState('tags').isDirty ? toTagInputs(values.tags) : undefined;

        const category = toCategoryInput(values.category, app.categoryId);

        updateAppMutation.mutate({
            id: app.id,
            input: {
                ...(category ? {category} : {}),
                description: values.description ?? '',
                name: values.name,
                portalDiscoverable: values.portalDiscoverable,
            },
        });
    }

    useEffect(() => {
        if (!appCategories || getFieldState('category').isDirty) {
            return;
        }

        setValue('category', getCategoryValue(app, appCategories));
    }, [app, appCategories, getFieldState, setValue]);

    useEffect(() => {
        if (!appTags || getFieldState('tags').isDirty) {
            return;
        }

        setValue('tags', getTagsValue(app, appTags));
    }, [app, appTags, getFieldState, setValue]);

    return (
        <Dialog
            onOpenChange={(nextOpen) => {
                if (nextOpen) {
                    reset(getFormValues(app, appCategories, appTags));

                    setIsOpen(true);

                    onOpenChange?.(true);
                } else {
                    closeDialog();
                }
            }}
            open={dialogOpen}
        >
            {triggerNode && <DialogTrigger asChild>{triggerNode}</DialogTrigger>}

            <DialogContent aria-describedby={undefined} size="md">
                <DialogMain>
                    <DialogHeader title={creating ? 'New App' : 'Edit App'} />

                    <Form {...form}>
                        <form className="flex min-h-0 flex-1 flex-col" onSubmit={handleSubmit(saveApp)}>
                            <DialogBody>
                                <fieldset className="space-y-4 border-0 p-0">
                                    <FormField
                                        control={control}
                                        name="name"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Name</FormLabel>

                                                <FormControl>
                                                    <Input {...field} />
                                                </FormControl>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />

                                    <FormField
                                        control={control}
                                        name="description"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Description</FormLabel>

                                                <FormControl>
                                                    <Textarea {...field} />
                                                </FormControl>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />

                                    {creating && (
                                        <FormField
                                            control={control}
                                            name="kind"
                                            render={({field}) => (
                                                <FormItem>
                                                    <FormLabel>Where it runs</FormLabel>

                                                    <RadioGroup onValueChange={field.onChange} value={field.value}>
                                                        {APP_KINDS.map((kind) => (
                                                            <div className="flex items-start gap-2" key={kind}>
                                                                <RadioGroupItem id={`appKind${kind}`} value={kind} />

                                                                <Label className="space-y-1" htmlFor={`appKind${kind}`}>
                                                                    <span className="block">
                                                                        {APP_KIND_LABELS[kind]}
                                                                    </span>

                                                                    <span className="block text-xs font-normal text-content-neutral-secondary">
                                                                        {APP_KIND_DESCRIPTIONS[kind]}
                                                                    </span>
                                                                </Label>
                                                            </div>
                                                        ))}
                                                    </RadioGroup>
                                                </FormItem>
                                            )}
                                        />
                                    )}

                                    <CategoryFormField
                                        categories={appCategories}
                                        categoriesLoading={appCategoriesLoading}
                                    />

                                    {!creating && <TagsFormField remainingTags={appTags || []} />}

                                    <FormField
                                        control={control}
                                        name="portalDiscoverable"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Show in App Portal</FormLabel>

                                                <FormControl>
                                                    <Switch
                                                        aria-label="Show in App Portal"
                                                        checked={field.value}
                                                        onCheckedChange={field.onChange}
                                                    />
                                                </FormControl>

                                                <FormDescription>
                                                    An app appears in the App Portal only when it is active and has an
                                                    instance you can open. An app that runs in ByteChef appears only
                                                    where it is deployed outside Development.
                                                </FormDescription>
                                            </FormItem>
                                        )}
                                    />

                                    {!creating && dialogOpen && (
                                        <AppIconField
                                            appId={app.id}
                                            disabled={saving}
                                            hasIcon={!!app.hasIcon}
                                            isShownInApp={app.kind !== AppKind.Standalone}
                                            onPendingFileChange={setPendingIconFile}
                                            onPreparingChange={setIconPreparing}
                                            onRemoveChange={setRemoveIcon}
                                            pendingFile={pendingIconFile}
                                            remove={removeIcon}
                                        />
                                    )}
                                </fieldset>

                                {iconSaving && (
                                    <p className="mt-4 text-sm text-content-neutral-secondary">Saving the icon...</p>
                                )}

                                {iconError && (
                                    <p className="mt-4 text-sm text-content-destructive" role="alert">
                                        {iconError}
                                    </p>
                                )}
                            </DialogBody>

                            <DialogFooter>
                                <DialogCancelButton label="Cancel" />

                                <Button
                                    disabled={iconPreparing || saving}
                                    label={creating ? 'Create' : 'Save'}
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

export default AppDialog;
