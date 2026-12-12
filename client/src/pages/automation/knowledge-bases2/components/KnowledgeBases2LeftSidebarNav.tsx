import useKnowledgeBasesLeftSidebarNav from '@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBasesLeftSidebarNav';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {TagIcon} from 'lucide-react';

const LIST_PATH = '/automation/knowledge-bases2';

const KnowledgeBases2LeftSidebarNav = () => {
    const {isLoading, tagId, tags} = useKnowledgeBasesLeftSidebarNav();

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
            leadItem={{current: !tagId, name: 'All Knowledge Bases', toLink: LIST_PATH}}
            loading={isLoading}
            title="Tags"
        />
    );
};

export default KnowledgeBases2LeftSidebarNav;
