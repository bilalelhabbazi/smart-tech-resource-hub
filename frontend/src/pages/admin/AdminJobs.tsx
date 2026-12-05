import { Box, Button, Collapse, Stack, Table, TableBody, TableCell, TableHead, TableRow, Typography } from '@mui/material'
import { Fragment, useCallback, useEffect, useState } from 'react'
import { api, errorMessage } from '../../api/client'
import type { Job } from '../../api/types'
import { useNotify } from '../../context/Notify'
import { Section, StatusChip, fmtDate } from './common'

export default function AdminJobs() {
  const notify = useNotify()
  const [jobs, setJobs] = useState<Job[]>([])
  const [open, setOpen] = useState<number | null>(null)
  const [busy, setBusy] = useState(false)
  const load = useCallback(() => {
    api.get<{ content: Job[] }>('/admin/ingestion-jobs', { params: { size: 50 } }).then((r) => setJobs(r.data.content)).catch((e) => notify(errorMessage(e), 'error'))
  }, [notify])
  useEffect(load, [load])
  const linkCheck = async () => {
    setBusy(true)
    try {
      const { data } = await api.post<Job>('/admin/link-check', null, { params: { batch: 50 }, timeout: 600_000 })
      notify(`${data.found} lien(s) vérifié(s), ${data.updated} cassé(s)`, 'info'); load()
    } catch (e) { notify(errorMessage(e), 'error') } finally { setBusy(false) }
  }
  return (
    <>
      <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
        <Typography variant="h5">Imports & vérification des liens</Typography>
        <Button variant="outlined" disabled={busy} onClick={linkCheck}>{busy ? 'Vérification…' : 'Vérifier 50 liens'}</Button>
      </Stack>
      <Section title="Journal des jobs d'ingestion">
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead><TableRow><TableCell>#</TableCell><TableCell>Type</TableCell><TableCell>Source</TableCell><TableCell>Statut</TableCell><TableCell>Début</TableCell>
              <TableCell align="right">Trouvés</TableCell><TableCell align="right">Créés</TableCell><TableCell align="right">MAJ</TableCell>
              <TableCell align="right">Doublons</TableCell><TableCell align="right">Erreurs</TableCell><TableCell>Par</TableCell><TableCell /></TableRow></TableHead>
            <TableBody>
              {jobs.map((j) => (
                <Fragment key={j.id}>
                  <TableRow hover>
                    <TableCell>{j.id}</TableCell><TableCell>{j.kind}{j.dryRun ? ' (simulation)' : ''}</TableCell><TableCell>{j.source ?? '—'}</TableCell>
                    <TableCell><StatusChip status={j.status} /></TableCell><TableCell sx={{ whiteSpace: 'nowrap' }}>{fmtDate(j.startedAt)}</TableCell>
                    <TableCell align="right">{j.found}</TableCell><TableCell align="right">{j.created}</TableCell><TableCell align="right">{j.updated}</TableCell>
                    <TableCell align="right">{j.duplicates}</TableCell><TableCell align="right">{j.failed}</TableCell><TableCell>{j.triggeredBy}</TableCell>
                    <TableCell>{j.log && <Button size="small" onClick={() => setOpen(open === j.id ? null : j.id)}>Journal</Button>}</TableCell>
                  </TableRow>
                  {j.log && (
                    <TableRow><TableCell colSpan={12} sx={{ py: 0, borderBottom: open === j.id ? undefined : 'none' }}>
                      <Collapse in={open === j.id} unmountOnExit>
                        <Box component="pre" sx={{ fontSize: 12, whiteSpace: 'pre-wrap', bgcolor: '#f5f6fa', p: 1.5, borderRadius: 1, my: 1 }}>{j.log}</Box>
                      </Collapse>
                    </TableCell></TableRow>
                  )}
                </Fragment>
              ))}
            </TableBody>
          </Table>
        </Box>
      </Section>
    </>
  )
}
