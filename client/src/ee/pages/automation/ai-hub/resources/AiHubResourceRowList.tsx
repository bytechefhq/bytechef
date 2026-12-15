import {ReactNode} from 'react';

const AiHubResourceRowList = ({children, label}: {children: ReactNode; label: string}) => (
    <div className="@container/list2">
        <ul aria-label={label} className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            {children}
        </ul>
    </div>
);

export default AiHubResourceRowList;
