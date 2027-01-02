import {Input} from '@/components/Input/Input';
import {MultiSelect} from '@/components/MultiSelect/MultiSelect';
import RequiredMark from '@/components/RequiredMark';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {
    MAX_ORGANIZATION_TEMPLATE_NAME_LENGTH,
    OrganizationTemplateDetailsI,
} from '@/ee/shared/components/organization-templates/useOrganizationTemplateDetails';
import {useId} from 'react';

interface OrganizationTemplateDetailsFieldsProps {
    categoryOptions: {label: string; value: string}[];
    details: OrganizationTemplateDetailsI;
    disabled: boolean;
    isNameTooLong: boolean;
    onChange: (changedDetails: Partial<OrganizationTemplateDetailsI>) => void;
}

const OrganizationTemplateDetailsFields = ({
    categoryOptions,
    details,
    disabled,
    isNameTooLong,
    onChange,
}: OrganizationTemplateDetailsFieldsProps) => {
    const id = useId();

    const categoriesId = `${id}-categories`;
    const descriptionId = `${id}-description`;
    const nameErrorId = `${id}-name-error`;
    const nameId = `${id}-name`;

    return (
        <fieldset className="space-y-4 border-0" disabled={disabled}>
            <div className="space-y-2">
                <Label className="gap-0" htmlFor={nameId}>
                    Name
                    <RequiredMark />
                </Label>

                <Input
                    aria-describedby={isNameTooLong ? nameErrorId : undefined}
                    aria-invalid={isNameTooLong}
                    id={nameId}
                    onChange={(event) => onChange({name: event.target.value})}
                    value={details.name}
                />

                {isNameTooLong && (
                    <p className="text-sm text-content-destructive" id={nameErrorId}>
                        {`Name must not be longer than ${MAX_ORGANIZATION_TEMPLATE_NAME_LENGTH} characters`}
                    </p>
                )}
            </div>

            <div className="space-y-2">
                <Label className="gap-0" htmlFor={descriptionId}>
                    Description
                    <RequiredMark />
                </Label>

                <Textarea
                    className="min-h-[80px] text-sm"
                    id={descriptionId}
                    onChange={(event) => onChange({description: event.target.value})}
                    placeholder="Describe what this template does..."
                    value={details.description}
                />
            </div>

            <div className="space-y-2">
                <Label htmlFor={categoriesId}>Categories</Label>

                <MultiSelect
                    id={categoriesId}
                    modalPopover
                    onValueChange={(categories) => onChange({categories})}
                    options={categoryOptions}
                    placeholder="Select categories"
                    value={details.categories}
                />
            </div>
        </fieldset>
    );
};

export default OrganizationTemplateDetailsFields;
