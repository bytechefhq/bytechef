import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger} from '@/components/ui/dropdown-menu';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import {useVariablesProvider} from '@/ee/shared/components/variables/providers/variablesProvider';
import {useVariablesStore} from '@/ee/shared/components/variables/stores/useVariablesStore';
import {Variable} from '@/shared/middleware/graphql';
import {coreTableFeatures} from '@/shared/util/table-features';
import {createColumnHelper, flexRender, useTable} from '@tanstack/react-table';
import {useCopyToClipboard} from '@uidotdev/usehooks';
import {CopyIcon, EllipsisVerticalIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const VALUE_TRUNCATE_LENGTH = 60;

const columnHelper = createColumnHelper<typeof coreTableFeatures, Variable>();

const toReference = (name: string) => `\${vars.${name}}`;

const NameCell = ({name}: {name: string}) => <span className="font-mono">{name}</span>;

const ValueCell = ({value}: {value: string}) => {
    if (value.length <= VALUE_TRUNCATE_LENGTH) {
        return <span>{value}</span>;
    }

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <span>{`${value.slice(0, VALUE_TRUNCATE_LENGTH)}…`}</span>
            </TooltipTrigger>

            <TooltipContent>{value}</TooltipContent>
        </Tooltip>
    );
};

const ReferenceCell = ({name}: {name: string}) => {
    /* eslint-disable @typescript-eslint/no-unused-vars */
    const [_, copyToClipboard] = useCopyToClipboard();

    const reference = toReference(name);

    return (
        <div className="flex items-center gap-1">
            <code>{reference}</code>

            <Button
                aria-label="Copy reference"
                icon={<CopyIcon className="size-4 text-content-neutral-tertiary" />}
                onClick={() => copyToClipboard(reference)}
                size="icon"
                variant="ghost"
            />
        </div>
    );
};

const formatLastModifiedDate = (lastModifiedDate?: string | null) =>
    lastModifiedDate
        ? `${new Date(lastModifiedDate).toLocaleDateString()} ${new Date(lastModifiedDate).toLocaleTimeString()}`
        : '';

const ActionsCell = ({variable}: {variable: Variable}) => {
    const {setCurrentVariable, setShowDeleteDialog, setShowEditDialog} = useVariablesStore(
        useShallow((state) => ({
            setCurrentVariable: state.setCurrentVariable,
            setShowDeleteDialog: state.setShowDeleteDialog,
            setShowEditDialog: state.setShowEditDialog,
        }))
    );

    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button
                    aria-label="Variable actions"
                    icon={<EllipsisVerticalIcon className="size-4" />}
                    size="icon"
                    variant="ghost"
                />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                <DropdownMenuItem
                    onClick={() => {
                        setCurrentVariable(variable);
                        setShowEditDialog(true);
                    }}
                >
                    Edit
                </DropdownMenuItem>

                <DropdownMenuItem
                    onClick={() => {
                        setCurrentVariable(variable);
                        setShowDeleteDialog(true);
                    }}
                    variant="destructive"
                >
                    Delete
                </DropdownMenuItem>
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

const baseColumns = columnHelper.columns([
    columnHelper.accessor('name', {
        cell: (info) => <NameCell name={info.getValue()} />,
        header: 'Name',
    }),
    columnHelper.accessor('value', {
        cell: (info) => <ValueCell value={info.getValue()} />,
        header: 'Value',
    }),
    columnHelper.display({
        cell: (info) => <ReferenceCell name={info.row.original.name} />,
        header: 'Reference',
        id: 'reference',
    }),
    columnHelper.accessor('lastModifiedDate', {
        cell: (info) => formatLastModifiedDate(info.getValue()),
        header: 'Last modified',
    }),
]);

const manageableColumns = columnHelper.columns([
    ...baseColumns,
    columnHelper.display({
        cell: (info) => <ActionsCell variable={info.row.original} />,
        header: '',
        id: 'actions',
    }),
]);

interface VariableTableProps {
    variables: Variable[];
}

const VariableTable = ({variables}: VariableTableProps) => {
    const {canManage} = useVariablesProvider();

    const columns = canManage ? manageableColumns : baseColumns;

    const reactTable = useTable({
        columns,
        data: variables,
        features: coreTableFeatures,
    });

    const headerGroups = reactTable.getHeaderGroups();
    const rows = reactTable.getRowModel().rows;

    return (
        <div className="w-full space-y-4 px-4 text-sm 3xl:mx-auto 3xl:w-4/5">
            <Table>
                <TableHeader>
                    {headerGroups.map((headerGroup) => (
                        <TableRow className="border-b-border/50" key={headerGroup.id}>
                            {headerGroup.headers.map((header) => (
                                <TableHead
                                    className="sticky top-0 z-10 bg-surface-neutral-primary p-3 text-left text-xs font-medium tracking-wide text-content-neutral-secondary uppercase"
                                    key={header.id}
                                >
                                    {!header.isPlaceholder &&
                                        flexRender(header.column.columnDef.header, header.getContext())}
                                </TableHead>
                            ))}
                        </TableRow>
                    ))}
                </TableHeader>

                <TableBody>
                    {rows.map((row) => (
                        <TableRow className="border-b-border/50" key={row.id}>
                            {row.getAllCells().map((cell) => (
                                <TableCell
                                    className={twMerge(
                                        'whitespace-nowrap',
                                        cell.id.endsWith('actions') && 'flex justify-end',
                                        cell.id.endsWith('name') && 'truncate xl:min-w-80'
                                    )}
                                    key={cell.id}
                                >
                                    {flexRender(cell.column.columnDef.cell, cell.getContext())}
                                </TableCell>
                            ))}
                        </TableRow>
                    ))}
                </TableBody>
            </Table>
        </div>
    );
};

export default VariableTable;
