import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ExecutionsRefreshButton from '@/shared/components/workflow-executions2/ExecutionsRefreshButton';
import Header from '@/shared/layout/Header';

interface ExecutionListPageHeaderProps {
    fetching: boolean;
    onRefresh: () => void;
    refreshVisible: boolean;
    totalElements?: number;
}

const ExecutionListPageHeader = ({
    fetching,
    onRefresh,
    refreshVisible,
    totalElements,
}: ExecutionListPageHeaderProps) => (
    <Header
        centerTitle
        position="main"
        right={
            refreshVisible && (
                <div className="flex items-center gap-2">
                    <ExecutionsRefreshButton fetching={fetching} label="Refresh executions" onRefresh={onRefresh} />
                </div>
            )
        }
        title={<ListPageTitle count={totalElements} plural="executions" singular="execution" title="Executions" />}
    />
);

export default ExecutionListPageHeader;
