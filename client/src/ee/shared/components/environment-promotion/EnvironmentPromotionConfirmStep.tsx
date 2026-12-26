import {Checkbox} from '@/components/ui/checkbox';
import {PromotionChangeKind} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

import {EnvironmentPromotionPreviewType} from './hooks/useEnvironmentPromotionDialog';

const APP_ASSET_TYPE = 'App';

const isAppWarning = (warning: string) =>
    warning.startsWith('App "') || warning.startsWith('The version or the one it replaces has apps');

export interface EnvironmentPromotionConfirmStepProps {
    destructiveChangeCount: number;
    isDestructiveAcknowledged: boolean;
    onDestructiveAcknowledgedChange: (value: boolean) => void;
    preview: EnvironmentPromotionPreviewType;
    targetLabel: string;
}

const EnvironmentPromotionConfirmStep = ({
    destructiveChangeCount,
    isDestructiveAcknowledged,
    onDestructiveAcknowledgedChange,
    preview,
    targetLabel,
}: EnvironmentPromotionConfirmStepProps) => {
    const changeCounts = useMemo(() => {
        const countByKind = (kind: PromotionChangeKind) =>
            preview.changes.filter((change) => change.kind === kind).length;

        return [
            {kind: PromotionChangeKind.Create, label: `${countByKind(PromotionChangeKind.Create)} to create`},
            {kind: PromotionChangeKind.Update, label: `${countByKind(PromotionChangeKind.Update)} to update`},
            {kind: PromotionChangeKind.Delete, label: `${countByKind(PromotionChangeKind.Delete)} to delete`},
        ];
    }, [preview]);

    const appChanges = useMemo(
        () =>
            preview.changes
                .filter((change) => change.assetType === APP_ASSET_TYPE)
                .map((change) => ({
                    details: (change.detail || '').split('. ').filter(Boolean),
                    key: change.key,
                    name: change.name,
                })),
        [preview]
    );

    const appWarnings = useMemo(() => (preview.warnings ?? []).filter(isAppWarning), [preview]);

    const willCreateTarget = preview.existingTargetId == null;

    return (
        <div className="space-y-4">
            <p className="text-sm">
                {willCreateTarget
                    ? `Promoting creates a new counterpart in ${targetLabel}.`
                    : `Promoting updates ${preview.existingTargetName} in ${targetLabel}.`}
            </p>

            <ul className="space-y-1 text-sm text-content-neutral-secondary">
                {changeCounts.map((changeCount) => (
                    <li key={changeCount.kind}>{changeCount.label}</li>
                ))}
            </ul>

            {(appChanges.length > 0 || appWarnings.length > 0) && (
                <section aria-label="Apps" className="space-y-2">
                    <h3 className="text-sm font-semibold">Apps</h3>

                    {appChanges.length > 0 && (
                        <ul className="space-y-2 text-sm">
                            {appChanges.map((appChange) => (
                                <li aria-label={appChange.name} key={appChange.key}>
                                    <span className="font-medium">{appChange.name}</span>

                                    {appChange.details.length > 0 && (
                                        <ul className="list-inside list-disc text-content-neutral-secondary">
                                            {appChange.details.map((detail) => (
                                                <li key={detail}>{detail}</li>
                                            ))}
                                        </ul>
                                    )}
                                </li>
                            ))}
                        </ul>
                    )}

                    {appWarnings.map((appWarning) => (
                        <p className="text-sm text-content-warning-primary" key={appWarning}>
                            {appWarning}
                        </p>
                    ))}
                </section>
            )}

            {destructiveChangeCount > 0 && (
                <fieldset className="flex items-start gap-2 border-0">
                    <Checkbox
                        checked={isDestructiveAcknowledged}
                        id="environment-promotion-destructive-acknowledgement"
                        onCheckedChange={(checked) => onDestructiveAcknowledgedChange(checked === true)}
                    />

                    <label
                        className="text-sm text-content-destructive-primary"
                        htmlFor="environment-promotion-destructive-acknowledgement"
                    >
                        {`I understand ${destructiveChangeCount} change(s) delete or overwrite data in ${targetLabel}`}
                    </label>
                </fieldset>
            )}
        </div>
    );
};

export default EnvironmentPromotionConfirmStep;
