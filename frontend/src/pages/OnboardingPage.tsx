import { PageBanner } from '../components/Bits'
import { Alert, Autocomplete, Box, Button, Card, CardContent, Chip, FormControlLabel, Stack, Switch, TextField, ToggleButton,
  ToggleButtonGroup, Typography } from '@mui/material'
import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import { LEVEL_LABELS } from '../api/labels'
import type { Career, Level, Preferences, Taxonomy } from '../api/types'
import { useAuth } from '../context/AuthContext'
import { useNotify } from '../context/Notify'

/** Onboarding facultatif : alimente le démarrage à froid des recommandations. */
export default function OnboardingPage() {
  const nav = useNavigate()
  const notify = useNotify()
  const { refresh } = useAuth()
  const [tax, setTax] = useState<Taxonomy | null>(null)
  const [prefs, setPrefs] = useState<Preferences>({ level: null, technologies: [], languages: ['fr', 'en'], goals: '', onboardingDone: false, trackingOptIn: true, career: null })
  const [err, setErr] = useState<string | null>(null)
  const [careers, setCareers] = useState<Career[]>([])
  const [params] = useSearchParams()

  useEffect(() => {
    api.get<Taxonomy>('/taxonomy').then((r) => setTax(r.data)).catch(() => undefined)
    const wanted = params.get('career')
    Promise.all([
      api.get<Career[]>('/taxonomy/careers').then((r) => r.data).catch(() => [] as Career[]),
      api.get<Preferences>('/me/preferences').then((r) => r.data).catch(() => null),
    ]).then(([cs, p]) => {
      setCareers(cs)
      let next: Preferences | null = p?.onboardingDone ? { ...p, goals: p.goals ?? '' } : null
      const c = wanted ? cs.find((x) => x.slug === wanted) : undefined
      if (c) {
        const base = next ?? { level: null, technologies: [], languages: ['fr', 'en'], goals: '', onboardingDone: false, trackingOptIn: true }
        next = { ...base, career: c.slug, technologies: Array.from(new Set([...base.technologies, ...c.technologies])) }
      }
      if (next) setPrefs(next)
    })
  }, [params])

  const career = careers.find((c) => c.slug === prefs.career) ?? null
  const chooseCareer = (c: Career | null) => setPrefs((p) => ({ ...p, career: c?.slug ?? null,
    technologies: c ? Array.from(new Set([...p.technologies, ...c.technologies])) : p.technologies }))
  const techOptions = Array.from(new Set([...(career?.technologies ?? []), ...(tax?.technologies ?? []).map((t) => t.name)]))

  const toggle = (key: 'technologies' | 'languages', v: string) =>
    setPrefs((p) => ({ ...p, [key]: p[key].includes(v) ? p[key].filter((x) => x !== v) : [...p[key], v] }))

  const save = async () => {
    try {
      await api.put('/me/preferences', prefs)
      await refresh()
      notify('Préférences enregistrées')
      nav('/')
    } catch (e) { setErr(errorMessage(e)) }
  }

  return (
    <Box sx={{ maxWidth: 860, mx: 'auto' }}>
      <PageBanner crumbs={[{ label: 'Accueil', to: '/' }, { label: 'Préférences' }]} title="Personnalisez votre expérience"
        description="Étape facultative : ces informations servent uniquement à proposer des recommandations pertinentes dès le premier jour." />
      {err && <Alert severity="error" sx={{ mb: 2 }}>{err}</Alert>}
      <Card sx={{ mb: 2 }}><CardContent>
        <Typography variant="h6" sx={{ mb: 0.5 }}>Métier visé</Typography>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 1.5 }}>
          Choisir un métier pré-remplit les technologies clés et oriente vos recommandations.
        </Typography>
        <Autocomplete options={careers} value={career} onChange={(_, v) => chooseCareer(v)}
          getOptionLabel={(c) => c.name} groupBy={(c) => c.domain ?? 'Autres'}
          isOptionEqualToValue={(a, b) => a.slug === b.slug}
          renderInput={(p) => <TextField {...p} placeholder="Ex. : Data Engineer, DevOps Engineer, SOC Analyst…" />} />
        {career && (
          <Box sx={{ mt: 1.5 }}>
            <Typography variant="body2">{career.mission}</Typography>
            <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75, mt: 1 }}>
              {career.subdomains.map((s) => <Chip key={s.slug} size="small" label={s.name} variant="outlined" />)}
            </Stack>
          </Box>
        )}
      </CardContent></Card>
      <Card sx={{ mb: 2 }}><CardContent>
        <Typography variant="h6" sx={{ mb: 1.5 }}>Technologies qui vous intéressent</Typography>
        {career && career.technologies.length > 0 && (
          <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1, mb: 2 }}>
            {career.technologies.map((t) => (
              <Chip key={t} label={t} clickable onClick={() => toggle('technologies', t)}
                color={prefs.technologies.includes(t) ? 'primary' : 'default'}
                variant={prefs.technologies.includes(t) ? 'filled' : 'outlined'} />
            ))}
          </Stack>
        )}
        <Autocomplete multiple freeSolo options={techOptions} value={prefs.technologies}
          onChange={(_, v) => setPrefs((p) => ({ ...p, technologies: (v as string[]).slice(0, 30) }))}
          renderInput={(p) => <TextField {...p} placeholder="Rechercher une technologie (Python, Kubernetes, Power BI…)" />} />
        <Typography variant="caption" color="text.secondary">Jusqu'à 30 technologies.</Typography>
      </CardContent></Card>
      <Card sx={{ mb: 2 }}><CardContent>
        <Typography variant="h6" sx={{ mb: 1.5 }}>Votre niveau</Typography>
        <ToggleButtonGroup exclusive value={prefs.level} onChange={(_, v) => setPrefs({ ...prefs, level: v as Level | null })}>
          {(Object.keys(LEVEL_LABELS) as Level[]).map((l) => <ToggleButton key={l} value={l}>{LEVEL_LABELS[l]}</ToggleButton>)}
        </ToggleButtonGroup>
        <Typography variant="h6" sx={{ mt: 3, mb: 1.5 }}>Langues</Typography>
        <Stack direction="row" spacing={1}>
          {[['fr', 'Français'], ['en', 'Anglais']].map(([v, l]) => (
            <Chip key={v} label={l} clickable onClick={() => toggle('languages', v)}
              color={prefs.languages.includes(v) ? 'primary' : 'default'} variant={prefs.languages.includes(v) ? 'filled' : 'outlined'} />
          ))}
        </Stack>
        <TextField label="Vos objectifs (facultatif)" fullWidth multiline minRows={2} sx={{ mt: 3 }} value={prefs.goals ?? ''}
          onChange={(e) => setPrefs({ ...prefs, goals: e.target.value })} placeholder="Ex. : préparer un stage en data engineering" />
        <FormControlLabel sx={{ mt: 2 }} control={<Switch checked={prefs.trackingOptIn} onChange={(e) => setPrefs({ ...prefs, trackingOptIn: e.target.checked })} />}
          label="Utiliser mes consultations pour améliorer mes recommandations" />
      </CardContent></Card>
      <Stack direction="row" spacing={2} sx={{ justifyContent: 'flex-end' }}>
        <Button onClick={() => nav('/')}>Plus tard</Button>
        <Button variant="contained" size="large" onClick={save}>Enregistrer</Button>
      </Stack>
    </Box>
  )
}
