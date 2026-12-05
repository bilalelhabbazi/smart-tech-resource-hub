import { createTheme } from '@mui/material/styles'

/**
 * Palette « communauté d'entreprise » (inspirée des thèmes de forums professionnels type Vanilla) :
 * barre de titre bleue, bannière d'accueil, panneaux blancs bordés, typographie Open Sans.
 */
export const C = {
  canvas: '#ffffff',
  page: '#f5f6f7',
  subtle: '#f7f8f9',
  inset: '#eef0f3',
  border: '#dddee0',
  borderMuted: '#ebecee',
  fg: '#2b2d33',
  heading: '#0f1923',
  muted: '#6b717c',
  accent: '#037dbc',
  accentDark: '#02618f',
  accentSubtle: '#e6f2f9',
  success: '#1e8e3e',
  successHover: '#187634',
  danger: '#d0021b',
  attention: '#b45309',
  header: '#037dbc',
  headerBorder: 'rgba(255,255,255,0.28)',
  footer: '#0d2a3e',
  shadow: '0 1px 3px rgba(15,25,35,0.06), 0 1px 2px rgba(15,25,35,0.04)',
  shadowHover: '0 6px 18px rgba(15,25,35,0.10)',
}

const FONT = '"Open Sans", -apple-system, BlinkMacSystemFont, "Segoe UI", Helvetica, Arial, sans-serif'

export const theme = createTheme({
  palette: {
    mode: 'light',
    primary: { main: C.accent, dark: C.accentDark, contrastText: '#fff' },
    secondary: { main: C.success, dark: C.successHover, contrastText: '#fff' },
    success: { main: C.success },
    error: { main: C.danger },
    warning: { main: C.attention },
    background: { default: C.canvas, paper: C.canvas },
    text: { primary: C.fg, secondary: C.muted },
    divider: C.border,
  },
  shape: { borderRadius: 6 },
  typography: {
    fontFamily: FONT,
    fontSize: 14,
    h3: { fontSize: 32, fontWeight: 700, color: C.heading },
    h4: { fontSize: 26, fontWeight: 700, color: C.heading },
    h5: { fontSize: 20, fontWeight: 700, color: C.heading },
    h6: { fontSize: 16, fontWeight: 700, color: C.heading },
    subtitle1: { fontWeight: 600 },
    subtitle2: { fontWeight: 600, fontSize: 14 },
    body2: { fontSize: 14, lineHeight: 1.55 },
    caption: { fontSize: 12 },
    button: { textTransform: 'none', fontWeight: 600, fontSize: 14 },
  },
  components: {
    MuiCssBaseline: {
      styleOverrides: {
        body: { backgroundColor: C.canvas, color: C.fg, WebkitFontSmoothing: 'antialiased' },
        a: { color: C.accent, textDecoration: 'none' },
        'a:hover': { textDecoration: 'underline' },
        '::selection': { backgroundColor: 'rgba(3,125,188,0.18)' },
      },
    },
    MuiLink: { defaultProps: { underline: 'hover' } },
    MuiPaper: { styleOverrides: { root: { backgroundImage: 'none' } } },
    MuiCard: {
      defaultProps: { variant: 'outlined', elevation: 0 },
      styleOverrides: { root: { borderColor: C.border, borderRadius: 6, boxShadow: C.shadow } },
    },
    MuiCardContent: { styleOverrides: { root: { padding: 20, '&:last-child': { paddingBottom: 20 } } } },
    MuiButton: {
      defaultProps: { disableElevation: true, disableRipple: true },
      styleOverrides: {
        root: { borderRadius: 6, minHeight: 36, padding: '6px 16px', lineHeight: '22px', transition: 'all .15s' },
        sizeSmall: { minHeight: 30, padding: '3px 12px', fontSize: 13 },
        sizeLarge: { minHeight: 44, padding: '10px 22px', fontSize: 15 },
        contained: { '&:hover': { backgroundColor: C.accentDark } },
        outlined: {
          color: C.accent, backgroundColor: C.canvas, borderColor: C.accent,
          '&:hover': { backgroundColor: C.accent, color: '#fff', borderColor: C.accent },
        },
        text: { color: C.accent, '&:hover': { backgroundColor: C.accentSubtle } },
      },
    },
    MuiChip: {
      styleOverrides: {
        root: { borderRadius: 4, height: 24, fontSize: 12, fontWeight: 600 },
        outlined: { borderColor: C.border, color: C.muted },
        label: { paddingLeft: 8, paddingRight: 8 },
      },
    },
    MuiAppBar: { defaultProps: { elevation: 0 } },
    MuiOutlinedInput: {
      styleOverrides: {
        root: {
          borderRadius: 6, backgroundColor: C.canvas, fontSize: 14,
          '& .MuiOutlinedInput-notchedOutline': { borderColor: C.border },
          '&:hover .MuiOutlinedInput-notchedOutline': { borderColor: '#b9bcc2' },
          '&.Mui-focused .MuiOutlinedInput-notchedOutline': { borderColor: C.accent, borderWidth: 1, boxShadow: '0 0 0 3px rgba(3,125,188,0.15)' },
        },
      },
    },
    MuiTextField: { defaultProps: { size: 'small' } },
    MuiFormControl: { defaultProps: { size: 'small' } },
    MuiSelect: { defaultProps: { size: 'small' } },
    MuiInputLabel: { styleOverrides: { root: { fontSize: 14 } } },
    MuiTableCell: {
      styleOverrides: {
        root: { borderColor: C.borderMuted, fontSize: 14 },
        head: { fontWeight: 700, color: C.heading, backgroundColor: C.subtle, fontSize: 13 },
      },
    },
    MuiTab: { styleOverrides: { root: { textTransform: 'none', fontWeight: 600, minHeight: 48, color: C.muted, '&.Mui-selected': { color: C.accent } } } },
    MuiTabs: { styleOverrides: { indicator: { backgroundColor: C.accent, height: 3, borderRadius: 2 } } },
    MuiTooltip: { styleOverrides: { tooltip: { backgroundColor: C.heading, fontSize: 12 } } },
    MuiLinearProgress: { styleOverrides: { root: { backgroundColor: C.inset, borderRadius: 4 } } },
    MuiDialog: { styleOverrides: { paper: { borderRadius: 8, border: `1px solid ${C.border}` } } },
    MuiAlert: { styleOverrides: { root: { borderRadius: 6 } } },
    MuiMenu: { styleOverrides: { paper: { border: `1px solid ${C.border}`, boxShadow: C.shadowHover } } },
  },
})

/** Couleur par type de ressource (barres, pastilles). */
export const TYPE_COLORS: Record<string, string> = {
  COURSE: '#7b4fd6', VIDEO: '#d93a3a', DOCUMENTATION: '#1e8e3e', REPOSITORY: '#4a5568', ARTICLE: '#c27c0e',
  TOOL: '#037dbc', BOOK: '#9c4a1a', DATASET: '#137f87', CERTIFICATION: '#d4680f',
}

/** Pastilles de couleur des technologies (convention « linguist »). */
const TECH_COLORS: Record<string, string> = {
  python: '#3572A5', java: '#b07219', javascript: '#f1e05a', typescript: '#3178c6', html: '#e34c26', css: '#663399',
  react: '#61dafb', 'node.js': '#3c873a', 'spring boot': '#6db33f', sql: '#e38c00', postgresql: '#336791',
  docker: '#384d54', kubernetes: '#326ce5', go: '#00ADD8', c: '#555555', git: '#f05032', 'machine learning': '#a97bff',
  'deep learning': '#ff6f00', pandas: '#150458', 'scikit-learn': '#f7931e', redis: '#dc382d', mongodb: '#47a248',
  sécurité: '#d1242f', kafka: '#231f20', aws: '#ff9900', azure: '#0078d4',
}
export function techColor(name: string): string {
  const k = name.toLowerCase()
  if (TECH_COLORS[k]) return TECH_COLORS[k]
  let h = 0
  for (const ch of k) h = (h * 31 + ch.charCodeAt(0)) % 360
  return `hsl(${h} 55% 45%)`
}
