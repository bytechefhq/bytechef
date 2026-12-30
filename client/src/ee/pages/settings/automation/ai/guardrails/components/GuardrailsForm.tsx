import Switch from '@/components/Switch/Switch';
import {Button} from '@/components/ui/button';
import {Label} from '@/components/ui/label';
import {RadioGroup, RadioGroupItem} from '@/components/ui/radio-group';
import {Textarea} from '@/components/ui/textarea';
import {
    WorkspaceGuardrailsBlockingMode,
    WorkspaceGuardrailsSettingsQuery,
    useUpdateWorkspaceGuardrailsSettingsMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';
import {toast} from 'sonner';

export const MAX_BLOCKED_TERM_LENGTH = 200;
export const MAX_BLOCKED_TERMS = 200;

type SwitchNameType = 'redactPii' | 'redactSecrets' | 'scanResponses';

interface GuardrailsFormValuesI {
    blockedTermsText: string;
    blockingMode: WorkspaceGuardrailsBlockingMode;
    redactPii: boolean;
    redactSecrets: boolean;
    scanResponses: boolean;
}

const SWITCHES: {description: string; label: string; name: SwitchNameType}[] = [
    {
        description:
            'Email addresses, phone numbers, card numbers and other personal data are replaced before a prompt leaves ByteChef. Tools still get the real values.',
        label: 'Hide personal data',
        name: 'redactPii',
    },
    {
        description: 'API keys, tokens and private keys are replaced before a prompt leaves ByteChef.',
        label: 'Hide secrets',
        name: 'redactSecrets',
    },
    {
        description:
            'Personal data and secrets that the model itself adds to its reply are replaced too. Streamed replies appear with a short delay.',
        label: 'Check replies',
        name: 'scanResponses',
    },
];

const BLOCKING_MODES: {description: string; label: string; value: WorkspaceGuardrailsBlockingMode}[] = [
    {
        description: 'The agent step or the chat turn fails and nothing is sent to the model.',
        label: 'Stop the run',
        value: WorkspaceGuardrailsBlockingMode.Block,
    },
    {
        description: 'The term is replaced with [BLOCKED] and the run continues.',
        label: 'Hide the term and continue',
        value: WorkspaceGuardrailsBlockingMode.RedactAndContinue,
    },
];

const toBlockedTerms = (blockedTermsText: string) => [
    ...new Set(
        blockedTermsText
            .split('\n')
            .map((blockedTerm) => blockedTerm.trim())
            .filter((blockedTerm) => blockedTerm.length > 0)
    ),
];

const toFormValues = (
    settings: WorkspaceGuardrailsSettingsQuery['workspaceGuardrailsSettings']
): GuardrailsFormValuesI => ({
    blockedTermsText: (settings?.blockedTerms ?? []).join('\n'),
    blockingMode: settings?.blockingMode ?? WorkspaceGuardrailsBlockingMode.Block,
    redactPii: settings?.redactPii ?? false,
    redactSecrets: settings?.redactSecrets ?? false,
    scanResponses: settings?.scanResponses ?? false,
});

const toSettings = ({blockedTermsText, ...values}: GuardrailsFormValuesI) => ({
    ...values,
    blockedTerms: toBlockedTerms(blockedTermsText),
});

interface GuardrailsFormProps {
    savedSettings: WorkspaceGuardrailsSettingsQuery['workspaceGuardrailsSettings'];
    workspaceId: string;
}

const GuardrailsForm = ({savedSettings, workspaceId}: GuardrailsFormProps) => {
    const [values, setValues] = useState(() => toFormValues(savedSettings));

    const queryClient = useQueryClient();

    const updateWorkspaceGuardrailsSettingsMutation = useUpdateWorkspaceGuardrailsSettingsMutation({
        onSuccess: async () => {
            await queryClient.invalidateQueries({queryKey: ['WorkspaceGuardrailsSettings']});

            toast.success('Guardrails saved');
        },
    });

    const savedValues = toFormValues(savedSettings);
    const settings = toSettings(values);

    const changed = JSON.stringify(settings) !== JSON.stringify(toSettings(savedValues));
    const pending = updateWorkspaceGuardrailsSettingsMutation.isPending;
    const termTooLong = settings.blockedTerms.some((blockedTerm) => blockedTerm.length > MAX_BLOCKED_TERM_LENGTH);
    const tooManyTerms = settings.blockedTerms.length > MAX_BLOCKED_TERMS;

    const blockedTermsInvalid = termTooLong || tooManyTerms;

    const handleSave = () => {
        updateWorkspaceGuardrailsSettingsMutation.mutate({input: {...settings, workspaceId}});
    };

    return (
        <div className="flex w-full flex-1 flex-col gap-6 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
            <p className="text-sm text-content-neutral-secondary">
                These checks cover the AI Agent steps, the AI Hub chats and the Copilot of this workspace. They do not
                cover workflows of connected users. Chats and run logs in ByteChef still show the real values.
            </p>

            {SWITCHES.map(({description, label, name}) => (
                <div className="flex items-start justify-between gap-6" key={name}>
                    <div className="flex flex-col gap-1">
                        <Label htmlFor={`guardrails-${name}`}>{label}</Label>

                        <p className="text-sm text-content-neutral-secondary">{description}</p>
                    </div>

                    <Switch
                        aria-label={label}
                        checked={values[name]}
                        className="flex-none"
                        disabled={pending}
                        id={`guardrails-${name}`}
                        onCheckedChange={(checked) =>
                            setValues((currentValues) => ({...currentValues, [name]: checked}))
                        }
                    />
                </div>
            ))}

            <div className="flex flex-col gap-2">
                <Label htmlFor="guardrails-blocked-terms">Blocked terms</Label>

                <p className="text-sm text-content-neutral-secondary" id="guardrails-blocked-terms-description">
                    Words or phrases that must not appear in a user&apos;s message, one per line. Upper and lower case
                    are treated the same.
                </p>

                <Textarea
                    aria-describedby="guardrails-blocked-terms-description guardrails-blocked-terms-error"
                    aria-invalid={blockedTermsInvalid}
                    className="min-h-32"
                    disabled={pending}
                    id="guardrails-blocked-terms"
                    onChange={(event) => {
                        const blockedTermsText = event.target.value;

                        setValues((currentValues) => ({...currentValues, blockedTermsText}));
                    }}
                    value={values.blockedTermsText}
                />

                {blockedTermsInvalid && (
                    <span className="text-sm text-content-destructive-primary" id="guardrails-blocked-terms-error">
                        {tooManyTerms
                            ? `Enter at most ${MAX_BLOCKED_TERMS} terms.`
                            : `A term can have at most ${MAX_BLOCKED_TERM_LENGTH} characters.`}
                    </span>
                )}
            </div>

            {settings.blockedTerms.length > 0 && (
                <div className="flex flex-col gap-2">
                    <Label id="guardrails-blocking-mode">When a message contains a blocked term</Label>

                    <RadioGroup
                        aria-labelledby="guardrails-blocking-mode"
                        disabled={pending}
                        onValueChange={(value) =>
                            setValues((currentValues) => ({
                                ...currentValues,
                                blockingMode: value as WorkspaceGuardrailsBlockingMode,
                            }))
                        }
                        value={values.blockingMode}
                    >
                        {BLOCKING_MODES.map(({description, label, value}) => (
                            <div className="flex items-start gap-2" key={value}>
                                <RadioGroupItem aria-label={label} id={`guardrails-${value}`} value={value} />

                                <div className="flex flex-col gap-1">
                                    <Label htmlFor={`guardrails-${value}`}>{label}</Label>

                                    <p className="text-sm text-content-neutral-secondary">{description}</p>
                                </div>
                            </div>
                        ))}
                    </RadioGroup>
                </div>
            )}

            <div className="flex justify-end gap-2">
                <Button
                    disabled={!changed || pending}
                    onClick={() => setValues(savedValues)}
                    size="sm"
                    variant="outline"
                >
                    Cancel
                </Button>

                <Button disabled={!changed || pending || blockedTermsInvalid} onClick={handleSave} size="sm">
                    Save
                </Button>
            </div>
        </div>
    );
};

export default GuardrailsForm;
