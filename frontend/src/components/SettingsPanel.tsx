import {
  BellRing,
  Bot,
  DatabaseZap,
  Eye,
  EyeOff,
  Gauge,
  Newspaper,
  Plus,
  Route,
  Save,
  ServerCog,
  Settings2,
  Trash2,
} from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import type { SystemSetting } from '../types/api';
import { Button } from './ui/button';

interface Props {
  settings: SystemSetting[];
  onSave: (key: string, value: string, description?: string | null) => Promise<void>;
}

export function SettingsPanel({ settings, onSave }: Props) {
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [savingKey, setSavingKey] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string | undefined>>({});
  const groups = useMemo(() => groupSettings(settings), [settings]);
  const [activeGroupId, setActiveGroupId] = useState<string | null>(null);
  const activeGroup = groups.find((group) => group.id === activeGroupId) ?? groups[0] ?? null;

  useEffect(() => {
    setDrafts(Object.fromEntries(settings.map((setting) => [setting.key, setting.value])));
  }, [settings]);

  useEffect(() => {
    if (groups.length === 0) {
      setActiveGroupId(null);
      return;
    }
    if (!activeGroupId || groups.every((group) => group.id !== activeGroupId)) {
      setActiveGroupId(groups[0].id);
    }
  }, [activeGroupId, groups]);

  const save = async (setting: SystemSetting) => {
    const value = drafts[setting.key] ?? '';
    const validationError = validateSettingValue(setting.key, value);
    if (validationError) {
      setFieldErrors((current) => ({ ...current, [setting.key]: validationError }));
      return;
    }
    setSavingKey(setting.key);
    try {
      await onSave(setting.key, value, setting.description);
      setFieldErrors((current) => ({ ...current, [setting.key]: undefined }));
    } finally {
      setSavingKey(null);
    }
  };

  return (
    <section className="panel settings-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Personal Runtime</p>
          <h2>개인 설정</h2>
        </div>
        <ServerCog size={18} />
      </div>

      <div className="settings-tab-layout">
        <nav className="settings-tabs" aria-label="설정 분류">
          {groups.map((group) => (
            <button
              key={group.id}
              type="button"
              className={group.id === activeGroup?.id ? 'settings-tab selected' : 'settings-tab'}
              onClick={() => setActiveGroupId(group.id)}
            >
              {groupIcon(group.id)}
              <span>
                <strong>{group.title}</strong>
                <small>{group.items.length}개 항목</small>
              </span>
            </button>
          ))}
        </nav>

        {activeGroup ? (
          <div className="runtime-group settings-active-group">
            <div className="runtime-group-title">
              <strong>{activeGroup.title}</strong>
              <span>{activeGroup.description}</span>
            </div>
            <div className="runtime-list settings-active-list">
              {activeGroup.items.map((setting) => (
                <div className="runtime-row" key={setting.key}>
                  <div>
                    <strong>{setting.key}</strong>
                    <span>{setting.description}</span>
                  </div>
                  <div className="runtime-editor">
                    <SettingValueInput
                      setting={setting}
                      value={drafts[setting.key] ?? ''}
                      onChange={(value) => setDrafts((current) => ({ ...current, [setting.key]: value }))}
                    />
                    {fieldErrors[setting.key] && <span className="field-error">{fieldErrors[setting.key]}</span>}
                  </div>
                  <Button type="button" variant="secondary" size="sm" disabled={savingKey === setting.key} onClick={() => save(setting)}>
                    <Save size={15} />
                    저장
                  </Button>
                </div>
              ))}
            </div>
          </div>
        ) : (
          <div className="empty-state compact">
            <p>표시할 설정이 없습니다.</p>
          </div>
        )}
      </div>
    </section>
  );
}

function SettingValueInput({
  setting,
  value,
  onChange,
}: {
  setting: SystemSetting;
  value: string;
  onChange: (value: string) => void;
}) {
  if (isJsonSetting(setting.key, value)) {
    const parsed = parseJson(value);
    if (Array.isArray(parsed) && parsed.every((item) => item == null || typeof item === 'object' && !Array.isArray(item))) {
      return <JsonObjectListEditor setting={setting} value={value} onChange={onChange} />;
    }
    return (
      <textarea
        className="runtime-textarea"
        value={value}
        rows={value.length > 120 ? 5 : 3}
        spellCheck={false}
        onChange={(event) => onChange(event.target.value)}
      />
    );
  }

  if (isBooleanString(value)) {
    return (
      <label className="switch-row runtime-switch">
        <input type="checkbox" checked={value.toLowerCase() === 'true'} onChange={(event) => onChange(String(event.target.checked))} />
        <span>{value.toLowerCase() === 'true' ? '사용' : '중지'}</span>
      </label>
    );
  }

  if (isSecretSetting(setting.key)) {
    return <SecretInput value={value} onChange={onChange} />;
  }

  if (isNumericString(value)) {
    return <input type="number" step="any" value={value} onChange={(event) => onChange(event.target.value)} />;
  }

  return <input type="text" value={value} onChange={(event) => onChange(event.target.value)} />;
}

function SecretInput({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const [visible, setVisible] = useState(false);
  return (
    <div className="secret-input">
      <input
        type={visible ? 'text' : 'password'}
        autoComplete="new-password"
        placeholder="API key 입력"
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      <button type="button" aria-label={visible ? '비밀값 숨기기' : '비밀값 보기'} onClick={() => setVisible((current) => !current)}>
        {visible ? <EyeOff size={15} /> : <Eye size={15} />}
      </button>
    </div>
  );
}

function JsonObjectListEditor({
  setting,
  value,
  onChange,
}: {
  setting: SystemSetting;
  value: string;
  onChange: (value: string) => void;
}) {
  const rows = parseJson(value);
  const items = Array.isArray(rows) ? rows.filter((item): item is Record<string, unknown> => item != null && typeof item === 'object' && !Array.isArray(item)) : [];
  const fields = inferJsonObjectFields(setting, items);

  if (fields.length === 0) {
    return (
      <textarea
        className="runtime-textarea"
        value={value}
        rows={4}
        spellCheck={false}
        onChange={(event) => onChange(event.target.value)}
      />
    );
  }

  const updateItems = (next: Record<string, unknown>[]) => {
    onChange(JSON.stringify(next, null, 2));
  };

  const updateCell = (index: number, field: string, nextValue: unknown) => {
    updateItems(items.map((item, itemIndex) => (itemIndex === index ? { ...item, [field]: nextValue } : item)));
  };

  const addItem = () => {
    const next = Object.fromEntries(fields.map((field) => [field, field.toLowerCase() === 'enabled' ? true : '']));
    updateItems([...items, next]);
  };

  const removeItem = (index: number) => {
    updateItems(items.filter((_, itemIndex) => itemIndex !== index));
  };

  return (
    <div className="runtime-json-list">
      {items.map((item, index) => (
        <div className="runtime-json-row" key={index}>
          {fields.map((field) => {
            const fieldValue = item[field];
            const booleanField = typeof fieldValue === 'boolean' || field.toLowerCase() === 'enabled';
            return (
              <label key={field}>
                <span>{field}</span>
                {booleanField ? (
                  <input
                    type="checkbox"
                    checked={Boolean(fieldValue)}
                    onChange={(event) => updateCell(index, field, event.target.checked)}
                  />
                ) : (
                  <input
                    value={fieldValue == null ? '' : String(fieldValue)}
                    onChange={(event) => updateCell(index, field, event.target.value)}
                  />
                )}
              </label>
            );
          })}
          <Button type="button" variant="danger" size="icon" aria-label="항목 삭제" onClick={() => removeItem(index)}>
            <Trash2 size={14} />
          </Button>
        </div>
      ))}
      <Button type="button" variant="secondary" size="sm" className="runtime-json-add" onClick={addItem}>
        <Plus size={14} />
        항목 추가
      </Button>
    </div>
  );
}

function isJsonSetting(key: string, value: string) {
  const trimmed = value.trim();
  return key.toLowerCase().includes('json') || trimmed.startsWith('{') || trimmed.startsWith('[');
}

function validateSettingValue(key: string, value: string) {
  if (!isJsonSetting(key, value)) {
    return null;
  }
  try {
    JSON.parse(value || (value.trim().startsWith('[') ? '[]' : '{}'));
    return null;
  } catch (error) {
    return error instanceof Error ? error.message : 'JSON 형식을 확인하세요.';
  }
}

function parseJson(value: string): unknown {
  try {
    return JSON.parse(value || 'null');
  } catch {
    return null;
  }
}

function inferJsonObjectFields(setting: SystemSetting, items: Record<string, unknown>[]) {
  const keys = Array.from(new Set(items.flatMap((item) => Object.keys(item))));
  if (keys.length > 0) {
    return keys;
  }
  if (setting.key === 'notification.channelsJson') {
    return ['name', 'type', 'url', 'enabled'];
  }
  return [];
}

function isBooleanString(value: string) {
  return value.toLowerCase() === 'true' || value.toLowerCase() === 'false';
}

function isNumericString(value: string) {
  return value.trim() !== '' && !Number.isNaN(Number(value)) && !value.includes('\n');
}

function groupIcon(id: string): ReactNode {
  switch (id) {
    case 'analysis':
      return <Gauge size={17} />;
    case 'ai':
      return <Bot size={17} />;
    case 'research':
      return <Newspaper size={17} />;
    case 'market':
      return <DatabaseZap size={17} />;
    case 'notification':
      return <BellRing size={17} />;
    case 'portfolio':
    case 'rebalance':
      return <Route size={17} />;
    case 'strategy':
      return <Settings2 size={17} />;
    default:
      return <Settings2 size={17} />;
  }
}

function isSecretSetting(key: string) {
  return key.toLowerCase().includes('apikey') || key.toLowerCase().includes('api_key') || key.toLowerCase().includes('secret');
}

function groupSettings(settings: SystemSetting[]) {
  const definitions = [
    {
      id: 'analysis',
      title: '분석 민감도',
      description: '매수 관심, 눌림 매수, 매도 주의로 전환되는 점수 기준입니다.',
      predicate: (key: string) => key.startsWith('analysis.'),
    },
    {
      id: 'ai',
      title: 'LLM 설정',
      description: 'AI 브리프와 분석 설명에 사용하는 LLM-compatible 연결값입니다.',
      predicate: (key: string) => key.startsWith('ai.'),
    },
    {
      id: 'research',
      title: '리서치 설정',
      description: '뉴스와 테마 후보 수집에 사용하는 동적 검색 설정입니다.',
      predicate: (key: string) => key.startsWith('research.'),
    },
    {
      id: 'market',
      title: '시장 데이터',
      description: '차트 provider와 fallback 순서를 조정합니다.',
      predicate: (key: string) => key.startsWith('market.'),
    },
    {
      id: 'notification',
      title: '외부 알림',
      description: 'Webhook 채널, 발송 등급, 중복 방지 시간을 설정합니다.',
      predicate: (key: string) => key.startsWith('notification.'),
    },
    {
      id: 'portfolio',
      title: '포트폴리오',
      description: '현금과 리밸런싱 계산 입력값입니다.',
      predicate: (key: string) => key.startsWith('portfolio.') || key.startsWith('rebalance.'),
    },
    {
      id: 'strategy',
      title: '전략 튜닝',
      description: '백테스트 기반 지표 가중치 조정 기준입니다.',
      predicate: (key: string) => key.startsWith('strategy.'),
    },
  ];
  const grouped = definitions
    .map((definition) => ({
      ...definition,
      items: settings.filter((setting) => definition.predicate(setting.key)),
    }))
    .filter((group) => group.items.length > 0);
  const assigned = new Set(grouped.flatMap((group) => group.items.map((setting) => setting.key)));
  const remaining = settings.filter((setting) => !assigned.has(setting.key));
  return remaining.length > 0
    ? [
        ...grouped,
        {
          id: 'general',
          title: '기타 설정',
          description: '서비스에서 동적으로 참조하는 추가 설정입니다.',
          predicate: () => false,
          items: remaining,
        },
      ]
    : grouped;
}
