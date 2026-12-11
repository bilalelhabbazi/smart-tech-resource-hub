import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import GuideView from '../components/GuideView'

const get = vi.fn()
vi.mock('../api/client', () => ({ api: { get: (...a: unknown[]) => get(...a) }, errorMessage: () => 'Accès refusé' }))

const guide = {
  title: "Guide de l'administrateur", audience: 'ADMIN', intro: 'Intro',
  sections: [
    { id: 'moteur', title: 'Piloter le moteur', steps: ['Choisir le mode'], items: [{ term: 'Automatique', text: 'Meilleur modèle validé' }] },
    { id: 'modeles', title: 'Modèles et MLOps', tips: ['Porte de qualité'], steps: ['Lancer'] },
  ],
}

describe('GuideView', () => {
  it("charge le guide du rôle demandé et filtre les sections", async () => {
    get.mockResolvedValueOnce({ data: guide })
    render(<MemoryRouter><GuideView endpoint="/admin/guide" banner={false} crumbs={[]} /></MemoryRouter>)
    expect(get).toHaveBeenCalledWith('/admin/guide')
    await waitFor(() => expect(screen.getByText('1. Piloter le moteur')).toBeTruthy())
    fireEvent.change(screen.getByPlaceholderText('Rechercher dans le guide…'), { target: { value: 'qualité' } })
    expect(screen.queryByText('1. Piloter le moteur')).toBeNull()
    expect(screen.getByText('1. Modèles et MLOps')).toBeTruthy()
  })

  it("affiche l'erreur quand le serveur refuse l'accès", async () => {
    get.mockRejectedValueOnce(new Error('403'))
    render(<MemoryRouter><GuideView endpoint="/admin/guide" banner={false} crumbs={[]} /></MemoryRouter>)
    await waitFor(() => expect(screen.getByText('Accès refusé')).toBeTruthy())
  })
})
