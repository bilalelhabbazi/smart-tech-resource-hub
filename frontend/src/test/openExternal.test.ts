import { afterEach, describe, expect, it, vi } from 'vitest'
import { openExternal } from '../api/tracking'

const click = (extra: object = {}) => ({ preventDefault: vi.fn(), button: 0, ...extra })

describe('openExternal (« Ouvrir la source »)', () => {
  afterEach(() => vi.restoreAllMocks())

  it('ouvre la source dans un nouvel onglet', () => {
    const tab = { opener: window } as unknown as Window
    const open = vi.spyOn(window, 'open').mockReturnValue(tab)
    const e = click()
    openExternal(e, 'https://www.php.net/manual/en/')
    expect(e.preventDefault).toHaveBeenCalled()
    expect(open).toHaveBeenCalledWith('https://www.php.net/manual/en/', '_blank')
    expect(tab.opener).toBeNull()
  })

  it("ouvre la source dans l'onglet courant si le navigateur bloque les nouveaux onglets", () => {
    vi.spyOn(window, 'open').mockReturnValue(null)
    const assign = vi.fn()
    vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, assign } as Location)
    openExternal(click(), 'https://learningnetwork.cisco.com')
    expect(assign).toHaveBeenCalledWith('https://learningnetwork.cisco.com')
  })

  it('laisse le navigateur gérer Ctrl+clic et clic du milieu', () => {
    const open = vi.spyOn(window, 'open')
    for (const e of [click({ ctrlKey: true }), click({ button: 1 })]) {
      openExternal(e, 'https://example.org')
      expect(e.preventDefault).not.toHaveBeenCalled()
    }
    expect(open).not.toHaveBeenCalled()
  })
})
