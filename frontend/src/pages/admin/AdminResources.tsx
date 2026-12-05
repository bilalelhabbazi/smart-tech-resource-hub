import { Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, FormControl, FormControlLabel, InputLabel,
  Link, MenuItem, Pagination, Select, Stack, Switch, Table, TableBody, TableCell, TableHead, TableRow, TextField, Typography } from '@mui/material'
import { useCallback, useEffect, useState } from 'react'
import { api, errorMessage } from '../../api/client'
import { LEVEL_LABELS, LICENSE_LABELS, STATUS_LABELS, TYPE_LABELS } from '../../api/labels'
import type { ImportReport, LicenseStatus, Page, ResourceCard, ResourceDetail, ResourceStatus, ResourceType, ResourceUpsert, Level } from '../../api/types'
import { useNotify } from '../../context/Notify'
import { Section, StatusChip } from './common'

const EMPTY: ResourceUpsert = { title: '', canonicalUrl: '', resourceType: 'DOCUMENTATION', technologies: [], tags: [], licenseStatus: 'TO_VERIFY', status: 'ACTIVE', sourceName: 'Manuel' }

function opts<T extends string>(labels: Record<T, string>) {
  return (Object.keys(labels) as T[]).map((k) => <MenuItem key={k} value={k}>{labels[k]}</MenuItem>)
}

export default function AdminResources() {
  const notify = useNotify()
  const [filters, setFilters] = useState({ q: '', status: '', type: '' })
  const [page, setPage] = useState(0)
  const [data, setData] = useState<Page<ResourceCard> | null>(null)
  const [edit, setEdit] = useState<{ id: number | null; form: ResourceUpsert } | null>(null)
  const [importOpen, setImportOpen] = useState(false)

  const load = useCallback(() => {
    const params: Record<string, string | number> = { page, size: 25 }
    Object.entries(filters).forEach(([k, v]) => { if (v) params[k] = v })
    api.get<Page<ResourceCard>>('/admin/resources', { params }).then((r) => setData(r.data))
      .catch((e) => notify(errorMessage(e), 'error'))
  }, [filters, page, notify])
  useEffect(load, [load])

  const open = async (id: number | null) => {
    if (id == null) { setEdit({ id: null, form: { ...EMPTY } }); return }
    const { data: d } = await api.get<ResourceDetail>(`/admin/resources/${id}`)
    setEdit({ id, form: { title: d.title, description: d.description, canonicalUrl: d.canonicalUrl, embedUrl: d.embedUrl,
      thumbnailUrl: d.thumbnailUrl, resourceType: d.resourceType, category: d.category, level: d.level, language: d.language,
      estimatedDuration: d.estimatedDuration, author: d.author, publisher: d.publisher, publishedAt: d.publishedAt, license: d.license,
      licenseStatus: d.licenseStatus, attribution: d.attribution, usageNotes: d.usageNotes, technologies: d.technologies, tags: d.tags,
      sourceName: d.sourceName, externalId: d.externalId, status: d.status } })
  }
  const save = async () => {
    if (!edit) return
    try {
      if (edit.id == null) await api.post('/admin/resources', edit.form); else await api.put(`/admin/resources/${edit.id}`, edit.form)
      notify('Ressource enregistrée'); setEdit(null); load()
    } catch (e) { notify(errorMessage(e), 'error') }
  }
  const changeStatus = async (id: number, status: ResourceStatus) => {
    try {
      await api.patch(`/admin/resources/${id}/status`, { status })
      setData((d) => (d ? { ...d, content: d.content.map((r) => (r.id === id ? { ...r, status } : r)) } : d))
      notify('Statut mis à jour')
    }
    catch (e) { notify(errorMessage(e), 'error') }
  }
  const remove = async (id: number) => {
    if (!window.confirm('Supprimer définitivement cette ressource ?')) return
    try { await api.delete(`/admin/resources/${id}`); load() } catch (e) { notify(errorMessage(e), 'error') }
  }
  const f = edit?.form
  const setF = (patch: Partial<ResourceUpsert>) => setEdit((e) => (e ? { ...e, form: { ...e.form, ...patch } } : e))

  return (
    <>
      <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
        <Typography variant="h5">Ressources</Typography>
        <Stack direction="row" spacing={1}>
          <Button variant="outlined" onClick={() => setImportOpen(true)}>Importer CSV / JSON</Button>
          <Button variant="contained" onClick={() => open(null)}>Nouvelle ressource</Button>
        </Stack>
      </Stack>
      <Section title="Filtres">
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
          <TextField size="small" label="Recherche" value={filters.q} onChange={(e) => { setPage(0); setFilters({ ...filters, q: e.target.value }) }} />
          <FormControl size="small" sx={{ minWidth: 180 }}><InputLabel>Statut</InputLabel>
            <Select label="Statut" value={filters.status} onChange={(e) => { setPage(0); setFilters({ ...filters, status: e.target.value }) }}>
              <MenuItem value="">Tous</MenuItem>{opts(STATUS_LABELS)}
            </Select></FormControl>
          <FormControl size="small" sx={{ minWidth: 180 }}><InputLabel>Type</InputLabel>
            <Select label="Type" value={filters.type} onChange={(e) => { setPage(0); setFilters({ ...filters, type: e.target.value }) }}>
              <MenuItem value="">Tous</MenuItem>{opts(TYPE_LABELS)}
            </Select></FormControl>
        </Stack>
      </Section>
      <Box sx={{ overflowX: 'auto' }}>
        <Table size="small">
          <TableHead><TableRow><TableCell>#</TableCell><TableCell>Titre</TableCell><TableCell>Type</TableCell><TableCell>Source</TableCell>
            <TableCell>Licence</TableCell><TableCell>Statut</TableCell><TableCell align="right">Actions</TableCell></TableRow></TableHead>
          <TableBody>
            {data?.content.map((r) => (
              <TableRow key={r.id} hover>
                <TableCell>{r.id}</TableCell>
                <TableCell sx={{ maxWidth: 360 }}><Link href={r.canonicalUrl} target="_blank" rel="noopener noreferrer">{r.title}</Link>
                  <Typography variant="caption" component="div" color="text.secondary">{r.technologies.join(', ')}</Typography></TableCell>
                <TableCell>{TYPE_LABELS[r.resourceType]}</TableCell>
                <TableCell>{r.sourceName}</TableCell>
                <TableCell><StatusChip status={r.licenseStatus === 'TO_VERIFY' ? 'TO_VERIFY' : 'ACTIVE'} label={LICENSE_LABELS[r.licenseStatus]} /></TableCell>
                <TableCell>
                  <Select size="small" value={r.status} onChange={(e) => changeStatus(r.id, e.target.value as ResourceStatus)} variant="standard"
                    inputProps={{ 'aria-label': `Statut de ${r.title}` }}>
                    {opts(STATUS_LABELS)}
                  </Select>
                </TableCell>
                <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                  <Button size="small" onClick={() => open(r.id)}>Modifier</Button>
                  <Button size="small" color="error" onClick={() => remove(r.id)}>Supprimer</Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Box>
      {data && data.totalPages > 1 && <Stack sx={{ alignItems: 'center', mt: 2 }}><Pagination count={data.totalPages} page={page + 1} onChange={(_, p) => setPage(p - 1)} /></Stack>}

      <Dialog open={!!edit} onClose={() => setEdit(null)} maxWidth="md" fullWidth>
        <DialogTitle>{edit?.id ? `Modifier #${edit.id}` : 'Nouvelle ressource'}</DialogTitle>
        {f && (
          <DialogContent>
            <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, gap: 2, pt: 1 }}>
              <TextField label="Titre" required value={f.title} onChange={(e) => setF({ title: e.target.value })} sx={{ gridColumn: '1 / -1' }} />
              <TextField label="URL canonique" required value={f.canonicalUrl} onChange={(e) => setF({ canonicalUrl: e.target.value })} sx={{ gridColumn: '1 / -1' }} />
              <TextField label="Description" multiline minRows={3} value={f.description ?? ''} onChange={(e) => setF({ description: e.target.value })} sx={{ gridColumn: '1 / -1' }} />
              <FormControl><InputLabel>Type</InputLabel><Select label="Type" value={f.resourceType} onChange={(e) => setF({ resourceType: e.target.value as ResourceType })}>{opts(TYPE_LABELS)}</Select></FormControl>
              <FormControl><InputLabel>Niveau</InputLabel><Select label="Niveau" value={f.level ?? ''} onChange={(e) => setF({ level: (e.target.value || null) as Level | null })}><MenuItem value="">—</MenuItem>{opts(LEVEL_LABELS)}</Select></FormControl>
              <TextField label="Catégorie" value={f.category ?? ''} onChange={(e) => setF({ category: e.target.value })} />
              <TextField label="Technologies (séparées par des virgules)" value={(f.technologies ?? []).join(', ')}
                onChange={(e) => setF({ technologies: e.target.value.split(',').map((s) => s.trim()).filter(Boolean) })} />
              <TextField label="Langue (fr, en…)" value={f.language ?? ''} onChange={(e) => setF({ language: e.target.value })} />
              <TextField label="Durée estimée (min)" type="number" value={f.estimatedDuration ?? ''} onChange={(e) => setF({ estimatedDuration: e.target.value ? Number(e.target.value) : null })} />
              <TextField label="Auteur" value={f.author ?? ''} onChange={(e) => setF({ author: e.target.value })} />
              <TextField label="Éditeur" value={f.publisher ?? ''} onChange={(e) => setF({ publisher: e.target.value })} />
              <TextField label="Source / provenance" required value={f.sourceName ?? ''} onChange={(e) => setF({ sourceName: e.target.value })} />
              <TextField label="Date de publication" type="date" value={f.publishedAt ?? ''} onChange={(e) => setF({ publishedAt: e.target.value || null })} slotProps={{ inputLabel: { shrink: true } }} />
              <TextField label="Licence" value={f.license ?? ''} onChange={(e) => setF({ license: e.target.value })} />
              <FormControl><InputLabel>Statut de licence</InputLabel><Select label="Statut de licence" value={f.licenseStatus ?? 'TO_VERIFY'} onChange={(e) => setF({ licenseStatus: e.target.value as LicenseStatus })}>{opts(LICENSE_LABELS)}</Select></FormControl>
              <TextField label="Attribution" value={f.attribution ?? ''} onChange={(e) => setF({ attribution: e.target.value })} />
              <TextField label="URL du lecteur intégré (YouTube embed)" value={f.embedUrl ?? ''} onChange={(e) => setF({ embedUrl: e.target.value })} />
              <TextField label="Notes d'utilisation" value={f.usageNotes ?? ''} onChange={(e) => setF({ usageNotes: e.target.value })} sx={{ gridColumn: '1 / -1' }} />
              <FormControl><InputLabel>Statut</InputLabel><Select label="Statut" value={f.status ?? 'ACTIVE'} onChange={(e) => setF({ status: e.target.value as ResourceStatus })}>{opts(STATUS_LABELS)}</Select></FormControl>
            </Box>
          </DialogContent>
        )}
        <DialogActions><Button onClick={() => setEdit(null)}>Annuler</Button><Button variant="contained" onClick={save}>Enregistrer</Button></DialogActions>
      </Dialog>

      <ImportDialog open={importOpen} onClose={() => { setImportOpen(false); load() }} />
    </>
  )
}

function ImportDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const [file, setFile] = useState<File | null>(null)
  const [dryRun, setDryRun] = useState(true)
  const [autoApprove, setAutoApprove] = useState(false)
  const [report, setReport] = useState<ImportReport | null>(null)
  const [err, setErr] = useState<string | null>(null)
  const run = async () => {
    if (!file) return
    const fd = new FormData()
    fd.append('file', file)
    setErr(null)
    try {
      const { data } = await api.post<ImportReport>('/admin/resources/import', fd, { params: { dryRun, autoApprove } })
      setReport(data)
    } catch (e) { setErr(errorMessage(e)) }
  }
  return (
    <Dialog open={open} onClose={onClose} maxWidth="sm" fullWidth>
      <DialogTitle>Importer des ressources</DialogTitle>
      <DialogContent>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          CSV (en-têtes : title, description, url, type, category, technologies, level, language, duration, author, publisher,
          published_at, license, license_status, tags, source, external_id — listes séparées par « ; ») ou JSON (tableau d'objets).
          Les doublons sont détectés par URL canonique et identifiant externe.
        </Typography>
        <Button variant="outlined" component="label">{file ? file.name : 'Choisir un fichier'}
          <input hidden type="file" accept=".csv,.json" onChange={(e) => { setFile(e.target.files?.[0] ?? null); setReport(null) }} />
        </Button>
        <Stack sx={{ mt: 2 }}>
          <FormControlLabel control={<Switch checked={dryRun} onChange={(e) => setDryRun(e.target.checked)} />} label="Simulation (aucune écriture)" />
          <FormControlLabel control={<Switch checked={autoApprove} onChange={(e) => setAutoApprove(e.target.checked)} />} label="Publier directement (sinon : en revue)" />
        </Stack>
        {err && <Alert severity="error" sx={{ mt: 2 }}>{err}</Alert>}
        {report && (
          <Alert severity={report.failed ? 'warning' : 'success'} sx={{ mt: 2 }}>
            {report.dryRun ? 'Simulation — ' : ''}{report.found} lue(s) · {report.created} créée(s) · {report.updated} mise(s) à jour ·
            {' '}{report.duplicates} doublon(s) · {report.failed} erreur(s) (job #{report.jobId})
            {report.errors.slice(0, 10).map((e) => <div key={e}><small>{e}</small></div>)}
          </Alert>
        )}
      </DialogContent>
      <DialogActions><Button onClick={onClose}>Fermer</Button><Button variant="contained" disabled={!file} onClick={run}>{dryRun ? 'Simuler' : 'Importer'}</Button></DialogActions>
    </Dialog>
  )
}
