import { ChevronRight, CircleUserRound, LogOut, Menu, X } from 'lucide-react'
import { Suspense, useEffect, useRef, useState } from 'react'
import { Link, Navigate, Outlet, useLocation } from 'react-router-dom'
import { Brand } from '../components/Brand'
import { useSession } from '../contexts/SessionContext'
import { loadProfile, logout, toRequestError, type UserSummary } from '../services/auth'
import { activeWorkspaceEntry, workspaceSections, type WorkspaceEntry, type WorkspaceSection } from './workspaceNavigation'
import './workspace.css'

type ProfileResult = { token: string; profile?: UserSummary; error?: string }

function Navigation({ sections, active, onNavigate }: {
  sections: WorkspaceSection[]; active?: WorkspaceEntry; onNavigate?: () => void
}) {
  return <nav className="workspace-menu" aria-label="Không gian làm việc">
    {sections.map((section) => <div className="workspace-menu-group" key={section.label} role="group" aria-label={section.label}>
      <p className="workspace-menu-label" aria-hidden="true">{section.label}</p>
      <ul>
        {section.items.map(({ to, label, icon: Icon }) => <li key={to}>
          <Link to={to} className="nav-link" onClick={onNavigate} aria-current={active?.to === to ? 'page' : undefined}>
            <Icon size={18} aria-hidden="true" /><span>{label}</span>
          </Link>
        </li>)}
      </ul>
    </div>)}
  </nav>
}

export function WorkspaceLayout() {
  const { session, setSession } = useSession()
  const token = session?.accessToken
  const { pathname } = useLocation()
  const [profileResult, setProfileResult] = useState<ProfileResult>()
  const [attempt, setAttempt] = useState(0)
  const [logoutError, setLogoutError] = useState('')
  const [loggingOut, setLoggingOut] = useState(false)
  const [menuOpen, setMenuOpen] = useState(false)
  const drawer = useRef<HTMLDialogElement>(null)
  const toggle = useRef<HTMLButtonElement>(null)
  const main = useRef<HTMLElement>(null)
  const profile = profileResult?.token === token ? profileResult?.profile : undefined
  const profileError = profileResult?.token === token ? profileResult?.error : undefined

  useEffect(() => {
    if (!token) return
    const request = new AbortController()
    loadProfile(token, request.signal)
      .then((profile) => setProfileResult({ token, profile }))
      .catch((reason: unknown) => {
        if (request.signal.aborted) return
        const error = toRequestError(reason)
        if (error.status === 401) setSession(null)
        else setProfileResult({ token, error: error.message })
      })
    return () => request.abort()
  }, [token, attempt, setSession])

  useEffect(() => {
    drawer.current?.close()
    window.scrollTo(0, 0)
  }, [pathname])

  useEffect(() => {
    const desktop = window.matchMedia('(min-width: 981px)')
    const closeAtDesktop = () => { if (desktop.matches) drawer.current?.close() }
    desktop.addEventListener('change', closeAtDesktop)
    return () => desktop.removeEventListener('change', closeAtDesktop)
  }, [])

  if (!session) return <Navigate to="/dang-nhap" replace />
  const sections = profile ? workspaceSections(profile) : []
  const active = activeWorkspaceEntry(sections, pathname)

  function openMenu() {
    if (!drawer.current || drawer.current.open) return
    toggle.current?.focus()
    drawer.current.showModal()
    setMenuOpen(true)
  }

  function navigateFromMenu() {
    drawer.current?.close()
    window.requestAnimationFrame(() => main.current?.focus({ preventScroll: true }))
  }

  async function handleLogout() {
    if (!token) return
    setLoggingOut(true)
    setLogoutError('')
    try {
      await logout(token)
      setSession(null)
    } catch (reason) {
      const error = toRequestError(reason)
      if (error.status === 401) setSession(null)
      else {
        drawer.current?.close()
        setLogoutError(error.message)
      }
    } finally {
      setLoggingOut(false)
    }
  }

  const logoutButton = <button className="nav-link logout-button" type="button" onClick={() => void handleLogout()} disabled={loggingOut}>
    <LogOut size={18} aria-hidden="true" /> {loggingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}
  </button>

  return (
    <div className="workspace">
      <a className="skip-link" href="#workspace-content">Đến nội dung</a>
      <aside className="workspace-nav">
        <Brand />
        <Navigation sections={sections} active={active} />
        <footer className="workspace-nav-footer">{logoutButton}</footer>
      </aside>
      <header className="workspace-mobile-header">
        <Brand />
        <button ref={toggle} className="workspace-menu-trigger" type="button" onClick={openMenu}
          aria-haspopup="dialog" aria-expanded={menuOpen} aria-controls="workspace-drawer">
          <Menu size={21} aria-hidden="true" /> Menu
        </button>
      </header>
      <dialog ref={drawer} id="workspace-drawer" className="workspace-drawer" aria-label="Menu FITZONE"
        onClose={() => setMenuOpen(false)} onClick={(event) => { if (event.target === event.currentTarget) drawer.current?.close() }}>
        <div className="workspace-drawer-body">
          <header><Brand /><button className="workspace-menu-trigger" type="button" autoFocus
            aria-label="Đóng menu" onClick={() => drawer.current?.close()}><X size={22} aria-hidden="true" /></button></header>
          <Navigation sections={sections} active={active} onNavigate={navigateFromMenu} />
          <footer className="workspace-nav-footer">{logoutButton}</footer>
        </div>
      </dialog>
      <div className="workspace-body">
        <header className="workspace-topbar">
          <div className="workspace-location"><span>FITZONE</span>{active && <><ChevronRight size={15} aria-hidden="true" /><strong>{active.label}</strong></>}</div>
          {profile && <Link to="/tai-khoan" className="workspace-user" aria-label={`Tài khoản của ${profile.fullName}`}>
            <CircleUserRound size={22} aria-hidden="true" /><span>{profile.fullName}</span>
          </Link>}
        </header>
        <main ref={main} id="workspace-content" tabIndex={-1} className="workspace-content">
          {logoutError && <p className="notice mb-5" role="alert">{logoutError}</p>}
          {profileError ? (
            <div className="panel" role="alert">
              <p>{profileError}</p>
              <button type="button" className="button-secondary mt-4" onClick={() => {
                setProfileResult(undefined)
                setAttempt((value) => value + 1)
              }}>Tải lại hồ sơ</button>
            </div>
          ) : profile ? (
            <Suspense fallback={<p className="resource-message" role="status">Đang tải trang…</p>}>
              <Outlet context={profile} />
            </Suspense>
          ) : <p role="status" className="panel">Đang tải hồ sơ…</p>}
        </main>
      </div>
    </div>
  )
}
