import { Box, Button, Stack, Table, TableBody, TableCell, TableHead, TableRow, TextField, Typography } from '@mui/material'
import { useCallback, useEffect, useState } from 'react'
import { api, errorMessage } from '../../api/client'
import type { AdminUser, AuditEntry } from '../../api/types'
import { useNotify } from '../../context/Notify'
import { Section, fmtDate } from './common'

export default function AdminUsers() {
  const notify = useNotify()
  const [q, setQ] = useState('')
  const [users, setUsers] = useState<AdminUser[]>([])
  const [audit, setAudit] = useState<AuditEntry[]>([])
  const load = useCallback(() => {
    api.get<{ content: AdminUser[] }>('/admin/users', { params: { q } }).then((r) => setUsers(r.data.content)).catch((e) => notify(errorMessage(e), 'error'))
    api.get<AuditEntry[]>('/admin/audit').then((r) => setAudit(r.data)).catch(() => undefined)
  }, [q, notify])
  useEffect(load, [load])
  const update = async (u: AdminUser, patch: { role?: string; enabled?: boolean }) => {
    try { await api.patch(`/admin/users/${u.id}`, patch); notify('Utilisateur mis à jour'); load() } catch (e) { notify(errorMessage(e), 'error') }
  }
  return (
    <>
      <Typography variant="h5" sx={{ mb: 2 }}>Utilisateurs & audit</Typography>
      <Section title="Utilisateurs" action={<TextField size="small" label="Rechercher" value={q} onChange={(e) => setQ(e.target.value)} />}>
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead><TableRow><TableCell>Email</TableCell><TableCell>Nom</TableCell><TableCell>Rôle</TableCell><TableCell>Actif</TableCell>
              <TableCell>Inscrit le</TableCell><TableCell>Dernière connexion</TableCell><TableCell align="right">Actions</TableCell></TableRow></TableHead>
            <TableBody>
              {users.map((u) => (
                <TableRow key={u.id}>
                  <TableCell>{u.email}</TableCell><TableCell>{u.displayName}</TableCell><TableCell>{u.role}</TableCell>
                  <TableCell>{u.enabled ? 'Oui' : 'Non'}</TableCell><TableCell>{fmtDate(u.createdAt)}</TableCell><TableCell>{fmtDate(u.lastLoginAt)}</TableCell>
                  <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                    <Stack direction="row" spacing={1} sx={{ justifyContent: 'flex-end' }}>
                      <Button size="small" onClick={() => update(u, { role: u.role === 'ADMIN' ? 'USER' : 'ADMIN' })}>{u.role === 'ADMIN' ? 'Retirer admin' : 'Promouvoir admin'}</Button>
                      <Button size="small" color={u.enabled ? 'error' : 'success'} onClick={() => update(u, { enabled: !u.enabled })}>{u.enabled ? 'Désactiver' : 'Réactiver'}</Button>
                    </Stack>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Box>
      </Section>
      <Section title="Journal d'audit (actions sensibles)">
        <Table size="small">
          <TableHead><TableRow><TableCell>Date</TableCell><TableCell>Auteur</TableCell><TableCell>Action</TableCell><TableCell>Cible</TableCell><TableCell>Détails</TableCell></TableRow></TableHead>
          <TableBody>
            {audit.map((a) => (
              <TableRow key={a.id}><TableCell sx={{ whiteSpace: 'nowrap' }}>{fmtDate(a.createdAt)}</TableCell><TableCell>{a.actor}</TableCell>
                <TableCell>{a.action}</TableCell><TableCell>{a.target}</TableCell><TableCell sx={{ maxWidth: 400, fontSize: 12 }}>{a.details}</TableCell></TableRow>
            ))}
          </TableBody>
        </Table>
      </Section>
    </>
  )
}
