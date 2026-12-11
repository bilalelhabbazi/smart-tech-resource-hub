import HubIcon from '@mui/icons-material/Hub'
import MenuIcon from '@mui/icons-material/Menu'
import SearchIcon from '@mui/icons-material/Search'
import {
  AppBar, Avatar, Box, Button, Divider, Drawer, IconButton, InputBase, Link, List, ListItemButton, Menu, MenuItem, Stack,
  Toolbar, Typography,
} from '@mui/material'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link as RouterLink, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { C } from '../theme'
import { BannerSlotContext } from './Bits'

const navSx = {
  color: '#fff', fontWeight: 600, fontSize: 14, px: 1.5, height: 64, display: 'flex', alignItems: 'center',
  textDecoration: 'none', position: 'relative', opacity: 0.92,
  '&:hover': { opacity: 1, textDecoration: 'none', bgcolor: 'rgba(255,255,255,.08)' },
  '&.active': { opacity: 1, '&::after': { content: '""', position: 'absolute', left: 12, right: 12, bottom: 0, height: 3,
    bgcolor: '#fff', borderRadius: '3px 3px 0 0' } },
}

const LINKS = [
  { to: '/', label: 'Accueil', end: true },
  { to: '/domains', label: 'Domaines' },
  { to: '/careers', label: 'Métiers' },
  { to: '/catalog', label: 'Catalogue' },
]

export default function Layout() {
  const { user, logout } = useAuth()
  const nav = useNavigate()
  const loc = useLocation()
  const [q, setQ] = useState('')
  const [anchor, setAnchor] = useState<HTMLElement | null>(null)
  const [drawer, setDrawer] = useState(false)
  const [slot, setSlot] = useState<HTMLElement | null>(null)
  const searchRef = useRef<HTMLInputElement>(null)

  // Raccourci « / » pour la recherche
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const t = e.target as HTMLElement
      if (e.key === '/' && !['INPUT', 'TEXTAREA'].includes(t.tagName) && !t.isContentEditable) {
        e.preventDefault(); searchRef.current?.focus()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])
  useEffect(() => { setDrawer(false); window.scrollTo(0, 0) }, [loc.pathname])

  const submit = (e: FormEvent) => {
    e.preventDefault()
    nav(`/catalog?q=${encodeURIComponent(q.trim())}`)
  }
  const links = [
    ...LINKS,
    ...(user ? [{ to: '/me', label: 'Mon espace' }] : []),
    ...(user?.role === 'ADMIN' ? [{ to: '/admin', label: 'Administration' }] : []),
  ]

  return (
    <BannerSlotContext.Provider value={slot}>
      <Box sx={{ minHeight: '100vh', display: 'flex', flexDirection: 'column', bgcolor: C.canvas }}>
        <a href="#main" style={{ position: 'absolute', left: -9999 }} onFocus={(e) => { e.currentTarget.style.left = '8px' }}
          onBlur={(e) => { e.currentTarget.style.left = '-9999px' }}>Aller au contenu</a>

        {/* Barre de titre */}
        <AppBar position="sticky" sx={{ bgcolor: C.header, boxShadow: '0 1px 0 rgba(0,0,0,.08), 0 2px 8px rgba(0,0,0,.08)' }}>
          <Toolbar disableGutters sx={{ maxWidth: 1240, width: '100%', mx: 'auto', px: { xs: 1, md: 4 }, minHeight: '64px !important', gap: 1 }}>
            <IconButton sx={{ color: '#fff', display: { md: 'none' } }} onClick={() => setDrawer(true)} aria-label="Menu">
              <MenuIcon />
            </IconButton>
            <Stack component={RouterLink} to="/" direction="row" spacing={1.25}
              sx={{ alignItems: 'center', color: '#fff', textDecoration: 'none', mr: 2, '&:hover': { textDecoration: 'none' } }}>
              <Box sx={{ width: 36, height: 36, borderRadius: '8px', bgcolor: '#fff', display: 'grid', placeItems: 'center' }}>
                <HubIcon sx={{ fontSize: 24, color: C.header }} />
              </Box>
              <Box sx={{ lineHeight: 1.1, display: { xs: 'none', sm: 'block' } }}>
                <Typography sx={{ fontWeight: 700, fontSize: 16, color: '#fff', lineHeight: 1.15 }}>Smart Tech Hub</Typography>
                <Typography sx={{ fontSize: 11, color: 'rgba(255,255,255,.8)', lineHeight: 1.15 }}>Resource Community</Typography>
              </Box>
            </Stack>
            <Stack direction="row" component="nav" aria-label="Navigation principale" sx={{ display: { xs: 'none', md: 'flex' }, height: 64 }}>
              {links.map((l) => (
                <Link key={l.to} component={NavLink} to={l.to} end={l.end} sx={navSx}>{l.label}</Link>
              ))}
            </Stack>
            <Box sx={{ flexGrow: 1 }} />
            <Box component="form" onSubmit={submit} role="search"
              sx={{ width: { xs: 160, sm: 240, lg: 300 }, display: 'flex', alignItems: 'center', bgcolor: 'rgba(255,255,255,.16)',
                border: `1px solid ${C.headerBorder}`, borderRadius: '6px', px: 1.25, height: 36, transition: 'all .15s',
                '&:focus-within': { bgcolor: '#fff', borderColor: '#fff', '& input': { color: C.fg }, '& svg': { color: C.muted } } }}>
              <SearchIcon sx={{ fontSize: 18, color: 'rgba(255,255,255,.85)' }} />
              <InputBase inputRef={searchRef} value={q} onChange={(e) => setQ(e.target.value)}
                placeholder="Rechercher…" inputProps={{ 'aria-label': 'Rechercher' }}
                sx={{ ml: 1, color: '#fff', flexGrow: 1, fontSize: 14, '& input::placeholder': { color: 'rgba(255,255,255,.85)', opacity: 1 } }} />
            </Box>
            {user ? (
              <>
                <IconButton onClick={(e) => setAnchor(e.currentTarget)} aria-label="Menu du compte" sx={{ p: 0.5, ml: 1 }}>
                  <Avatar sx={{ width: 34, height: 34, bgcolor: C.footer, fontSize: 14, fontWeight: 700, border: '2px solid #fff' }}>
                    {user.displayName.slice(0, 1).toUpperCase()}
                  </Avatar>
                </IconButton>
                <Menu anchorEl={anchor} open={!!anchor} onClose={() => setAnchor(null)}
                  slotProps={{ paper: { sx: { mt: 1, minWidth: 240 } } }}
                  anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }} transformOrigin={{ vertical: 'top', horizontal: 'right' }}>
                  <Stack direction="row" spacing={1.5} sx={{ px: 2, py: 1.5, alignItems: 'center' }}>
                    <Avatar sx={{ width: 40, height: 40, bgcolor: C.accent, fontWeight: 700 }}>{user.displayName.slice(0, 1).toUpperCase()}</Avatar>
                    <Box sx={{ minWidth: 0 }}>
                      <Typography sx={{ fontWeight: 700, fontSize: 14, color: C.heading }} noWrap>{user.displayName}</Typography>
                      <Typography variant="caption" color="text.secondary" noWrap component="div">{user.email}</Typography>
                    </Box>
                  </Stack>
                  <Divider />
                  <MenuItem onClick={() => { setAnchor(null); nav('/me') }}>Mon espace</MenuItem>
                  <MenuItem onClick={() => { setAnchor(null); nav('/onboarding') }}>Préférences</MenuItem>
                  <MenuItem onClick={() => { setAnchor(null); nav('/guide') }}>Guide d'utilisation</MenuItem>
                  {user.role === 'ADMIN' && <MenuItem onClick={() => { setAnchor(null); nav('/admin') }}>Administration</MenuItem>}
                  {user.role === 'ADMIN' && <MenuItem onClick={() => { setAnchor(null); nav('/admin/guide') }}>Guide de l'administrateur</MenuItem>}
                  <Divider />
                  <MenuItem onClick={() => { setAnchor(null); logout(); nav('/') }}>Se déconnecter</MenuItem>
                </Menu>
              </>
            ) : (
              <Stack direction="row" spacing={1} sx={{ ml: 1.5 }}>
                <Button component={RouterLink} to="/login" sx={{ color: '#fff', display: { xs: 'none', sm: 'inline-flex' },
                  '&:hover': { bgcolor: 'rgba(255,255,255,.1)' } }}>Connexion</Button>
                <Button component={RouterLink} to="/register" variant="contained"
                  sx={{ bgcolor: '#fff', color: C.header, '&:hover': { bgcolor: '#eaf4fa' } }}>
                  Inscription
                </Button>
              </Stack>
            )}
          </Toolbar>
        </AppBar>

        <Drawer open={drawer} onClose={() => setDrawer(false)}>
          <Box sx={{ width: 260, pt: 2 }}>
            <Typography sx={{ px: 2, pb: 1, fontWeight: 700, color: C.heading }}>Smart Tech Hub</Typography>
            <List>
              {links.map((l) => (
                <ListItemButton key={l.to} component={NavLink} to={l.to} end={l.end}
                  sx={{ fontWeight: 600, '&.active': { color: C.accent, bgcolor: C.accentSubtle } }}>{l.label}</ListItemButton>
              ))}
            </List>
          </Box>
        </Drawer>

        {/* Emplacement de la bannière déclarée par la page */}
        <div ref={setSlot} />

        <Box component="main" id="main" sx={{ flexGrow: 1, width: '100%', maxWidth: 1240, mx: 'auto', px: { xs: 2, md: 4 }, py: { xs: 3, md: 4 } }}>
          <Outlet />
        </Box>

        {/* Pied de page */}
        <Box component="footer" sx={{ bgcolor: C.footer, color: 'rgba(255,255,255,.78)', mt: 4 }}>
          <Box sx={{ maxWidth: 1240, mx: 'auto', px: { xs: 2, md: 4 }, py: 5, display: 'grid', gap: 4,
            gridTemplateColumns: { xs: '1fr', md: '2fr 1fr 1fr' } }}>
            <Box>
              <Stack direction="row" spacing={1.25} sx={{ alignItems: 'center', mb: 1.5 }}>
                <Box sx={{ width: 32, height: 32, borderRadius: '8px', bgcolor: '#fff', display: 'grid', placeItems: 'center' }}>
                  <HubIcon sx={{ fontSize: 20, color: C.footer }} />
                </Box>
                <Typography sx={{ fontWeight: 700, color: '#fff' }}>Smart Tech Resource Hub</Typography>
              </Stack>
              <Typography sx={{ fontSize: 13, maxWidth: 440, lineHeight: 1.6 }}>
                Plateforme de ressources informatiques avec recommandation intelligente. Les contenus restent la propriété
                de leurs auteurs : nous référençons les métadonnées et renvoyons vers la source.
              </Typography>
            </Box>
            <FooterCol title="Explorer" links={[['/domains', 'Domaines'], ['/careers', 'Métiers'], ['/catalog', 'Catalogue']]} />
            <FooterCol title="Compte" links={user ? [['/me', 'Mon espace'], ['/onboarding', 'Préférences'], ['/guide', "Guide d'utilisation"]] : [['/login', 'Connexion'], ['/register', 'Inscription']]} />
          </Box>
          <Box sx={{ borderTop: '1px solid rgba(255,255,255,.12)' }}>
            <Box sx={{ maxWidth: 1240, mx: 'auto', px: { xs: 2, md: 4 }, py: 2, fontSize: 12 }}>
              © 2026 Smart Tech Resource Hub — ISGA · Big Data &amp; IA
            </Box>
          </Box>
        </Box>
      </Box>
    </BannerSlotContext.Provider>
  )
}

function FooterCol({ title, links }: { title: string; links: string[][] }) {
  return (
    <Box>
      <Typography sx={{ fontWeight: 700, color: '#fff', fontSize: 13, textTransform: 'uppercase', letterSpacing: '.06em', mb: 1.5 }}>{title}</Typography>
      <Stack spacing={1}>
        {links.map(([to, label]) => (
          <Link key={to} component={RouterLink} to={to} sx={{ color: 'rgba(255,255,255,.78)', fontSize: 14, '&:hover': { color: '#fff' } }}>{label}</Link>
        ))}
      </Stack>
    </Box>
  )
}
