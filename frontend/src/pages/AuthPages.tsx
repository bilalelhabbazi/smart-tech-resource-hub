import HubIcon from '@mui/icons-material/Hub'
import { Alert, Box, Button, Link, Stack, TextField, Typography } from '@mui/material'
import { useState, type FormEvent, type ReactNode } from 'react'
import { Link as RouterLink, useNavigate, useSearchParams } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { C } from '../theme'

function Shell({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box sx={{ display: 'flex', justifyContent: 'center', py: { xs: 2, md: 6 } }}>
      <Box sx={{ width: '100%', maxWidth: 420, bgcolor: C.canvas, border: `1px solid ${C.border}`, borderRadius: '8px',
        boxShadow: C.shadowHover, overflow: 'hidden' }}>
        <Box sx={{ background: 'linear-gradient(135deg, #0478b4 0%, #035f8f 60%, #0b4a6e 100%)', color: '#fff', px: 3, py: 3, textAlign: 'center' }}>
          <Box sx={{ width: 48, height: 48, borderRadius: '10px', bgcolor: '#fff', display: 'grid', placeItems: 'center', mx: 'auto', mb: 1.5 }}>
            <HubIcon sx={{ fontSize: 30, color: C.header }} />
          </Box>
          <Typography component="h1" sx={{ fontSize: 22, fontWeight: 700, color: '#fff' }}>{title}</Typography>
        </Box>
        <Box sx={{ p: 3 }}>{children}</Box>
      </Box>
    </Box>
  )
}

export function LoginPage() {
  const { login } = useAuth()
  const nav = useNavigate()
  const [params] = useSearchParams()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [err, setErr] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault(); setBusy(true); setErr(null)
    try {
      const u = await login(email, password)
      nav(params.get('next') ?? (u.role === 'ADMIN' ? '/admin' : '/'))
    } catch (x) { setErr(errorMessage(x)) } finally { setBusy(false) }
  }
  return (
    <Shell title="Connexion à Smart Tech Hub">
      <Stack component="form" spacing={2} onSubmit={submit}>
        {err && <Alert severity="error">{err}</Alert>}
        <TextField label="Email" type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        <TextField label="Mot de passe" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
        <Button type="submit" variant="contained" size="large" disabled={busy}>Se connecter</Button>
        <Stack direction="row" sx={{ justifyContent: 'space-between' }}>
          <Link component={RouterLink} to="/forgot-password">Mot de passe oublié ?</Link>
          <Link component={RouterLink} to="/register">Créer un compte</Link>
        </Stack>
      </Stack>
    </Shell>
  )
}

export function RegisterPage() {
  const { register } = useAuth()
  const nav = useNavigate()
  const [form, setForm] = useState({ displayName: '', email: '', password: '' })
  const [err, setErr] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const submit = async (e: FormEvent) => {
    e.preventDefault(); setBusy(true); setErr(null)
    try {
      await register(form.email, form.password, form.displayName)
      nav('/onboarding')
    } catch (x) { setErr(errorMessage(x)) } finally { setBusy(false) }
  }
  return (
    <Shell title="Créer un compte">
      <Stack component="form" spacing={2} onSubmit={submit}>
        {err && <Alert severity="error">{err}</Alert>}
        <TextField label="Nom affiché" required value={form.displayName} onChange={(e) => setForm({ ...form, displayName: e.target.value })} />
        <TextField label="Email" type="email" autoComplete="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
        <TextField label="Mot de passe" type="password" autoComplete="new-password" required helperText="8 caractères minimum"
          value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} slotProps={{ htmlInput: { minLength: 8 } }} />
        <Typography variant="caption" color="text.secondary">
          Nous collectons uniquement les données nécessaires (compte, préférences, interactions sur la plateforme).
          Vous pouvez désactiver le suivi ou supprimer vos données à tout moment.
        </Typography>
        <Button type="submit" variant="contained" size="large" disabled={busy}>Créer mon compte</Button>
        <Link component={RouterLink} to="/login">J'ai déjà un compte</Link>
      </Stack>
    </Shell>
  )
}

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [done, setDone] = useState<string | null>(null)
  const submit = async (e: FormEvent) => {
    e.preventDefault()
    const r = await api.post<{ message: string }>('/auth/forgot-password', { email }).catch(() => null)
    setDone(r?.data.message ?? 'Si un compte existe pour cet email, un lien a été émis.')
  }
  return (
    <Shell title="Mot de passe oublié">
      <Stack component="form" spacing={2} onSubmit={submit}>
        {done && <Alert severity="info">{done}</Alert>}
        <TextField label="Email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        <Button type="submit" variant="contained">Recevoir un lien</Button>
      </Stack>
    </Shell>
  )
}

export function ResetPasswordPage() {
  const [params] = useSearchParams()
  const nav = useNavigate()
  const [password, setPassword] = useState('')
  const [err, setErr] = useState<string | null>(null)
  const submit = async (e: FormEvent) => {
    e.preventDefault()
    try {
      await api.post('/auth/reset-password', { token: params.get('token'), newPassword: password })
      nav('/login')
    } catch (x) { setErr(errorMessage(x)) }
  }
  return (
    <Shell title="Nouveau mot de passe">
      <Stack component="form" spacing={2} onSubmit={submit}>
        {err && <Alert severity="error">{err}</Alert>}
        <TextField label="Nouveau mot de passe" type="password" required value={password} onChange={(e) => setPassword(e.target.value)}
          slotProps={{ htmlInput: { minLength: 8 } }} />
        <Button type="submit" variant="contained">Mettre à jour</Button>
      </Stack>
    </Shell>
  )
}
