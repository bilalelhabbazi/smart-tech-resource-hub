import { Box, Chip, Typography } from '@mui/material'
import type { ReactNode } from 'react'
import { BorderBox } from '../../components/Bits'
import { C } from '../../theme'

export function Stat({ label, value, hint }: { label: string; value: ReactNode; hint?: string }) {
  return (
    <Box sx={{ border: `1px solid ${C.border}`, borderRadius: '6px', p: 2 }}>
      <Typography sx={{ fontSize: 12, color: C.muted, fontWeight: 600 }}>{label}</Typography>
      <Typography sx={{ fontSize: 28, fontWeight: 600, lineHeight: 1.3, my: 0.25 }}>{value}</Typography>
      {hint && <Typography variant="caption" color="text.secondary">{hint}</Typography>}
    </Box>
  )
}

/** Section d'administration : boîte bordée avec en-tête gris. */
export function Section({ title, children, action }: { title: string; children: ReactNode; action?: ReactNode }) {
  return (
    <BorderBox title={title} actions={action} sx={{ mb: 3 }}>
      <Box sx={{ p: 2 }}>{children}</Box>
    </BorderBox>
  )
}

const STATUS_COLOR: Record<string, 'success' | 'warning' | 'error' | 'default' | 'info'> = {
  ACTIVE: 'success', VALIDATED: 'success', SUCCESS: 'success', PENDING_REVIEW: 'warning', TO_VERIFY: 'warning',
  CANDIDATE: 'info', PARTIAL: 'warning', RUNNING: 'info', UNAVAILABLE: 'error', REJECTED: 'error', FAILED: 'error',
  RETIRED: 'default', ARCHIVED: 'default',
}
export function StatusChip({ status, label }: { status: string; label?: string }) {
  return <Chip size="small" label={label ?? status} color={STATUS_COLOR[status] ?? 'default'} />
}

export const fmtDate = (d: string | null | undefined) => (d ? new Date(d).toLocaleString('fr-FR') : '—')
export const pct = (v: number | null | undefined, digits = 1) => (v == null ? '—' : `${(v * 100).toFixed(digits)} %`)
export const num = (v: number | null | undefined, digits = 3) => (v == null ? '—' : v.toFixed(digits))
