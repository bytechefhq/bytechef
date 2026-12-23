import {FieldType, PRODUCTION_ENVIRONMENT, toEnvironmentName} from '@/shared/constants';
import {ApprovalForm} from '@/shared/middleware/platform/workflow/execution';
import {useResumeJobMutation} from '@/shared/mutations/platform/resumeJobs.mutations';
import {isApprovalPauseDelayed, useGetApprovalFormQuery} from '@/shared/queries/platform/approvalForms.queries';
import {encodeApprovalFiles, omitApprovalFiles} from '@/shared/util/approval-form-files';
import {useEffect, useMemo, useState} from 'react';
import {useForm} from 'react-hook-form';

interface ApprovalFormInputI {
    fieldName?: string;
    fieldType?: number;
}

export const toSubmittedValues = (
    inputs: ApprovalFormInputI[] | undefined,
    values: Record<string, unknown>
): Record<string, unknown> => {
    const submittedValues = {...values};

    (inputs || []).forEach((input) => {
        const {fieldName, fieldType} = input;

        if (!fieldName || fieldType !== FieldType.NUMBER_INPUT) {
            return;
        }

        const value = submittedValues[fieldName];

        if (typeof value !== 'string') {
            return;
        }

        const trimmedValue = value.trim();

        if (trimmedValue === '') {
            delete submittedValues[fieldName];

            return;
        }

        const numberValue = Number(trimmedValue);

        if (!Number.isNaN(numberValue)) {
            submittedValues[fieldName] = numberValue;
        }
    });

    return submittedValues;
};

interface UseApprovalFormOptionsI {
    approvalForm?: ApprovalForm;

    onSubmitted?: (approved: boolean) => void;

    submitOverride?: (data: Record<string, unknown>, approved: boolean) => Promise<void>;
}

export default function useApprovalForm(id: string | undefined, options?: UseApprovalFormOptionsI) {
    const [approved, setApproved] = useState<boolean | null>(null);
    const [encodingFiles, setEncodingFiles] = useState(false);
    const [fileError, setFileError] = useState<string | null>(null);
    const [overrideError, setOverrideError] = useState<string | null>(null);
    const [overrideSubmitted, setOverrideSubmitted] = useState(false);
    const [overrideSubmitting, setOverrideSubmitting] = useState(false);

    const {
        data: fetchedDefinition,
        error,
        failureCount,
        failureReason,
        isLoading: loading,
    } = useGetApprovalFormQuery(id ?? '', options?.approvalForm ? false : undefined);

    const resumeJobMutation = useResumeJobMutation();

    const form = useForm<Record<string, unknown>>({
        defaultValues: {},
        mode: 'onSubmit',
    });

    const definition = options?.approvalForm ?? fetchedDefinition;

    const uiDefinition = useMemo(() => {
        if (!definition) {
            return null;
        }

        const {environmentId, formDescription, formTitle, inputs} = definition;

        return {
            description: formDescription || '',
            environmentId: environmentId ?? null,
            environmentName: environmentId == null ? null : toEnvironmentName(environmentId ?? PRODUCTION_ENVIRONMENT),
            inputs: inputs || [],
            title: formTitle || 'Approval Request',
        };
    }, [definition]);

    const handleSubmit = async (values: Record<string, unknown>, approveValue: boolean) => {
        if (!id) {
            return;
        }

        const formValues = toSubmittedValues(definition?.inputs, values);

        let submittedValues: Record<string, unknown>;

        setFileError(null);
        setEncodingFiles(true);

        try {
            submittedValues = approveValue ? await encodeApprovalFiles(formValues) : omitApprovalFiles(formValues);
        } catch (encodeError) {
            setFileError(encodeError instanceof Error ? encodeError.message : 'Failed to read the file.');

            return;
        } finally {
            setEncodingFiles(false);
        }

        if (options?.submitOverride) {
            setOverrideSubmitting(true);
            setOverrideError(null);

            try {
                await options.submitOverride(submittedValues, approveValue);

                setApproved(approveValue);
                setOverrideSubmitted(true);

                options?.onSubmitted?.(approveValue);
            } catch (submitError) {
                setOverrideError(submitError instanceof Error ? submitError.message : 'Failed to submit the approval.');
            } finally {
                setOverrideSubmitting(false);
            }

            return;
        }

        try {
            await resumeJobMutation.mutateAsync({approved: approveValue, data: submittedValues, id});

            setApproved(approveValue);

            options?.onSubmitted?.(approveValue);
        } catch {
            // error surfaced via resumeJobMutation.error
        }
    };

    useEffect(() => {
        if (definition?.inputs) {
            const defaultValues: Record<string, unknown> = {};

            definition.inputs.forEach((input) => {
                if (input.fieldType === FieldType.CUSTOM_HTML || !input.fieldName) {
                    return;
                }

                if (input.defaultValue !== undefined) {
                    if (input.fieldType === FieldType.CHECKBOX) {
                        defaultValues[input.fieldName] = !!input.defaultValue;
                    } else {
                        defaultValues[input.fieldName] = input.defaultValue;
                    }
                }
            });

            form.reset(defaultValues);
        }
    }, [definition, form]);

    return {
        approved,
        definition,
        error,
        form,
        handleSubmit,
        loading,
        pauseDelayed: loading && isApprovalPauseDelayed(failureCount, failureReason),
        submitError:
            fileError ?? (options?.submitOverride ? overrideError : (resumeJobMutation.error?.message ?? null)),
        submitted: options?.submitOverride ? overrideSubmitted : resumeJobMutation.isSuccess,
        submitting: encodingFiles || (options?.submitOverride ? overrideSubmitting : resumeJobMutation.isPending),
        uiDefinition,
    };
}
