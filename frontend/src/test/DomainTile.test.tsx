import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import DomainTile from '../components/DomainTile'
import type { Domain } from '../api/types'

const d: Domain = {
  id: 1, name: 'Cybersecurity', slug: 'cybersecurity', description: 'Protéger les systèmes.', kind: 'DOMAIN', resourceCount: 55,
  subdomains: Array.from({ length: 8 }, (_, i) => ({
    id: i, name: `S${i}`, slug: `s${i}`, description: null, languages: [], frameworks: [], tools: [], careers: [],
    levelHint: null, resourceCount: 1, typeCounts: {},
  })),
}

describe('DomainTile', () => {
  it('affiche le domaine, ses compteurs et pointe vers sa page', () => {
    render(<MemoryRouter><DomainTile d={d} /></MemoryRouter>)
    expect(screen.getByText('Cybersecurity')).toBeTruthy()
    expect(screen.getByText('55')).toBeTruthy()
    expect(screen.getByText('8')).toBeTruthy()
    expect(screen.getByRole('link').getAttribute('href')).toBe('/domains/cybersecurity')
  })
})
