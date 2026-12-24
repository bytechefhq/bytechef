import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import LoadingIcon from '@/components/LoadingIcon';
import {
    APPROVAL_CHANNELS,
    SlackChannelElementI,
} from '@/pages/platform/workflow-editor/components/properties/hooks/useSlackChannelElement';
import {isExpressionText} from '@/pages/platform/workflow-editor/components/properties/respondentRows';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import {useGetClusterElementNodeOptionsQuery} from '@/shared/queries/platform/workflowNodeOptions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {KeyboardEvent, useId, useMemo, useState} from 'react';

const MAX_VISIBLE_USERS = 20;
const MIN_SEARCH_LENGTH = 2;
const RESPONDENT_SEARCH = 'respondentSearch';

interface RespondentIdInputProps {
    describedBy?: string;
    inputId: string;
    invalid: boolean;
    onChange: (id: string) => void;
    onConfirm: () => void;
    onPick: (id: string, name: string) => void;
    placeholder: string;
    slackChannel?: SlackChannelElementI;
    unconfirmed: boolean;
    value: string;
}

const RespondentIdInput = ({
    describedBy,
    inputId,
    invalid,
    onChange,
    onConfirm,
    onPick,
    placeholder,
    slackChannel,
    unconfirmed,
    value,
}: RespondentIdInputProps) => {
    const [searching, setSearching] = useState(false);

    const resultsId = useId();

    const workflowId = useWorkflowDataStore((state) => state.workflow.id);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const typedText = value.trim();

    const searchActive = !!slackChannel && searching && !isExpressionText(typedText);
    const resultsVisible = searchActive && typedText.length >= MIN_SEARCH_LENGTH;
    const confirmVisible = searchActive && unconfirmed;
    const panelVisible = resultsVisible || confirmVisible;

    const {
        data: users,
        isError,
        isFetching,
    } = useGetClusterElementNodeOptionsQuery(
        {
            loadDependencyValueKey: String(currentEnvironmentId),
            request: {
                clusterElementType: APPROVAL_CHANNELS,
                clusterElementWorkflowNodeName: slackChannel?.clusterElementWorkflowNodeName ?? '',
                environmentId: currentEnvironmentId,
                id: workflowId ?? '',
                propertyName: RESPONDENT_SEARCH,
                workflowNodeName: slackChannel?.workflowNodeName ?? '',
            },
        },
        resultsVisible && !!workflowId,
        {retry: false}
    );

    const matchingUsers = useMemo(() => {
        const lowerCaseText = typedText.toLowerCase();

        return (users ?? [])
            .map((user) => ({id: String(user.value), name: user.label || String(user.value)}))
            .filter(
                ({id, name}) => id.toLowerCase().includes(lowerCaseText) || name.toLowerCase().includes(lowerCaseText)
            );
    }, [typedText, users]);

    const loading = isFetching && !users;
    const failed = isError && !isFetching && !users;

    const description =
        [describedBy, resultsVisible && resultsId].filter((descriptionId) => !!descriptionId).join(' ') || undefined;

    const stopSearching = () => setSearching(false);

    const handleChange = (nextValue: string) => {
        setSearching(true);

        onChange(nextValue);
    };

    const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        if (event.key === 'Escape' && panelVisible) {
            event.stopPropagation();

            stopSearching();
        }
    };

    return (
        <div
            className="flex min-w-0 flex-col gap-1"
            onBlur={(event) => {
                if (!event.currentTarget.contains(event.relatedTarget)) {
                    stopSearching();
                }
            }}
            onKeyDown={handleKeyDown}
        >
            <Input
                aria-describedby={description}
                aria-invalid={invalid}
                autoComplete="off"
                id={inputId}
                onChange={(event) => handleChange(event.target.value)}
                onFocus={() => unconfirmed && setSearching(true)}
                placeholder={placeholder}
                value={value}
            />

            {panelVisible && (
                <div
                    className="rounded-md border border-stroke-neutral-secondary p-1 text-sm"
                    onMouseDown={(event) => event.preventDefault()}
                >
                    {resultsVisible && (
                        <div aria-live="polite" className="px-2 text-xs text-muted-foreground" id={resultsId}>
                            {loading && (
                                <span className="flex items-center py-1">
                                    <LoadingIcon className="ml-0" />
                                    Searching Slack...
                                </span>
                            )}

                            {failed && (
                                <p className="py-1 text-content-destructive-primary">
                                    Slack people could not be loaded. Enter the user ID instead.
                                </p>
                            )}

                            {!loading && !failed && matchingUsers.length === 0 && (
                                <p className="py-1">No Slack person matches.</p>
                            )}

                            {matchingUsers.length > 0 && (
                                <p className="sr-only">{`Slack people found: ${matchingUsers.length}`}</p>
                            )}
                        </div>
                    )}

                    {resultsVisible && matchingUsers.length > 0 && (
                        <ul aria-label="Slack people" className="max-h-48 overflow-y-auto">
                            {matchingUsers.slice(0, MAX_VISIBLE_USERS).map(({id, name}) => (
                                <li key={id}>
                                    <Button
                                        className="w-full justify-between gap-2 font-normal"
                                        onClick={() => {
                                            stopSearching();

                                            onPick(id, name);
                                        }}
                                        size="sm"
                                        type="button"
                                        variant="ghost"
                                    >
                                        <span className="truncate">{name}</span>

                                        <span className="text-xs text-muted-foreground">{id}</span>
                                    </Button>
                                </li>
                            ))}
                        </ul>
                    )}

                    {resultsVisible && matchingUsers.length > MAX_VISIBLE_USERS && (
                        <p className="px-2 py-1 text-xs text-muted-foreground">Keep typing to see more people.</p>
                    )}

                    {confirmVisible && (
                        <Button
                            className="w-full justify-start font-normal"
                            label={`Use "${typedText}" as the ID`}
                            onClick={() => {
                                stopSearching();

                                onConfirm();
                            }}
                            size="sm"
                            type="button"
                            variant="ghost"
                        />
                    )}
                </div>
            )}
        </div>
    );
};

export default RespondentIdInput;
