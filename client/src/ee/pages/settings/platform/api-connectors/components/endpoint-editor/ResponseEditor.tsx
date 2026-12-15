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
import {FormControl, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {PlusIcon, Trash2Icon} from 'lucide-react';

import {ResponseDefinitionI} from '../../types/api-connector-wizard.types';
import {getStatusCodeColor} from '../../utils/endpointEditor-utils';
import JsonSchemaFormField from './JsonSchemaFormField';
import useResponseEditor from './hooks/useResponseEditor';

interface ResponseEditorProps {
    onChange: (responses: ResponseDefinitionI[]) => void;
    responses: ResponseDefinitionI[];
}

const ResponseEditor = ({onChange, responses}: ResponseEditorProps) => {
    const {
        control,
        editingResponse,
        handleAddDialog,
        handleDialogOpen,
        handleEditDialog,
        handleRemoveResponse,
        handleSaveResponse,
        handleSubmit,
        isDialogOpen,
        responsesWithIds,
    } = useResponseEditor({onChange, responses});

    return (
        <div className="flex flex-col gap-2">
            <div className="flex items-center justify-between">
                <span className="text-sm font-medium">Responses</span>

                <Button
                    icon={<PlusIcon className="size-3" />}
                    onClick={handleAddDialog}
                    size="sm"
                    type="button"
                    variant="ghost"
                >
                    Add
                </Button>
            </div>

            {responsesWithIds.length === 0 ? (
                <p className="text-xs text-muted-foreground">No responses defined.</p>
            ) : (
                <ul className="divide-y rounded-md border text-sm">
                    {responsesWithIds.map((response) => (
                        <li
                            className="flex cursor-pointer items-center justify-between p-2 hover:bg-surface-neutral-primary-hover"
                            key={response.id}
                            onClick={() => handleEditDialog(response)}
                            onKeyDown={(event) => {
                                if (event.key === 'Enter' || event.key === ' ') {
                                    event.preventDefault();
                                    handleEditDialog(response);
                                }
                            }}
                            role="button"
                            tabIndex={0}
                        >
                            <div className="flex items-center gap-2">
                                <span
                                    className={`rounded px-1.5 py-0.5 text-xs font-medium ${getStatusCodeColor(response.statusCode)}`}
                                >
                                    {response.statusCode}
                                </span>

                                <span className="text-content-neutral-secondary">{response.description}</span>

                                {response.contentType && (
                                    <span className="text-xs text-content-neutral-tertiary">
                                        ({response.contentType})
                                    </span>
                                )}
                            </div>

                            <Button
                                aria-label="Remove response"
                                icon={<Trash2Icon className="size-3" />}
                                onClick={(event) => {
                                    event.stopPropagation();
                                    handleRemoveResponse(response.id);
                                }}
                                size="icon"
                                type="button"
                                variant="ghost"
                            />
                        </li>
                    ))}
                </ul>
            )}

            <Dialog onOpenChange={handleDialogOpen} open={isDialogOpen}>
                <DialogContent>
                    <DialogMain>
                        <form
                            className="flex min-h-0 flex-1 flex-col"
                            onSubmit={(event) => {
                                event.stopPropagation();

                                void handleSubmit(handleSaveResponse)(event);
                            }}
                        >
                            <DialogHeader title={`${editingResponse ? 'Edit' : 'Add'} Response`} />

                            <DialogBody>
                                <div className="grid grid-cols-2 gap-4">
                                    <FormField
                                        control={control}
                                        name="statusCode"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Status Code</FormLabel>

                                                <Select onValueChange={field.onChange} value={field.value}>
                                                    <FormControl>
                                                        <SelectTrigger>
                                                            <SelectValue />
                                                        </SelectTrigger>
                                                    </FormControl>

                                                    <SelectContent>
                                                        <SelectItem value="200">200 OK</SelectItem>

                                                        <SelectItem value="201">201 Created</SelectItem>

                                                        <SelectItem value="204">204 No Content</SelectItem>

                                                        <SelectItem value="400">400 Bad Request</SelectItem>

                                                        <SelectItem value="401">401 Unauthorized</SelectItem>

                                                        <SelectItem value="403">403 Forbidden</SelectItem>

                                                        <SelectItem value="404">404 Not Found</SelectItem>

                                                        <SelectItem value="500">500 Server Error</SelectItem>
                                                    </SelectContent>
                                                </Select>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />

                                    <FormField
                                        control={control}
                                        name="contentType"
                                        render={({field}) => (
                                            <FormItem>
                                                <FormLabel>Content Type</FormLabel>

                                                <Select onValueChange={field.onChange} value={field.value}>
                                                    <FormControl>
                                                        <SelectTrigger>
                                                            <SelectValue />
                                                        </SelectTrigger>
                                                    </FormControl>

                                                    <SelectContent>
                                                        <SelectItem value="application/json">
                                                            application/json
                                                        </SelectItem>

                                                        <SelectItem value="application/xml">application/xml</SelectItem>

                                                        <SelectItem value="text/plain">text/plain</SelectItem>

                                                        <SelectItem value="text/html">text/html</SelectItem>
                                                    </SelectContent>
                                                </Select>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />
                                </div>

                                <FormField
                                    control={control}
                                    name="description"
                                    render={({field}) => (
                                        <FormItem>
                                            <FormLabel>Description</FormLabel>

                                            <FormControl>
                                                <Input placeholder="Successful response" {...field} />
                                            </FormControl>

                                            <FormMessage />
                                        </FormItem>
                                    )}
                                    rules={{required: 'Description is required'}}
                                />

                                <JsonSchemaFormField control={control} label="JSON Schema (optional)" name="schema" />
                            </DialogBody>

                            <DialogFooter>
                                <DialogCancelButton />

                                <Button type="submit">{editingResponse ? 'Update' : 'Add'}</Button>
                            </DialogFooter>
                        </form>
                    </DialogMain>
                </DialogContent>
            </Dialog>
        </div>
    );
};

export default ResponseEditor;
