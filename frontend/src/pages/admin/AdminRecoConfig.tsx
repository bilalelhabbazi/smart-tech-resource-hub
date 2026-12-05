import { Alert, Box, Button, Card, CardContent, Chip, FormControl, InputLabel, MenuItem, Select, Slider, Stack, Table,
  TableBody, TableCell, TableHead, TableRow, TextField, ToggleButton, ToggleButtonGroup, Typography } from '@mui/material'
import { useCallback, useEffect, useState } from 'react'
import { api, errorMessage } from '../../api/client'
import type { ConfigHistory, ModelCatalog, ModelVersion, RecoConfig, RecoMode, RecoSlot } from '../../api/types'
import { useNotify } from '../../context/Notify'
import { Section, fmtDate } from './common'

const SLOT_LABELS: Record<RecoSlot, string> = {
  FOR_YOU: 'Pour vous', SIMILAR: 'Similaires', POPULAR: 'Populaires', TRENDING: 'Tendances',
  BY_TECHNOLOGY: 'Par technologie', NEW: 'Nouveautés', CONTINUE: 'Continuer',
}
const MODE_HELP: Record<RecoMode, string> = {
  MANUAL: "Vous choisissez explicitement le modèle (une version validée est exigée pour un modèle entraîné).",
  DEFAULT: 'Configuration stable de référence ; sert aussi de repli.',
  AUTO: 'Le système choisit le meilleur modèle VALIDÉ selon les données disponibles et le NDCG@10 ; repli sur le défaut sinon.',
}

export default function AdminRecoConfig() {
  const notify = useNotify()
  const [configs, setConfigs] = useState<RecoConfig[]>([])
  const [catalog, setCatalog] = useState<ModelCatalog | null>(null)
  const [models, setModels] = useState<ModelVersion[]>([])
  const [history, setHistory] = useState<ConfigHistory[]>([])
  const [slot, setSlot] = useState<RecoSlot>('FOR_YOU')
  const [draft, setDraft] = useState<RecoConfig | null>(null)
  const [reason, setReason] = useState('')

  const load = useCallback(() => {
    api.get<RecoConfig[]>('/admin/recommendation-config').then((r) => setConfigs(r.data)).catch((e) => notify(errorMessage(e), 'error'))
    api.get<ModelCatalog>('/admin/models/catalog').then((r) => setCatalog(r.data)).catch(() => undefined)
    api.get<ModelVersion[]>('/admin/models').then((r) => setModels(r.data)).catch(() => undefined)
    api.get<ConfigHistory[]>('/admin/recommendation-config/history').then((r) => setHistory(r.data)).catch(() => undefined)
  }, [notify])
  useEffect(load, [load])
  useEffect(() => { const c = configs.find((x) => x.slot === slot); setDraft(c ? { ...c, weights: { ...c.weights } } : null) }, [configs, slot])

  const compatible = (catalog?.models ?? []).filter((m) => m.slots.includes(slot))
  const versions = draft ? models.filter((m) => m.modelName === draft.modelName && m.status === 'VALIDATED') : []

  const save = async () => {
    if (!draft) return
    try {
      await api.put(`/admin/recommendation-config/${slot}`, { ...draft, modelVersion: draft.modelVersion || null, reason })
      notify('Configuration enregistrée et journalisée'); setReason(''); load()
    } catch (e) { notify(errorMessage(e), 'error') }
  }
  const setW = (k: string, v: number) => setDraft((d) => (d ? { ...d, weights: { ...d.weights, [k]: v } } : d))

  return (
    <>
      <Typography variant="h5" sx={{ mb: 2 }}>Moteur de recommandation</Typography>
      {catalog && (
        <Alert severity={catalog.collaborativeReady ? 'success' : 'info'} sx={{ mb: 2 }}>
          {catalog.interactions} interactions · {catalog.users} utilisateurs actifs —
          {catalog.collaborativeReady ? ' volume suffisant pour les modèles collaboratifs.' : ' démarrage à froid : les modèles collaboratifs sont exclus du mode automatique.'}
          {' '}Service ML : <b>{String(catalog.ml?.status ?? 'inconnu')}</b>
        </Alert>
      )}
      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr 1fr', md: 'repeat(4, 1fr)', xl: 'repeat(7, 1fr)' }, gap: 1.5, mb: 3 }}>
        {configs.map((c) => (
          <Card key={c.slot} onClick={() => setSlot(c.slot)} sx={{ cursor: 'pointer', borderColor: c.slot === slot ? 'primary.main' : undefined, borderWidth: c.slot === slot ? 2 : 1 }}>
            <CardContent sx={{ p: 1.5, '&:last-child': { pb: 1.5 } }}>
              <Typography variant="subtitle2">{SLOT_LABELS[c.slot]}</Typography>
              <Chip size="small" label={c.mode} sx={{ my: 0.5 }} color={c.mode === 'AUTO' ? 'secondary' : c.mode === 'MANUAL' ? 'primary' : 'default'} />
              <Typography variant="caption" component="div" color="text.secondary">
                Actif : <b>{c.effectiveModel}</b>{c.effectiveVersion ? ` ${c.effectiveVersion}` : ''}
              </Typography>
            </CardContent>
          </Card>
        ))}
      </Box>

      {draft && (
        <Section title={`Configuration — ${SLOT_LABELS[slot]}`}>
          <Alert severity="info" variant="outlined" sx={{ mb: 2 }}>Modèle effectif : <b>{draft.effectiveModel}</b>
            {draft.effectiveVersion && ` (${draft.effectiveVersion})`} — {draft.effectiveReason}</Alert>
          <Typography variant="subtitle2" sx={{ mb: 1 }}>Mode de sélection</Typography>
          <ToggleButtonGroup exclusive value={draft.mode} onChange={(_, v) => v && setDraft({ ...draft, mode: v })} sx={{ mb: 1 }}>
            <ToggleButton value="MANUAL">Manuel</ToggleButton><ToggleButton value="DEFAULT">Par défaut</ToggleButton><ToggleButton value="AUTO">Automatique</ToggleButton>
          </ToggleButtonGroup>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>{MODE_HELP[draft.mode]}</Typography>

          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: 'repeat(3, 1fr)' }, gap: 2, mb: 2 }}>
            <FormControl><InputLabel>Modèle (manuel)</InputLabel>
              <Select label="Modèle (manuel)" value={draft.modelName} onChange={(e) => setDraft({ ...draft, modelName: e.target.value, modelVersion: null })}>
                {compatible.map((m) => <MenuItem key={m.name} value={m.name}>{m.label}{!m.dataSufficient ? ' — données insuffisantes' : ''}</MenuItem>)}
              </Select></FormControl>
            <FormControl disabled={!compatible.find((m) => m.name === draft.modelName)?.needsTraining}><InputLabel shrink>Version</InputLabel>
              <Select label="Version" displayEmpty notched value={draft.modelVersion ?? ''} onChange={(e) => setDraft({ ...draft, modelVersion: e.target.value || null })}>
                <MenuItem value="">Dernière version validée</MenuItem>
                {versions.map((v) => <MenuItem key={v.id} value={v.version}>{v.version}{v.isDefault ? ' (référence)' : ''}</MenuItem>)}
              </Select></FormControl>
            <FormControl><InputLabel>Modèle par défaut / repli</InputLabel>
              <Select label="Modèle par défaut / repli" value={draft.defaultModel} onChange={(e) => setDraft({ ...draft, defaultModel: e.target.value })}>
                {compatible.map((m) => <MenuItem key={m.name} value={m.name}>{m.label}</MenuItem>)}
              </Select></FormControl>
          </Box>

          <Typography variant="subtitle2" sx={{ mb: 1 }}>Paramètres avancés</Typography>
          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: 'repeat(3, 1fr)' }, gap: 3, mb: 2 }}>
            <TextField type="number" label="Top-N" value={draft.topN} onChange={(e) => setDraft({ ...draft, topN: Number(e.target.value) })} slotProps={{ htmlInput: { min: 1, max: 100 } }} />
            <TextField type="number" label="Fenêtre temporelle (jours)" value={draft.timeWindowDays} onChange={(e) => setDraft({ ...draft, timeWindowDays: Number(e.target.value) })} />
            <TextField type="number" label="Exclure les vues récentes (jours)" value={draft.excludeSeenDays} onChange={(e) => setDraft({ ...draft, excludeSeenDays: Number(e.target.value) })} />
            <Box><Typography variant="body2">Diversité (MMR) : {draft.diversity.toFixed(2)}</Typography>
              <Slider min={0} max={1} step={0.05} value={draft.diversity} onChange={(_, v) => setDraft({ ...draft, diversity: v as number })} /></Box>
            <Box><Typography variant="body2">Fraîcheur : {draft.freshness.toFixed(2)}</Typography>
              <Slider min={0} max={1} step={0.05} value={draft.freshness} onChange={(_, v) => setDraft({ ...draft, freshness: v as number })} /></Box>
            <TextField type="number" label="Seuil minimal de score" value={draft.minScore} onChange={(e) => setDraft({ ...draft, minScore: Number(e.target.value) })} slotProps={{ htmlInput: { step: 0.05, min: 0 } }} />
          </Box>
          {(draft.modelName === 'hybrid' || slot === 'FOR_YOU') && (
            <>
              <Typography variant="subtitle2" sx={{ mb: 1 }}>Poids des signaux (modèle hybride)</Typography>
              <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: 'repeat(3, 1fr)' }, gap: 3, mb: 2 }}>
                {(['content', 'collab', 'popularity'] as const).map((k) => (
                  <Box key={k}><Typography variant="body2">{k} : {(draft.weights[k] ?? 0).toFixed(2)}</Typography>
                    <Slider min={0} max={1} step={0.05} value={draft.weights[k] ?? 0} onChange={(_, v) => setW(k, v as number)} /></Box>
                ))}
              </Box>
            </>
          )}
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
            <TextField fullWidth required label="Raison du changement (journalisée)" value={reason} onChange={(e) => setReason(e.target.value)} />
            <Button variant="contained" disabled={!reason.trim()} onClick={save} sx={{ minWidth: 180 }}>Enregistrer</Button>
          </Stack>
        </Section>
      )}

      <Section title="Historique des changements">
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead><TableRow><TableCell>Date</TableCell><TableCell>Liste</TableCell><TableCell>Auteur</TableCell><TableCell>Raison</TableCell><TableCell>Ancienne → nouvelle configuration</TableCell></TableRow></TableHead>
            <TableBody>
              {history.map((h) => (
                <TableRow key={h.id}>
                  <TableCell sx={{ whiteSpace: 'nowrap' }}>{fmtDate(h.changedAt)}</TableCell><TableCell>{h.slot}</TableCell>
                  <TableCell>{h.changedBy}</TableCell><TableCell>{h.reason}</TableCell>
                  <TableCell sx={{ fontFamily: 'monospace', fontSize: 11, maxWidth: 520 }}>
                    <div style={{ color: '#a33' }}>{h.oldConfig}</div><div style={{ color: '#2a7' }}>{h.newConfig}</div>
                  </TableCell>
                </TableRow>
              ))}
              {history.length === 0 && <TableRow><TableCell colSpan={5}>Aucun changement enregistré.</TableCell></TableRow>}
            </TableBody>
          </Table>
        </Box>
      </Section>
    </>
  )
}
