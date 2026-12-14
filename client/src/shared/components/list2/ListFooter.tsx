import {type ReactNode} from 'react';

interface ListFooterProps {
    children: ReactNode;
}

const ListFooter = ({children}: ListFooterProps) => (
    <div className="w-full px-4 py-3 3xl:mx-auto 3xl:w-4/5" data-testid="list-footer">
        {children}
    </div>
);

export default ListFooter;
