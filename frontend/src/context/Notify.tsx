import { Alert, Snackbar } from '@mui/material'
import { createContext, useCallback, useContext, useState, type ReactNode } from 'react'

type Severity = 'success' | 'error' | 'info' | 'warning'
const Ctx = createContext<(msg: string, severity?: Severity) => void>(() => undefined)

export function NotifyProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<{ msg: string; severity: Severity; open: boolean }>({ msg: '', severity: 'info', open: false })
  const notify = useCallback((msg: string, severity: Severity = 'success') => setState({ msg, severity, open: true }), [])
  return (
    <Ctx.Provider value={notify}>
      {children}
      <Snackbar open={state.open} autoHideDuration={5000} onClose={() => setState((s) => ({ ...s, open: false }))}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'center' }}>
        <Alert severity={state.severity} variant="filled" onClose={() => setState((s) => ({ ...s, open: false }))}>{state.msg}</Alert>
      </Snackbar>
    </Ctx.Provider>
  )
}

// eslint-disable-next-line react-refresh/only-export-components
export const useNotify = () => useContext(Ctx)
