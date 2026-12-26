import {AppLinkTextI} from '@/pages/automation/apps/utils/appLinkTexts';
import {TriangleAlertIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

interface AppLinkTextsProps {
    ariaLabel?: string;
    texts: AppLinkTextI[];
}

const AppLinkTexts = ({ariaLabel = 'What the links open', texts}: AppLinkTextsProps) =>
    texts.length > 0 && (
        <ul aria-label={ariaLabel} className="space-y-1 text-sm">
            {texts.map(({text, warning}, index) => (
                <li
                    className={twMerge(
                        'flex items-start gap-2 text-content-neutral-secondary',
                        warning && 'text-content-warning-primary'
                    )}
                    key={`${index}:${text}`}
                >
                    {warning && <TriangleAlertIcon aria-hidden="true" className="mt-0.5 size-4 shrink-0" />}

                    <bdi className="min-w-0 break-words">{text}</bdi>
                </li>
            ))}
        </ul>
    );

export default AppLinkTexts;
