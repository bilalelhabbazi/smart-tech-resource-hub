import { Box, Link, Stack, Typography } from '@mui/material'
import { Link as RouterLink } from 'react-router-dom'
import { duration, LANG_LABELS, LEVEL_LABELS, TYPE_LABELS } from '../api/labels'
import type { ResourceCard } from '../api/types'
import { C, TYPE_COLORS } from '../theme'
import { viewerFor } from './inPlatform'
import { Label, Topic, TypeBadge, techSlug } from './Bits'

const Dot = () => <Box component="span" sx={{ mx: 0.75, color: '#b9bcc2' }}>•</Box>

/** Ligne de liste au style « discussion » : pastille, titre, extrait, méta-ligne, étiquettes. */
export default function ResourceRow({ r }: { r: ResourceCard }) {
  const meta = [
    r.level && LEVEL_LABELS[r.level],
    duration(r.estimatedDuration),
    r.language && (LANG_LABELS[r.language] ?? r.language),
    r.publisher,
  ].filter(Boolean) as string[]
  return (
    <Box component="li" sx={{ listStyle: 'none', px: { xs: 2, md: 2.5 }, py: 2, borderTop: `1px solid ${C.borderMuted}`,
      display: 'flex', gap: 2, transition: 'background-color .12s', '&:first-of-type': { borderTop: 0 },
      '&:hover': { bgcolor: '#fafbfc' } }}>
      <TypeBadge type={r.resourceType} />
      <Box sx={{ flexGrow: 1, minWidth: 0 }}>
        <Link component={RouterLink} to={`/resources/${r.id}`}
          sx={{ fontSize: 16, fontWeight: 700, lineHeight: 1.35, color: C.heading, display: 'block',
            '&:hover': { color: C.accent, textDecoration: 'none' } }}>
          {r.title}
        </Link>
        {r.description && (
          <Typography variant="body2" sx={{ mt: 0.5, color: '#4a505b', display: '-webkit-box', WebkitLineClamp: 2,
            WebkitBoxOrient: 'vertical', overflow: 'hidden', maxWidth: 820 }}>{r.description}</Typography>
        )}
        <Stack direction="row" sx={{ flexWrap: 'wrap', alignItems: 'center', rowGap: 0.75, columnGap: 1, mt: 1 }}>
          <Label color={TYPE_COLORS[r.resourceType]}>{TYPE_LABELS[r.resourceType]}</Label>
          {viewerFor(r) !== 'link' && <Label color={C.success}>Dans la plateforme</Label>}
          <Box component="span" sx={{ fontSize: 13, color: C.muted }}>
            {meta.map((m, i) => <span key={i}>{i > 0 && <Dot />}{m}</span>)}
            {r.category && <>{meta.length > 0 && <Dot />}<Box component="span" sx={{ fontWeight: 600, color: '#4a505b' }}>{r.category}</Box></>}
          </Box>
        </Stack>
        {r.technologies.length > 0 && (
          <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75, mt: 1 }}>
            {r.technologies.slice(0, 6).map((t) => <Topic key={t} name={t} to={`/catalog?technology=${techSlug(t)}`} />)}
          </Stack>
        )}
      </Box>
      {r.thumbnailUrl && (
        <Link component={RouterLink} to={`/resources/${r.id}`} sx={{ flexShrink: 0, display: { xs: 'none', sm: 'block' } }}>
          <Box component="img" src={r.thumbnailUrl} alt="" loading="lazy"
            sx={{ width: 168, aspectRatio: '16 / 9', objectFit: 'cover', borderRadius: '6px', border: `1px solid ${C.border}` }} />
        </Link>
      )}
    </Box>
  )
}
