import Button from '@/components/Button/Button';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import formatWorkflowInputTestValue from '@/pages/platform/workflow-editor/components/workflow-inputs/utils/formatWorkflowInputTestValue';
import {WorkflowInput, WorkflowTestConfiguration} from '@/shared/middleware/platform/configuration';
import {EditIcon, Trash2Icon} from 'lucide-react';

interface WorkflowInputsTableProps {
    codeWorkflow?: boolean;
    internalOnlyVisible?: boolean;
    openDeleteDialog: (index: number) => void;
    openEditDialog: (index?: number) => void;
    workflowInputs: WorkflowInput[];
    workflowTestConfigurationInputs?: WorkflowTestConfiguration['inputs'];
}

const WorkflowInputsTable = ({
    codeWorkflow,
    internalOnlyVisible,
    openDeleteDialog,
    openEditDialog,
    workflowInputs,
    workflowTestConfigurationInputs,
}: WorkflowInputsTableProps) => (
    <Table className="table-fixed">
        <TableHeader>
            <TableRow className="border-b-border/50">
                <TableHead className={internalOnlyVisible ? 'w-[22%] truncate' : 'w-[25%] truncate'}>Name</TableHead>

                <TableHead className={internalOnlyVisible ? 'w-[18%] truncate' : 'w-[21%] truncate'}>Label</TableHead>

                <TableHead className="w-[10%] truncate">Type</TableHead>

                <TableHead className="w-[11%] truncate">Required</TableHead>

                {internalOnlyVisible && <TableHead className="w-[11%] truncate">Internal only</TableHead>}

                <TableHead className={internalOnlyVisible ? 'w-[14%] truncate' : 'w-[19%] truncate'}>
                    Test Value
                </TableHead>

                <TableHead className="w-[14%] truncate">Actions</TableHead>
            </TableRow>
        </TableHeader>

        <TableBody>
            {workflowInputs?.map((input, index) => {
                const inputType = input.componentReference ? 'component' : input.type;
                const testValue = formatWorkflowInputTestValue(workflowTestConfigurationInputs?.[input.name]);

                return (
                    <TableRow className="cursor-pointer border-b-border/50" key={`${input.name}-${index}`}>
                        <TableCell className="truncate" title={input.name}>
                            {input.name}
                        </TableCell>

                        <TableCell className="truncate" title={input.label}>
                            {input.label}
                        </TableCell>

                        <TableCell className="truncate" title={inputType}>
                            {inputType}
                        </TableCell>

                        <TableCell>{input.required === true ? 'true' : 'false'}</TableCell>

                        {internalOnlyVisible && <TableCell>{input.internalOnly === true ? 'true' : 'false'}</TableCell>}

                        <TableCell className="truncate" title={testValue}>
                            {testValue}
                        </TableCell>

                        <TableCell className="flex justify-end">
                            <Button
                                aria-label="Edit input"
                                icon={<EditIcon />}
                                onClick={() => openEditDialog(index)}
                                size="icon"
                                variant="ghost"
                            />

                            {!codeWorkflow && (
                                <Button
                                    aria-label="Delete input"
                                    icon={<Trash2Icon className="text-destructive" />}
                                    onClick={() => openDeleteDialog(index)}
                                    size="icon"
                                    variant="ghost"
                                />
                            )}
                        </TableCell>
                    </TableRow>
                );
            })}
        </TableBody>
    </Table>
);

export default WorkflowInputsTable;
