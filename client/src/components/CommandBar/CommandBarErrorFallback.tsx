import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useEffect} from 'react';
import {toast} from 'sonner';

const CommandBarErrorFallback = () => {
    const setOpen = useCommandBarStore((state) => state.setOpen);

    useEffect(() => {
        toast.error('The command bar could not be opened.');

        setOpen(false);
    }, [setOpen]);

    return null;
};

export default CommandBarErrorFallback;
