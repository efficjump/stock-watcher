import { Save, SlidersHorizontal } from 'lucide-react';
import { useEffect, useState } from 'react';
import type { IndicatorSetting } from '../types/api';
import { Button } from './ui/button';

interface Props {
  settings: IndicatorSetting[];
  savingId?: number | null;
  onSave: (setting: IndicatorSetting, patch: { enabled: boolean; weight: number; paramsJson: string }) => Promise<void>;
}

interface Draft {
  enabled: boolean;
  weight: number;
  paramsJson: string;
  error?: string;
}

export function IndicatorSettings({ settings, savingId, onSave }: Props) {
  const [drafts, setDrafts] = useState<Record<number, Draft>>({});

  useEffect(() => {
    const next: Record<number, Draft> = {};
    for (const setting of settings) {
      next[setting.id] = {
        enabled: setting.enabled,
        weight: setting.weight,
        paramsJson: setting.paramsJson && setting.paramsJson !== '{}' ? setting.paramsJson : setting.defaultParamsJson,
      };
    }
    setDrafts(next);
  }, [settings]);

  const update = (id: number, patch: Partial<Draft>) => {
    setDrafts((current) => ({ ...current, [id]: { ...current[id], ...patch } }));
  };

  const save = async (setting: IndicatorSetting) => {
    const draft = drafts[setting.id];
    try {
      JSON.parse(draft.paramsJson || '{}');
      update(setting.id, { error: undefined });
      await onSave(setting, {
        enabled: draft.enabled,
        weight: Number(draft.weight),
        paramsJson: draft.paramsJson || '{}',
      });
    } catch (error) {
      update(setting.id, { error: error instanceof Error ? error.message : 'JSON을 확인하세요.' });
    }
  };

  return (
    <section className="panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Tools</p>
          <h2>종목별 분석 도구</h2>
        </div>
        <SlidersHorizontal size={18} />
      </div>

      {settings.length === 0 ? (
        <div className="empty-state">
          <p>분석 도구 대기 중입니다.</p>
        </div>
      ) : (
        <div className="settings-list">
          {settings.map((setting) => {
            const draft = drafts[setting.id];
            if (!draft) return null;
            return (
              <div className="tool-row" key={setting.id}>
                <div className="tool-main">
                  <label className="switch-row">
                    <input
                      type="checkbox"
                      checked={draft.enabled}
                      onChange={(event) => update(setting.id, { enabled: event.target.checked })}
                    />
                    <span>{setting.name}</span>
                  </label>
                  <p>{setting.description}</p>
                  <small>{setting.category} · {setting.code}</small>
                </div>
                <div className="tool-controls">
                  <label>
                    <span>가중치 {Number(draft.weight).toFixed(1)}</span>
                    <input
                      type="range"
                      min={0}
                      max={5}
                      step={0.1}
                      value={draft.weight}
                      onChange={(event) => update(setting.id, { weight: Number(event.target.value) })}
                    />
                  </label>
                  <textarea
                    value={draft.paramsJson}
                    rows={3}
                    spellCheck={false}
                    onChange={(event) => update(setting.id, { paramsJson: event.target.value })}
                  />
                  {draft.error && <span className="field-error">{draft.error}</span>}
                  <Button type="button" variant="secondary" disabled={savingId === setting.id} onClick={() => save(setting)}>
                    <Save size={15} />
                    저장
                  </Button>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
}
