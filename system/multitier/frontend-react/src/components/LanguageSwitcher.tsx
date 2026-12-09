import { useEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react';
import { Globe } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { setLanguage } from '../i18n';
import { LANGUAGES, isLanguage, type Language } from '../i18n/languages';

// Inline SVG flags (local, no CDN; emoji flags do not render on Windows). Decorative only.
const FLAGS: Record<Language, ReactNode> = {
  en: (
    <>
      <rect width="24" height="16" fill="#012169" />
      <path d="M0 0L24 16M24 0L0 16" stroke="#fff" strokeWidth="3.2" />
      <path d="M0 0L24 16M24 0L0 16" stroke="#c8102e" strokeWidth="1.1" />
      <path d="M12 0v16M0 8h24" stroke="#fff" strokeWidth="5.3" />
      <path d="M12 0v16M0 8h24" stroke="#c8102e" strokeWidth="3.2" />
    </>
  ),
  sr: (
    <>
      <rect width="24" height="5.34" fill="#c6363c" />
      <rect y="5.33" width="24" height="5.34" fill="#0c4076" />
      <rect y="10.66" width="24" height="5.34" fill="#fff" />
    </>
  ),
  de: (
    <>
      <rect width="24" height="5.34" fill="#000" />
      <rect y="5.33" width="24" height="5.34" fill="#dd0000" />
      <rect y="10.66" width="24" height="5.34" fill="#ffce00" />
    </>
  ),
  fr: (
    <>
      <rect width="8" height="16" fill="#0055a4" />
      <rect x="8" width="8" height="16" fill="#fff" />
      <rect x="16" width="8" height="16" fill="#ef4135" />
    </>
  ),
};

function Flag({ code }: Readonly<{ code: Language }>) {
  return (
    <svg className="store-language-flag" viewBox="0 0 24 16" width="20" height="14" aria-hidden="true" focusable="false">
      {FLAGS[code]}
    </svg>
  );
}

/**
 * The language picker in the header's utility strip: a small custom dropdown (button + listbox) so each code can carry a flag.
 * Options show flag + short code (EN, DE…) so the strip stays narrow on phones; a visually hidden native name follows the code,
 * so the accessible name ("EN English") contains the visible text (axe label-content-name-mismatch).
 */
export function LanguageSwitcher() {
  const { t, i18n } = useTranslation();
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const rootRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const listRef = useRef<HTMLUListElement>(null);

  const currentIndex = Math.max(0, LANGUAGES.findIndex((l) => l.code === i18n.language));
  const current = LANGUAGES[currentIndex] ?? LANGUAGES[0];
  const activeCode = (LANGUAGES[active] ?? current).code;

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (e: MouseEvent | TouchEvent) => {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('touchstart', onPointerDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('touchstart', onPointerDown);
    };
  }, [open]);

  useEffect(() => {
    if (open) listRef.current?.focus();
  }, [open]);

  const openList = () => {
    setActive(currentIndex);
    setOpen(true);
  };

  const close = (refocus: boolean) => {
    setOpen(false);
    if (refocus) triggerRef.current?.focus();
  };

  const choose = (code: string) => {
    if (isLanguage(code)) setLanguage(code);
    close(true);
  };

  const onTriggerKeyDown = (e: KeyboardEvent<HTMLButtonElement>) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      openList();
    }
  };

  const onListKeyDown = (e: KeyboardEvent<HTMLUListElement>) => {
    switch (e.key) {
      case 'ArrowDown':
        e.preventDefault();
        setActive((i) => (i + 1) % LANGUAGES.length);
        break;
      case 'ArrowUp':
        e.preventDefault();
        setActive((i) => (i - 1 + LANGUAGES.length) % LANGUAGES.length);
        break;
      case 'Home':
        e.preventDefault();
        setActive(0);
        break;
      case 'End':
        e.preventDefault();
        setActive(LANGUAGES.length - 1);
        break;
      case 'Enter':
      case ' ':
        e.preventDefault();
        choose(activeCode);
        break;
      case 'Escape':
        e.preventDefault();
        close(true);
        break;
      case 'Tab':
        setOpen(false);
        break;
    }
  };

  return (
    <div className="store-language" ref={rootRef}>
      <Globe size={14} aria-hidden="true" />
      <button
        ref={triggerRef}
        type="button"
        className="store-language-select"
        data-testid="language-switcher"
        aria-haspopup="listbox"
        aria-expanded={open}
        title={t('header.language')}
        data-language={current.code}
        onClick={() => (open ? close(false) : openList())}
        onKeyDown={onTriggerKeyDown}
      >
        <Flag code={current.code} />
        <span>{current.label}</span>
        <span className="visually-hidden"> {current.nativeName}</span>
      </button>
      {open && (
        <ul
          ref={listRef}
          className="store-language-list"
          role="listbox"
          tabIndex={-1}
          aria-label={t('header.language')}
          aria-activedescendant={`language-option-${activeCode}`}
          onKeyDown={onListKeyDown}
          // A click picks the option under it; the listbox owns both the click and the keyboard (Enter, arrows).
          onClick={(e) => {
            const option = (e.target as HTMLElement).closest<HTMLElement>('[data-language]');
            if (option?.dataset.language) choose(option.dataset.language);
          }}
        >
          {LANGUAGES.map((language, index) => (
            <li
              key={language.code}
              id={`language-option-${language.code}`}
              role="option"
              lang={language.code}
              data-language={language.code}
              aria-selected={language.code === current.code}
              className={`store-language-option${index === active ? ' is-active' : ''}`}
              onMouseEnter={() => setActive(index)}
            >
              <Flag code={language.code} />
              <span>{language.label}</span>
              <span className="visually-hidden"> {language.nativeName}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
