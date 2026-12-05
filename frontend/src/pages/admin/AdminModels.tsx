import { Alert, Box, Button, Checkbox, Chip, Collapse, FormControlLabel, IconButton, Stack, Table, TableBody, TableCell,
  TableHead, TableRow, Typography } from '@mui/material'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import { Fragment, useCallback, useEffect, useState } from 'react'
import { api, errorMessage } from '../../api/client'
import type { ModelStatus, ModelVersion } from '../../api/types'
import { useNotify } from '../../context/Notify'
import { Section, StatusChip, fmtDate, num } from './common'

const TRAINABLE = ['content', 'item_cf', 'als', 'hybrid']

export default function AdminModels() {
  const notify = useNotify()
  const [models, setModels] = useState<ModelVersion[]>([])
  const [open, setOpen] = useState<number | null>(null)
  const [selected, setSelected] = useState<string[]>(TRAINABLE)
  const [autoApprove, setAutoApprove] = useState(false)
  const [busy, setBusy] = useState(false)
  const [report, setReport] = useState<string | null>(null)

  const load = useCallback(() => { api.get<ModelVersion[]>('/admin/models').then((r) => setModels(r.data)).catch((e) => notify(errorMessage(e), 'error')) }, [notify])
  useEffect(load, [load])

  const decide = async (m: ModelVersion, status: ModelStatus) => {
    const notes = window.prompt(`Note de décision pour ${m.modelName} ${m.version} (${status})`, '') ?? undefined
    try { await api.patch(`/admin/models/${m.id}/status`, { status, notes }); notify(`Version ${status}`); load() } catch (e) { notify(errorMessage(e), 'error') }
  }
  const setDefault = async (m: ModelVersion) => {
    try { await api.post(`/admin/models/${m.id}/default`); notify('Version de référence mise à jour'); load() } catch (e) { notify(errorMessage(e), 'error') }
  }
  const train = async () => {
    setBusy(true); setReport(null)
    try {
      const { data } = await api.post('/admin/models/train', { models: selected, autoApprove }, { timeout: 600_000 })
      const trained = (data.trained ?? []) as { model: string; status?: string; ndcg10?: number; error?: string }[]
      setReport(trained.map((t) => `${t.model} → ${t.error ? 'erreur : ' + t.error : `${t.status} (NDCG@10 ${num(t.ndcg10 ?? null)})`}`).join(' · '))
      load()
    } catch (e) { notify(errorMessage(e), 'error') } finally { setBusy(false) }
  }

  return (
    <>
      <Typography variant="h5" sx={{ mb: 2 }}>Modèles & MLOps</Typography>
      <Section title="Entraîner et évaluer">
        <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
          Séparation temporelle train/test, comparaison à la baseline popularité, enregistrement dans MLflow et dans le registre.
          Un candidat ne peut être activé qu'après validation.
        </Typography>
        <Stack direction="row" sx={{ flexWrap: 'wrap', alignItems: 'center' }}>
          {TRAINABLE.map((m) => (
            <FormControlLabel key={m} label={m} control={<Checkbox checked={selected.includes(m)}
              onChange={(e) => setSelected((s) => e.target.checked ? [...s, m] : s.filter((x) => x !== m))} />} />
          ))}
          <FormControlLabel label="Valider automatiquement si la porte de qualité est franchie"
            control={<Checkbox checked={autoApprove} onChange={(e) => setAutoApprove(e.target.checked)} />} />
          <Button variant="contained" disabled={busy || selected.length === 0} onClick={train}>{busy ? 'Entraînement…' : 'Lancer'}</Button>
        </Stack>
        {report && <Alert severity="info" sx={{ mt: 2 }}>{report}</Alert>}
      </Section>

      <Section title="Registre des versions">
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead><TableRow>
              <TableCell /><TableCell>Modèle</TableCell><TableCell>Version</TableCell><TableCell>Statut</TableCell><TableCell>Entraîné le</TableCell>
              <TableCell align="right">P@10</TableCell><TableCell align="right">R@10</TableCell><TableCell align="right">NDCG@10</TableCell>
              <TableCell align="right">MAP@10</TableCell><TableCell align="right">MRR</TableCell><TableCell align="right">Couverture</TableCell>
              <TableCell>Porte</TableCell><TableCell align="right">Actions</TableCell>
            </TableRow></TableHead>
            <TableBody>
              {models.map((m) => {
                const e10 = m.evaluations.find((e) => e.k === 10)
                return (
                  <Fragment key={m.id}>
                    <TableRow hover>
                      <TableCell><IconButton size="small" aria-label="Détails" onClick={() => setOpen(open === m.id ? null : m.id)}><ExpandMoreIcon fontSize="small" /></IconButton></TableCell>
                      <TableCell><b>{m.modelName}</b></TableCell>
                      <TableCell>{m.version} {m.isDefault && <Chip size="small" label="référence" color="primary" />}</TableCell>
                      <TableCell><StatusChip status={m.status} /></TableCell>
                      <TableCell sx={{ whiteSpace: 'nowrap' }}>{fmtDate(m.trainedAt)}</TableCell>
                      <TableCell align="right">{num(e10?.precision)}</TableCell><TableCell align="right">{num(e10?.recall)}</TableCell>
                      <TableCell align="right"><b>{num(e10?.ndcg)}</b></TableCell><TableCell align="right">{num(e10?.map)}</TableCell>
                      <TableCell align="right">{num(e10?.mrr)}</TableCell><TableCell align="right">{num(e10?.coverage, 2)}</TableCell>
                      <TableCell>{m.passesGate ? '✔' : '✘'}</TableCell>
                      <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                        {m.status !== 'VALIDATED' && <Button size="small" color="success" onClick={() => decide(m, 'VALIDATED')}>Valider</Button>}
                        {m.status === 'CANDIDATE' && <Button size="small" color="error" onClick={() => decide(m, 'REJECTED')}>Rejeter</Button>}
                        {m.status === 'VALIDATED' && !m.isDefault && <Button size="small" onClick={() => setDefault(m)}>Référence</Button>}
                        {m.status === 'VALIDATED' && <Button size="small" onClick={() => decide(m, 'ARCHIVED')}>Archiver</Button>}
                      </TableCell>
                    </TableRow>
                    <TableRow>
                      <TableCell colSpan={13} sx={{ py: 0, borderBottom: open === m.id ? undefined : 'none' }}>
                        <Collapse in={open === m.id} unmountOnExit>
                          <Box sx={{ py: 2, display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, gap: 2 }}>
                            <Box>
                              <Typography variant="subtitle2">Évaluation offline</Typography>
                              <Table size="small"><TableHead><TableRow><TableCell>K</TableCell><TableCell>Precision</TableCell><TableCell>Recall</TableCell><TableCell>NDCG</TableCell><TableCell>MAP</TableCell><TableCell>Diversité</TableCell><TableCell>Nouveauté</TableCell></TableRow></TableHead>
                                <TableBody>{m.evaluations.map((e) => (
                                  <TableRow key={e.k}><TableCell>{e.k}</TableCell><TableCell>{num(e.precision)}</TableCell><TableCell>{num(e.recall)}</TableCell><TableCell>{num(e.ndcg)}</TableCell><TableCell>{num(e.map)}</TableCell><TableCell>{num(e.diversity)}</TableCell><TableCell>{num(e.novelty, 2)}</TableCell></TableRow>
                                ))}</TableBody></Table>
                              <Typography variant="caption" color="text.secondary">
                                {m.evaluations[0]?.nEvalUsers ?? 0} utilisateurs évalués · split au {fmtDate(m.evaluations[0]?.splitAt)} ·
                                {` ${m.nUsers ?? 0} utilisateurs, ${m.nItems ?? 0} ressources, ${m.nInteractions ?? 0} interactions`}
                              </Typography>
                            </Box>
                            <Box>
                              <Typography variant="subtitle2">Paramètres & traçabilité</Typography>
                              <Typography variant="body2" sx={{ fontFamily: 'monospace', fontSize: 12, wordBreak: 'break-all' }}>{m.params}</Typography>
                              <Typography variant="body2" sx={{ mt: 1 }}>Run MLflow : {m.mlflowRunId ?? '—'}</Typography>
                              <Typography variant="body2">Décision : {m.validatedBy ?? '—'} {m.validatedAt && `le ${fmtDate(m.validatedAt)}`}</Typography>
                              {m.notes && <Typography variant="body2" color="text.secondary">{m.notes}</Typography>}
                            </Box>
                          </Box>
                        </Collapse>
                      </TableCell>
                    </TableRow>
                  </Fragment>
                )
              })}
              {models.length === 0 && <TableRow><TableCell colSpan={13}>Aucun modèle enregistré : démarrez le profil « ml ».</TableCell></TableRow>}
            </TableBody>
          </Table>
        </Box>
      </Section>
    </>
  )
}
