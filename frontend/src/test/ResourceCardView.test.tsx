import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import ResourceCardView from '../components/ResourceCardView'
import type { ResourceCard } from '../api/types'

const r: ResourceCard = {
  id: 7, title: 'The Python Tutorial', description: 'Tutoriel officiel', canonicalUrl: 'https://docs.python.org/3/tutorial',
  thumbnailUrl: null, resourceType: 'DOCUMENTATION', category: 'Python', level: 'BEGINNER', language: 'en',
  estimatedDuration: 600, publisher: 'PSF', technologies: ['Python'], sourceName: 'Python Docs', licenseStatus: 'ALLOWED', status: 'ACTIVE', embedUrl: null,
}

describe('ResourceCardView', () => {
  it('affiche les métadonnées principales et la raison de recommandation', () => {
    render(<MemoryRouter><ResourceCardView r={r} reason="Correspond à vos intérêts : Python" /></MemoryRouter>)
    expect(screen.getByText('The Python Tutorial')).toBeTruthy()
    expect(screen.getByText('Documentation')).toBeTruthy()
    expect(screen.getByText('Débutant')).toBeTruthy()
    expect(screen.getByText('PSF')).toBeTruthy()
    expect(screen.getByText('10 h')).toBeTruthy()
    expect(screen.getByText(/Correspond à vos intérêts : Python/)).toBeTruthy()
    expect(screen.getByRole('link', { name: 'The Python Tutorial' }).getAttribute('href')).toBe('/resources/7')
  })
})
