import { Alert, Box, CircularProgress, Table, TableBody, TableCell, TableHead, TableRow, Typography } from '@mui/material'
import { useEffect, useMemo, useState } from 'react'
import { Bar, BarChart, CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api, errorMessage } from '../../api/client'
import type { Dashboard } from '../../api/types'
import { Section, Stat, fmtDate, pct } from './common'

const SERIES = [['VIEW', '#2b3a67'], ['OUTBOUND_CLICK', '#0f9d8a'], ['RECO_CLICK', '#c9861a'], ['FAVORITE', '#d64b5b'], ['SEARCH', '#7a5bd6']] as const

export default function AdminDashboard() {
  const [d, setD] = useState<Dashboard | null>(null)
  const [err, setErr] = useState<string | null>(null)
  useEffect(() => { api.get<Dashboard>('/admin/dashboard').then((r) => setD(r.data)).catch((e) => setErr(errorMessage(e))) }, [])

  const daily = useMemo(() => (d?.daily30d ?? []).map((p) => ({ day: p.day.slice(5), ...p.counts })), [d])
  if (err) return <Alert severity="error">{err}</Alert>
  if (!d) return <CircularProgress />
  const grid4 = { display: 'grid', gridTemplateColumns: { xs: '1fr 1fr', lg: 'repeat(4, 1fr)' }, gap: 2, mb: 3 }

  return (
    <>
      <Typography variant="h5" sx={{ mb: 2 }}>Tableau de bord</Typography>
      <Box sx={grid4}>
        <Stat label="Utilisateurs" value={d.users} hint={`+${d.newUsers7d} sur 7 jours`} />
        <Stat label="Utilisateurs actifs" value={d.activeUsers7d} hint={`${d.activeUsers30d} sur 30 jours`} />
        <Stat label="Ressources actives" value={d.activeResources} hint={`${d.resources} au total`} />
        <Stat label="Recherches (7 j)" value={d.searches7d} hint={`${d.zeroResultSearches7d} sans résultat`} />
      </Box>

      <Section title="Interactions quotidiennes (30 jours)">
        <Box sx={{ height: 280 }}>
          <ResponsiveContainer>
            <LineChart data={daily}>
              <CartesianGrid strokeDasharray="3 3" stroke="#e3e6ee" />
              <XAxis dataKey="day" fontSize={12} /><YAxis fontSize={12} /><Tooltip /><Legend />
              {SERIES.map(([k, c]) => <Line key={k} type="monotone" dataKey={k} stroke={c} dot={false} strokeWidth={2} />)}
            </LineChart>
          </ResponsiveContainer>
        </Box>
      </Section>

      <Section title="Visionnage vidéo — mesuré par le lecteur intégré (30 jours)">
        <Box sx={{ ...grid4, mb: 2 }}>
          <Stat label="Minutes regardées" value={d.video.watchMinutes30d} hint={`${d.video.sessions30d} séance(s) · ${d.video.viewers30d} spectateur(s)`} />
          <Stat label="Taux de complétion" value={pct(d.video.completionRate, 0)} hint="vidéos vues à ≥ 90 %" />
          <Stat label="Position moyenne atteinte" value={pct(d.video.avgWatchedRatio, 0)} />
          <Stat label="Pauses / déplacements" value={`${d.video.pauses30d} / ${d.video.seeks30d}`} />
        </Box>
        <Table size="small"><TableBody>
          {d.video.topVideosMinutes.map((v) => <TableRow key={v.key}><TableCell>{v.key}</TableCell><TableCell align="right">{v.count} min</TableCell></TableRow>)}
          {d.video.topVideosMinutes.length === 0 && <TableRow><TableCell>Aucun visionnage sur la période.</TableCell></TableRow>}
        </TableBody></Table>
      </Section>

      <Section title="Performance des recommandations (30 jours)">
        <Table size="small">
          <TableHead><TableRow>
            <TableCell>Liste</TableCell><TableCell>Modèle</TableCell><TableCell>Version</TableCell>
            <TableCell align="right">Listes</TableCell><TableCell align="right">Items affichés</TableCell>
            <TableCell align="right">Clics</TableCell><TableCell align="right">CTR</TableCell>
            <TableCell align="right">Latence moy.</TableCell><TableCell align="right">Replis</TableCell>
          </TableRow></TableHead>
          <TableBody>
            {d.recoCtr.map((r) => (
              <TableRow key={r.slot + r.model + r.version}>
                <TableCell>{r.slot}</TableCell><TableCell>{r.model}</TableCell><TableCell>{r.version}</TableCell>
                <TableCell align="right">{r.lists}</TableCell><TableCell align="right">{r.items}</TableCell>
                <TableCell align="right">{r.clicks}</TableCell><TableCell align="right"><b>{pct(r.ctr, 2)}</b></TableCell>
                <TableCell align="right">{r.avgLatencyMs ? `${Math.round(r.avgLatencyMs)} ms` : '—'}</TableCell>
                <TableCell align="right">{r.fallbacks}</TableCell>
              </TableRow>
            ))}
            {d.recoCtr.length === 0 && <TableRow><TableCell colSpan={9}>Aucune recommandation affichée sur la période.</TableCell></TableRow>}
          </TableBody>
        </Table>
      </Section>

      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', lg: '1fr 1fr' }, gap: 3 }}>
        <Section title="Ressources les plus consultées">
          <Table size="small"><TableBody>
            {d.topResources.map((r) => <TableRow key={r.key}><TableCell>{r.key}</TableCell><TableCell align="right">{r.count}</TableCell></TableRow>)}
          </TableBody></Table>
        </Section>
        <Section title="Recherches fréquentes">
          <Table size="small"><TableBody>
            {d.topSearches.map((r) => <TableRow key={r.key}><TableCell>{r.key}</TableCell><TableCell align="right">{r.count}</TableCell></TableRow>)}
            {d.topSearches.length === 0 && <TableRow><TableCell>—</TableCell></TableRow>}
          </TableBody></Table>
        </Section>
        <Section title="Catalogue par type">
          <Box sx={{ height: 240 }}>
            <ResponsiveContainer>
              <BarChart data={d.resourcesByType.map((x) => ({ type: x.key, n: x.count }))}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e3e6ee" />
                <XAxis dataKey="type" fontSize={11} /><YAxis fontSize={12} /><Tooltip />
                <Bar dataKey="n" name="Ressources" fill="#2b3a67" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </Box>
        </Section>
        <Section title="Qualité des données">
          <Table size="small"><TableBody>
            <TableRow><TableCell>Description manquante ou trop courte</TableCell><TableCell align="right">{d.quality.missingDescription}</TableCell></TableRow>
            <TableRow><TableCell>Sans technologie associée</TableCell><TableCell align="right">{d.quality.withoutTechnology}</TableCell></TableRow>
            <TableRow><TableCell>Licence à vérifier / inconnue</TableCell><TableCell align="right">{d.quality.toVerifyLicense}</TableCell></TableRow>
            <TableRow><TableCell>En attente de validation</TableCell><TableCell align="right">{d.quality.pendingReview}</TableCell></TableRow>
            <TableRow><TableCell>Liens indisponibles</TableCell><TableCell align="right">{d.quality.unavailable}</TableCell></TableRow>
          </TableBody></Table>
        </Section>
      </Box>
      <Typography variant="caption" color="text.secondary">Généré le {fmtDate(d.generatedAt)} (cache 2 min)</Typography>
    </>
  )
}
