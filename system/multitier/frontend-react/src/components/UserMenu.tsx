import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import { LogOut, User } from 'lucide-react';
import { useSession } from '../auth/useSession';

/**
 * Shows the signed-in username (linking to My account) and a logout button.
 * On desktop the panel is always visible; on phones CSS hides it behind the account icon button, which toggles it.
 * One DOM for both, so the drivers' selectors match exactly one element.
 */
export function UserMenu() {
  const { t } = useTranslation();
  const session = useSession();
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (e: MouseEvent | TouchEvent) => {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) setOpen(false);
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setOpen(false);
        buttonRef.current?.focus();
      }
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('touchstart', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('touchstart', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  if (session.status !== 'signed-in' || !session.username) return null;

  return (
    <div className="store-user-menu" ref={rootRef}>
      <button
        type="button"
        ref={buttonRef}
        className="store-account-button"
        aria-haspopup="true"
        aria-expanded={open}
        aria-label={t('userMenu.myAccount')}
        onClick={() => setOpen((o) => !o)}
      >
        <User size={24} strokeWidth={1.8} aria-hidden="true" />
      </button>
      <div className={`store-user-panel${open ? ' is-open' : ''}`}>
        <div className="store-header-link store-user">
          <span className="store-header-hint" aria-hidden="true">
            {t('userMenu.hello')}
          </span>
          <Link to="/account" data-testid="username" title={t('userMenu.myAccount')} onClick={() => setOpen(false)}>
            {session.username}
          </Link>
        </div>
        <button type="button" className="btn btn-outline-secondary store-logout" onClick={session.signOut}>
          <LogOut size={16} aria-hidden="true" />
          {t('userMenu.logout')}
        </button>
      </div>
    </div>
  );
}
