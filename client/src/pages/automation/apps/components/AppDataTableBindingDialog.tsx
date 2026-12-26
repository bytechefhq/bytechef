import Button from '@/components/Button/Button';
import ComboBox from '@/components/ComboBox/ComboBox';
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
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Checkbox} from '@/components/ui/checkbox';
import {Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {Label} from '@/components/ui/label';
import {
    APP_DATA_TABLE_OPERATIONS,
    APP_DATA_TABLE_OPERATION_LABELS,
    APP_SERVER_SET_VALUE_TYPE_LABELS,
} from '@/pages/automation/apps/constants';
import {
    AppDataTableOperation,
    AppServerSetValueInput,
    AppServerSetValueType,
    ColumnType,
    useAppDataTablesQuery,
    useBindAppDataTableMutation,
    useDataTablesQuery,
} from '@/shared/middleware/graphql';
import {zodResolver} from '@hookform/resolvers/zod';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon, Trash2Icon} from 'lucide-react';
import {ReactNode, useMemo, useState} from 'react';
import {useFieldArray, useForm, useWatch} from 'react-hook-form';
import {z} from 'zod';

const NO_OWNER_COLUMN = '-';

const OWNER_COLUMN_TYPES: string[] = [ColumnType.Number, ColumnType.String];

const formSchema = z
    .object({
        dataTableId: z.string().min(1, 'Data table is required'),
        key: z
            .string()
            .regex(
                /^[a-z][a-z0-9_-]{0,63}$/,
                'Table key must start with a lowercase letter and contain only lowercase letters, digits, hyphens and underscores (max 64 characters)'
            ),
        operations: z.array(z.enum(AppDataTableOperation)).min(1, 'Select at least one operation.'),
        ownerColumn: z.string(),
        serverSetValues: z.array(
            z.object({
                column: z.string().min(1, 'Column is required'),
                type: z.enum(AppServerSetValueType),
                value: z.string(),
            })
        ),
        writableColumns: z.array(z.string()),
    })
    .superRefine((values, context) => {
        if (values.writableColumns.includes(values.ownerColumn)) {
            context.addIssue({
                code: 'custom',
                message: 'The owner column cannot be writable.',
                path: ['writableColumns'],
            });
        }

        values.serverSetValues.forEach((serverSetValue, index) => {
            const columnPath = ['serverSetValues', index, 'column'];

            if (values.writableColumns.includes(serverSetValue.column)) {
                context.addIssue({
                    code: 'custom',
                    message: 'A writable column cannot have a server-set value.',
                    path: columnPath,
                });
            } else if (serverSetValue.column === values.ownerColumn) {
                context.addIssue({
                    code: 'custom',
                    message: 'The owner column cannot have a server-set value.',
                    path: columnPath,
                });
            } else if (
                values.serverSetValues
                    .slice(0, index)
                    .some((previousServerSetValue) => previousServerSetValue.column === serverSetValue.column)
            ) {
                context.addIssue({
                    code: 'custom',
                    message: 'A column can have one server-set value.',
                    path: columnPath,
                });
            }

            if (serverSetValue.type === AppServerSetValueType.Constant && !serverSetValue.value) {
                context.addIssue({
                    code: 'custom',
                    message: 'Value is required',
                    path: ['serverSetValues', index, 'value'],
                });
            }
        });
    });

type AppDataTableBindingFormType = z.infer<typeof formSchema>;

const EMPTY_BINDING: AppDataTableBindingFormType = {
    dataTableId: '',
    key: '',
    operations: [],
    ownerColumn: NO_OWNER_COLUMN,
    serverSetValues: [],
    writableColumns: [],
};

interface CheckboxItemI {
    label: string;
    value: string;
}

interface CheckboxListProps {
    idPrefix: string;
    items: CheckboxItemI[];
    onChange: (values: string[]) => void;
    selectedValues: string[];
}

const CheckboxList = ({idPrefix, items, onChange, selectedValues}: CheckboxListProps) => (
    <div className="grid grid-cols-2 gap-2">
        {items.map((item) => (
            <div className="flex items-center gap-2" key={item.value}>
                <Checkbox
                    checked={selectedValues.includes(item.value)}
                    id={`${idPrefix}-${item.value}`}
                    onCheckedChange={(checked) =>
                        onChange(
                            checked
                                ? [...selectedValues, item.value]
                                : selectedValues.filter((selectedValue) => selectedValue !== item.value)
                        )
                    }
                />

                <Label htmlFor={`${idPrefix}-${item.value}`}>{item.label}</Label>
            </div>
        ))}
    </div>
);

interface AppDataTableBindingDialogProps {
    appInstanceId: string;
    environmentId: string;
    triggerNode?: ReactNode;
    workspaceId: string;
}

const AppDataTableBindingDialog = ({
    appInstanceId,
    environmentId,
    triggerNode,
    workspaceId,
}: AppDataTableBindingDialogProps) => {
    const [isOpen, setIsOpen] = useState(false);

    const queryClient = useQueryClient();

    const form = useForm<AppDataTableBindingFormType>({
        defaultValues: EMPTY_BINDING,
        resolver: zodResolver(formSchema),
    });

    const {control, handleSubmit, reset, setValue} = form;

    const {append, fields, remove} = useFieldArray({control, name: 'serverSetValues'});

    const enteredKey = useWatch({control, name: 'key'});
    const selectedDataTableId = useWatch({control, name: 'dataTableId'});
    const serverSetValues = useWatch({control, name: 'serverSetValues'});

    const {data: appDataTablesData} = useAppDataTablesQuery({appInstanceId}, {enabled: isOpen});

    const {data: dataTablesData} = useDataTablesQuery({environmentId, workspaceId}, {enabled: isOpen});

    const bindAppDataTableMutation = useBindAppDataTableMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['appDataTables']});

            closeDialog();
        },
    });

    const keyAlreadyBound = (appDataTablesData?.appDataTables ?? []).some(
        (appDataTable) => appDataTable.key === enteredKey
    );

    const bindableDataTables = useMemo(
        () =>
            (dataTablesData?.dataTables ?? []).filter(
                (dataTable) => !dataTable.columns.some((column) => column.type === ColumnType.Link)
            ),
        [dataTablesData?.dataTables]
    );

    const dataTableItems = useMemo(
        () => bindableDataTables.map((dataTable) => ({label: dataTable.baseName, value: dataTable.id})),
        [bindableDataTables]
    );

    const columnNames = useMemo(
        () =>
            bindableDataTables
                .find((dataTable) => dataTable.id === selectedDataTableId)
                ?.columns.map((column) => column.name) ?? [],
        [bindableDataTables, selectedDataTableId]
    );

    const ownerColumnNames = useMemo(
        () =>
            bindableDataTables
                .find((dataTable) => dataTable.id === selectedDataTableId)
                ?.columns.filter((column) => OWNER_COLUMN_TYPES.includes(column.type))
                .map((column) => column.name) ?? [],
        [bindableDataTables, selectedDataTableId]
    );

    const columnItems = useMemo(
        () => columnNames.map((columnName) => ({label: columnName, value: columnName})),
        [columnNames]
    );

    function closeDialog() {
        reset(EMPTY_BINDING);

        setIsOpen(false);
    }

    function saveBinding(values: AppDataTableBindingFormType) {
        const serverSetValueInputs: AppServerSetValueInput[] = values.serverSetValues.map((serverSetValue) =>
            serverSetValue.type === AppServerSetValueType.Constant
                ? {column: serverSetValue.column, type: serverSetValue.type, value: serverSetValue.value}
                : {column: serverSetValue.column, type: serverSetValue.type}
        );

        bindAppDataTableMutation.mutate({
            appInstanceId,
            input: {
                dataTableId: values.dataTableId,
                key: values.key,
                operations: APP_DATA_TABLE_OPERATIONS.filter((operation) => values.operations.includes(operation)),
                ownerColumn: values.ownerColumn === NO_OWNER_COLUMN ? null : values.ownerColumn,
                serverSetValues: serverSetValueInputs,
                writableColumns: columnNames.filter((columnName) => values.writableColumns.includes(columnName)),
            },
        });
    }

    return (
        <Dialog
            onOpenChange={(nextOpen) => {
                if (nextOpen) {
                    setIsOpen(true);
                } else {
                    closeDialog();
                }
            }}
            open={isOpen}
        >
            {triggerNode && <DialogTrigger asChild>{triggerNode}</DialogTrigger>}

            <DialogContent aria-describedby={undefined} size="md">
                <DialogMain>
                    <DialogHeader title="Bind Data Table" />

                    <Form {...form}>
                        <form className="flex min-h-0 flex-1 flex-col" onSubmit={handleSubmit(saveBinding)}>
                            <DialogBody>
                                <fieldset className="space-y-4 border-0 p-0">
                                    <FormField
                                        control={control}
                                        name="key"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Table key</FormLabel>

                                                <FormControl>
                                                    <Input placeholder="requests" {...field} />
                                                </FormControl>

                                                {keyAlreadyBound && (
                                                    <FormDescription>
                                                        A binding with this key exists. Binding again replaces the
                                                        current binding.
                                                    </FormDescription>
                                                )}

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />

                                    <FormField
                                        control={control}
                                        name="dataTableId"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Data table</FormLabel>

                                                <FormControl>
                                                    <ComboBox
                                                        aria-label="Data table"
                                                        emptyMessage="No data table without link columns exists in this instance's workspace and environment."
                                                        items={dataTableItems}
                                                        onChange={(item) => {
                                                            field.onChange(item?.value ?? '');

                                                            setValue('ownerColumn', NO_OWNER_COLUMN);
                                                            setValue('serverSetValues', []);
                                                            setValue('writableColumns', []);
                                                        }}
                                                        value={field.value}
                                                    />
                                                </FormControl>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />

                                    <FormField
                                        control={control}
                                        name="operations"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Operations</FormLabel>

                                                <CheckboxList
                                                    idPrefix="data-table-operation"
                                                    items={APP_DATA_TABLE_OPERATIONS.map((operation) => ({
                                                        label: APP_DATA_TABLE_OPERATION_LABELS[operation],
                                                        value: operation,
                                                    }))}
                                                    onChange={field.onChange}
                                                    selectedValues={field.value}
                                                />

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />

                                    {selectedDataTableId && (
                                        <>
                                            <FormField
                                                control={control}
                                                name="ownerColumn"
                                                render={({field}) => (
                                                    <FormItem>
                                                        <FormLabel>Owner column</FormLabel>

                                                        <Select onValueChange={field.onChange} value={field.value}>
                                                            <FormControl>
                                                                <SelectTrigger>
                                                                    <SelectValue />
                                                                </SelectTrigger>
                                                            </FormControl>

                                                            <SelectContent>
                                                                <SelectItem value={NO_OWNER_COLUMN}>None</SelectItem>

                                                                {ownerColumnNames.map((columnName) => (
                                                                    <SelectItem key={columnName} value={columnName}>
                                                                        {columnName}
                                                                    </SelectItem>
                                                                ))}
                                                            </SelectContent>
                                                        </Select>

                                                        <p className="text-xs text-content-neutral-secondary">
                                                            ByteChef fills it with the user id of the person calling and
                                                            limits every call to their own rows.
                                                        </p>

                                                        <FormMessage />
                                                    </FormItem>
                                                )}
                                            />

                                            <FormField
                                                control={control}
                                                name="writableColumns"
                                                render={({field}) => (
                                                    <FormItem>
                                                        <FormLabel>Writable columns</FormLabel>

                                                        <CheckboxList
                                                            idPrefix="data-table-writable-column"
                                                            items={columnItems}
                                                            onChange={field.onChange}
                                                            selectedValues={field.value}
                                                        />

                                                        <FormMessage />
                                                    </FormItem>
                                                )}
                                            />

                                            <fieldset className="space-y-2 border-0 p-0">
                                                <legend className="text-sm font-medium">Server-set values</legend>

                                                {fields.map((serverSetValueField, index) => (
                                                    <div
                                                        className="flex items-start gap-2"
                                                        key={serverSetValueField.id}
                                                    >
                                                        <FormField
                                                            control={control}
                                                            name={`serverSetValues.${index}.column`}
                                                            render={({field}) => (
                                                                <FormItem className="flex-1">
                                                                    <Select
                                                                        onValueChange={field.onChange}
                                                                        value={field.value}
                                                                    >
                                                                        <FormControl>
                                                                            <SelectTrigger
                                                                                aria-label={`Column of server-set value ${index + 1}`}
                                                                            >
                                                                                <SelectValue placeholder="Column" />
                                                                            </SelectTrigger>
                                                                        </FormControl>

                                                                        <SelectContent>
                                                                            {columnNames.map((columnName) => (
                                                                                <SelectItem
                                                                                    key={columnName}
                                                                                    value={columnName}
                                                                                >
                                                                                    {columnName}
                                                                                </SelectItem>
                                                                            ))}
                                                                        </SelectContent>
                                                                    </Select>

                                                                    <FormMessage />
                                                                </FormItem>
                                                            )}
                                                        />

                                                        <FormField
                                                            control={control}
                                                            name={`serverSetValues.${index}.type`}
                                                            render={({field}) => (
                                                                <FormItem className="flex-1">
                                                                    <Select
                                                                        onValueChange={field.onChange}
                                                                        value={field.value}
                                                                    >
                                                                        <FormControl>
                                                                            <SelectTrigger
                                                                                aria-label={`Type of server-set value ${index + 1}`}
                                                                            >
                                                                                <SelectValue />
                                                                            </SelectTrigger>
                                                                        </FormControl>

                                                                        <SelectContent>
                                                                            {Object.values(AppServerSetValueType).map(
                                                                                (serverSetValueType) => (
                                                                                    <SelectItem
                                                                                        key={serverSetValueType}
                                                                                        value={serverSetValueType}
                                                                                    >
                                                                                        {
                                                                                            APP_SERVER_SET_VALUE_TYPE_LABELS[
                                                                                                serverSetValueType
                                                                                            ]
                                                                                        }
                                                                                    </SelectItem>
                                                                                )
                                                                            )}
                                                                        </SelectContent>
                                                                    </Select>

                                                                    <FormMessage />
                                                                </FormItem>
                                                            )}
                                                        />

                                                        {serverSetValues[index]?.type ===
                                                            AppServerSetValueType.Constant && (
                                                            <FormField
                                                                control={control}
                                                                name={`serverSetValues.${index}.value`}
                                                                render={({field}) => (
                                                                    <FormItem className="flex-1">
                                                                        <FormControl>
                                                                            <Input
                                                                                aria-label={`Value of server-set value ${index + 1}`}
                                                                                placeholder="Value"
                                                                                {...field}
                                                                            />
                                                                        </FormControl>

                                                                        <FormMessage />
                                                                    </FormItem>
                                                                )}
                                                            />
                                                        )}

                                                        <Button
                                                            aria-label={`Remove server-set value ${index + 1}`}
                                                            icon={<Trash2Icon />}
                                                            onClick={() => remove(index)}
                                                            type="button"
                                                            variant="ghost"
                                                        />
                                                    </div>
                                                ))}

                                                <Button
                                                    icon={<PlusIcon />}
                                                    label="Add Server-set Value"
                                                    onClick={() =>
                                                        append({
                                                            column: '',
                                                            type: AppServerSetValueType.Constant,
                                                            value: '',
                                                        })
                                                    }
                                                    type="button"
                                                    variant="outline"
                                                />
                                            </fieldset>
                                        </>
                                    )}
                                </fieldset>
                            </DialogBody>

                            <DialogFooter>
                                <DialogCancelButton />

                                <Button disabled={bindAppDataTableMutation.isPending} label="Bind" type="submit" />
                            </DialogFooter>
                        </form>
                    </Form>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AppDataTableBindingDialog;
