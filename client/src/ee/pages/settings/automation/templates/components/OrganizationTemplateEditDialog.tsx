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
import LoadingIcon from '@/components/LoadingIcon';
import {OrganizationTemplateRowType} from '@/ee/pages/settings/automation/templates/hooks/useOrganizationTemplates';
import OrganizationTemplateDetailsFields from '@/ee/shared/components/organization-templates/OrganizationTemplateDetailsFields';
import {refreshOrganizationTemplateQueries} from '@/ee/shared/components/organization-templates/organizationTemplateUtils';
import {useOrganizationTemplateDetails} from '@/ee/shared/components/organization-templates/useOrganizationTemplateDetails';
import {useUpdateOrganizationTemplateMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

interface OrganizationTemplateEditDialogProps {
    onClose: () => void;
    organizationTemplate: OrganizationTemplateRowType;
}

const OrganizationTemplateEditDialog = ({onClose, organizationTemplate}: OrganizationTemplateEditDialogProps) => {
    const {categoryOptions, details, handleDetailsChange, hasUnsavedDetails, isDetailsValid, isNameTooLong} =
        useOrganizationTemplateDetails({defaultName: organizationTemplate.name, organizationTemplate});

    const queryClient = useQueryClient();

    const updateMutation = useUpdateOrganizationTemplateMutation({
        onError: (_error, {uuid}) => refreshOrganizationTemplateQueries(queryClient, uuid),
        onSuccess: async (_data, {uuid}) => {
            await refreshOrganizationTemplateQueries(queryClient, uuid);

            onClose();
        },
    });

    const handleSaveClick = () => updateMutation.mutate({...details, uuid: organizationTemplate.uuid});

    return (
        <Dialog onOpenChange={(open) => !open && !updateMutation.isPending && onClose()} open>
            <DialogContent size="md">
                <DialogMain>
                    <DialogHeader showCloseButton={!updateMutation.isPending} title="Edit template details" />

                    <DialogBody>
                        <OrganizationTemplateDetailsFields
                            categoryOptions={categoryOptions}
                            details={details}
                            disabled={updateMutation.isPending}
                            isNameTooLong={isNameTooLong}
                            onChange={handleDetailsChange}
                        />
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton disabled={updateMutation.isPending} />

                        <Button
                            disabled={!hasUnsavedDetails || !isDetailsValid || updateMutation.isPending}
                            icon={updateMutation.isPending ? <LoadingIcon /> : undefined}
                            label="Save"
                            onClick={handleSaveClick}
                        />
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default OrganizationTemplateEditDialog;
