import { ArrowLeft, Check, LayoutGrid, ListChecks, Shuffle, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import type { DiscoveryCategoryOption } from '../services/discoveryCategoryPrefs';
import type { DiscoveryCategoryMode } from '../types/models';
import '../styles/discover-todos.css';

interface DiscoverTodosMenuProps {
  open: boolean;
  anchorRect: DOMRect | null;
  activeMode: DiscoveryCategoryMode;
  selectedCategory: string;
  selectedCategoryKeys: string[];
  categoryOptions: DiscoveryCategoryOption[];
  onClose: () => void;
  onSelectMixed: () => void;
  onSelectExpanded: () => void;
  onApplyMulti: (keys: string[]) => void;
}

function useIsDesktopPopover(): boolean {
  const [isDesktop, setIsDesktop] = useState(() =>
    typeof window !== 'undefined' ? window.innerWidth >= 600 : true
  );
  useEffect(() => {
    const mq = window.matchMedia('(min-width: 600px)');
    const update = () => setIsDesktop(mq.matches);
    update();
    mq.addEventListener('change', update);
    return () => mq.removeEventListener('change', update);
  }, []);
  return isDesktop;
}

export function DiscoverTodosMenu({
  open,
  anchorRect,
  activeMode,
  selectedCategory,
  selectedCategoryKeys,
  categoryOptions,
  onClose,
  onSelectMixed,
  onSelectExpanded,
  onApplyMulti,
}: DiscoverTodosMenuProps) {
  const isDesktop = useIsDesktopPopover();
  const [step, setStep] = useState<'menu' | 'multi'>('menu');
  const [draftKeys, setDraftKeys] = useState<string[]>(selectedCategoryKeys);

  useEffect(() => {
    if (open) {
      setStep('menu');
      setDraftKeys(selectedCategoryKeys);
    }
  }, [open, selectedCategoryKeys]);

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [onClose, open]);

  if (!open) return null;

  const isMixedActive = selectedCategory === 'Todos' && activeMode === 'mixed';
  const isExpandedActive = activeMode === 'expanded';
  const isMultiActive = activeMode === 'multi' && selectedCategoryKeys.length > 0;

  const desktopStyle =
    isDesktop && anchorRect
      ? {
          top: Math.min(anchorRect.bottom + 8, Math.max(12, window.innerHeight - 360)),
          left: Math.min(Math.max(12, anchorRect.left), Math.max(12, window.innerWidth - 322)),
        }
      : undefined;

  const toggleDraftKey = (key: string) => {
    setDraftKeys((prev) =>
      prev.includes(key) ? prev.filter((item) => item !== key) : [...prev, key]
    );
  };

  return (
    <div
      className={`todos-menu-backdrop${isDesktop ? ' is-desktop' : ''}`}
      onClick={onClose}
      data-testid="discover_todos_menu_backdrop"
    >
      <div
        className={`todos-menu-sheet${isDesktop ? ' is-desktop' : ''}`}
        style={desktopStyle}
        role="dialog"
        aria-modal={!isDesktop}
        aria-label={step === 'menu' ? 'Opções de Todos' : 'Selecionar categorias'}
        onClick={(e) => e.stopPropagation()}
        data-testid="discover_todos_menu"
      >
        <div className="todos-menu-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
            {step === 'multi' && (
              <button
                type="button"
                className="touch-target"
                onClick={() => setStep('menu')}
                aria-label="Voltar"
              >
                <ArrowLeft size={18} />
              </button>
            )}
            <span className="todos-menu-title">
              {step === 'menu' ? 'Todos' : 'Selecionar categorias'}
            </span>
          </div>
          <button
            type="button"
            className="touch-target"
            onClick={onClose}
            aria-label="Fechar"
          >
            <X size={18} />
          </button>
        </div>

        {step === 'menu' ? (
          <div style={{ display: 'grid', gap: 4 }}>
            <button
              type="button"
              className={`todos-menu-option${isMixedActive ? ' active' : ''}`}
              onClick={() => {
                onSelectMixed();
                onClose();
              }}
              data-testid="discover_todos_opt_mixed"
            >
              <Shuffle size={18} />
              <span className="todos-menu-option-text">
                <span>Todas as categorias (misto)</span>
                <span className="todos-menu-option-sub">
                  Intercala categorias na região ativa
                </span>
              </span>
              {isMixedActive && <Check size={16} />}
            </button>

            <button
              type="button"
              className={`todos-menu-option${isExpandedActive ? ' active' : ''}`}
              onClick={() => {
                onSelectExpanded();
                onClose();
              }}
              data-testid="discover_todos_opt_expanded"
            >
              <LayoutGrid size={18} />
              <span className="todos-menu-option-text">
                <span>Ver todas (expandido)</span>
                <span className="todos-menu-option-sub">
                  Grelha completa em vez das linhas horizontais
                </span>
              </span>
              {isExpandedActive && <Check size={16} />}
            </button>

            <button
              type="button"
              className={`todos-menu-option${isMultiActive ? ' active' : ''}`}
              onClick={() => setStep('multi')}
              data-testid="discover_todos_opt_multi"
            >
              <ListChecks size={18} />
              <span className="todos-menu-option-text">
                <span>Selecionar categorias</span>
                <span className="todos-menu-option-sub">
                  {isMultiActive
                    ? `${selectedCategoryKeys.length} selecionada(s)`
                    : 'Filtrar várias categorias em conjunto'}
                </span>
              </span>
              {isMultiActive && <Check size={16} />}
            </button>
          </div>
        ) : (
          <>
            <div className="todos-multi-list" data-testid="discover_todos_multi_list">
              {categoryOptions.length === 0 ? (
                <div style={{ padding: 12, fontSize: 12, color: 'var(--text-secondary)' }}>
                  Nenhuma categoria disponível nesta região.
                </div>
              ) : (
                categoryOptions.map((opt) => {
                  const checked = draftKeys.includes(opt.key);
                  return (
                    <button
                      key={opt.key}
                      type="button"
                      className={`todos-multi-row${checked ? ' checked' : ''}`}
                      onClick={() => toggleDraftKey(opt.key)}
                      aria-pressed={checked}
                      data-testid={`discover_todos_cat_${opt.key}`}
                    >
                      <span className="todos-multi-check">
                        {checked && <Check size={13} strokeWidth={3} />}
                      </span>
                      <span className="truncate-1">{opt.name}</span>
                    </button>
                  );
                })
              )}
            </div>
            <div className="todos-multi-actions">
              <button
                type="button"
                className="btn-secondary"
                style={{ minHeight: 48 }}
                onClick={() => setDraftKeys([])}
                data-testid="discover_todos_multi_clear"
              >
                Limpar
              </button>
              <button
                type="button"
                className="btn-primary"
                style={{ flex: 1, minHeight: 48 }}
                onClick={() => {
                  onApplyMulti(draftKeys);
                  onClose();
                }}
                data-testid="discover_todos_multi_apply"
              >
                Aplicar{draftKeys.length > 0 ? ` (${draftKeys.length})` : ''}
              </button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
