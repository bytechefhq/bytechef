import useDataTablesLeftSidebarNav from '@/pages/automation/datatables/components/hooks/useDataTablesLeftSidebarNav';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {TagIcon} from 'lucide-react';

const LIST_PATH = '/automation/datatables2';

const DataTables2LeftSidebarNav = () => {
    const {isLoading, tagId, tags} = useDataTablesLeftSidebarNav();

    return (
        <LeftSidebarFilterNav
            emptyMessage="No defined tags."
            icon={<TagIcon className="mr-1 size-4" />}
            items={tags.map((tag) => ({
                current: String(tag.id) === tagId,
                id: tag.id,
                name: tag.name,
                toLink: `${LIST_PATH}?tagId=${tag.id}`,
            }))}
            leadItem={{current: !tagId, name: 'All Tables', toLink: LIST_PATH}}
            loading={isLoading}
            title="Tags"
        />
    );
};

export default DataTables2LeftSidebarNav;
