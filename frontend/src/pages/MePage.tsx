import { PageBanner } from '../components/Bits'
import { Alert, Box, Button, Card, CardContent, Dialog, DialogActions, DialogContent, DialogTitle, LinearProgress,
  List, ListItem, ListItemText, Stack, Tab, Tabs, Typography } from '@mui/material'
import { useEffect, useState } from 'react'
import { Link as RouterLink, useNavigate } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import type { HistoryItem, Page, Progress, ResourceCard } from '../api/types'
import ResourceCardView from '../components/ResourceCardView'
import { useAuth } from '../context/AuthContext'
import { useNotify } from '../context/Notify'

const EVENT_LABELS: Record<string, string> = {
  VIEW: 'Consultée', CLICK: 'Clic', RECO_CLICK: 'Ouverte depuis une recommandation', OUTBOUND_CLICK: 'Source ouverte',
  FAVORITE: 'Ajoutée aux favoris', UNFAVORITE: 'Retirée des favoris', RATING: 'Notée', SEARCH: 'Recherche',
  PROGRESS_START: 'Commencée', PROGRESS_UPDATE: 'Progression', PROGRESS_COMPLETE: 'Terminée', VIDEO_PLAY: 'Vidéo lancée',
}

const grid = { display: 'grid', gridTemplateColumns: { xs: '1fr', sm: 'repeat(2,1fr)', lg: 'repeat(4,1fr)' }, gap: 2 }

export default function MePage() {
  const { user, logout } = useAuth()
  const notify = useNotify()
  const nav = useNavigate()
  const [tab, setTab] = useState(0)
  const [favs, setFavs] = useState<Page<ResourceCard> | null>(null)
  const [progress, setProgress] = useState<Progress[]>([])
  const [history, setHistory] = useState<Page<HistoryItem> | null>(null)
  const [confirm, setConfirm] = useState<'history' | 'account' | null>(null)

  const load = () => {
    api.get<Page<ResourceCard>>('/me/favorites').then((r) => setFavs(r.data)).catch(() => undefined)
    api.get<Progress[]>('/me/progress').then((r) => setProgress(r.data)).catch(() => undefined)
    api.get<Page<HistoryItem>>('/me/history').then((r) => setHistory(r.data)).catch(() => undefined)
  }
  useEffect(load, [])

  const doConfirm = async () => {
    try {
      if (confirm === 'history') {
        await api.delete('/me/history'); notify('Historique supprimé'); load()
      } else if (confirm === 'account') {
        await api.delete('/me'); logout(); nav('/'); notify('Compte supprimé')
      }
    } catch (e) { notify(errorMessage(e), 'error') }
    setConfirm(null)
  }

  return (
    <>
      <PageBanner crumbs={[{ label: 'Accueil', to: '/' }, { label: 'Mon espace' }]} title="Mon espace"
        description={`${user?.displayName ?? ''} · ${user?.email ?? ''}`} />
      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 3 }} variant="scrollable">
        <Tab label={`Favoris${favs ? ` (${favs.totalElements})` : ''}`} />
        <Tab label={`En cours (${progress.filter((p) => p.status === 'IN_PROGRESS').length})`} />
        <Tab label="Historique" />
        <Tab label="Données & confidentialité" />
      </Tabs>

      {tab === 0 && (favs?.content.length ? <Box sx={grid}>{favs.content.map((r) => <ResourceCardView key={r.id} r={r} />)}</Box>
        : <Alert severity="info">Aucun favori pour le moment. <RouterLink to="/catalog">Explorer le catalogue</RouterLink></Alert>)}

      {tab === 1 && (progress.length ? (
        <Box sx={grid}>
          {progress.map((p) => (
            <Box key={p.resource.id}>
              <ResourceCardView r={p.resource} compact />
              <LinearProgress variant="determinate" value={p.percent} sx={{ mt: 1, height: 6, borderRadius: 3 }}
                color={p.status === 'COMPLETED' ? 'success' : 'primary'} aria-label={`Progression ${p.percent} %`} />
              <Typography variant="caption">{p.status === 'COMPLETED' ? 'Terminé' : `${p.percent} %`}</Typography>
            </Box>
          ))}
        </Box>) : <Alert severity="info">Indiquez votre progression depuis la fiche d'une ressource.</Alert>)}

      {tab === 2 && (
        <Card><List dense>
          {history?.content.map((h) => (
            <ListItem key={h.eventId} divider>
              <ListItemText
                primary={h.resource ? <RouterLink to={`/resources/${h.resource.id}`}>{h.resource.title}</RouterLink> : EVENT_LABELS[h.type] ?? h.type}
                secondary={`${EVENT_LABELS[h.type] ?? h.type} · ${new Date(h.at).toLocaleString('fr-FR')}`} />
            </ListItem>
          ))}
          {history && history.content.length === 0 && <ListItem><ListItemText primary="Historique vide" /></ListItem>}
        </List></Card>
      )}

      {tab === 3 && (
        <Stack spacing={2} sx={{ maxWidth: 720 }}>
          <Card><CardContent>
            <Typography variant="h6">Ce que nous collectons</Typography>
            <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
              Votre compte, vos préférences déclarées et vos interactions sur la plateforme (consultations, favoris, notes,
              progression, recherches). Un clic vers un site externe ne nous permet pas de connaître le temps passé sur ce site.
              Vous pouvez désactiver l'utilisation de vos consultations dans vos préférences.
            </Typography>
            <Button sx={{ mt: 1 }} component={RouterLink} to="/onboarding">Gérer mes préférences</Button>
          </CardContent></Card>
          <Card><CardContent>
            <Typography variant="h6">Supprimer mon historique</Typography>
            <Typography variant="body2" color="text.secondary" sx={{ my: 1 }}>Efface vos événements et recherches. Vos favoris et notes sont conservés.</Typography>
            <Button color="warning" variant="outlined" onClick={() => setConfirm('history')}>Supprimer l'historique</Button>
          </CardContent></Card>
          <Card><CardContent>
            <Typography variant="h6">Supprimer mon compte</Typography>
            <Typography variant="body2" color="text.secondary" sx={{ my: 1 }}>Suppression définitive du compte et de toutes les données associées.</Typography>
            <Button color="error" variant="contained" onClick={() => setConfirm('account')}>Supprimer mon compte</Button>
          </CardContent></Card>
        </Stack>
      )}

      <Dialog open={!!confirm} onClose={() => setConfirm(null)}>
        <DialogTitle>Confirmer la suppression</DialogTitle>
        <DialogContent>Cette action est irréversible.</DialogContent>
        <DialogActions>
          <Button onClick={() => setConfirm(null)}>Annuler</Button>
          <Button color="error" variant="contained" onClick={doConfirm}>Supprimer</Button>
        </DialogActions>
      </Dialog>
    </>
  )
}
