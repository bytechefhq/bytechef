import {
    useComponentRuleSettingsQuery,
    useResetComponentRuleSettingsMutation,
    useUpdateComponentRuleSettingsMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useState} from 'react';

export const MAX_APPROVAL_EXPIRES_IN_HOURS = 2160;

interface UseComponentRuleSettingsFormProps {
    onSuccess?: () => void;
    workspaceId: string | null;
}

const parseApprovalExpiresInHours = (value: string): number | undefined => {
    if (!/^\d+$/.test(value.trim())) {
        return undefined;
    }

    const approvalExpiresInHours = Number(value);

    if (approvalExpiresInHours < 1 || approvalExpiresInHours > MAX_APPROVAL_EXPIRES_IN_HOURS) {
        return undefined;
    }

    return approvalExpiresInHours;
};

const useComponentRuleSettingsForm = ({onSuccess, workspaceId}: UseComponentRuleSettingsFormProps) => {
    const [approvalExpiresInHoursValue, setApprovalExpiresInHoursValue] = useState('');
    const [observeMode, setObserveMode] = useState(false);

    const queryClient = useQueryClient();

    const {data: componentRuleSettingsData} = useComponentRuleSettingsQuery({workspaceId});

    const handleSuccess = () => {
        void queryClient.invalidateQueries({queryKey: ['ComponentRuleSettings']});

        onSuccess?.();
    };

    const resetComponentRuleSettingsMutation = useResetComponentRuleSettingsMutation({onSuccess: handleSuccess});
    const updateComponentRuleSettingsMutation = useUpdateComponentRuleSettingsMutation({onSuccess: handleSuccess});

    const componentRuleSettings = componentRuleSettingsData?.componentRuleSettings;

    const savedApprovalExpiresInHoursValue = componentRuleSettings
        ? String(componentRuleSettings.approvalExpiresInHours)
        : '';
    const savedObserveMode = componentRuleSettings?.observeMode ?? false;

    const approvalExpiresInHours = parseApprovalExpiresInHours(approvalExpiresInHoursValue);

    const changed =
        componentRuleSettings !== undefined &&
        (approvalExpiresInHoursValue !== savedApprovalExpiresInHoursValue || observeMode !== savedObserveMode);

    const pending = resetComponentRuleSettingsMutation.isPending || updateComponentRuleSettingsMutation.isPending;

    const handleCancel = () => {
        setApprovalExpiresInHoursValue(savedApprovalExpiresInHoursValue);
        setObserveMode(savedObserveMode);
    };

    const handleReset = () => {
        if (workspaceId !== null) {
            resetComponentRuleSettingsMutation.mutate({workspaceId});
        }
    };

    const handleSave = () => {
        if (approvalExpiresInHours !== undefined) {
            updateComponentRuleSettingsMutation.mutate({approvalExpiresInHours, observeMode, workspaceId});
        }
    };

    useEffect(() => {
        setApprovalExpiresInHoursValue(savedApprovalExpiresInHoursValue);
        setObserveMode(savedObserveMode);
    }, [savedApprovalExpiresInHoursValue, savedObserveMode]);

    return {
        approvalExpiresInHoursValue,
        approvalExpiryInvalid: componentRuleSettings !== undefined && approvalExpiresInHours === undefined,
        changed,
        handleCancel,
        handleReset,
        handleSave,
        inherited: componentRuleSettings?.inherited ?? false,
        loaded: componentRuleSettings !== undefined,
        observeMode,
        pending,
        saveDisabled: !changed || approvalExpiresInHours === undefined || pending,
        setApprovalExpiresInHoursValue,
        setObserveMode,
    };
};

export default useComponentRuleSettingsForm;
