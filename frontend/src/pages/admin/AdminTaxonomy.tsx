import { Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, FormControlLabel, Link, Stack, Switch,
  Table, TableBody, TableCell, TableHead, TableRow, TextField, Typography } from '@mui/material'
import { useCallback, useEffect, useState } from 'react'
import { api, errorMessage } from '../../api/client'
import type { ImportReport, Source, Taxonomy } from '../../api/types'
import { useNotify } from '../../context/Notify'
import { Section, fmtDate } from './common'

type SourceForm = Omit<Source, 'id' | 'lastSyncAt'>
const EMPTY_SOURCE: SourceForm = { name: '', kind: 'API', connector: 'GITHUB', baseUrl: '', enabled: false, syncQuery: '', syncIntervalH: 24, dailyQuota: 30, autoApprove: false, termsUrl: '' }

export default function AdminTaxonomy() {
  const notify = useNotify()
  const [tax, setTax] = useState<Taxonomy | null>(null)
  const [techs, setTechs] = useState<{ id: number; name: string }[]>([])
  const [sources, setSources] = useState<Source[]>([])
  const [connectors, setConnectors] = useState<string[]>([])
  const [newCat, setNewCat] = useState('')
  const [newTech, setNewTech] = useState('')
  const [edit, setEdit] = useState<{ id: number | null; form: SourceForm } | null>(null)

  const load = useCallback(() => {
    api.get<Taxonomy>('/taxonomy').then((r) => setTax(r.data)).catch(() => undefined)
    api.get('/admin/technologies').then((r) => setTechs(r.data)).catch(() => undefined)
    api.get<Source[]>('/admin/sources').then((r) => setSources(r.data)).catch(() => undefined)
    api.get<string[]>('/admin/sources/connectors').then((r) => setConnectors(r.data)).catch(() => undefined)
  }, [])
  useEffect(load, [load])

  const act = async (fn: () => Promise<unknown>, ok: string) => {
    try { await fn(); notify(ok); load() } catch (e) { notify(errorMessage(e), 'error') }
  }
  const sync = async (s: Source, dryRun: boolean) => {
    try {
      const { data } = await api.post<ImportReport>(`/admin/sources/${s.id}/sync`, null, { params: { dryRun } })
      notify(`${s.name} : ${data.found} trouvée(s), ${data.created} créée(s), ${data.updated} mise(s) à jour, ${data.duplicates} doublon(s)`, 'info')
      load()
    } catch (e) { notify(errorMessage(e), 'error') }
  }
  const saveSource = () => edit && act(() => edit.id == null ? api.post('/admin/sources', edit.form) : api.put(`/admin/sources/${edit.id}`, edit.form), 'Source enregistrée').then(() => setEdit(null))
  const f = edit?.form
  const setF = (p: Partial<SourceForm>) => setEdit((e) => (e ? { ...e, form: { ...e.form, ...p } } : e))

  return (
    <>
      <Typography variant="h5" sx={{ mb: 2 }}>Taxonomie & sources</Typography>
      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', lg: '1fr 1fr' }, gap: 3 }}>
        <Section title="Catégories">
          <Stack direction="row" spacing={1} sx={{ mb: 2 }}>
            <TextField size="small" label="Nouvelle catégorie" value={newCat} onChange={(e) => setNewCat(e.target.value)} />
            <Button variant="contained" disabled={!newCat.trim()} onClick={() => act(() => api.post('/admin/categories', { name: newCat }), 'Catégorie créée').then(() => setNewCat(''))}>Ajouter</Button>
          </Stack>
          <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1 }}>
            {tax?.categories.map((c) => (
              <Chip key={c.id} label={`${c.name} (${c.resourceCount})`}
                onDelete={c.resourceCount === 0 ? () => act(() => api.delete(`/admin/categories/${c.id}`), 'Catégorie supprimée') : undefined} />
            ))}
          </Stack>
        </Section>
        <Section title={`Technologies (${techs.length})`}>
          <Stack direction="row" spacing={1} sx={{ mb: 2 }}>
            <TextField size="small" label="Nouvelle technologie" value={newTech} onChange={(e) => setNewTech(e.target.value)} />
            <Button variant="contained" disabled={!newTech.trim()} onClick={() => act(() => api.post('/admin/technologies', { name: newTech }), 'Technologie ajoutée').then(() => setNewTech(''))}>Ajouter</Button>
          </Stack>
          <Box sx={{ maxHeight: 240, overflowY: 'auto' }}>
            <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1 }}>
              {techs.map((t) => <Chip key={t.id} size="small" label={t.name}
                onDelete={() => window.confirm(`Supprimer ${t.name} ?`) && act(() => api.delete(`/admin/technologies/${t.id}`), 'Technologie supprimée')} />)}
            </Stack>
          </Box>
        </Section>
      </Box>

      <Section title="Sources & connecteurs" action={<Button variant="contained" onClick={() => setEdit({ id: null, form: { ...EMPTY_SOURCE } })}>Nouvelle source API</Button>}>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Les connecteurs utilisent uniquement les API officielles et récupèrent les métadonnées autorisées. Vérifiez les conditions
          d'utilisation et les quotas avant d'activer une source. Les éléments importés restent « en revue » sauf publication automatique.
        </Typography>
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead><TableRow><TableCell>Nom</TableCell><TableCell>Type</TableCell><TableCell>Requête</TableCell><TableCell>Quota / fréquence</TableCell>
              <TableCell>Active</TableCell><TableCell>Dernière synchro</TableCell><TableCell align="right">Actions</TableCell></TableRow></TableHead>
            <TableBody>
              {sources.map((s) => (
                <TableRow key={s.id}>
                  <TableCell>{s.name}{s.termsUrl && <Link href={s.termsUrl} target="_blank" rel="noopener noreferrer" sx={{ ml: 1, fontSize: 12 }}>conditions</Link>}</TableCell>
                  <TableCell>{s.kind}{s.connector ? ` · ${s.connector}` : ''}</TableCell>
                  <TableCell>{s.syncQuery ?? '—'}</TableCell>
                  <TableCell>{s.kind === 'API' ? `${s.dailyQuota} / ${s.syncIntervalH} h` : '—'}</TableCell>
                  <TableCell>{s.enabled ? 'Oui' : 'Non'}</TableCell>
                  <TableCell>{fmtDate(s.lastSyncAt)}</TableCell>
                  <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                    {s.connector && <>
                      <Button size="small" onClick={() => sync(s, true)}>Simuler</Button>
                      <Button size="small" onClick={() => sync(s, false)}>Synchroniser</Button>
                    </>}
                    <Button size="small" onClick={() => setEdit({ id: s.id, form: { ...s } })}>Modifier</Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Box>
      </Section>

      <Dialog open={!!edit} onClose={() => setEdit(null)} maxWidth="sm" fullWidth>
        <DialogTitle>{edit?.id ? 'Modifier la source' : 'Nouvelle source'}</DialogTitle>
        {f && (
          <DialogContent>
            <Stack spacing={2} sx={{ pt: 1 }}>
              <TextField label="Nom" value={f.name} onChange={(e) => setF({ name: e.target.value })} />
              <TextField select label="Type" value={f.kind} onChange={(e) => setF({ kind: e.target.value })} slotProps={{ select: { native: true } }}>
                <option value="API">API</option><option value="MANUAL">Manuelle</option>
              </TextField>
              {f.kind === 'API' && (
                <TextField select label="Connecteur" value={f.connector ?? ''} onChange={(e) => setF({ connector: e.target.value })} slotProps={{ select: { native: true } }}>
                  {connectors.map((c) => <option key={c} value={c}>{c}</option>)}
                </TextField>
              )}
              <TextField label="Requête de synchronisation" helperText="GitHub : syntaxe de recherche (ex. topic:python stars:>500) · YouTube : mots-clés · Stack Exchange : tag"
                value={f.syncQuery ?? ''} onChange={(e) => setF({ syncQuery: e.target.value })} />
              <Stack direction="row" spacing={2}>
                <TextField type="number" label="Quota par synchro" value={f.dailyQuota} onChange={(e) => setF({ dailyQuota: Number(e.target.value) })} />
                <TextField type="number" label="Intervalle (heures)" value={f.syncIntervalH} onChange={(e) => setF({ syncIntervalH: Number(e.target.value) })} />
              </Stack>
              <TextField label="URL de base" value={f.baseUrl ?? ''} onChange={(e) => setF({ baseUrl: e.target.value })} />
              <TextField label="Conditions d'utilisation (URL)" value={f.termsUrl ?? ''} onChange={(e) => setF({ termsUrl: e.target.value })} />
              <FormControlLabel control={<Switch checked={f.enabled} onChange={(e) => setF({ enabled: e.target.checked })} />} label="Synchronisation planifiée active" />
              <FormControlLabel control={<Switch checked={f.autoApprove} onChange={(e) => setF({ autoApprove: e.target.checked })} />} label="Publier automatiquement les éléments importés" />
            </Stack>
          </DialogContent>
        )}
        <DialogActions><Button onClick={() => setEdit(null)}>Annuler</Button><Button variant="contained" onClick={saveSource}>Enregistrer</Button></DialogActions>
      </Dialog>
    </>
  )
}
