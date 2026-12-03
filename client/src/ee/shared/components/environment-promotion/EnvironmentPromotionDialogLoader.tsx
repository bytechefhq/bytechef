import EEVersion from '@/shared/edition/EEVersion';
import {Suspense, lazy} from 'react';

import type {EnvironmentPromotionDialogProps} from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog';

const EnvironmentPromotionDialog = lazy(
    () => import('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog')
);

const EnvironmentPromotionDialogLoader = (props: EnvironmentPromotionDialogProps) => (
    <EEVersion hidden={true}>
        <Suspense fallback={null}>
            <EnvironmentPromotionDialog {...props} />
        </Suspense>
    </EEVersion>
);

export default EnvironmentPromotionDialogLoader;
