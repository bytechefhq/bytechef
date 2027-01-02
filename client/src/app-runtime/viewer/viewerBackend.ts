import type {CallRequestI} from '../worker/protocol';
import type {EndMemoryI} from './endMemory';
import type {FileTransfersI, FileTransfersOptionsI} from './fileTransfers';
import type {LoadedAppI, SourceStateI} from './loadApp';
import type {PreviewReportI} from './previewReports';
import type {SelectedPartI} from './selection';

export type FileTransferEventsType = Omit<FileTransfersOptionsI, 'instanceId' | 'maxFileSizeBytes'>;

export interface SavedSelectionI {
    part: SelectedPartI;
    sha256: string;
}

export interface ViewerBackendI {
    createCallSender: () => (call: CallRequestI, signal?: AbortSignal) => Promise<unknown>;
    createEndMemory: (app: LoadedAppI) => EndMemoryI;
    createFileTransfers: (app: LoadedAppI, events: FileTransferEventsType) => FileTransfersI;
    deleteSelection: () => Promise<void>;
    id: string;
    isExpectedError?: (error: Error) => boolean;
    loadApp: () => Promise<LoadedAppI>;
    loadSelection: () => Promise<SavedSelectionI | undefined>;
    loadSourceState: () => Promise<SourceStateI>;
    openLink: (address: URL) => void;
    ownAddresses: string[];
    saveSelection: (sha256: string, part: SelectedPartI) => Promise<SelectedPartI>;
    sendReport?: (report: PreviewReportI) => Promise<boolean>;
    unavailableChatText?: string;
    unavailableDownloadText?: string;
}
