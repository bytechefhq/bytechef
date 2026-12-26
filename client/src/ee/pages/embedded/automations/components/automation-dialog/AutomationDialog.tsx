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
import {Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {Switch} from '@/components/ui/switch';
import {Textarea} from '@/components/ui/textarea';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useForm} from 'react-hook-form';

export interface AutomationFormValuesI {
    description: string;
    label: string;
    multipleCopiesAllowed: boolean;
    permissionExpression: string;
    referencesAllowed: boolean;
}

interface AutomationDialogProps {
    onClose: () => void;
    onSubmit: (values: AutomationFormValuesI) => void;
    showMultipleCopiesAllowed?: boolean;
    showReferencesAllowed?: boolean;
    workflow?: {
        description?: string | null;
        label?: string | null;
        multipleCopiesAllowed?: boolean | null;
        permissionExpression?: string | null;
        referencesAllowed?: boolean | null;
    };
}

const AutomationDialog = ({
    onClose,
    onSubmit,
    showMultipleCopiesAllowed = false,
    showReferencesAllowed = false,
    workflow,
}: AutomationDialogProps) => {
    const canManageSettings = useHasEmbeddedScope('INTEGRATION_SETTINGS', UNION_ENVIRONMENT_ID);

    const isEditMode = workflow !== undefined;

    const form = useForm<AutomationFormValuesI>({
        defaultValues: {
            description: workflow?.description ?? '',
            label: workflow?.label ?? '',
            multipleCopiesAllowed: workflow?.multipleCopiesAllowed ?? false,
            permissionExpression: workflow?.permissionExpression ?? '',
            referencesAllowed: workflow?.referencesAllowed ?? true,
        },
    });

    const {control, handleSubmit} = form;

    const saveWorkflow = (formValues: AutomationFormValuesI) => {
        onSubmit(formValues);
    };

    return (
        <Dialog
            onOpenChange={(open) => {
                if (!open) {
                    onClose();
                }
            }}
            open
        >
            <DialogContent aria-label="Workflow Dialog" onInteractOutside={(event) => event.preventDefault()}>
                <DialogMain>
                    <Form {...form}>
                        <form className="flex min-h-0 flex-1 flex-col" onSubmit={handleSubmit(saveWorkflow)}>
                            <DialogHeader
                                description={
                                    isEditMode
                                        ? "Update the workflow's label and description."
                                        : 'Create a new workflow by filling out the form below.'
                                }
                                title={isEditMode ? 'Edit Workflow' : 'Create Workflow'}
                            />

                            <DialogBody>
                                <FormField
                                    control={control}
                                    name="label"
                                    render={({field}) => (
                                        <FormItem>
                                            <FormLabel>Label</FormLabel>

                                            <FormControl>
                                                <Input {...field} />
                                            </FormControl>

                                            <FormMessage />
                                        </FormItem>
                                    )}
                                    rules={{required: true}}
                                />

                                <FormField
                                    control={control}
                                    name="description"
                                    render={({field}) => (
                                        <FormItem>
                                            <FormLabel>Description</FormLabel>

                                            <FormControl>
                                                <Textarea rows={5} {...field} />
                                            </FormControl>

                                            <FormMessage />
                                        </FormItem>
                                    )}
                                />

                                {canManageSettings && (
                                    <FormField
                                        control={control}
                                        name="permissionExpression"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Permission Expression</FormLabel>

                                                <FormControl>
                                                    <Textarea
                                                        placeholder="e.g. metadata['tier'] == 'gold'"
                                                        rows={3}
                                                        {...field}
                                                    />
                                                </FormControl>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />
                                )}

                                {canManageSettings && showMultipleCopiesAllowed && (
                                    <FormField
                                        control={control}
                                        name="multipleCopiesAllowed"
                                        render={({field}) => (
                                            <FormItem className="flex items-center justify-between gap-4">
                                                <div className="space-y-1">
                                                    <FormLabel>Users can make more than one copy</FormLabel>

                                                    <FormDescription>
                                                        Each copy is a separate workflow the user owns.
                                                    </FormDescription>
                                                </div>

                                                <FormControl>
                                                    <Switch checked={field.value} onCheckedChange={field.onChange} />
                                                </FormControl>
                                            </FormItem>
                                        )}
                                    />
                                )}

                                {canManageSettings && showReferencesAllowed && (
                                    <FormField
                                        control={control}
                                        name="referencesAllowed"
                                        render={({field}) => (
                                            <FormItem className="flex items-center justify-between gap-4">
                                                <div className="space-y-1">
                                                    <FormLabel>Users can add it as a reference</FormLabel>

                                                    <FormDescription>
                                                        A reference follows the template and can be offered to AI
                                                        agents. Turn this off to let users only copy it.
                                                    </FormDescription>
                                                </div>

                                                <FormControl>
                                                    <Switch checked={field.value} onCheckedChange={field.onChange} />
                                                </FormControl>
                                            </FormItem>
                                        )}
                                    />
                                )}
                            </DialogBody>

                            <DialogFooter>
                                <DialogCancelButton />

                                <Button label="Save" type="submit" />
                            </DialogFooter>
                        </form>
                    </Form>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AutomationDialog;
