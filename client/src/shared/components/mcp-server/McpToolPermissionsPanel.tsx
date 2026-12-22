import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Checkbox} from '@/components/ui/checkbox';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {Skeleton} from '@/components/ui/skeleton';
import {ChevronDownIcon, SearchIcon} from 'lucide-react';
import {type ReactNode, useId, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {
    MCP_TOOL_PERMISSION_LABELS,
    type McpClientToolI,
    type McpToolGroupType,
    type McpToolParametersType,
    type McpToolPermissionType,
    convertToMcpToolPermissions,
    getMcpToolGroupExceptions,
    getMcpToolGroupPermission,
    getMcpToolPermission,
    getStringArray,
    hasOutdatedReadOnlyTools,
    isMcpPermissionsMode,
    setMcpToolGroupPermission,
    setMcpToolPermission,
    withKnownReadOnlyTools,
} from './utils/mcpToolPermissions';

export interface McpToolPermissionsPanelProps {
    askAvailable: boolean;
    error?: string;
    gated?: boolean;
    loading?: boolean;
    notice?: ReactNode;
    onChange: (parameters: McpToolParametersType) => void;
    parameters: McpToolParametersType;
    tools?: McpClientToolI[];
}

const GROUPS: {label: string; type: McpToolGroupType}[] = [
    {label: 'Read-only tools', type: 'readOnly'},
    {label: 'Write and delete tools', type: 'write'},
];

const PERMISSIONS: McpToolPermissionType[] = ['allow', 'ask', 'block'];

const getToolLabel = (tool: McpClientToolI) => tool.title || tool.name;

const matchesSearchText = (tool: McpClientToolI, searchText: string) =>
    [tool.name, tool.title, tool.description].some((text) =>
        text?.toLowerCase().includes(searchText.trim().toLowerCase())
    );

const McpToolPermissionsPanel = ({
    askAvailable,
    error,
    gated = false,
    loading = false,
    notice,
    onChange,
    parameters,
    tools,
}: McpToolPermissionsPanelProps) => {
    const [openGroups, setOpenGroups] = useState<Record<McpToolGroupType, boolean>>({readOnly: false, write: true});
    const [pendingGroupChange, setPendingGroupChange] = useState<{
        group: McpToolGroupType;
        permission: McpToolPermissionType;
    } | null>(null);
    const [searchText, setSearchText] = useState('');

    const handleGroupChange = (group: McpToolGroupType, permission: McpToolPermissionType) => {
        if (getMcpToolGroupExceptions(parameters, group, tools).length) {
            setPendingGroupChange({group, permission});

            return;
        }

        onChange(setMcpToolGroupPermission(parameters, group, permission, tools));
    };

    const listStatus = (
        <>
            {loading && (
                <div aria-label="Loading tools" className="space-y-2" role="status">
                    <Skeleton className="h-9 w-full" />

                    <Skeleton className="h-9 w-full" />
                </div>
            )}

            {error && <p className="text-sm text-muted-foreground">{error}</p>}
        </>
    );

    if (!isMcpPermissionsMode(parameters)) {
        return (
            <fieldset className="space-y-4 border-0 p-0">
                <McpToolFilterFields onChange={onChange} parameters={parameters} tools={tools} />

                {listStatus}

                <Button
                    label="Set permissions per tool"
                    onClick={() => onChange(convertToMcpToolPermissions(parameters, gated, tools))}
                    size="sm"
                    type="button"
                    variant="outline"
                />
            </fieldset>
        );
    }

    return (
        <fieldset className="space-y-4 border-0 p-0">
            <div className="flex items-center justify-between gap-4">
                <span className="text-sm font-medium">Tool permissions</span>

                {!!tools?.length && (
                    <div className="relative w-48">
                        <SearchIcon
                            aria-hidden="true"
                            className="pointer-events-none absolute top-1/2 left-2 size-4 -translate-y-1/2 text-content-neutral-secondary"
                        />

                        <Input
                            aria-label="Search tools"
                            className="h-8 pl-8"
                            onChange={(event) => setSearchText(event.target.value)}
                            onKeyDown={(event) => {
                                if (event.key === 'Enter') {
                                    event.preventDefault();
                                }
                            }}
                            placeholder="Search"
                            type="search"
                            value={searchText}
                        />
                    </div>
                )}
            </div>

            {notice}

            {tools && hasOutdatedReadOnlyTools(parameters, tools) && (
                <div className="flex items-center justify-between gap-4 text-sm text-muted-foreground">
                    <span>
                        Some read-only tools still follow the Write and delete permission, because the server listed
                        them as read-only after these permissions were saved.
                    </span>

                    <Button
                        label="Update groups"
                        onClick={() => onChange(withKnownReadOnlyTools(parameters, tools))}
                        size="sm"
                        type="button"
                        variant="outline"
                    />
                </div>
            )}

            {GROUPS.map(({label, type}) => {
                const groupTools = tools?.filter((tool) => tool.readOnly === (type === 'readOnly'));
                const visibleTools = groupTools?.filter((tool) => matchesSearchText(tool, searchText)) ?? [];

                return (
                    <Collapsible
                        aria-label={label}
                        key={type}
                        onOpenChange={(open) => setOpenGroups((groups) => ({...groups, [type]: open}))}
                        open={openGroups[type] || !!searchText.trim()}
                        role="group"
                    >
                        <div className="flex items-center justify-between gap-4">
                            <CollapsibleTrigger
                                className="group flex min-w-0 items-center gap-2 text-sm font-medium"
                                disabled={!groupTools?.length}
                            >
                                <ChevronDownIcon
                                    className={twMerge(
                                        'size-4 shrink-0 transition-transform group-data-[state=closed]:-rotate-90',
                                        !groupTools?.length && 'invisible'
                                    )}
                                />

                                <span>{label}</span>

                                {groupTools && (
                                    <Badge
                                        label={String(groupTools.length)}
                                        styleType="secondary-filled"
                                        weight="regular"
                                    />
                                )}
                            </CollapsibleTrigger>

                            <McpToolPermissionSelect
                                askAvailable={askAvailable}
                                label={label}
                                onChange={(permission) => handleGroupChange(type, permission)}
                                permission={getMcpToolGroupPermission(parameters, type)}
                            />
                        </div>

                        {tools && (
                            <CollapsibleContent>
                                <ul className="mt-2 space-y-2 pl-6">
                                    {visibleTools.map((tool) => (
                                        <li className="flex items-center justify-between gap-4" key={tool.name}>
                                            <div className="min-w-0">
                                                <p className="truncate text-sm" title={tool.name}>
                                                    {getToolLabel(tool)}
                                                </p>

                                                {tool.description && (
                                                    <p
                                                        className="truncate text-xs text-muted-foreground"
                                                        title={tool.description}
                                                    >
                                                        {tool.description}
                                                    </p>
                                                )}
                                            </div>

                                            <McpToolPermissionSelect
                                                askAvailable={askAvailable}
                                                label={getToolLabel(tool)}
                                                onChange={(permission) =>
                                                    onChange(setMcpToolPermission(parameters, tool, permission, tools))
                                                }
                                                permission={getMcpToolPermission(parameters, tool)}
                                            />
                                        </li>
                                    ))}
                                </ul>
                            </CollapsibleContent>
                        )}
                    </Collapsible>
                );
            })}

            {listStatus}

            <AlertDialog
                confirmButtonVariant="default"
                confirmLabel="Change permission"
                description="The permissions you set for single tools in this group will be removed."
                onCancel={() => setPendingGroupChange(null)}
                onConfirm={() => {
                    if (pendingGroupChange) {
                        onChange(
                            setMcpToolGroupPermission(
                                parameters,
                                pendingGroupChange.group,
                                pendingGroupChange.permission,
                                tools
                            )
                        );
                    }

                    setPendingGroupChange(null);
                }}
                open={!!pendingGroupChange}
                title="Change the permission of the whole group?"
            />
        </fieldset>
    );
};

export default McpToolPermissionsPanel;

interface McpToolPermissionSelectProps {
    askAvailable: boolean;
    label: string;
    onChange: (permission: McpToolPermissionType) => void;
    permission: McpToolPermissionType;
}

const McpToolPermissionSelect = ({askAvailable, label, onChange, permission}: McpToolPermissionSelectProps) => (
    <Select
        onValueChange={(value) => {
            if (value && value !== permission) {
                onChange(value as McpToolPermissionType);
            }
        }}
        value={permission}
    >
        <SelectTrigger aria-label={label} className="w-32 shrink-0">
            <SelectValue />
        </SelectTrigger>

        <SelectContent>
            {PERMISSIONS.filter((value) => askAvailable || value !== 'ask' || permission === 'ask').map((value) => (
                <SelectItem disabled={value === 'ask' && !askAvailable} key={value} value={value}>
                    {MCP_TOOL_PERMISSION_LABELS[value]}
                </SelectItem>
            ))}
        </SelectContent>
    </Select>
);

interface McpToolFilterFieldsProps {
    onChange: (parameters: McpToolParametersType) => void;
    parameters: McpToolParametersType;
    tools?: McpClientToolI[];
}

const McpToolFilterFields = ({onChange, parameters, tools}: McpToolFilterFieldsProps) => {
    const id = useId();

    const filterType =
        parameters.toolFilterType === 'include' || parameters.toolFilterType === 'exclude'
            ? parameters.toolFilterType
            : 'all';

    const toolsParameterName = filterType === 'include' ? 'toolsToInclude' : 'toolsToExclude';

    const selectedNames = getStringArray(parameters[toolsParameterName]);

    const listedNames = new Set(tools?.map((tool) => tool.name));

    const options = [
        ...(tools ?? []).map((tool) => ({label: getToolLabel(tool), name: tool.name})),
        ...selectedNames.filter((name) => !listedNames.has(name)).map((name) => ({label: name, name})),
    ];

    return (
        <>
            <div className="space-y-2">
                <span className="text-sm font-medium">Tools</span>

                <Select
                    onValueChange={(value) => {
                        if (value && value !== filterType) {
                            onChange({...parameters, toolFilterType: value});
                        }
                    }}
                    value={filterType}
                >
                    <SelectTrigger aria-label="Tools" className="w-full">
                        <SelectValue />
                    </SelectTrigger>

                    <SelectContent>
                        <SelectItem value="all">All</SelectItem>

                        <SelectItem value="include">Include</SelectItem>

                        <SelectItem value="exclude">Exclude</SelectItem>
                    </SelectContent>
                </Select>
            </div>

            {filterType !== 'all' && (
                <ul className="space-y-2">
                    {options.map(({label, name}) => (
                        <li className="flex items-center gap-2" key={name}>
                            <Checkbox
                                checked={selectedNames.includes(name)}
                                id={`${id}-${name}`}
                                onCheckedChange={(checked) =>
                                    onChange({
                                        ...parameters,
                                        [toolsParameterName]: checked
                                            ? [...selectedNames, name]
                                            : selectedNames.filter((selectedName) => selectedName !== name),
                                    })
                                }
                            />

                            <label className="text-sm" htmlFor={`${id}-${name}`}>
                                {label}
                            </label>
                        </li>
                    ))}
                </ul>
            )}
        </>
    );
};
