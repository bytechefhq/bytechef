import Button from '@/components/Button/Button';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {ArrowDownIcon, ArrowUpIcon, PlusIcon, Trash2Icon} from 'lucide-react';

import useIdentityProviderGroupRolesSection from './hooks/useIdentityProviderGroupRolesSection';

interface LinkSelectProps {
    label: string;
    onValueChange: (value: string) => void;
    options: {label: string; value: string}[];
    placeholder: string;
    value: string;
}

const LinkSelect = ({label, onValueChange, options, placeholder, value}: LinkSelectProps) => (
    <Select onValueChange={onValueChange} value={value}>
        <SelectTrigger aria-label={label} className="min-w-0 flex-1">
            <SelectValue placeholder={placeholder} />
        </SelectTrigger>

        <SelectContent>
            {options.map((option) => (
                <SelectItem key={option.value} value={option.value}>
                    {option.label}
                </SelectItem>
            ))}
        </SelectContent>
    </Select>
);

interface IdentityProviderGroupRolesSectionProps {
    identityProviderId: string;
}

const IdentityProviderGroupRolesSection = ({identityProviderId}: IdentityProviderGroupRolesSectionProps) => {
    const {
        error,
        groupOptions,
        handleAddClick,
        handleLinkChange,
        handleMoveClick,
        handleRemoveClick,
        handleSaveClick,
        hasDuplicates,
        isLoadError,
        isLoading,
        links,
        roleOptions,
        saveDisabled,
        workspaceOptions,
    } = useIdentityProviderGroupRolesSection(identityProviderId);

    const isReady = !isLoading && !isLoadError;
    const hasGroups = groupOptions.length > 0;

    return (
        <fieldset className="min-w-0 space-y-4 border-0 p-0">
            <legend className="text-sm font-semibold">Group roles</legend>

            <p className="text-xs text-muted-foreground">
                Give the members of a group a role in a workspace. A member of several linked groups gets the role of
                the first one in the list. Roles given by hand stay as they are.
            </p>

            {isLoading && <p className="text-xs text-muted-foreground">Loading group roles...</p>}

            {!isLoading && isLoadError && (
                <p className="text-sm text-destructive" role="alert">
                    The group roles could not be loaded. Close this dialog and open it again.
                </p>
            )}

            {isReady && !hasGroups && (
                <p className="text-xs text-muted-foreground">
                    No groups yet. Groups appear here after your identity provider sends them with SCIM.
                </p>
            )}

            {isReady && hasGroups && (
                <>
                    {links.length > 0 && (
                        <ol className="space-y-2">
                            {links.map((link, index) => (
                                <li className="space-y-2 rounded-md border p-2" key={link.key}>
                                    <div className="flex items-center gap-1">
                                        <LinkSelect
                                            label={`Group ${index + 1}`}
                                            onValueChange={(value) => handleLinkChange(link.key, 'scimGroupId', value)}
                                            options={groupOptions}
                                            placeholder="Group"
                                            value={link.scimGroupId}
                                        />

                                        <Button
                                            aria-label={`Move link ${index + 1} up`}
                                            disabled={index === 0}
                                            icon={<ArrowUpIcon />}
                                            onClick={() => handleMoveClick(index, -1)}
                                            size="icon"
                                            type="button"
                                            variant="ghost"
                                        />

                                        <Button
                                            aria-label={`Move link ${index + 1} down`}
                                            disabled={index === links.length - 1}
                                            icon={<ArrowDownIcon />}
                                            onClick={() => handleMoveClick(index, 1)}
                                            size="icon"
                                            type="button"
                                            variant="ghost"
                                        />

                                        <Button
                                            aria-label={`Remove link ${index + 1}`}
                                            icon={<Trash2Icon />}
                                            onClick={() => handleRemoveClick(link.key)}
                                            size="icon"
                                            type="button"
                                            variant="ghost"
                                        />
                                    </div>

                                    <div className="flex gap-2">
                                        <LinkSelect
                                            label={`Workspace ${index + 1}`}
                                            onValueChange={(value) => handleLinkChange(link.key, 'workspaceId', value)}
                                            options={workspaceOptions}
                                            placeholder="Workspace"
                                            value={link.workspaceId}
                                        />

                                        <LinkSelect
                                            label={`Role ${index + 1}`}
                                            onValueChange={(value) => handleLinkChange(link.key, 'roleValue', value)}
                                            options={roleOptions}
                                            placeholder="Role"
                                            value={link.roleValue}
                                        />
                                    </div>
                                </li>
                            ))}
                        </ol>
                    )}

                    {hasDuplicates && (
                        <p className="text-xs text-destructive">A group can be linked to a workspace only once.</p>
                    )}

                    {error && (
                        <p className="text-sm text-destructive" role="alert">
                            {error}
                        </p>
                    )}

                    <div className="flex gap-2">
                        <Button
                            icon={<PlusIcon />}
                            label="Add link"
                            onClick={handleAddClick}
                            type="button"
                            variant="outline"
                        />

                        <Button
                            disabled={saveDisabled}
                            label="Save group roles"
                            onClick={handleSaveClick}
                            type="button"
                            variant="outline"
                        />
                    </div>
                </>
            )}
        </fieldset>
    );
};

export default IdentityProviderGroupRolesSection;
