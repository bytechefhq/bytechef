import {AuditEventItemType} from '@/ee/pages/settings/platform/audit-events/types';
import ListTable from '@/shared/components/list2/ListTable';
import {type ReactNode} from 'react';

import {AuditEventListColumnHeader} from './AuditEventListSkeleton';
import AuditEventRow2 from './AuditEventRow2';

interface AuditEventList2Props {
    auditEvents: AuditEventItemType[];
    footer?: ReactNode;
    listSearchText: string;
    onClearSearch: () => void;
    onSelect: (auditEvent: AuditEventItemType) => void;
    top?: ReactNode;
}

const AuditEventList2 = ({auditEvents, footer, listSearchText, onClearSearch, onSelect, top}: AuditEventList2Props) => (
    <ListTable
        columnHeader={<AuditEventListColumnHeader />}
        footer={footer}
        itemCount={auditEvents.length}
        label="Audit events"
        listSearchText={listSearchText}
        onClearSearch={onClearSearch}
        pluralLabel="audit events"
        top={top}
    >
        {auditEvents.map((auditEvent) => (
            <AuditEventRow2 auditEvent={auditEvent} key={auditEvent.id} onSelect={onSelect} />
        ))}
    </ListTable>
);

export default AuditEventList2;
