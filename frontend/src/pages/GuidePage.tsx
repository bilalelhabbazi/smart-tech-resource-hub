import GuideView from '../components/GuideView'

/** Guide de l'utilisateur (comptes connectés). */
export default function GuidePage() {
  return <GuideView endpoint="/me/guide" crumbs={[{ label: 'Accueil', to: '/' }, { label: "Guide d'utilisation" }]} />
}
