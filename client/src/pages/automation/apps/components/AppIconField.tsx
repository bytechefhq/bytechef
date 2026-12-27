import Button from '@/components/Button/Button';
import {APP_ICON_ACCEPTED_TYPES, getAppIconPreviewUrl, prepareAppIcon} from '@/pages/automation/apps/appIcon';
import {AppWindowIcon} from 'lucide-react';
import {ChangeEvent, useEffect, useRef, useState} from 'react';

interface PendingIconPreviewI {
    file: File;
    url: string;
}

interface AppIconFieldProps {
    appId?: string;
    disabled?: boolean;
    hasIcon: boolean;
    onPendingFileChange: (file: File | undefined) => void;
    onPreparingChange: (isPreparing: boolean) => void;
    onRemoveChange: (remove: boolean) => void;
    pendingFile?: File;
    remove: boolean;
}

const AppIconField = ({
    appId,
    disabled,
    hasIcon,
    onPendingFileChange,
    onPreparingChange,
    onRemoveChange,
    pendingFile,
    remove,
}: AppIconFieldProps) => {
    const [failedIconUrl, setFailedIconUrl] = useState<string | undefined>();
    const [isPreparing, setIsPreparing] = useState(false);
    const [pendingIconPreview, setPendingIconPreview] = useState<PendingIconPreviewI | undefined>();
    const [preparationError, setPreparationError] = useState<string | undefined>();

    const abortControllerRef = useRef<AbortController | undefined>(undefined);
    const fileInputRef = useRef<HTMLInputElement>(null);

    const pendingIconUrl = pendingFile && pendingIconPreview?.file === pendingFile ? pendingIconPreview.url : undefined;

    const iconUrl = appId && hasIcon && !remove && !pendingFile ? getAppIconPreviewUrl(appId) : undefined;

    const currentIconUrl = iconUrl && iconUrl !== failedIconUrl ? iconUrl : undefined;

    const hasAnyIcon = !!pendingFile || (hasIcon && !remove);

    const changePreparing = (preparing: boolean) => {
        setIsPreparing(preparing);

        onPreparingChange(preparing);
    };

    const handleFileChange = async (event: ChangeEvent<HTMLInputElement>) => {
        const file = event.target.files?.[0];

        event.target.value = '';

        if (!file) {
            return;
        }

        abortControllerRef.current?.abort();

        const abortController = new AbortController();

        abortControllerRef.current = abortController;

        setPreparationError(undefined);
        changePreparing(true);

        try {
            const preparedFile = await prepareAppIcon(file, abortController.signal);

            if (abortController.signal.aborted) {
                return;
            }

            onPendingFileChange(preparedFile);
            onRemoveChange(false);
        } catch (error) {
            if (abortController.signal.aborted) {
                return;
            }

            setPreparationError(error instanceof Error ? error.message : 'The icon could not be prepared.');
        }

        changePreparing(false);
    };

    const handleRemove = () => {
        abortControllerRef.current?.abort();

        setPreparationError(undefined);
        changePreparing(false);

        onPendingFileChange(undefined);
        onRemoveChange(hasIcon);
    };

    useEffect(() => {
        if (!pendingFile) {
            setPendingIconPreview(undefined);

            return undefined;
        }

        const objectUrl = URL.createObjectURL(pendingFile);

        setPendingIconPreview({file: pendingFile, url: objectUrl});

        return () => URL.revokeObjectURL(objectUrl);
    }, [pendingFile]);

    useEffect(() => () => abortControllerRef.current?.abort(), []);

    return (
        <fieldset className="space-y-2 border-0 p-0" disabled={disabled}>
            <legend className="text-sm font-medium">Icon</legend>

            <div className="flex items-center gap-3">
                {pendingIconUrl && (
                    <img alt="Selected icon" className="size-10 rounded-md object-contain" src={pendingIconUrl} />
                )}

                {!pendingFile && currentIconUrl && (
                    <img
                        alt="Current icon"
                        className="size-10 rounded-md object-contain"
                        onError={() => setFailedIconUrl(currentIconUrl)}
                        src={currentIconUrl}
                    />
                )}

                {!pendingIconUrl && !currentIconUrl && (
                    <span className="flex size-10 items-center justify-center rounded-md bg-surface-neutral-secondary">
                        <AppWindowIcon className="size-5 text-content-neutral-secondary" />
                    </span>
                )}

                <input
                    accept={APP_ICON_ACCEPTED_TYPES.join(',')}
                    aria-label="Icon file"
                    className="hidden"
                    onChange={handleFileChange}
                    ref={fileInputRef}
                    type="file"
                />

                <Button
                    label={hasAnyIcon ? 'Replace icon' : 'Upload icon'}
                    onClick={() => fileInputRef.current?.click()}
                    size="sm"
                    type="button"
                    variant="outline"
                />

                {(hasAnyIcon || isPreparing) && (
                    <Button label="Remove icon" onClick={handleRemove} size="sm" type="button" variant="ghost" />
                )}
            </div>

            {pendingFile && <p className="text-xs text-content-neutral-secondary">{`Selected: ${pendingFile.name}`}</p>}

            {isPreparing && (
                <p className="text-xs text-content-neutral-secondary" role="status">
                    Preparing the icon...
                </p>
            )}

            {preparationError && (
                <p className="text-xs text-content-destructive" role="alert">
                    {preparationError}
                </p>
            )}

            {!isPreparing && !preparationError && (
                <p className="text-xs text-content-neutral-secondary">
                    PNG, JPEG or WebP. Larger pictures are made smaller.
                </p>
            )}
        </fieldset>
    );
};

export default AppIconField;
