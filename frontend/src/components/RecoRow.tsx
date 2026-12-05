import { Box, Button, Skeleton, Stack, Tooltip, Typography } from '@mui/material'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { track } from '../api/tracking'
import type { RecommendationResponse } from '../api/types'
import { C } from '../theme'
import { Label } from './Bits'
import ResourceCardView from './ResourceCardView'

interface Props {
  title: string
  slot: string
  params?: Record<string, string | number | undefined>
  subtitle?: string
  hideWhenEmpty?: boolean
  showModel?: boolean
  columns?: number
  initial?: number
  compact?: boolean
}

/** Liste de recommandations (grille façon « éléments épinglés ») : traçable par requestId, clics journalisés. */
export default function RecoRow({ title, slot, params, subtitle, hideWhenEmpty = true, showModel, columns = 3, initial = 6, compact }: Props) {
  const [data, setData] = useState<RecommendationResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [expanded, setExpanded] = useState(false)
  const key = JSON.stringify(params ?? {})

  useEffect(() => {
    let alive = true
    setLoading(true)
    setExpanded(false)
    api.get<RecommendationResponse>('/recommendations', { params: { slot, ...params } })
      .then((r) => { if (alive) setData(r.data) })
      .catch(() => { if (alive) setData(null) })
      .finally(() => { if (alive) setLoading(false) })
    return () => { alive = false }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [slot, key])

  if (!loading && hideWhenEmpty && (!data || data.items.length === 0)) return null
  const items = data?.items ?? []
  const shown = expanded ? items : items.slice(0, initial)

  return (
    <Box component="section" sx={{ mb: 4 }} aria-label={title || slot}>
      {(title || subtitle) && (
        <Stack direction="row" sx={{ alignItems: 'baseline', mb: 2, pb: 1, gap: 1.5, flexWrap: 'wrap', borderBottom: `1px solid ${C.border}` }}>
          {title && <Typography component="h2" sx={{ fontSize: 18, fontWeight: 700, color: C.heading }}>{title}</Typography>}
          {subtitle && <Typography variant="body2" color="text.secondary">{subtitle}</Typography>}
          {showModel && data && (
            <Tooltip title={`Mode ${data.mode}${data.fallback ? ' — repli' : ''}`}>
              <span><Label>{data.model}{data.modelVersion ? ` · ${data.modelVersion}` : ''}</Label></span>
            </Tooltip>
          )}
        </Stack>
      )}
      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, minmax(0,1fr))', lg: `repeat(${columns}, minmax(0,1fr))` } }}>
        {loading
          ? Array.from({ length: Math.min(initial, columns * 2) }).map((_, i) => <Skeleton key={i} variant="rounded" height={200} />)
          : shown.map((it) => (
            <ResourceCardView key={it.resource.id} r={it.resource} reason={compact ? undefined : it.reason} compact={compact}
              onOpen={() => track({ type: 'RECO_CLICK', resourceId: it.resource.id, slot, requestId: data!.requestId, position: it.position })} />
          ))}
      </Box>
      {!loading && items.length > initial && (
        <Box sx={{ mt: 2, textAlign: 'center' }}>
          <Button size="small" variant="outlined" onClick={() => setExpanded((e) => !e)}>
            {expanded ? 'Afficher moins' : `Afficher ${items.length - initial} de plus`}
          </Button>
        </Box>
      )}
    </Box>
  )
}
