import { AlertTriangle, CheckCircle2, X } from 'lucide-react';
import { Button } from './ui/button';

export interface ConfirmRequest {
  title: string;
  message: string;
  confirmLabel: string;
  tone?: 'danger' | 'default';
  onConfirm: () => Promise<void> | void;
}

interface Props {
  request?: ConfirmRequest | null;
  busy?: boolean;
  onCancel: () => void;
  onConfirm: () => Promise<void>;
}

export function ConfirmDialog({ request, busy = false, onCancel, onConfirm }: Props) {
  if (!request) {
    return null;
  }

  return (
    <div className="confirm-backdrop" role="presentation">
      <div className="confirm-dialog" role="dialog" aria-modal="true" aria-labelledby="confirm-title">
        <div className={`confirm-icon ${request.tone === 'danger' ? 'danger' : ''}`}>
          {request.tone === 'danger' ? <AlertTriangle size={20} /> : <CheckCircle2 size={20} />}
        </div>
        <div className="confirm-body">
          <strong id="confirm-title">{request.title}</strong>
          <p>{request.message}</p>
        </div>
        <div className="confirm-actions">
          <Button type="button" variant="secondary" disabled={busy} onClick={onCancel}>
            <X size={15} />
            취소
          </Button>
          <Button type="button" variant={request.tone === 'danger' ? 'danger' : 'default'} disabled={busy} onClick={onConfirm}>
            {request.confirmLabel}
          </Button>
        </div>
      </div>
    </div>
  );
}
